package fi.radioplus.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.RemoteException;

import com.hcn.autoradio.IRadioServiceAPI;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.HashMap;
import java.util.Map;

/** Selects a known contract by inspecting the installed stock APK, without loading its code. */
final class RadioApiFactory {
    static final String DESCRIPTOR = "com.hcn.autoradio.IRadioServiceAPI";
    private static final long MAX_APK_BYTES = 100L * 1024 * 1024;
    private static final ExecutorService INSPECTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile Detection latest;
    private static volatile NwdRadioApi resolvedNwd;
    private static volatile ReglinkRadioApi resolvedReglink;
    private static final ReglinkRadioConnectionCache reglinkConnections = new ReglinkRadioConnectionCache();
    private static final SyuRadioApi.Connections syuConnections = new SyuRadioApi.Connections();
    private static final ImotorRadioApi.Connections imotorConnections = new ImotorRadioApi.Connections();
    private static SpdAudioSourceReader spdSource;
    private static final SpdRadioConnectionCache spdConnections = new SpdRadioConnectionCache();
    private static final Map<String, String> cachedFileHashes = new HashMap<>();
    // Shared by the UI and playback bindings, so a channel tap cannot initialize
    // the vendor audio path twice. Accessed only on INSPECTOR.
    private static NwdAudioRouting nwdAudio;
    // One hardware endpoint must have one scan/band state and operation lock,
    // even when the activity and playback service bind independently.
    private static final NwdRadioConnectionCache nwdConnections = new NwdRadioConnectionCache();
    private static final Map<String, String> cachedIdentities = new HashMap<>();
    private static final Map<String, Detection> cachedDetections = new HashMap<>();

    interface Callback { void onResolved(IRadioServiceAPI api, Detection detection); }
    interface DetectionCallback { void onDetected(Detection detection); }

    static final class Detection {
        final RadioBackendProfile profile;
        final String stockVersion;
        final String sha256;
        final String contractHash;
        final String problem;
        final String stockPackage;

        static boolean isUis8581(IRadioServiceAPI api, Detection device) {
            return api instanceof ZeHcnRadioApi || (api instanceof LegacyHcnRadioApi
                    && device != null && device.isUis8581Legacy());
        }

        boolean isUis8581Legacy() {
            return profile == RadioBackendProfile.HCN_LEGACY_25
                    && RadioBackendContract.PACKAGE_NAME.equals(stockPackage)
                    && RadioBackendProfile.isUis8581Legacy(sha256);
        }

        boolean isAtotoA5L() {
            return profile == RadioBackendProfile.HCN_LEGACY_25
                    && RadioBackendContract.PACKAGE_NAME.equals(stockPackage)
                    && RadioBackendProfile.ATOTO_A5L_APK_SHA256.equalsIgnoreCase(sha256);
        }

        boolean isJunsunV1ProC2024() {
            return profile == RadioBackendProfile.HCN_LEGACY_25
                    && RadioBackendContract.PACKAGE_NAME.equals(stockPackage)
                    && RadioBackendProfile.MT8163_20240912_APK_SHA256.equalsIgnoreCase(sha256);
        }

        RadioMetadataReader.ListenerMode listenerMode() {
            if (profile == RadioBackendProfile.HCN_ZE_31
                    && RadioBackendContract.PACKAGE_NAME.equals(stockPackage)
                    && RadioBackendProfile.ZE_20260317_APK_SHA256.equalsIgnoreCase(sha256)) {
                return RadioMetadataReader.ListenerMode.JUNSUN_ZE;
            }
            if (isUis8581Legacy()) return RadioMetadataReader.ListenerMode.UIS8581_LEGACY;
            if (isAtotoA5L()) return RadioMetadataReader.ListenerMode.ATOTO;
            if (isJunsunV1ProC2024()) return RadioMetadataReader.ListenerMode.JUNSUN_V1_PRO_C;
            return RadioMetadataReader.ListenerMode.STANDARD;
        }

