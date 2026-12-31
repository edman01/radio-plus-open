package fi.radioplus.app;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.RemoteException;
import android.os.SystemClock;
import android.util.Log;

import com.hcn.autoradio.IRadioServiceAPI;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

final class RadioServiceClient {
    private static final String TAG = "RadioServiceClient";
    private static final long REBIND_DELAY_MS = 1500L;
    private static final long BIND_TIMEOUT_MS = 6000L;
    private static final long RADIO_TEXT_TTL_MS = 6000L;
    interface Listener {
        void onConnectionChanged(boolean connected, String message);

        void onStateChanged(RadioState state);

        void onRadioError(String message);
        default void onSyuFactoryTune(SyuFactoryTune offer) { }

        default void onUnsupportedRadio(String message) { onRadioError(message); }
    }

    interface RemoteAction {
        void run(IRadioServiceAPI service) throws RemoteException;
    }

    interface PresetResult {
        void onResult(int band, int[] frequencies, boolean vendorMetadataAvailable, Map<Integer, String> cachedNames);
    }

    static final class RadioState {
        final int band;
        final int frequency;
        final String rdsName;
        final String radioText;
        final String programType;
        final boolean rdsAvailable;
        final boolean stereo;
        final boolean localMode;
        final boolean autoScanning;
        final boolean scanning;
        final boolean seeking;
        final boolean oemFavorite;

        RadioState(
                int band,
                int frequency,
                String rdsName,
                String radioText,
                String programType,
                boolean rdsAvailable,
                boolean stereo,
                boolean localMode,
                boolean autoScanning,
                boolean scanning,
                boolean seeking,
                boolean oemFavorite
        ) {
            this.band = band;
            this.frequency = frequency;
            this.rdsName = RadioMetadataReader.clean(rdsName);
            this.radioText = RadioMetadataReader.clean(radioText);
            this.programType = RadioMetadataReader.clean(programType);
            this.rdsAvailable = rdsAvailable || !this.rdsName.isEmpty() || !this.radioText.isEmpty();
            this.stereo = stereo;
            this.localMode = localMode;
            this.autoScanning = autoScanning;
            this.scanning = scanning;
            this.seeking = seeking;
            this.oemFavorite = oemFavorite;
        }

        boolean hasSameContent(RadioState other) {
            return other != null
                    && band == other.band
                    && frequency == other.frequency
                    && rdsName.equals(other.rdsName)
                    && radioText.equals(other.radioText)
                    && programType.equals(other.programType)
                    && rdsAvailable == other.rdsAvailable
                    && stereo == other.stereo
                    && localMode == other.localMode
                    && autoScanning == other.autoScanning
                    && scanning == other.scanning
                    && seeking == other.seeking
                    && oemFavorite == other.oemFavorite;
        }
    }

    private final Context context;
    private final Listener listener;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService actionExecutor = Executors.newSingleThreadExecutor();
    private volatile RadioMetadataReader metadataReader = new RadioMetadataReader();
    private final RdsTextStabilizer radioTextStabilizer = new RdsTextStabilizer();
    // Only poll workers take this lock. Lifecycle methods must remain responsive
    // while a remote read waits behind a scan, tune, or slow Binder transaction.
    private final Object pollingStateLock = new Object();

    private ScheduledExecutorService pollExecutor;
    private volatile long pollingGeneration;
    private long cachedPollingGeneration = -1L;
    private boolean tracedMetadataRead;
    private volatile IRadioServiceAPI service;
    private volatile boolean closed;
    private boolean bound;
    private boolean inspecting;
    private RadioApiFactory.Detection boundDetection;
    private int connectionGeneration;
    private boolean shouldBeBound;
    private int cachedMetadataBand = -1;
    private int cachedMetadataFrequency = -1;
    private String cachedRdsName = "";
    private String cachedRadioText = "";
    private String cachedProgramType = "";
    private long cachedRadioTextAt;
    private RadioState lastDispatchedState;

    private final Runnable rebindRunnable = this::bindInternal;
    private final Runnable connectionWatchdog = () -> {
        if (!closed && shouldBeBound && service == null) {
            recoverBinding();
        }
    };