        RadioMetadataReader readerForBinding(RadioMetadataReader current) {
            // A normal UI return reuses the listener and any event-only station name.
            // Keep the cached modes distinct so a factory app change starts fresh.
            RadioMetadataReader.ListenerMode mode = listenerMode();
            return current.listenerMode == mode ? current : new RadioMetadataReader(mode);
        }

        Detection(RadioBackendProfile profile, String version, String hash, String problem) {
            this(profile, profile.stockPackage(), version, hash, problem);
        }

        Detection(RadioBackendProfile profile, String stockPackage, String version, String hash, String problem) {
            this(profile, stockPackage, version, hash, hash, problem);
        }

        Detection(RadioBackendProfile profile, String stockPackage, String version, String hash,
                String contractHash, String problem) {
            this.profile = profile;
            this.stockPackage = stockPackage;
            this.stockVersion = version;
            this.sha256 = hash;
            this.contractHash = contractHash;
            this.problem = problem;
        }
    }

    private RadioApiFactory() { }

    static void detect(Context context, DetectionCallback callback) {
        Context application = context.getApplicationContext();
        SupportTestLog.init(application);
        INSPECTOR.execute(() -> {
            Detection detection = inspectInstalled(application);
            SupportTestLog.event(SupportTestLog.Event.DETECTED, detection.profile.ordinal(), 0);
            if (latest == null || latest.profile != detection.profile
                    || !latest.sha256.equals(detection.sha256)) {
                resolvedNwd = null;
                resolvedReglink = null;
                reglinkConnections.clear();
            }
            latest = detection;
            MAIN.post(() -> callback.onDetected(detection));
        });
    }

    static void resolve(Context context, IBinder binder, Callback callback) {
        resolve(context, null, binder, callback);
    }

    static void resolve(Context context, Detection expected, IBinder binder, Callback callback) {
        Context application = context.getApplicationContext();
        INSPECTOR.execute(() -> {
            Detection detection = inspectInstalled(application);
            IRadioServiceAPI api = null;
            if (expected != null && (expected.profile != detection.profile
                    || !expected.sha256.equals(detection.sha256))) {
                detection = new Detection(RadioBackendProfile.UNKNOWN, detection.stockPackage,
                        detection.stockVersion, detection.sha256, "The stock APK changed while binding; reopen Radio+");
            }
            if (detection.profile != RadioBackendProfile.UNKNOWN) {
                try {
                    boolean decoder = detection.profile == RadioBackendProfile.NWD_222;
                    if (detection.profile.isNwd() && (nwdAudio == null
                            || nwdAudio.usesDecoderLifecycle() != decoder)) {
                        nwdAudio = new NwdAudioRouting(application, decoder);
                    }
                    if (detection.profile.isAssistedReglink()
                            && detection.profile.isEnabledForDeviceControl()) {
                        ReglinkRadioApi assisted = reglinkConnections.resolve(binder, detection.profile);
                        api = assisted;
                        if (assisted.isS602External4754()) {
                            Detection daemon = inspectPackage(application, ReglinkRdsNames.PACKAGE);
                            if (daemon != null && ReglinkRdsNames.APK_SHA256.equals(daemon.sha256)) {
                                assisted.observeRdsNames(application);
                            }
                        }
                    } else if (detection.profile.isSyu()) {
                        api = syuConnections.acquire(binder, SyuRadioApi::readTunerType, application, detection.profile);
                    } else if (detection.profile.isImotor()) {
                        api = imotorConnections.acquire(binder, application);
                    } else if (detection.profile.isSpd()) {
                        if (spdSource == null) spdSource = new SpdAudioSourceReader(application);
                        api = spdConnections.resolve(binder, spdSource);
                    } else {
                        api = detection.profile.isNwd()
                                ? nwdConnections.resolve(detection.profile, binder, nwdAudio)
                                : create(detection.profile, binder);
                    }
                } catch (RemoteException | RuntimeException error) {
                    SupportTestLog.failure(SupportTestLog.Event.BIND_ERROR, error);
                    SupportTestLog.problem(SupportTestLog.Problem.ENDPOINT_FAILED);
                    detection = new Detection(RadioBackendProfile.UNKNOWN, detection.stockPackage, detection.stockVersion,
                            detection.sha256, endpointProblem(error));
                }
            }
            if (!(api instanceof ReglinkRadioApi)) reglinkConnections.clear();
            latest = detection;
            resolvedNwd = api instanceof NwdRadioApi ? (NwdRadioApi) api : null;
            resolvedReglink = api instanceof ReglinkRadioApi ? (ReglinkRadioApi) api : null;
            SupportTestLog.event(api == null ? SupportTestLog.Event.BIND_ERROR : SupportTestLog.Event.CONNECTED,
                    detection.profile.ordinal(), 0);
            IRadioServiceAPI resolved = api;
            Detection result = detection;
            MAIN.post(() -> callback.onResolved(resolved, result));
        });
    }