    RadioServiceClient(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
    }

    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            if (closed || !shouldBeBound) {
                return;
            }
            mainHandler.removeCallbacks(rebindRunnable);
            mainHandler.removeCallbacks(connectionWatchdog);
            RadioApiFactory.release(service);
            service = null;
            stopPolling();
            int generation = ++connectionGeneration;
            RadioApiFactory.resolve(context, boundDetection, binder, (api, detection) -> {
                if (closed || !shouldBeBound || !bound || generation != connectionGeneration) {
                    RadioApiFactory.release(api);
                    return;
                }
                if (api == null) {
                    notifyUnsupported(generation);
                    return;
                }
                service = api;
                notifyConnection(true, tr("Radiolaitteisto yhdistetty", "Radio hardware connected")
                        + " (" + detection.profile.label + ")");
                startPolling();
            });
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            connectionGeneration++;
            RadioApiFactory.release(service);
            service = null;
            stopPolling();
            notifyConnection(false, tr(
                    "Radiolaitteiston yhteys katkesi",
                    "Radio hardware connection lost"
            ));
            mainHandler.removeCallbacks(connectionWatchdog);
            mainHandler.postDelayed(connectionWatchdog, REBIND_DELAY_MS);
        }

        @Override
        public void onBindingDied(ComponentName name) {
            connectionGeneration++;
            RadioApiFactory.release(service);
            service = null;
            stopPolling();
            notifyConnection(false, tr(
                    "Radiolaitteisto käynnistyy uudelleen",
                    "Radio hardware is restarting"
            ));
            recoverBinding();
        }

        @Override
        public void onNullBinding(ComponentName name) {
            connectionGeneration++;
            RadioApiFactory.release(service);
            service = null;
            stopPolling();
            notifyConnection(false, tr(
                    "Radiolaitteisto ei tarjonnut ohjausrajapintaa",
                    "Radio hardware did not provide a control interface"
            ));
            recoverBinding();
        }
    };

    void bind() {
        if (closed) {
            return;
        }
        shouldBeBound = true;
        bindInternal();
    }

    private void bindInternal() {
        if (closed || !shouldBeBound || bound || inspecting) {
            return;
        }
        inspecting = true;
        int generation = ++connectionGeneration;
        RadioApiFactory.detect(context, detection -> {
            if (generation != connectionGeneration) return;
            inspecting = false;
            if (closed || !shouldBeBound) return;
            if (detection.profile == RadioBackendProfile.UNKNOWN
                    || detection.profile == RadioBackendProfile.QF_EXT) {
                notifyUnsupported(generation);
                return;
            }
            bindRecognizedRadio(detection);
        });
    }

    private void bindRecognizedRadio(RadioApiFactory.Detection detection) {
        boundDetection = detection;
        metadataReader = detection.readerForBinding(metadataReader);
        Intent intent = RadioBackendContract.serviceIntent(detection.profile);
        try {
            if (detection.profile.isNwd()) context.startService(intent);
            bound = context.bindService(intent, connection, Context.BIND_AUTO_CREATE);
            if (!bound) {
                notifyConnection(false, tr(
                        "Vakioradion viritinpalvelua ei löytynyt",
                        "The stock radio tuner service was not found"
                ));
                scheduleRebind();
            } else {
                // Some Junsun builds return true from bindService even when
                // FMPlugService has wedged and never calls onServiceConnected.
                // Without a timeout the Activity stays disconnected forever.
                mainHandler.removeCallbacks(connectionWatchdog);
                mainHandler.postDelayed(connectionWatchdog, BIND_TIMEOUT_MS);
            }
        } catch (SecurityException error) {
            SupportTestLog.problem(SupportTestLog.Problem.SERVICE_ACCESS_DENIED);
            SupportTestLog.failure(SupportTestLog.Event.BIND_ERROR, error);
            bound = false;
            Log.e(TAG, "Palveluun sitoutuminen estettiin", error);
            notifyConnection(false, tr(
                    "ROM esti radiolaitteiston käytön",
                    "The ROM blocked access to the radio hardware"
            ));
            scheduleRebind();
        } catch (RuntimeException error) {
            SupportTestLog.failure(SupportTestLog.Event.BIND_ERROR, error);
            bound = false;
            Log.e(TAG, "Palveluun sitoutuminen epäonnistui", error);
            notifyConnection(false, tr(
                    "Radiolaitteisto ei ole käytettävissä",
                    "Radio hardware is unavailable"
            ));
            scheduleRebind();
        }
    }

    void unbind() {
        connectionGeneration++;
        inspecting = false;
        shouldBeBound = false;
        mainHandler.removeCallbacks(rebindRunnable);
        mainHandler.removeCallbacks(connectionWatchdog);
        stopPolling();
        if (bound) {
            try {
                context.unbindService(connection);
            } catch (IllegalArgumentException ignored) {
                // Palvelu on voinut kuolla ennen Activityn sulkeutumista.
            }
        }
        bound = false;
        RadioApiFactory.release(service);
        service = null;
    }

    private void scheduleRebind() {
        if (closed || !shouldBeBound) {
            return;
        }
        mainHandler.removeCallbacks(rebindRunnable);
        mainHandler.postDelayed(rebindRunnable, REBIND_DELAY_MS);
    }

    private void recoverBinding() {
        if (closed || !shouldBeBound) {
            return;
        }
        mainHandler.removeCallbacks(connectionWatchdog);
        connectionGeneration++;
        inspecting = false;
        stopPolling();
        RadioApiFactory.release(service);
        service = null;
        if (bound) {
            try {
                context.unbindService(connection);
            } catch (IllegalArgumentException ignored) {
                // Kuollut sidonta voi olla jo järjestelmän poistama.
            }
        }
        bound = false;
        scheduleRebind();
    }

    void close() {
        closed = true;
        unbind();
        actionExecutor.shutdownNow();
    }

    boolean isAtotoA5L() {
        return boundDetection != null && boundDetection.isAtotoA5L();
    }

    boolean isConnected() {
        return service != null;
    }

    int assistedFmBank() {
        IRadioServiceAPI current = service;
        return current instanceof SyuRadioApi ? ((SyuRadioApi) current).assistedFmBank() : -1;
    }

    void confirmSyuOffer(SyuFactoryTune offer, java.util.function.Consumer<Boolean> done) {
        IRadioServiceAPI current = service;
        long generation = pollingGeneration;
        if (!(current instanceof SyuRadioApi) || closed) return;
        SyuRadioApi syu = (SyuRadioApi) current;
        try {
            actionExecutor.execute(() -> {
                if (!isCurrentPoll(current, generation)) return;
                boolean verified = syu.confirmHandoff(offer);
                mainHandler.post(() -> {
                    if (isCurrentPoll(current, generation)) done.accept(verified && syu.consumeOffer(offer));
                });
            });
        } catch (java.util.concurrent.RejectedExecutionException stopped) {
            // The UI disconnected.
        }
    }

    boolean supportsSeekScan() {
        IRadioServiceAPI current = service;
        return current instanceof ConfirmedSourceRadio && ((ConfirmedSourceRadio) current).supportsSeekScan();
    }

    /**
     * Only this tuner reports names a few seconds after an ordinary tune and tells us at once
     * when it loses the audio. Collecting names must never take the audio back.
     */
    boolean canNameSeekScan() {
        IRadioServiceAPI current = service;
        return current instanceof ConfirmedSourceRadio && ((ConfirmedSourceRadio) current).canNameSeekScan();
    }

    boolean readsHalfSteps() { return RadioApiFactory.readsHalfSteps(service); }

    boolean isSyuRadio() {
        return service instanceof SyuRadioApi;
    }

    RadioBackendProfile syuProfile() {
        IRadioServiceAPI current = service;
        return current instanceof SyuRadioApi ? ((SyuRadioApi) current).profile : RadioBackendProfile.UNKNOWN;
    }

    boolean canUseObservedScanFallback() {
        IRadioServiceAPI current = service;
        // A sweep may report a dial position or band edge as the last frequency.
        // On UIS8581A only the presets returned by the radio confirm a station.
        return RadioApiFactory.usesHcnFramework(current) && !RadioApiFactory.Detection.isUis8581(current, boundDetection);
    }

    AlternativeFrequencies.Kind afKind() {
        return BuildConfig.AF_TEST && service != null ? AlternativeFrequencies.kind(boundDetection)
                : AlternativeFrequencies.Kind.NONE;
    }

    // The result is availability (probe) or delivery (explicit action), never the AF state.
    void sessionAf(Boolean desired, java.util.function.Consumer<Boolean> done) {
        IRadioServiceAPI current = service;
        long generation = pollingGeneration;
        if (!(current instanceof LegacyHcnRadioApi) || afKind() != AlternativeFrequencies.Kind.HCN_SESSION) {
            done.accept(false);
            return;
        }
        try {
            actionExecutor.execute(() -> {
                boolean sent = false;
                try {
                    if (isCurrentPoll(current, generation) && FrequencyRules.isFm(current.getCurrentBand())) {
                        sent = metadataReader.sessionAf(desired, () -> isCurrentPoll(current, generation)
                                && current.asBinder().isBinderAlive());
                    }
                } catch (RemoteException | RuntimeException ignored) { }
                boolean result = sent;
                mainHandler.post(() -> done.accept(result && isCurrentPoll(current, generation)));
            });
        } catch (RejectedExecutionException ignored) { done.accept(false); }
    }

    void alternativeFrequencies(Boolean desired, java.util.function.Consumer<Boolean> done) {
        final IRadioServiceAPI current = service;
        final long generation = pollingGeneration;
        final AlternativeFrequencies.Kind kind = afKind();
        if (current == null || kind == AlternativeFrequencies.Kind.NONE) { done.accept(null); return; }
        try {
            actionExecutor.execute(() -> {
                Boolean value = null;
                try {
                    if (isCurrentPoll(current, generation) && FrequencyRules.isFm(current.getCurrentBand())) {
                        if (current instanceof SyuRadioApi && kind == AlternativeFrequencies.Kind.SYU) {
                            value = ((SyuRadioApi) current).af(desired, () -> isCurrentPoll(current, generation));
                        }
                        AlternativeFrequencies.Wire remote = kind == AlternativeFrequencies.Kind.SYU
                                ? null : AlternativeFrequencies.wire(current, kind);
                        if (remote != null) {
                            AlternativeFrequencies.Wire guarded = (code, args) -> {
                                if (!isCurrentPoll(current, generation)) throw new RemoteException("Disconnected");
                                return remote.call(code, args);
                            };
                            value = AlternativeFrequencies.access(kind, guarded, desired);
                            // Some stock tuners publish asynchronously. Only retry READS.
                            for (int i = 0; desired != null && value != null && !desired.equals(value) && i < 3; i++) {
                                SystemClock.sleep(120);
                                value = AlternativeFrequencies.access(kind, guarded, null);
                            }
                        }
                    }
                } catch (RemoteException | RuntimeException ignored) { value = null; }
                final Boolean confirmed = value;
                mainHandler.post(() -> done.accept(isCurrentPoll(current, generation) ? confirmed : null));
            });
        } catch (RejectedExecutionException ignored) { done.accept(null); }
    }

    boolean canTuneForStationNames() {
        IRadioServiceAPI current = service;
        return canTuneForStationNames(current) && !RadioApiFactory.Detection.isUis8581(current, boundDetection);
    }

    static boolean canTuneForStationNames(IRadioServiceAPI current) {
        // Reglink has at most a frequency-keyed, read-only cache. Retuning
        // every found station cannot ask the stock decoder to fill that cache.
        // The ZE service always returns an empty PS. Finish with its presets
        // and learn names from RadioPlayer during ordinary listening.
        return current != null && !(current instanceof ReglinkRadioApi) && !(current instanceof ZeHcnRadioApi);
    }

    void perform(RemoteAction action) {
        long generation = pollingGeneration;
        perform(service, generation, action);
    }

    boolean canSwitchBand() {
        IRadioServiceAPI current = service;
        return !(current instanceof ConfirmedSourceRadio) || ((ConfirmedSourceRadio) current).canSwitchBand();
    }

    boolean requestBandChange(int displayedBand) {
        long generation = pollingGeneration;
        IRadioServiceAPI current = service;
        if (!isCurrentPoll(current, generation)) return false;
        StationNameResolutionPolicy.userSelectedPlayback();
        perform(current, generation, remote -> {
            if (remote instanceof ReglinkRadioApi && ((ReglinkRadioApi) remote).isS602External4754()) {
                ((ReglinkRadioApi) remote).recallBandFrom(displayedBand, () -> isCurrentPoll(remote, generation));
            } else remote.onBandEvent();
        });
        return true;
    }

    boolean seekNextFm(FmSeekScan scan, java.util.function.IntConsumer done) {
        IRadioServiceAPI current = service;
        long generation = pollingGeneration;
        if (!supportsSeekScan() || !isCurrentPoll(current, generation)) return false;
        try {
            actionExecutor.execute(() -> {
                int result;
                try {
                    result = ((ConfirmedSourceRadio) current).seekNext(scan,
                            () -> isCurrentPoll(current, generation));
                } catch (RemoteException | RuntimeException unavailable) {
                    result = -1;
                }
                int hit = result;
                mainHandler.post(() -> done.accept(isCurrentPoll(current, generation) ? hit : -1));
            });
            return true;
        } catch (RejectedExecutionException stopped) {
            return false;
        }
    }

    boolean requestScan(boolean start) {
        long generation = pollingGeneration;
        IRadioServiceAPI current = service;
        if (!isCurrentPoll(current, generation)) return false;
        perform(current, generation, remote -> dispatchScan(remote, start, () -> isCurrentPoll(remote, generation)));
        return true;
    }

    static void dispatchScan(IRadioServiceAPI remote, boolean start, java.util.function.BooleanSupplier current)
            throws RemoteException {
        if (!current.getAsBoolean()) return;
        if (remote instanceof ReglinkRadioApi) {
            // A late Stop must never toggle a completed scan back on.
            ReglinkRadioApi api = (ReglinkRadioApi) remote;
            if (start) api.startScan(current); else api.stopScan(current);
        } else {
            if (RadioApiFactory.usesHcnFramework(remote)) {
                SupportTestLog.event(start ? SupportTestLog.Event.SCAN_REQUEST : SupportTestLog.Event.HCN_SCAN_STOP);
            }
            remote.onASEvent();
        }
    }

    private void perform(IRadioServiceAPI current, long generation, RemoteAction action) {
        perform(current, generation, false, action);
    }

    private void perform(IRadioServiceAPI current, long generation,
            boolean forceStateDispatch, RemoteAction action) {
        if (closed) {
            return;
        }
        if (current == null) {
            notifyConnection(false, tr(
                    "Radiolaitteisto ei ole yhdistetty",
                    "Radio hardware is not connected"
            ));
            return;
        }
        if (!isCurrentPoll(current, generation)) return;
        try {
            actionExecutor.submit(() -> {
                if (!isCurrentPoll(current, generation)) return;
                try {
                    action.run(current);
                    if (isCurrentPoll(current, generation)) pollNow(generation, forceStateDispatch);
                } catch (NwdRadioApi.CommandRejectedException | ConfirmedSourceRadio.CommandRejectedException
                        | ReglinkRadioApi.CommandRejectedException | ReglinkRadioApi.BandTransitionReadback rejected) {
                    if (!isCurrentPoll(current, generation)) return;
                    Log.w(TAG, "Radio command unavailable; connection and source left unchanged", rejected);
                    notifyError(current, generation,
                            current instanceof SyuRadioApi && ((SyuRadioApi) current).type != 1
                                    && ((SyuRadioApi) current).readHealth().radioOwnsSource()
                                    ? context.getString(R.string.reglink_start_stock)
                                    : tr("Radio-ohjaus epäonnistui", "Radio control failed"));
                    pollNow(generation, forceStateDispatch);
                } catch (RemoteException | RuntimeException | LinkageError error) {
                    SupportTestLog.failure(SupportTestLog.Event.ENDPOINT_ERROR, error);
                    SupportTestLog.event(SupportTestLog.Event.ENDPOINT_ERROR, 1, 0);
                    if (!isCurrentPoll(current, generation)) return;
                    Log.e(TAG, "Radio-ohjaus epäonnistui", error);
                    String message = tr(
                            "Radio-ohjaus epäonnistui",
                            "Radio control failed"
                    );
                    mainHandler.post(() -> {
                        if (isCurrentPoll(current, generation)) handleConnectionFailure(current, message);
                    });
                }
            });
        } catch (RejectedExecutionException error) {
            Log.w(TAG, "Radio action ignored during shutdown", error);
        }
    }

    void tuneTo(int targetBand, int frequency) {
        if (FrequencyRules.isValid(targetBand, frequency)) StationNameResolutionPolicy.userSelectedPlayback();
        tuneTo(targetBand, frequency, () -> true, true);
    }

    void tuneTo(int targetBand, int frequency, BooleanSupplier selectionCurrent) {
        tuneTo(targetBand, frequency, selectionCurrent, false);
    }

    private void tuneTo(int targetBand, int frequency, BooleanSupplier selectionCurrent,
            boolean explicitPlayback) {
        long generation = pollingGeneration;
        IRadioServiceAPI current = service;
        if (!FrequencyRules.isValid(targetBand, frequency)) {
            notifyError(tr(
                    "Viritystaajuus ei ole kelvollinen",
                    "The tuning frequency is invalid"
            ));
            return;
        }
        // An explicit Tune needs a fresh hardware readback even when the
        // requested station is already current. Periodic polls stay deduplicated.
        perform(current, generation, true, remote -> {
            BooleanSupplier mayTune = () -> selectionCurrent.getAsBoolean() && isCurrentPoll(remote, generation);
            if (!mayTune.getAsBoolean()) return;
            if (remote instanceof ReglinkRadioApi) {
                if (!((ReglinkRadioApi) remote).tuneToBand(targetBand, frequency,
                        mayTune)) {
                    if (!mayTune.getAsBoolean()) return;
                    throw new ReglinkRadioApi.CommandRejectedException("Reglink tuning was not confirmed");
                }
                return;
            }
            if (remote instanceof SyuRadioApi) {
                SyuRadioApi syu = (SyuRadioApi) remote;
                if (syu.selectStation(targetBand, frequency, mayTune)) {
                    RadioPlaybackService.adoptSyuTune(syu, mayTune);
                }
                return;
            }
            if (remote instanceof ConfirmedSourceRadio) {
                ConfirmedSourceRadio sourceRadio = (ConfirmedSourceRadio) remote;
                sourceRadio.validateTuningTarget(targetBand, frequency);
                if (!mayTune.getAsBoolean()) return;
                boolean playing = explicitPlayback
                        ? sourceRadio.requestPlayAudioForTuning(mayTune)
                        : sourceRadio.requestPlayAudio(mayTune, false);
                if (!playing) {
                    if (!mayTune.getAsBoolean()) return;
                    throw new ConfirmedSourceRadio.CommandRejectedException("Radio playback was not confirmed");
                }
                if (!sourceRadio.tuneToBand(targetBand, frequency, mayTune)) {
                    if (!mayTune.getAsBoolean()) return;
                    throw new ConfirmedSourceRadio.CommandRejectedException("Radio tuning was not confirmed");
                }
                return;
            }
            if (remote instanceof NwdRadioApi) {
                try { ((NwdRadioApi) remote).validateTuningTarget(targetBand, frequency); }
                catch (RemoteException error) {
                    if (!mayTune.getAsBoolean()) return;
                    notifyError(remote, generation,
                            tr("Radio-ohjaus epäonnistui", "Radio control failed"));
                    return;
                }
                if (!mayTune.getAsBoolean()) return;
                if (!remote.requestPlayAudio()) {
                    if (!mayTune.getAsBoolean()) return;
                    notifyError(remote, generation,
                            tr("Radio-ohjaus epäonnistui", "Radio control failed"));
                    return;
                }
                if (!mayTune.getAsBoolean()) return;
                if (!((NwdRadioApi) remote).tuneToBand(targetBand, frequency,
                        mayTune)) {
                    if (!mayTune.getAsBoolean()) return;
                    notifyError(remote, generation,
                            tr("Radiokaistaa ei voitu valita", "Could not select the radio band"));
                }
                return;
            }
            if (remote instanceof TsRadioApi) {
                if (!((TsRadioApi) remote).tuneToBand(targetBand, frequency,
                        mayTune)) {
                    if (!mayTune.getAsBoolean()) return;
                    notifyError(remote, generation,
                            tr("Radiokaistaa ei voitu valita", "Could not select the radio band"));
                    return;
                }
                if (mayTune.getAsBoolean()) remote.requestPlayAudio();
                return;
            }
            SupportTestLog.event(SupportTestLog.Event.TUNE_REQUEST, targetBand, frequency);
            int currentBand = remote.getCurrentBand();
            int normalizedTarget = normalizeBand(targetBand);
            int guard = 0;
            while (normalizeBand(currentBand) != normalizedTarget && guard < 5) {
                if (!mayTune.getAsBoolean()) return;
                remote.onBandEvent();
                if (!mayTune.getAsBoolean()) return;
                currentBand = remote.getCurrentBand();
                guard++;
            }
            if (!mayTune.getAsBoolean()) return;
            if (normalizeBand(currentBand) == normalizedTarget) {
                remote.gotoFreq(frequency);
            } else if (!metadataReader.tuneToBand(normalizedTarget, frequency)) {
                if (!mayTune.getAsBoolean()) return;
                notifyError(remote, generation, tr(
                        "Valittua radiokaistaa ei voitu avata",
                        "The selected radio band could not be opened"
                ));
                return;
            }
            if (mayTune.getAsBoolean()) remote.requestPlayAudio();
        });
    }

    void readPresetFrequencies(int band, PresetResult callback) {
        IRadioServiceAPI current = service;
        long generation = pollingGeneration;
        if (!isCurrentPoll(current, generation)) return;
        try {
            actionExecutor.submit(() -> {
                if (!isCurrentPoll(current, generation)) return;
                if (current instanceof ReglinkRadioApi) {
                    int[] frequencies = new int[0];
                    boolean complete = false;
                    try {
                        frequencies = sanitizePresets(band, ((ReglinkRadioApi) current).readScanPresets(band,
                                () -> isCurrentPoll(current, generation)));
                        complete = true;
                    } catch (RemoteException | RuntimeException error) {
                        Log.w(TAG, "Reglink scan results were not confirmed", error);
                    }
                    final int[] results = frequencies;
                    final boolean available = complete;
                    Map<Integer, String> names = ((ReglinkRadioApi) current).cachedScanNames(
                            band, results, () -> isCurrentPoll(current, generation));
                    mainHandler.post(() -> {
                        if (isCurrentPoll(current, generation)) callback.onResult(band, results, available, names);
                    });
                    return;
                }
                if (current instanceof NwdRadioApi) {
                    if (!((NwdRadioApi) current).supportsScanning()) {
                        mainHandler.post(() -> {
                            if (isCurrentPoll(current, generation)) callback.onResult(band, new int[0], false, Collections.emptyMap());
                        });
                        return;
                    }
                    int[] frequencies = new int[0];
                    boolean available = false;
                    try {
                        frequencies = sanitizePresets(band, ((NwdRadioApi) current).readScanPresets(band,
                                () -> isCurrentPoll(current, generation)));
                        available = true;
                    } catch (RemoteException | RuntimeException error) {
                        if (isCurrentPoll(current, generation)) {
                            Log.w(TAG, "NWD scan results could not be read completely", error);
                        }
                    }
                    final int[] results = frequencies;
                    final boolean complete = available;
                    mainHandler.post(() -> {
                        if (isCurrentPoll(current, generation)) callback.onResult(band, results, complete, Collections.emptyMap());
                    });
                    return;
                }
                if (current instanceof TsRadioApi || !RadioApiFactory.selectedSupportsScanning()) {
                    mainHandler.post(() -> {
                        if (isCurrentPoll(current, generation)) callback.onResult(band, new int[0], false, Collections.emptyMap());
                    });
                    return;
                }
                int[] raw = metadataReader.readPresets(band);
                int[] sanitized = sanitizePresets(band, raw);
                SupportTestLog.event(SupportTestLog.Event.SCAN_RESULTS, band, sanitized.length);
                boolean available = metadataReader.canReadPresets();
                mainHandler.post(() -> {
                    if (isCurrentPoll(current, generation)) {
                        callback.onResult(band, sanitized, available, Collections.emptyMap());
                    }
                });
            });
        } catch (RejectedExecutionException error) {
            Log.w(TAG, "Preset read ignored during shutdown", error);
        }
    }

    private int normalizeBand(int band) {
        return band >= 3 ? 3 : Math.max(0, band);
    }

    private synchronized void startPolling() {
        if (closed) {
            return;
        }
        stopPolling();
        long generation = pollingGeneration;
        pollExecutor = Executors.newSingleThreadScheduledExecutor();
        pollExecutor.scheduleWithFixedDelay(() -> pollNow(generation), 0, 800, TimeUnit.MILLISECONDS);
    }

    private synchronized void stopPolling() {
        // Also invalidate already-queued UI delivery when the next binding
        // resolves to exactly the same shared API instance.
        pollingGeneration++;
        if (pollExecutor != null) {
            pollExecutor.shutdownNow();
            pollExecutor = null;
        }
    }

    private void pollNow() {
        pollNow(pollingGeneration);
    }

    private void pollNow(long generation) {
        pollNow(generation, false);
    }

    private void pollNow(long generation, boolean forceStateDispatch) {
        IRadioServiceAPI current = service;
        if (!isCurrentPoll(current, generation)) return;
        synchronized (pollingStateLock) {
            if (!isCurrentPoll(current, generation)) return;
            if (cachedPollingGeneration != generation) {
                cachedPollingGeneration = generation;
                tracedMetadataRead = false;
                if (BuildConfig.REGLINK_STOCK_ASSISTED && RadioApiFactory.usesHcnFramework(current)) {
                    SupportTestLog.event(SupportTestLog.Event.HCN_POLL_BEGIN);
                }
                cachedMetadataBand = -1;
                cachedMetadataFrequency = -1;
                cachedRdsName = "";
                cachedRadioText = "";
                cachedProgramType = "";
                cachedRadioTextAt = 0L;
                radioTextStabilizer.reset();
                lastDispatchedState = null;
            }
            pollCurrent(current, generation, forceStateDispatch);
        }
    }

    private boolean isCurrentPoll(IRadioServiceAPI current, long generation) {
        return current != null && !closed && service == current && pollingGeneration == generation;
    }

    private void pollCurrent(IRadioServiceAPI current, long generation, boolean forceStateDispatch) {
        try {
            if (current instanceof SyuRadioApi && isCurrentPoll(current, generation)) {
                SyuFactoryTune offer = ((SyuRadioApi) current).takeOffer();
                if (offer != null) mainHandler.post(() -> {
                    if (isCurrentPoll(current, generation)) listener.onSyuFactoryTune(offer);
                });
            }
            ReglinkRadioApi.Snapshot reglink = current instanceof ReglinkRadioApi
                    ? ((ReglinkRadioApi) current).snapshotForPoll() : null;
            NwdRadioApi.Frequency nwdFrequency = current instanceof NwdRadioApi
                    ? ((NwdRadioApi) current).frequency() : null;
            ConfirmedSourceRadio.Station stationSnapshot = current instanceof ConfirmedSourceRadio
                    ? ((ConfirmedSourceRadio) current).station() : null;
            int band = reglink != null ? reglink.band : stationSnapshot != null ? stationSnapshot.band
                    : nwdFrequency == null ? current.getCurrentBand() : nwdFrequency.band();
            int frequency = reglink != null ? reglink.khz : stationSnapshot != null ? stationSnapshot.frequency
                    : nwdFrequency == null ? current.getCurrentFreq() : nwdFrequency.khz;
            boolean uis8581 = RadioApiFactory.Detection.isUis8581(current, boundDetection);
            if (!FrequencyRules.isValidReadback(band, frequency, RadioApiFactory.readsHalfSteps(current))) {
                if (uis8581) metadataReader.discardUisSample();
                return;
            }
            if (isCurrentPoll(current, generation)) RadioPlaybackService.observeVisibleFrequency(current, band, frequency);
            String serviceRdsName = RadioMetadataReader.clean(reglink != null ? ((ReglinkRadioApi) current).cachedStationName(band, frequency)
                    : stationSnapshot != null ? stationSnapshot.ps
                    : nwdFrequency == null ? current.getCurrentFreqRdsPs() : nwdFrequency.name);
            boolean hcn = RadioApiFactory.usesHcnFramework(current);
            boolean traceInfo = BuildConfig.REGLINK_STOCK_ASSISTED && hcn && !tracedMetadataRead;
            if (traceInfo) {
                tracedMetadataRead = true;
                SupportTestLog.event(SupportTestLog.Event.HCN_INFO_BEGIN);
            }
            boolean ze = current instanceof ZeHcnRadioApi;
            boolean uisAutoScan = uis8581 && current.IsAS();
            RadioMetadataReader.Metadata metadata = hcn
                    ? (uisAutoScan ? metadataReader.discardUisSample() : metadataReader.read(frequency)) : null;
            if (traceInfo) {
                SupportTestLog.event(SupportTestLog.Event.HCN_INFO_END, metadata == null ? 0 : 1,
                        metadata != null && metadata.frequency == frequency ? 1 : 0);
            }
            // The player and tuner are separate calls. Do not assign a new
            // station name to the previous preset if a retune raced this read.
            if (uis8581 && metadata != null && !metadata.stationName.isEmpty()
                    && (frequency != cachedMetadataFrequency || !metadata.stationName.equals(cachedRdsName))
                    && current.getCurrentFreq() != frequency) {
                metadataReader.discardUisSample();
                return;
            }
            if (nwdFrequency != null) {
                String text = ((NwdRadioApi) current).radioText();
                NwdRadioApi.Frequency after = ((NwdRadioApi) current).frequency();
                if (after.rawBand == nwdFrequency.rawBand && after.khz == frequency) {
                    metadata = new RadioMetadataReader.Metadata(frequency, serviceRdsName, text, "", false);
                }
            }
            if (uisAutoScan || band != cachedMetadataBand || frequency != cachedMetadataFrequency) {
                cachedMetadataBand = band;
                cachedMetadataFrequency = frequency;
                cachedRdsName = "";
                cachedRadioText = "";
                cachedProgramType = "";
                cachedRadioTextAt = 0L;
                radioTextStabilizer.reset();
            }
            if (current instanceof SyuRadioApi) {
                // Both strings belong to the same atomic tuner snapshot. Respect explicit
                // clear events immediately, including when another source takes over.
                cachedRdsName = serviceRdsName;
                metadata = new RadioMetadataReader.Metadata(frequency, serviceRdsName,
                        stationSnapshot.radioText, "", false);
                if (metadata.radioText.isEmpty() || metadata.radioText.equalsIgnoreCase(serviceRdsName)) {
                    cachedRadioText = "";
                    cachedRadioTextAt = 0L;
                    radioTextStabilizer.reset();
                }
            } else if (!serviceRdsName.isEmpty()) {
                cachedRdsName = serviceRdsName;
            }
            boolean metadataMatches = metadata != null
                    && metadata.frequency == frequency;
            if (metadataMatches) {
                if (!metadata.stationName.isEmpty()) {
                    cachedRdsName = metadata.stationName;
                }
                if (!metadata.radioText.isEmpty()
                        && !metadata.radioText.equalsIgnoreCase(cachedRdsName)) {
                    long key = stationKey(band, frequency);
                    String stableRadioText = hcn
                            ? radioTextStabilizer.observeHcn(key, metadata.radioText, SystemClock.elapsedRealtime())
                            : radioTextStabilizer.observe(key, metadata.radioText);
                    if (!stableRadioText.isEmpty() && stableRadioText.equals(metadata.radioText)) {
                        cachedRadioText = stableRadioText;
                        cachedRadioTextAt = SystemClock.elapsedRealtime();
                    }
                } else {
                    radioTextStabilizer.observe(stationKey(band, frequency), "");
                }
                if (!metadata.programType.isEmpty()) {
                    cachedProgramType = metadata.programType;
                }
            }
            if (!cachedRadioText.isEmpty()
                    && SystemClock.elapsedRealtime() - cachedRadioTextAt > RADIO_TEXT_TTL_MS) {
                cachedRadioText = "";
                radioTextStabilizer.reset();
            }
            boolean autoScanning = uis8581 ? uisAutoScan : current.IsAS();
            boolean scanning = autoScanning || current.IsPS() || current.IsScan();
            if (ze && (lastDispatchedState == null || lastDispatchedState.autoScanning != autoScanning
                    || lastDispatchedState.scanning != scanning)) {
                SupportTestLog.event(SupportTestLog.Event.ZE_SCAN, (autoScanning ? 1 : 0) | (scanning ? 2 : 0), band);
            }
            RadioState state = new RadioState(
                    band,
                    frequency,
                    cachedRdsName,
                    cachedRadioText,
                    cachedProgramType,
                    metadataMatches && metadata.rdsAvailable,
                    current.IsStereo(),
                    current.IsDxLocal(),
                    autoScanning,
                    scanning,
                    current.IsSeek(),
                    current.currentFreqIsFavorite()
            );
            if (!isCurrentPoll(current, generation)) return;
            if (!forceStateDispatch && state.hasSameContent(lastDispatchedState)) {
                return;
            }
            boolean traceState = BuildConfig.REGLINK_STOCK_ASSISTED && hcn && lastDispatchedState == null;
            if (traceState) SupportTestLog.event(SupportTestLog.Event.HCN_STATE_READY);
            lastDispatchedState = state;
            mainHandler.post(() -> {
                if (!isCurrentPoll(current, generation)) return;
                if (traceState) SupportTestLog.event(SupportTestLog.Event.HCN_UI_BEGIN);
                listener.onStateChanged(state);
                if (traceState) SupportTestLog.event(SupportTestLog.Event.HCN_UI_DONE);
            });
        } catch (RemoteException | RuntimeException | LinkageError error) {
            if (error instanceof ReglinkRadioApi.BandTransitionReadback) return; // Next poll; no reconnect or replay.
            SupportTestLog.failure(SupportTestLog.Event.ENDPOINT_ERROR, error);
            SupportTestLog.event(SupportTestLog.Event.ENDPOINT_ERROR, 2, 0);
            if (!isCurrentPoll(current, generation)) return;
            Log.e(TAG, "Radiotilan lukeminen epäonnistui", error);
            String message = tr(
                    "Radiotilan lukeminen epäonnistui",
                    "Reading the radio state failed"
            );
            mainHandler.post(() -> {
                if (isCurrentPoll(current, generation)) handleConnectionFailure(current, message);
            });
        }
    }

    private static long stationKey(int band, int frequency) {
        return ((long) band << 32) | (frequency & 0xffffffffL);
    }

    private void handleConnectionFailure(IRadioServiceAPI failedService, String message) {
        if (service != failedService) {
            return;
        }
        RadioApiFactory.release(service);
        service = null;
        stopPolling();
        notifyConnection(false, message);
        mainHandler.post(this::recoverBinding);
    }

    private void notifyConnection(boolean connected, String message) {
        if (!closed) {
            mainHandler.post(() -> {
                if (!closed) {
                    listener.onConnectionChanged(connected, message);
                }
            });
        }
    }

    private void notifyUnsupported(int generation) {
        String message = RadioApiFactory.unsupportedMessage(context);
        mainHandler.post(() -> {
            if (closed || !shouldBeBound || generation != connectionGeneration) return;
            listener.onConnectionChanged(false, message);
            listener.onUnsupportedRadio(message);
        });
    }

    private void notifyError(String message) {
        if (!closed) {
            mainHandler.post(() -> {
                if (!closed) {
                    listener.onRadioError(message);
                }
            });
        }
    }

    private void notifyError(IRadioServiceAPI current, long generation, String message) {
        if (!isCurrentPoll(current, generation)) return;
        mainHandler.post(() -> {
            if (isCurrentPoll(current, generation)) listener.onRadioError(message);
        });
    }

    private String tr(String finnish, String english) {
        return AppLanguage.text(context, finnish, english);
    }

    static int[] sanitizePresets(int band, int[] raw) {
        if (raw == null || raw.length == 0) {
            return new int[0];
        }
        HashMap<Integer, Integer> counts = new HashMap<>();
        for (int frequency : raw) {
            if (validFrequency(band, frequency)) {
                counts.put(frequency, counts.getOrDefault(frequency, 0) + 1);
            }
        }
        ArrayList<Integer> clean = new ArrayList<>();
        for (Map.Entry<Integer, Integer> entry : counts.entrySet()) {
            // OEM pads unused preset slots with the band minimum. Those values
            // appear repeatedly and must not become fake stations.
            int paddingFrequency = FrequencyRules.isFm(band)
                    ? FrequencyRules.FM_MIN
                    : FrequencyRules.AM_MIN;
            if (entry.getKey() != paddingFrequency || entry.getValue() == 1) {
                clean.add(entry.getKey());
            }
        }
        int[] result = new int[clean.size()];
        for (int i = 0; i < clean.size(); i++) {
            result[i] = clean.get(i);
        }
        Arrays.sort(result);
        return result;
    }

    private static boolean validFrequency(int band, int frequency) {
        return FrequencyRules.isValid(band, frequency);
    }
}