    static IRadioServiceAPI create(RadioBackendProfile profile, IBinder binder)
            throws RemoteException {
        // UNKNOWN must be rejected before even looking up the Binder descriptor.
        if (profile == null || profile == RadioBackendProfile.UNKNOWN) {
            throw new RemoteException("Unrecognized stock radio contract");
        }
        if (profile.isReglink()) {
            // Reject before inspecting or transacting on any supplied Binder.
            throw new RemoteException("Reglink audio ownership is not supported; control disabled");
        }
        if (profile.isSpd()) {
            throw new RemoteException("SPD requires its verified source-routing dependency");
        }
        if (profile.isImotor()) {
            throw new RemoteException("iMotor requires its audio-focus host");
        }
        if (profile.isTs()) return new TsRadioApi(binder);
        if (profile.isNwd()) {
            throw new RemoteException("NWD requires its verified audio-routing dependency");
        }
        if (!profile.isHcn() || binder == null || !DESCRIPTOR.equals(binder.getInterfaceDescriptor())) {
            throw new RemoteException("Unexpected stock radio Binder descriptor");
        }
        if (profile == RadioBackendProfile.HCN_LEGACY_25) return new LegacyHcnRadioApi(binder);
        IRadioServiceAPI service = IRadioServiceAPI.Stub.asInterface(binder);
        return profile == RadioBackendProfile.HCN_ZE_31 ? new ZeHcnRadioApi(service) : service;
    }

    static void release(IRadioServiceAPI api) {
        if (api instanceof SyuRadioApi) INSPECTOR.execute(() -> syuConnections.release(api));
        if (api instanceof ImotorRadioApi) INSPECTOR.execute(() -> imotorConnections.release(api));
    }

    static String endpointProblem(Exception error) {
        if (error instanceof SyuRadioApi.UnsupportedType) return error.getMessage();
        if (error instanceof NwdRadioApi.UnsupportedTunerException) {
            int type = ((NwdRadioApi.UnsupportedTunerException) error).tunerType;
            return "NWD runtime tuner type " + type
                    + " is not enabled in this build; Radio+ sent no tuning or audio-routing commands";
        }
        return "The stock radio endpoint or tuner implementation is not supported";
    }

    private static Detection inspectInstalled(Context context) {
        Detection recognized = null;
        Detection lastUnknown = null;
        for (String stockPackage : new String[]{RadioBackendContract.PACKAGE_NAME, "com.ts.MainUI",
                "com.nwd.radio.service", "com.spd.radio", "com.reglink.services", "com.syu.ms",
                RadioBackendProfile.QF_PACKAGE, RadioBackendProfile.IMOTOR_PACKAGE}) {
            if ("com.syu.ms".equals(stockPackage) && !BuildConfig.SYU_TEST) continue;
            if (RadioBackendProfile.QF_PACKAGE.equals(stockPackage) && !BuildConfig.QF_TEST) continue;
            Detection candidate = inspectPackage(context, stockPackage);
            if (candidate == null) continue;
            if (candidate.profile.isSyu()) {
                Detection radio = inspectPackage(context, "com.syu.radio");
                Detection media = candidate.profile == RadioBackendProfile.DUDU_7862_261118
                        ? inspectPackage(context, "com.syu.music") : null;
                if (!candidate.profile.verifiedSyuPackages(candidate.sha256,
                        radio == null ? null : radio.sha256, media == null ? null : media.sha256)) {
                    candidate = unknown(stockPackage, candidate.stockVersion,
                            "The SYU radio packages do not match the inspected firmware");
                }
            }
            if (candidate.profile.isNwd()) {
                // Both packages contain commands used by this adapter. A UI APK
                // or a service descriptor alone cannot establish this contract.
                Detection kernel = inspectPackage(context, "com.nwd.kernel");
                if (kernel == null || !RadioBackendProfile.verifiedNwdPair(candidate.contractHash, kernel.contractHash)) {
                    candidate = unknown(stockPackage, candidate.stockVersion,
                            "The NWD audio-routing service has not been verified");
                }
            }
            if (candidate.profile.isReglink()) {
                Detection radio = inspectPackage(context, "com.reglink.apps.radio");
                Detection tuner = inspectPackage(context, "com.reglink.apps.mtkradio");
                if (radio == null || tuner == null || !RadioBackendProfile.verifiedReglinkTriplet(
                        candidate.contractHash, radio.contractHash, tuner.contractHash)) {
                    candidate = unknown(stockPackage, candidate.stockVersion,
                            "The Reglink radio service combination has not been verified");
                    SupportTestLog.problem(SupportTestLog.Problem.STOCK_COMBINATION);
                }
            }
            if (candidate.profile.isSpd() && !verifiedSpdFramework()) {
                candidate = new Detection(RadioBackendProfile.UNKNOWN, stockPackage,
                        candidate.stockVersion, candidate.sha256,
                        "The SPD audio-source framework has not been verified");
            }
            if (candidate.profile.isImotor() && !verifiedImotorFramework()) {
                candidate = new Detection(RadioBackendProfile.UNKNOWN, stockPackage,
                        candidate.stockVersion, candidate.sha256,
                        "The iMotor radio framework has not been verified");
            }
            if (candidate.profile != RadioBackendProfile.UNKNOWN && !candidate.profile.isEnabledForDeviceControl()) {
                if (candidate.profile.isAssistedReglink()) {
                    SupportTestLog.problem(SupportTestLog.Problem.TEST_BUILD_REQUIRED);
                }
                candidate = new Detection(RadioBackendProfile.UNKNOWN, stockPackage,
                        candidate.stockVersion, candidate.sha256, candidate.profile.isReglink()
                        ? "Reglink audio ownership is not supported; control is disabled in this build"
                        : "This NWD tuner profile is not enabled in this build");
            }
            if (candidate.profile == RadioBackendProfile.UNKNOWN) {
                lastUnknown = candidate;
            } else if (recognized != null) {
                return unknown("", "Multiple verified stock radio backends are installed; automatic control blocked");
            } else {
                recognized = candidate;
            }
        }
        if (recognized != null) return recognized;
        return lastUnknown != null ? lastUnknown
                : unknown("", "No supported stock radio package was found");
    }

    @SuppressWarnings("deprecation")
    private static Detection inspectPackage(Context context, String stockPackage) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(
                    stockPackage, Build.VERSION.SDK_INT >= 28
                            ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES);
            ApplicationInfo application = info.applicationInfo;
            String version = info.versionName == null ? "" : info.versionName;
            if (application == null || !application.enabled || application.sourceDir == null
                    || (application.splitSourceDirs != null && application.splitSourceDirs.length > 0)) {
                return unknown(stockPackage, version, "The stock radio APK layout is not recognized");
            }
            File apk = new File(application.sourceDir);
            long length = apk.length();
            long modified = apk.lastModified();
            String identity = apk.getCanonicalPath() + ":" + info.lastUpdateTime
                    + ":" + length + ":" + modified;
            if (identity.equals(cachedIdentities.get(stockPackage))) {
                Detection cached = cachedDetections.get(stockPackage);
                if (cached != null) return cached;
            }
            if (!apk.isFile() || length <= 0 || length > MAX_APK_BYTES) {
                return unknown(stockPackage, version, "The stock radio APK could not be inspected");
            }
            String hash = sha256(apk);
            SupportTestLog.apk(stockPackage, hash);
            String codeIdentity = "";
            try {
                Signature[] signers = Build.VERSION.SDK_INT >= 28
                        ? (info.signingInfo == null ? null : info.signingInfo.getApkContentsSigners())
                        : info.signatures;
                if (signers != null && signers.length == 1
                        && !RadioBackendProfile.ZE_20260317_APK_SHA256.equalsIgnoreCase(hash)
                        && !RadioBackendProfile.isUis8581Legacy(hash)) {
                    codeIdentity = StockRadioUpdate.identity(apk, signers[0].toByteArray());
                }
            } catch (IOException | RuntimeException ignored) {
                // An unreadable payload can only match by its original full APK hash.
            }
            if (length != apk.length() || modified != apk.lastModified()) {
                return unknown(stockPackage, version, "The stock radio changed during inspection; reopen Radio+");
            }
            String contractHash = hash;
            // QF broadcasts are reviewed only for the exact stock APK, never a derived identity.
            if (!codeIdentity.isEmpty() && !RadioBackendProfile.QF_PACKAGE.equals(stockPackage)) {
                SharedPreferences verified = context.getSharedPreferences("stock_radio_v1", Context.MODE_PRIVATE);
                if (StockRadioUpdate.known(stockPackage, hash)) {
                    verified.edit().putString(stockPackage, codeIdentity + ":" + hash).apply();
                } else {
                    String match = StockRadioUpdate.match(stockPackage, codeIdentity,
                            verified.getString(stockPackage, ""));
                    if (!match.isEmpty()) contractHash = match;
                }
            }
            RadioBackendProfile profile = RadioBackendProfile.forApkSha256(contractHash);
            if (profile == RadioBackendProfile.UNKNOWN && ("com.reglink.services".equals(stockPackage)
                    || RadioBackendContract.PACKAGE_NAME.equals(stockPackage))) {
                SupportTestLog.problem(SupportTestLog.Problem.STOCK_APK_UNKNOWN);
            }
            if (!stockPackage.equals(profile.stockPackage())) profile = RadioBackendProfile.UNKNOWN;
            Detection detection = new Detection(profile, stockPackage, version, hash, contractHash,
                    profile == RadioBackendProfile.UNKNOWN
                            ? "This stock radio APK has not yet been verified" : "");
            cachedIdentities.put(stockPackage, identity);
            cachedDetections.put(stockPackage, detection);
            return detection;
        } catch (PackageManager.NameNotFoundException error) {
            return null;
        } catch (IOException | RuntimeException | NoSuchAlgorithmException error) {
            return unknown(stockPackage, "", "The stock radio APK could not be inspected");
        }
    }

    private static Detection unknown(String version, String problem) {
        return new Detection(RadioBackendProfile.UNKNOWN, version, "", problem);
    }

    private static Detection unknown(String stockPackage, String version, String problem) {
        return new Detection(RadioBackendProfile.UNKNOWN, stockPackage, version, "", problem);
    }

    private static String sha256(File apk) throws IOException, NoSuchAlgorithmException {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        long bytes = 0;
        try (FileInputStream input = new FileInputStream(apk)) {
            byte[] buffer = new byte[64 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) {
                bytes += count;
                if (bytes > MAX_APK_BYTES) throw new IOException("Unbounded stock APK");
                digest.update(buffer, 0, count);
            }
        }
        return StockRadioUpdate.hex(digest.digest());
    }

    private static boolean verifiedSpdFramework() {
        try {
            return RadioBackendProfile.verifiedSpdDependencies(
                    inspectedFileHash(new File("/system/framework/framework.jar")),
                    inspectedFileHash(new File("/system/framework/services.jar")));
        } catch (IOException | RuntimeException | NoSuchAlgorithmException error) {
            return false;
        }
    }

    private static boolean verifiedImotorFramework() {
        try {
            return RadioBackendProfile.verifiedImotorFramework(
                    inspectedFileHash(new File("/system/framework/com.imotor.framework.jar")),
                    inspectedFileHash(new File("/system/framework/com.imotor.services.jar")));
        } catch (IOException | RuntimeException | NoSuchAlgorithmException error) {
            return false;
        }
    }

    private static String inspectedFileHash(File file) throws IOException, NoSuchAlgorithmException {
        long length = file.length();
        long modified = file.lastModified();
        if (!file.isFile() || length <= 0 || length > MAX_APK_BYTES) throw new IOException("Unrecognized framework file");
        String identity = file.getCanonicalPath() + ":" + length + ":" + modified;
        String hash = cachedFileHashes.get(identity);
        if (hash == null) hash = sha256(file);
        if (length != file.length() || modified != file.lastModified()) throw new IOException("Framework changed during inspection");
        cachedFileHashes.put(identity, hash);
        return hash;
    }

    static boolean supportsOemFavorites(IRadioServiceAPI api) {
        return usesHcnFramework(api) && !(api instanceof LegacyHcnRadioApi) && !(api instanceof ZeHcnRadioApi);
    }

    static boolean supportsSeparateAudioFocus(IRadioServiceAPI api) {
        return usesHcnFramework(api) && !(api instanceof LegacyHcnRadioApi) && !(api instanceof ZeHcnRadioApi);
    }

    static boolean usesHcnFramework(IRadioServiceAPI api) {
        return api != null && !(api instanceof TsRadioApi) && !(api instanceof NwdRadioApi)
                && !(api instanceof ReglinkRadioApi) && !(api instanceof ConfirmedSourceRadio);
    }

    static boolean supportsScanning(IRadioServiceAPI api) {
        return usesHcnFramework(api) || (api instanceof NwdRadioApi && ((NwdRadioApi) api).supportsScanning())
                || (api instanceof ReglinkRadioApi && ((ReglinkRadioApi) api).isStockAssisted());
    }
    static boolean supportsLocalMode(IRadioServiceAPI api) {
        return api != null && !(api instanceof TsRadioApi) && !(api instanceof ReglinkRadioApi)
                && !(api instanceof ConfirmedSourceRadio);
    }

    // Seek-based sweeps do not use the stock preset scan, LOCAL/DX or preview command.
    static boolean selectedUsesFmSeekScan() {
        Detection detection = latest;
        return detection != null && detection.profile.isEnabledForDeviceControl()
                && (detection.profile.isSyu() || detection.profile.isImotor()
                    || detection.profile == RadioBackendProfile.QF_EXT);
    }

    /** SYU, QF and iMotor tuners may report 50 kHz channels. Saving still uses the 100 kHz grid. */
    static boolean readsHalfSteps(IRadioServiceAPI api) {
        return api instanceof SyuRadioApi || api instanceof ImotorRadioApi;
    }

    static boolean selectedSupportsScanning() {
        Detection detection = latest;
        NwdRadioApi api = resolvedNwd;
        return detection != null && (detection.profile.isHcn()
                || (detection.profile.isAssistedReglink() && liveReglink())
                || (detection.profile.isNwd() && api != null && api.asBinder().isBinderAlive() && api.supportsScanning()));
    }
    static boolean selectedIsUnknown() {
        Detection detection = latest;
        return detection != null && detection.profile == RadioBackendProfile.UNKNOWN;
    }
    static boolean selectedSupportsLocalMode() {
        Detection detection = latest;
        return (selectedSupportsScanning() && !selectedUsesReglink())
                || (detection != null && detection.profile.isNwd() && liveNwd());
    }
    private static boolean liveNwd() {
        NwdRadioApi api = resolvedNwd;
        return api != null && api.asBinder().isBinderAlive();
    }
    // Avoid a second full backend inspection on every start of a non-QF radio.
    // Package presence only selects the startup path. Detection still checks the exact APK.
    static boolean hasQfPackage(Context context) {
        if (!BuildConfig.QF_TEST) return false;
        try {
            return context.getPackageManager().getApplicationInfo(RadioBackendProfile.QF_PACKAGE, 0).enabled;
        } catch (PackageManager.NameNotFoundException | RuntimeException unavailable) {
            return false;
        }
    }

    static boolean selectedUsesQf() {
        Detection detection = latest;
        return detection != null && detection.profile == RadioBackendProfile.QF_EXT;
    }
    static boolean selectedUsesNwd() {
        Detection detection = latest;
        return detection != null && "com.nwd.radio.service".equals(detection.stockPackage);
    }
    static boolean selectedUsesConfirmedSource() {
        Detection detection = latest;
        return selectedUsesSpd() || (detection != null && ("com.syu.ms".equals(detection.stockPackage)
                || RadioBackendProfile.IMOTOR_PACKAGE.equals(detection.stockPackage)));
    }

    // Radio+ holds media focus on iMotor firmware, so its media buttons arrive as usual.
    static boolean selectedUsesImotor() {
        Detection detection = latest;
        return detection != null && detection.profile.isImotor();
    }
    static boolean selectedUsesSpd() {
        Detection detection = latest;
        return detection != null && "com.spd.radio".equals(detection.stockPackage);
    }
    static boolean selectedUsesReglink() {
        Detection detection = latest;
        return detection != null && "com.reglink.services".equals(detection.stockPackage);
    }
    private static boolean liveReglink() {
        ReglinkRadioApi api = resolvedReglink;
        return api != null && api.asBinder().isBinderAlive() && api.isStockAssisted();
    }
    static boolean usesS602LauncherLists() {
        ReglinkRadioApi api = resolvedReglink;
        return api != null && !api.isClosed() && api.isS602External4754();
    }
    static boolean selectedSupportsTuning() {
        Detection detection = latest;
        return detection != null && detection.profile != RadioBackendProfile.UNKNOWN
                && (!detection.profile.isReglink() || (detection.profile.isEnabledForDeviceControl() && liveReglink()));
    }
    static boolean selectedSupportsStationSeek() {
        Detection detection = latest;
        return detection != null && detection.profile != RadioBackendProfile.UNKNOWN
                && detection.profile != RadioBackendProfile.QF_EXT
                && !detection.profile.isReglink()
                && (!detection.profile.usesConfirmedSource() || detection.profile.isImotor())
                && !detection.profile.isNwdMcu();
    }

    static String unsupportedMessage(Context context) {
        return AppLanguage.wrap(context).getString(R.string.backend_unrecognized);
    }

    static String description(Context context) {
        Detection detection = latest;
        if (detection == null) return AppLanguage.text(context,
                "Vakioradion tunnistus: odottaa yhteyttä", "Stock radio detection: awaiting connection");
        String details = AppLanguage.text(context, "Radion ohjaus: ", "Radio control: ")
                + detection.profile.label;
        if (!detection.stockVersion.isEmpty()) details += "\n" + detection.stockPackage + " " + detection.stockVersion;
        if (!detection.sha256.isEmpty()) details += "\nAPK SHA-256: " + detection.sha256;
        if (!detection.problem.isEmpty()) details += "\n" + detection.problem;
        return details;
    }
}
