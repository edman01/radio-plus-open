package fi.radioplus.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.MediaDescription;
import android.media.MediaMetadata;
import android.media.browse.MediaBrowser.MediaItem;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.RemoteException;
import android.os.SystemClock;
import android.net.Uri;
import android.service.media.MediaBrowserService;
import android.util.Log;
import android.view.KeyEvent;
import android.view.ViewConfiguration;
import android.widget.Toast;

import com.hcn.autoradio.IRadioServiceAPI;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;

/**
 * Keeps the stock radio tuner service alive while Radio+ is playing in the
 * background. The stock process owns the analog FM audio route in the ROM.
 */
public final class RadioPlaybackService extends MediaBrowserService {
    private static final String TAG = "RadioBackground";
    private static final String CHANNEL_ID = "radio_playback";
    private static final int NOTIFICATION_ID = 701;
    private static final long MIN_REBIND_DELAY_MS = 1500L;
    private static final long MAX_REBIND_DELAY_MS = 30_000L;
    private static final long OEM_BIND_TIMEOUT_MS = 6000L;
    private static final long MEDIA_LONG_PRESS_GRACE_MS = 100L;
    private static final long METADATA_REFRESH_MS = 1500L;
    private static final long PAUSE_FOCUS_HANDOFF_MS = 650L;
    private static final long OEM_GAIN_SETTLE_MS = 650L;
    // The stock session can register again after the ordinary focus/unmute handoff.
    private static final long HCN_STARTUP_SETTLE_MS = 3_000L;
    // Stock's wheel registration plays a finite silent media file. Its finish
    // time is not tied to BOOT_COMPLETED or SCREEN_ON. Only observe while busy.
    private static final long HCN_WHEEL_STARTUP_WINDOW_MS = 30_000L;
    // Junsun's framework exposes these as McuConstant.K_STEP_FORWARD (274)
    // and K_STEP_BACKWARD (275). They are not Android DPAD directions.
    private static final int KEYCODE_JUNSUN_TUNER_NEXT = 274;
    private static final int KEYCODE_JUNSUN_TUNER_PREVIOUS = 275;
    private static final int KEYCODE_JUNSUN_SKIP_NEXT = 272;
    private static final int KEYCODE_JUNSUN_SKIP_PREVIOUS = 273;
    private static final long TUNE_CONFIRM_DELAY_MS = 140L;
    private static final int MEDIA_ARTWORK_SIZE_PX = 320;
    private static final String MEDIA_ROOT_ID = "radio_plus";
    private static final String MEDIA_FAVORITES_ID = "radio_plus:favorites";
    private static final String MEDIA_STATIONS_ID = "radio_plus:stations";
    private static final String ACTION_STOP =
            "fi.radioplus.app.action.STOP_BACKGROUND_PLAYBACK";
    private static final String ACTION_PAUSE_PLAYBACK =
            "fi.radioplus.app.action.PAUSE_PLAYBACK";
    private static final String ACTION_MEDIA_PREVIOUS =
            "fi.radioplus.app.action.MEDIA_PREVIOUS";
    private static final String ACTION_MEDIA_TOGGLE =
            "fi.radioplus.app.action.MEDIA_TOGGLE";
    private static final String ACTION_MEDIA_NEXT =
            "fi.radioplus.app.action.MEDIA_NEXT";
    private static final String ACTION_TAKE_OVER_PLAYBACK =
            "fi.radioplus.app.action.TAKE_OVER_PLAYBACK";
    private static final String ACTION_OPEN_UI =
            "fi.radioplus.app.action.OPEN_UI";
    static final String ACTION_DEVICE_START = "fi.radioplus.app.action.DEVICE_START";
    static final String ACTION_TUNE_STATION =
            "fi.radioplus.app.action.TUNE_WIDGET_STATION";
    static final String ACTION_TUNE_UI_STATION =
            "fi.radioplus.app.action.TUNE_UI_STATION";
    static final String EXTRA_STATION_BAND =
            "fi.radioplus.app.extra.STATION_BAND";
    static final String EXTRA_STATION_FREQUENCY =
            "fi.radioplus.app.extra.STATION_FREQUENCY";
    static final String EXTRA_STATION_NAME =
            "fi.radioplus.app.extra.STATION_NAME";
    private static volatile RadioPlaybackService runningInstance;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private boolean bound;
    private volatile boolean stopping;
    private boolean foregroundStarted;
    // A MediaBrowser client (for example the Junsun launcher) may bind this
    // service without asking the radio to play. Never acquire the vendor's
    // global audio focus until an explicit app, widget or media-key command.
    private volatile boolean playbackRequested;
    private final AudioRouteTrace audioTrace = new AudioRouteTrace(SupportTestLog::audio);
    // Invalidate queued/delayed work on pause/resume, not on each consecutive
    // Next press: every press in one playback epoch must advance one station.
    private volatile long playbackEpoch;
    private volatile long playbackRequestRevision;
    private volatile PendingNwdPause pendingNwdPause;
    private boolean stopAfterNwdPause;
    // Accessed by serialized tuner commands; pause/resume changes playbackEpoch.
    private volatile long activatedPlaybackEpoch = -1L;
    private volatile boolean uiTakeoverRequired;
    private volatile long routingClaimId;
    private volatile AudioTrack foregroundFmKeys;
    private volatile long uiBackgroundGeneration;
    // Activity can resume before the service or OEM binder exists. Read again on adoption.
    private static volatile boolean radioUiResumed;
    private long restoredUiGeneration = -1L;
    private long restoredUiEpoch = -1L;
    private long restoredUiSleep = -1L;
    private IRadioServiceAPI restoredUiEndpoint;
    private volatile long screenSleepGeneration;
    // Coalesce overlapping boot/ACC/UI intents, but not a new sleep cycle or OEM connection.
    private long lastStartupWheelAt = -HCN_WHEEL_STARTUP_WINDOW_MS;
    private long lastStartupWheelCycle = -1L;
    private long lastStartupWheelEpoch = -1L;
    private IRadioServiceAPI lastStartupWheelEndpoint;
    private long lastWheelRepairAt = -2_000L;
    private final PlaybackOwnershipPolicy playbackOwnership = new PlaybackOwnershipPolicy();
    private Runnable pendingRoutingClaim;
    private volatile String routingPulseStatus = "not-requested";
    // FMPlugService acquires its own singleton AudioFocusRequest in onCreate().
    // Track only a focus release explicitly requested through Radio+'s pause
    // control; never pretend that Radio+ owns the vendor service's request.
    private final OemFocusSessionState oemFocusState = new OemFocusSessionState();
    private volatile boolean oemRouteActive;
    private final MediaKeyPressTracker mediaKeyPressTracker =
            new MediaKeyPressTracker();
    private final MediaKeyEventDeduplicator mediaKeyEvents = new MediaKeyEventDeduplicator();
    private volatile IRadioServiceAPI radio;
    private IBinder radioBinder;
    private boolean inspectingBackend;
    private volatile RadioApiFactory.Detection boundDetection;
    private volatile HcnWheelHistory hcnWheelHistory = new HcnWheelHistory();
    // Only an explicit pause of this live, verified V7 session arms its next
    // playback epoch. A source loss, new binder or ACC cycle is not a resume.
    private final AtomicLong hcnResumeEpoch = new AtomicLong(-1L);
    private int backendGeneration;
    private long rebindDelayMs = MIN_REBIND_DELAY_MS;
    private FavoriteStore favoriteStore;
    private StationStore stationStore;
    private StationNavigationStore stationNavigationStore;
    private volatile FavoriteStation pendingWidgetStation;
    private boolean pendingStationReusesPlayback;
    private static final String EXTRA_UI_FROM_FAVORITES = "fi.radioplus.app.extra.UI_FROM_FAVORITES";
    private Boolean pendingStationFromFavorites;
    private boolean pendingStationPreviousPlaybackRequested;
    private long pendingStationPlaybackRevision;
    private RadioCommand pendingRadioCommand;
    private String pendingRadioCommandName = "";
    private MediaSession mediaSession;
    private int publishedMediaBand = -1;
    private int publishedMediaFrequency = -1;
    private String publishedMediaName = "";
    private String publishedRadioText = "";
    private String publishedLogo = "";
    private final RadioPlaybackHealthReader playbackHealthReader =
            new RadioPlaybackHealthReader();
    private AudioManager audioManager;
    private AudioFocusRequest pauseFocusRequest;
    private boolean pauseFocusHeld;
    private final AudioManager.OnAudioFocusChangeListener pauseFocusListener =
            focusChange -> {
                // Radio+ does not render PCM audio. This short-lived request is
                // used only to make FMPlugService execute its stock
                // AUDIOFOCUS_LOSS -> setMute(true) path.
            };
    // The tuner helper only switches bands. Registering a second listener on
    // the same RadioPlayer singleton would displace the UI's RDS listener.
    private final RadioMetadataReader tunerMetadataReader =
            new RadioMetadataReader(RadioMetadataReader.ListenerMode.TUNING_ONLY);
    private RadioVolumeGuard radioVolumeGuard;
    private BroadcastReceiver accWakeReceiver;
    private long screenOffAtElapsed = -1L;

    private final Runnable rebindTask = this::bindOemRadio;
    private final Runnable startupVolumePolicyTask =
            this::reassertRadioVolumePolicy;
    private final Runnable oemBindWatchdogTask = () -> {
        if (stopping || !bound || radio != null) {
            return;
        }
        Log.w(TAG, "Stock radio bind timed out; rebuilding the binding");
        audioTrace.connection(SystemClock.elapsedRealtime(), false);
        releaseBinding();
        scheduleRebind();
    };
    private final Runnable metadataRefreshTask = new Runnable() {
        @Override
        public void run() {
            resolvePendingNwdPause();
            refreshMediaMetadataFromRadio();
            reconcilePlaybackOwnership();
            applyRadioVolumePolicy();
            if (!stopping) {
                mainHandler.postDelayed(this, METADATA_REFRESH_MS);
            }
        }
    };
    private final IBinder.DeathRecipient radioDeathRecipient = () ->
            mainHandler.post(() -> handleOemConnectionLoss("binder died"));
    private final Runnable pendingShortMediaTask = () -> {
        handleTrackedMediaDecision(mediaKeyPressTracker.onFallback(
                SystemClock.elapsedRealtime(), mediaKeyFallbackTimeout()
        ));
        scheduleShortMediaKey();
    };

    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            if (stopping) {
                return;
            }
            mainHandler.removeCallbacks(rebindTask);
            mainHandler.removeCallbacks(oemBindWatchdogTask);
            rebindDelayMs = MIN_REBIND_DELAY_MS;
            radioBinder = binder;
            RadioApiFactory.release(radio);
            radio = null;
            hcnWheelHistory = new HcnWheelHistory();
            hcnResumeEpoch.set(-1L);
            oemRouteActive = false;
            oemFocusState.onServiceConnected();
            try {
                binder.linkToDeath(radioDeathRecipient, 0);
            } catch (RemoteException error) {
                handleOemConnectionLoss("binder died while connecting");
                return;
            }
            int generation = ++backendGeneration;
            RadioApiFactory.resolve(RadioPlaybackService.this, boundDetection, binder, (api, detection) -> {
                if (stopping || !bound || radioBinder != binder || generation != backendGeneration) {
                    RadioApiFactory.release(api);
                    return;
                }
                if (api == null) {
                    Log.w(TAG, "Stock radio contract not recognized; no control calls sent");
                    setPlaybackRequested(false);
                    return;
                }
                radio = api;
                // A pending command may have arrived before we identified the backend.
                if (api instanceof SyuRadioApi && playbackRequested) updatePlaybackState();
                audioTrace.connection(SystemClock.elapsedRealtime(), true);
                if (detection.profile.isHcn()) {
                    // HCN firmware can construct a Handler inside SourceInfo.getInstance().
                    // Resolve it on the main looper before the first tuner-executor read.
                    playbackHealthReader.initializeSource();
                }
                if (shouldIgnoreRawMediaKeys()) resetRawMediaKeyDecisions();
                Log.i(TAG, "Selected stock radio profile: " + detection.profile.label);
                onRecognizedRadioConnected();
            });
        }

        private void onRecognizedRadioConnected() {
            if (pendingWidgetStation != null) {
                tunePendingWidgetStation();
            } else if (pendingRadioCommand != null) {
                executeRadioCommand(pendingRadioCommandName, pendingRadioCommand);
            } else if (playbackRequested) {
                requestPlayback(false);
            } else {
                // A launcher or MediaBrowser client may bind for metadata only.
                // FMPlugService owns the global radio focus, so a passive bind
                // must never release it.
                Log.i(TAG, "Stock radio bound without a playback request");
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            handleOemConnectionLoss("service disconnected");
        }

        @Override
        public void onBindingDied(ComponentName name) {
            handleOemConnectionLoss("binding died");
        }

        @Override
        public void onNullBinding(ComponentName name) {
            handleOemConnectionLoss("null binding");
        }
    };

    static void ensureRunning(Context context) {
        Intent service = new Intent(context, RadioPlaybackService.class)
                .setAction(ACTION_TAKE_OVER_PLAYBACK);
        context.startForegroundService(service);
    }

    static void ensureRunningForDeviceStart(Context context) {
        context.startForegroundService(new Intent(context, RadioPlaybackService.class).setAction(ACTION_DEVICE_START));
    }

    static void ensureRunningForUi(Context context) {
        RadioPlaybackService current = runningInstance;
        // Reopening the screen is not a Play command. Preserve both ongoing
        // radio playback and an intentional pause without another focus/PCM
        // handoff. A cold launch first checks whether the stock radio already
        // plays, rather than treating screen creation as an explicit Play.
        if (current == null || current.stopping || (!current.playbackRequested && current.playbackRequestRevision == 0)) {
            context.startForegroundService(new Intent(context, RadioPlaybackService.class)
                    .setAction(ACTION_OPEN_UI));
        }
    }

    static void tuneStation(Context context, FavoriteStation station) {
        tuneStation(context, station, null);
    }

    static void tuneStation(Context context, FavoriteStation station, Boolean fromFavorites) {
        if (station == null
                || !FrequencyRules.isValid(station.band, station.frequency)) {
            return;
        }
        RadioPlaybackService current = runningInstance;
        if (current != null && !current.stopping) {
            current.mainHandler.post(() -> current.queueStation(station, !current.uiTakeoverRequired, fromFavorites));
            return;
        }
        Intent service = new Intent(context, RadioPlaybackService.class);
        service.setAction(ACTION_TUNE_UI_STATION);
        if (fromFavorites != null) service.putExtra(EXTRA_UI_FROM_FAVORITES, fromFavorites.booleanValue());
        service.putExtra(EXTRA_STATION_BAND, station.band);
        service.putExtra(EXTRA_STATION_FREQUENCY, station.frequency);
        service.putExtra(EXTRA_STATION_NAME, station.name);
        context.startForegroundService(service);
    }

    static void noteUiResumed() {
        radioUiResumed = true;
        RadioPlaybackService s = runningInstance;
        if (s != null && !s.stopping && s.isVerifiedV7(s.radio)) {
            // Warm return: the service is already running, so OPEN_UI is deliberately not sent.
            s.scheduleRoutingClaim(s.radio, s.playbackEpoch, RoutingReason.UI_REOPEN, s.uiBackgroundGeneration);
        }
    }

    static void noteUiBackgrounded() {
        radioUiResumed = false;
        RadioPlaybackService current = runningInstance;
        if (current != null && !current.stopping) {
            current.uiTakeoverRequired = true;
            current.uiBackgroundGeneration++;
            current.releaseForegroundFmKeys();
        }
    }

    static boolean supportsWheelRouteRepair() {
        RadioPlaybackService s = runningInstance;
        return s != null && !s.stopping && s.isVerifiedV7(s.radio);
    }

    /** Explicit foreground UI action. Never start playback or infer a direction from RF. */
    static boolean requestWheelRouteRepair() {
        RadioPlaybackService s = runningInstance;
        if (s == null) return false;
        IRadioServiceAPI endpoint = s.radio;
        long epoch = s.playbackEpoch;
        if (!s.isVerifiedV7(endpoint) || !s.isCurrentPlayback(epoch, endpoint)
                || !s.oemRouteActive || s.activatedPlaybackEpoch != epoch) return false;
        long now = SystemClock.elapsedRealtime();
        if (now - s.lastWheelRepairAt >= 2_000L) {
            s.lastWheelRepairAt = now;
            s.scheduleRoutingClaim(endpoint, epoch, RoutingReason.REPAIR, s.uiBackgroundGeneration);
        }
        return true; // Request accepted, not proof of system media-key ownership.
    }

    static void pause(Context context) {
        Intent service = new Intent(context, RadioPlaybackService.class)
                .setAction(ACTION_PAUSE_PLAYBACK);
        context.startForegroundService(service);
    }

    static void skipStation(Context context, boolean next) {
        context.startForegroundService(new Intent(context, RadioPlaybackService.class)
                .setAction(next ? ACTION_MEDIA_NEXT : ACTION_MEDIA_PREVIOUS));
    }

    static boolean isPlaybackRequested() {
        RadioPlaybackService current = runningInstance;
        return current != null && !current.stopping && current.playbackRequested
                && current.hasConfirmedSyuPlayback();
    }

    private boolean hasConfirmedSyuPlayback() {
        IRadioServiceAPI current = radio;
        return !(current instanceof SyuRadioApi) || ((SyuRadioApi) current).playbackReady();
    }

    // Only the foreground client's successful, current manual tune can adopt
    // playback after an earlier unconfirmed cold start. Never send another Play.
    static void adoptSyuTune(SyuRadioApi endpoint, BooleanSupplier current) {
        RadioPlaybackService service = runningInstance;
        if (service == null || service.stopping || service.radio != endpoint) return;
        long revision = service.playbackRequestRevision;
        service.mainHandler.post(() -> {
            if (service.stopping || service.radio != endpoint || !current.getAsBoolean()
                    || service.playbackRequestRevision != revision || !endpoint.playbackReady()) return;
            if (!service.playbackRequested) service.setPlaybackRequested(true, InputGain.DISABLE);
            service.activatedPlaybackEpoch = service.playbackEpoch;
            service.oemRouteActive = true;
            service.updatePlaybackState();
            if (service.foregroundStarted) service.refreshNotification();
        });
    }

    static ReglinkRadioApi activeWheelRadio() {
        RadioPlaybackService s = runningInstance;
        if (!BuildConfig.REGLINK_STOCK_ASSISTED || s == null || s.stopping
                || !s.playbackRequested || !s.oemRouteActive) return null;
        IRadioServiceAPI api = s.radio;
        return api instanceof ReglinkRadioApi && ((ReglinkRadioApi) api).isS602External4754()
                && !((ReglinkRadioApi) api).isClosed() ? (ReglinkRadioApi) api : null;
    }

    static boolean postWheelSkip(ReglinkRadioApi api, boolean next, BooleanSupplier visible) {
        RadioPlaybackService s = runningInstance;
        if (s == null || activeWheelRadio() != api || !visible.getAsBoolean()) return false;
        long epoch = s.playbackEpoch;
        boolean favorites = s.stationNavigationStore.favoritesSelected();
        BooleanSupplier current = () -> visible.getAsBoolean() && s.isCurrentPlayback(epoch, api);
        return s.mainHandler.post(() -> {
            if (current.getAsBoolean()) s.selectAdjacentStation(next, api, favorites, current);
        });
    }

    /** Read on the UI thread; local state does not prove system media-key ownership. */
    static String steeringDiagnosticStatus() {
        RadioPlaybackService current = runningInstance;
        if (current == null || current.stopping) return "service=false";
        return "service=true session=" + (current.mediaSession != null && current.mediaSession.isActive())
                + "\nplayRequested=" + current.playbackRequested
                + " oemConnected=" + (current.radio != null)
                + " routeReported=" + current.oemRouteActive
                + "\nroutingPulse=" + current.routingPulseStatus;
    }

    static void publishMediaState(
            int band,
            int frequency,
            String stationName,
            String radioText
    ) {
        RadioPlaybackService current = runningInstance;
        if (current == null || current.stopping) {
            return;
        }
        current.mainHandler.post(() -> current.updateMediaMetadata(
                band,
                frequency,
                stationName,
                radioText
        ));
    }

    static void notifyMediaLibraryChanged() {
        RadioPlaybackService current = runningInstance;
        if (current == null || current.stopping) {
            return;
        }
        current.mainHandler.post(current::notifyMediaLibraryChangedInternal);
    }

    static void refreshLocalizedText() {
        RadioPlaybackService current = runningInstance;
        if (current == null || current.stopping) {
            return;
        }
        current.mainHandler.post(() -> {
            current.createNotificationChannel();
            current.refreshNotification();
            current.notifyMediaLibraryChangedInternal();
        });
    }

    @Override
    public void onCreate() {
        super.onCreate();
        SupportTestLog.init(this);
        runningInstance = this;
        favoriteStore = new FavoriteStore(this);
        stationStore = new StationStore(this);
        stationNavigationStore = new StationNavigationStore(this);
        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        radioVolumeGuard = new RadioVolumeGuard();
        registerAccWakeMonitor();
        createNotificationChannel();
        createMediaSession();
        // Passive startup must never create a PCM route. Internal dev builds
        // register one finite media-routing pulse only after explicit playback,
        // then release it before restoring the OEM analog route.
        Log.i(TAG, "MediaSession created without taking audio ownership");
        startForeground(NOTIFICATION_ID, createNotification());
        foregroundStarted = true;
        // Bluetooth, the launcher and System UI may bind only to browse the
        // media library. Do not wake or attach the stock tuner for that passive
        // bind; onStartCommand and explicit station/media commands bind it when
        // actual playback has been requested.
        mainHandler.post(metadataRefreshTask);
        if (RadioApiFactory.hasQfPackage(this)) {
            RadioApiFactory.detect(this, detection -> {
                if (!stopping && detection.profile == RadioBackendProfile.QF_EXT) stopForQf();
            });
        }
    }

    private void stopForQf() {
        stopping = true;
        foregroundStarted = false;
        setPlaybackRequested(false);
        mainHandler.removeCallbacks(metadataRefreshTask);
        if (mediaSession != null) mediaSession.setActive(false);
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (BuildConfig.QF_TEST && RadioApiFactory.selectedUsesQf()) {
            stopForQf();
            return START_NOT_STICKY;
        }
        // START_STICKY used to restart the process with a null Intent and the
        // old default playbackRequested=true. That could seize or reset the
        // stock radio's audio long after the user had left Radio+. A killed
        // foreground service is now resumed only by an explicit app, widget
        // or steering-wheel command.
        if (intent == null) {
            return START_NOT_STICKY;
        }
        String action = intent == null ? null : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            pausePlayback();
            if (pendingNwdPause != null) {
                // Keep observing our unresolved MCU start until it can be
                // canceled safely; stopping now would discard that pause intent.
                stopAfterNwdPause = true;
                return START_NOT_STICKY;
            }
            stopping = true;
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_PAUSE_PLAYBACK.equals(action)) {
            pausePlayback();
            return START_NOT_STICKY;
        }
        if (Intent.ACTION_MEDIA_BUTTON.equals(action)) {
            KeyEvent event = intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT);
            WheelFieldTrace.INSTANCE.input(WheelFieldTrace.Input.SERVICE, event);
            handleMediaKeyEvent(event);
            return START_NOT_STICKY;
        }
        if (ACTION_MEDIA_PREVIOUS.equals(action)) {
            SteeringDiagnosticTrace.get().event("service-intent", "previous");
            selectAdjacentStation(false);
            return START_NOT_STICKY;
        }
        if (ACTION_MEDIA_TOGGLE.equals(action)) {
            togglePlayback();
            return START_NOT_STICKY;
        }
        if (ACTION_MEDIA_NEXT.equals(action)) {
            SteeringDiagnosticTrace.get().event("service-intent", "next");
            selectAdjacentStation(true);
            return START_NOT_STICKY;
        }
        if (ACTION_TUNE_UI_STATION.equals(action)) {
            queueWidgetStation(intent, !uiTakeoverRequired);
            return START_NOT_STICKY;
        }
        if (ACTION_TUNE_STATION.equals(action)) {
            queueWidgetStation(intent);
            return START_NOT_STICKY;
        }
        if (ACTION_TAKE_OVER_PLAYBACK.equals(action)) {
            requestPlayback(true);
            return START_NOT_STICKY;
        }
        if (ACTION_OPEN_UI.equals(action)) {
            requestPlaybackForUi(false);
            return START_NOT_STICKY;
        }
        if (ACTION_DEVICE_START.equals(action)) {
            if (!AutoStartPreferences.isEnabled(this)) return START_NOT_STICKY;
            // A live service that has already yielded or been paused is not a cold boot.
            if (!(isVerifiedV7(radio) && !playbackRequested && playbackRequestRevision != 0)) {
                requestPlaybackForUi(true);
            }
            return START_NOT_STICKY;
        }

        setPlaybackRequested(true);
        if (!bound && !stopping) {
            bindOemRadio();
        } else if (radio != null) {
            requestPlayback(false);
        }
        return START_NOT_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return super.onBind(intent);
    }

    @Override
    public void onDestroy() {
        stopping = true;
        audioTrace.playback(false);
        pendingNwdPause = null;
        stopAfterNwdPause = false;
        playbackEpoch++;
        cancelRoutingClaim(4);
        if (runningInstance == this) {
            runningInstance = null;
        }
        foregroundStarted = false;
        mainHandler.removeCallbacksAndMessages(null);
        mediaKeyPressTracker.reset();
        abandonPauseAudioFocus();
        unregisterAccWakeMonitor();
        if (radioVolumeGuard != null) {
            radioVolumeGuard.stop();
            radioVolumeGuard = null;
        }
        if (mediaSession != null) {
            mediaSession.setActive(false);
            mediaSession.release();
            mediaSession = null;
        }
        // The queued pause cannot run any more, and this tuner plays in system_server.
        if (radio instanceof ImotorRadioApi) ((ImotorRadioApi) radio).stopPlayback();
        releaseBinding();
        executor.shutdownNow();
        super.onDestroy();
    }

    private void registerAccWakeMonitor() {
        if (accWakeReceiver != null) {
            return;
        }
        accWakeReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                String action = intent == null ? null : intent.getAction();
                if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                    screenSleepGeneration++;
                    releaseForegroundFmKeys();
                    hcnWheelHistory = new HcnWheelHistory();
                    hcnResumeEpoch.set(-1L);
                    screenOffAtElapsed = SystemClock.elapsedRealtime();
                    return;
                }
                if (!Intent.ACTION_SCREEN_ON.equals(action)) return;
                hcnWheelHistory = new HcnWheelHistory();
                long now = SystemClock.elapsedRealtime();
                if (AutoStartLaunchPolicy.isWakeAfterSleep(screenOffAtElapsed, now)) {
                    boolean autoStart = AutoStartPreferences.isEnabled(context);
                    if (autoStart) AutoStartLauncher.launch(context, "ACC/screen wake");
                    if ((autoStart || AutoStartPreferences.remembersWheelRestore(context)) && isVerifiedV7(radio)
                            && playbackRequested && oemRouteActive && activatedPlaybackEpoch == playbackEpoch) {
                        // Also covers a wake whose launcher call coalesced with a nearby ACC broadcast.
                        // The wheel path alone cannot launch the UI or resume paused playback.
                        scheduleRoutingClaim(radio, playbackEpoch, RoutingReason.STARTUP, screenSleepGeneration);
                    }
                }
                screenOffAtElapsed = -1L;
            }
        };
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(accWakeReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(accWakeReceiver, filter);
        }
    }

    private void unregisterAccWakeMonitor() {
        if (accWakeReceiver == null) {
            return;
        }
        try {
            unregisterReceiver(accWakeReceiver);
        } catch (IllegalArgumentException ignored) {
            // The process may already have detached the receiver.
        }
        accWakeReceiver = null;
    }

    @Override
    public BrowserRoot onGetRoot(
            String clientPackageName,
            int clientUid,
            Bundle rootHints
    ) {
        return new BrowserRoot(MEDIA_ROOT_ID, null);
    }

    @Override
    public void onLoadChildren(String parentId, Result<List<MediaItem>> result) {
        if (MEDIA_ROOT_ID.equals(parentId)) {
            ArrayList<MediaItem> roots = new ArrayList<>();
            roots.add(createBrowsableItem(
                    MEDIA_FAVORITES_ID,
                    tr("Suosikit", "Favorites"),
                    tr("Radio+:aan tallennetut suosikit", "Favorites saved in Radio+")
            ));
            roots.add(createBrowsableItem(
                    MEDIA_STATIONS_ID,
                    tr("Asemalista", "Station list"),
                    tr("Kaikki löydetyt asemat", "All found stations")
            ));
            result.sendResult(roots);
            return;
        }
        List<FavoriteStation> stations;
        if (MEDIA_FAVORITES_ID.equals(parentId)) {
            stations = favoriteStore.load();
        } else if (MEDIA_STATIONS_ID.equals(parentId)) {
            stations = stationStore.load();
        } else {
            result.sendResult(Collections.emptyList());
            return;
        }
        ArrayList<MediaItem> items = new ArrayList<>(stations.size());
        for (FavoriteStation station : stations) {
            items.add(createPlayableItem(station));
        }
        result.sendResult(items);
    }

    private void bindOemRadio() {
        if (stopping || bound || radio != null || inspectingBackend) {
            return;
        }
        mainHandler.removeCallbacks(rebindTask);
        inspectingBackend = true;
        int generation = ++backendGeneration;
        RadioApiFactory.detect(this, detection -> {
            if (generation != backendGeneration) return;
            inspectingBackend = false;
            // A connection may have become usable while APK inspection ran.
            // Never let an obsolete detection replace an established backend.
            if (stopping || bound || radio != null) return;
            // The QF factory activity owns focus, buttons and playback. It has no exported service.
            if (detection.profile == RadioBackendProfile.QF_EXT) {
                stopForQf();
                return;
            }
            if (detection.profile == RadioBackendProfile.UNKNOWN) {
                Log.w(TAG, "Stock radio APK not recognized; binding and control blocked");
                setPlaybackRequested(false);
                return;
            }
            bindRecognizedOemRadio(detection);
        });
    }

    private void bindRecognizedOemRadio(RadioApiFactory.Detection detection) {
        boundDetection = detection;
        if (shouldIgnoreRawMediaKeys()) resetRawMediaKeyDecisions();
        Intent intent = RadioBackendContract.serviceIntent(detection.profile);
        try {
            if (detection.profile.isNwd()) startService(intent);
            bound = bindService(intent, connection, Context.BIND_AUTO_CREATE);
            if (!bound) {
                scheduleRebind();
            } else {
                // bindService may report success even though a wedged vendor
                // process never supplies the Binder. Recover instead of
                // leaving queued playback commands without audio forever.
                mainHandler.removeCallbacks(oemBindWatchdogTask);
                mainHandler.postDelayed(oemBindWatchdogTask, OEM_BIND_TIMEOUT_MS);
            }
        } catch (RuntimeException exception) {
            bound = false;
            Log.w(TAG, "Stock radio keep-alive binding unavailable", exception);
            scheduleRebind();
        }
    }

    private void releaseBinding() {
        backendGeneration++;
        inspectingBackend = false;
        mainHandler.removeCallbacks(oemBindWatchdogTask);
        IBinder binder = radioBinder;
        if (binder != null) {
            try {
                binder.unlinkToDeath(radioDeathRecipient, 0);
            } catch (RuntimeException ignored) {
                // A dead vendor binder may already have removed the recipient.
            }
        }
        if (bound) {
            try {
                unbindService(connection);
            } catch (IllegalArgumentException ignored) {
                // The vendor process may have removed a dead binding already.
            }
        }
        bound = false;
        RadioApiFactory.release(radio);
        radio = null;
        radioBinder = null;
        resetOemPlaybackOwnership();
    }

    private void handleOemConnectionLoss(String reason) {
        if (stopping) {
            return;
        }
        Log.w(TAG, "Stock radio connection lost: " + reason);
        audioTrace.connection(SystemClock.elapsedRealtime(), false);
        if (radio instanceof NwdRadioApi || radio instanceof ConfirmedSourceRadio || radio instanceof ReglinkRadioApi
                || (boundDetection != null && (boundDetection.profile.isNwd() || boundDetection.profile.usesConfirmedSource()
                    || boundDetection.profile.isReglink()))) {
            // The shared backend cache can return this same API object after a
            // rebind. Identity alone must not revive a pre-loss queued tune
            // or its in-flight continuation; keep HCN/TS recovery unchanged.
            playbackEpoch++;
            playbackRequestRevision++;
            pendingWidgetStation = null;
            pendingRadioCommand = null;
            pendingRadioCommandName = "";
            resetRawMediaKeyDecisions();
        }
        backendGeneration++;
        inspectingBackend = false;
        RadioApiFactory.release(radio);
        radio = null;
        resetOemPlaybackOwnership();
        // Leave the ServiceConnection callback before unbinding. Several
        // Junsun builds otherwise retain a logically bound but dead handle.
        mainHandler.post(() -> {
            if (stopping || radio != null) {
                return;
            }
            releaseBinding();
            scheduleRebind();
        });
    }

    private void scheduleRebind() {
        if (stopping) {
            return;
        }
        mainHandler.removeCallbacks(rebindTask);
        long delay = rebindDelayMs;
        rebindDelayMs = Math.min(MAX_REBIND_DELAY_MS, rebindDelayMs * 2L);
        mainHandler.postDelayed(rebindTask, delay);
    }

    private void requestPlayback(boolean explicitTakeover) {
        abandonPauseAudioFocus();
        setPlaybackRequested(true);
        executeRadioCommand("play", (current, epoch) -> {
            activateOemPlayback(current, explicitTakeover, epoch);
            Log.i(TAG, "Stock radio background playback requested");
        });
    }

    private void requestPlaybackForUi(boolean deviceStart) {
        IRadioServiceAPI endpoint = radio;
        long activeEpoch = playbackEpoch;
        if (deviceStart && isVerifiedV7(endpoint) && isCurrentPlayback(activeEpoch, endpoint)
                && oemRouteActive && activatedPlaybackEpoch == activeEpoch) {
            // A wake/duplicate boot signal is not another Play. Check the source when the
            // deferred wheel repair runs; never unmute or take focus from a new player here.
            scheduleRoutingClaim(endpoint, activeEpoch, RoutingReason.STARTUP, screenSleepGeneration);
            return;
        }
        // Inspect before activating the shared input gain too: even that write
        // can disturb an already audible OEM route after process recreation.
        boolean alreadyPlaying = playbackRequested;
        long sleepCycle = screenSleepGeneration;
        setPlaybackRequested(true, InputGain.DISABLE);
        long requestRevision = playbackRequestRevision;
        executeRadioCommand("open radio screen", (current, epoch) -> {
            RadioPlaybackHealthReader.Snapshot health = readPlaybackHealth();
            if (!isCurrentPlayback(epoch, current)
                    || playbackRequestRevision != requestRevision) return;
            boolean v7 = isVerifiedV7(current);
            if (deviceStart && !v7) {
                // Auto-start may wake idle SYU FM but cannot take over an external source.
                boolean takeOver = !(current instanceof SyuRadioApi)
                        || (health.sourceKnown && (health.radioOwnsSource()
                                || "syu.source/0".equals(health.sourcePackage)));
                activateOemPlayback(current, takeOver, epoch);
                return;
            }
            boolean rememberedUi = !deviceStart && v7 && AutoStartPreferences.remembersWheelRestore(this);
            boolean externalAtBoot = deviceStart && health.sourceKnown && !isRadioOrOwnSource(health);
            // With a remembered repair, opening the screen isn't consent to interrupt music.
            // Anonymous Android playback is not proof of FM when the OEM source is unavailable.
            boolean unconfirmedOnOpen = rememberedUi && (!health.sourceKnown || !health.hcnOwnsSource()
                    || (health.muteKnown && health.muted));
            if ((externalAtBoot || unconfirmedOnOpen) && (alreadyPlaying || androidMediaPlaying())) {
                mainHandler.post(() -> {
                    if (isCurrentPlayback(epoch, current) && playbackRequestRevision == requestRevision)
                        setPlaybackRequested(false, InputGain.DISABLE);
                });
                return;
            }
            boolean startupWheel = v7 && (deviceStart || AutoStartPreferences.isEnabled(this)
                    || AutoStartPreferences.remembersWheelRestore(this));
            if (RadioApiFactory.supportsSeparateAudioFocus(current)
                    && OemFocusInteropPolicy.shouldAdoptPlayingRadioForUi(
                            health.sourceKnown, health.hcnOwnsSource(), health.muteKnown, health.muted,
                            oemFocusState.wasFocusReleasedByRadioPlus())) {
                // Adopt observed playback, not the manufacturer's focus handle.
                // No source selection, focus/mute/gain write or retune.
                oemRouteActive = true;
                oemFocusState.markRouteRequested();
                oemFocusState.markFocusResumed();
                activatedPlaybackEpoch = epoch;
                if (v7 && radioUiResumed) {
                    // onResume may have arrived before binding. Register once per visible
                    // FM visit, independently of station selection and the Auto-start setting.
                    scheduleRoutingClaim(current, epoch, RoutingReason.UI_REOPEN, uiBackgroundGeneration);
                } else if (startupWheel) scheduleRoutingClaim(current, epoch, RoutingReason.STARTUP, sleepCycle);
                uiTakeoverRequired = false;
                Log.i(TAG, "Already-playing stock radio adopted without audio reinitialization");
                return;
            }
            // Unknown, paused or external playback still needs the established
            // startup path. Explicit Play commands never use the adoption path.
            activateOemPlayback(current, true, epoch, startupWheel, sleepCycle);
        });
    }

    private void pausePlayback() {
        if (radio instanceof ReglinkRadioApi || RadioApiFactory.selectedUsesReglink()) {
            // This OEM MCU service implements shutdown via GLOBAL mute. Do not
            // pretend playback stopped or mute the user's next audio source.
            Toast.makeText(this, AppLanguage.text(this,
                    "Tauotus ei ole käytössä Reglink-testissä. Käytä vakioradion ohjausta.",
                    "Pause is unavailable in this Reglink test. Use the stock radio controls."), Toast.LENGTH_LONG).show();
            return;
        }
        StationNameResolutionPolicy.userSelectedPlayback();
        SteeringDiagnosticTrace.get().event("playback", "pause-request");
        IRadioServiceAPI current = radio;
        boolean ownV7Pause = isVerifiedV7(current) &&
                (playbackRequested ? activatedPlaybackEpoch == playbackEpoch
                        : hcnResumeEpoch.get() == playbackEpoch + 1);
        if (current instanceof ConfirmedSourceRadio) ((ConfirmedSourceRadio) current).cancelPendingAudioStart();
        pendingNwdPause = current instanceof NwdRadioApi
                && ((NwdRadioApi) current).markPendingAudioCancellation()
                ? new PendingNwdPause((NwdRadioApi) current,
                        playbackEpoch + (playbackRequested ? 1L : 0L), playbackRequestRevision + 1L)
                : null;
        setPlaybackRequested(false);
        if (ownV7Pause) hcnResumeEpoch.set(playbackEpoch + 1);
        if (pendingNwdPause != null) {
            resolvePendingNwdPause();
            return;
        }
        long pauseEpoch = playbackEpoch;
        if (usesSourceExitBackend()) {
            // TS and NWD exit their radio source through the verified vendor
            // command. HCN's focus/mute handoff does not apply.
            releasePlaybackFocus();
            return;
        }
        // FMPlugService.releaseAudioFocus() only abandons the stock request; it
        // does not call RadioPlayer.setMute(true). Taking media focus first
        // makes the stock focus listener run its real mute path, exactly as it
        // does when switching from radio to another media source.
        boolean focusTaken = takePauseAudioFocus();
        // Direct framework mute is independent of the asynchronous OEM Binder
        // connection, so a tap also stops audio during service reconnection.
        boolean directMuteSent = setTunerMuted(true);
        if (focusTaken) {
            // Give the stock process time to handle AUDIOFOCUS_LOSS before the
            // fallback release. Calling release first bypasses its mute code.
            mainHandler.postDelayed(() -> {
                if (playbackEpoch == pauseEpoch && !playbackRequested) releasePlaybackFocus();
            }, 250L);
            mainHandler.postDelayed(() -> {
                if (playbackEpoch == pauseEpoch && !playbackRequested) abandonPauseAudioFocus();
            },
                    PAUSE_FOCUS_HANDOFF_MS);
        } else {
            releasePlaybackFocus();
        }
        Log.i(TAG, "Pause requested; focus takeover=" + focusTaken
                + ", direct tuner mute=" + directMuteSent);
        // FMPlugService unmutes the tuner 500 ms after an earlier focus gain.
        // Reassert the explicit pause after that vendor callback has finished.
        mainHandler.postDelayed(this::reassertPausedRoute, 700L);
        mainHandler.postDelayed(this::reassertPausedRoute, 1400L);
    }

    private void resolvePendingNwdPause() {
        PendingNwdPause pending = pendingNwdPause;
        if (pending == null || playbackRequested
                || !isCurrentNwdRequest(pending.api, pending.epoch, pending.revision)) return;
        executeRadioCommand("cancel pending NWD audio start", (current, epoch) -> {
            if (pendingNwdPause != pending || playbackRequested
                    || !isCurrentNwdRequest(pending.api, pending.epoch, pending.revision)) return;
            // Never retry Play, tune or a generic pause here. Only the original
            // unresolved source=4 request is eligible for this cancellation.
            pending.api.cancelPendingAudioStart();
            boolean unresolved = pending.api.hasPendingAudioStart();
            mainHandler.post(() -> {
                if (pendingNwdPause != pending || playbackRequested
                        || !isCurrentNwdRequest(pending.api, pending.epoch, pending.revision)) return;
                if (unresolved) return;
                pendingNwdPause = null;
                oemRouteActive = false;
                updatePlaybackState();
                if (foregroundStarted) refreshNotification();
                if (stopAfterNwdPause) {
                    stopAfterNwdPause = false;
                    stopping = true;
                    stopForeground(STOP_FOREGROUND_REMOVE);
                    stopSelf();
                }
            });
        });
    }

    private static final class PendingNwdPause {
        final NwdRadioApi api;
        final long epoch;
        final long revision;

        PendingNwdPause(NwdRadioApi api, long epoch, long revision) {
            this.api = api;
            this.epoch = epoch;
            this.revision = revision;
        }
    }

    private void reassertPausedRoute() {
        if (stopping || playbackRequested) {
            return;
        }
        boolean muted = setTunerMuted(true);
        Log.i(TAG, muted
                ? "Stock radio pause reasserted"
                : "Stock radio pause reassertion unavailable");
    }

    private boolean takePauseAudioFocus() {
        if (audioManager == null) {
            return false;
        }
        abandonPauseAudioFocus();
        if (pauseFocusRequest == null) {
            AudioAttributes attributes = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build();
            pauseFocusRequest = new AudioFocusRequest.Builder(
                    AudioManager.AUDIOFOCUS_GAIN
            )
                    .setAudioAttributes(attributes)
                    .setAcceptsDelayedFocusGain(false)
                    .setOnAudioFocusChangeListener(
                            pauseFocusListener,
                            mainHandler
                    )
                    .build();
        }
        int result;
        try {
            result = audioManager.requestAudioFocus(pauseFocusRequest);
        } catch (RuntimeException error) {
            Log.w(TAG, "Pause audio-focus takeover failed", error);
            return false;
        }
        pauseFocusHeld = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        return pauseFocusHeld;
    }

    private void abandonPauseAudioFocus() {
        if (!pauseFocusHeld || audioManager == null || pauseFocusRequest == null) {
            return;
        }
        try {
            audioManager.abandonAudioFocusRequest(pauseFocusRequest);
        } catch (RuntimeException error) {
            Log.w(TAG, "Pause audio-focus release failed", error);
        } finally {
            pauseFocusHeld = false;
        }
    }

    private void releasePlaybackFocus() {
        if (stopping || playbackRequested) return;
        SteeringDiagnosticTrace.get().event("playback", "pause-release requested=" + playbackRequested);
        executeRadioCommand("pause", (current, epoch) -> {
            if (stopping || playbackRequested || playbackEpoch != epoch || radio != current) return;
            if (RadioApiFactory.supportsSeparateAudioFocus(current)
                    && !oemFocusState.wasFocusReleasedByRadioPlus()) {
                current.releaseAudioFocus();
                oemFocusState.markFocusReleasedByRadioPlus();
            }
            boolean muted = setTunerMuted(true);
            oemRouteActive = false;
            Log.i(TAG, muted
                    ? "Stock radio playback paused and tuner muted"
                    : "Stock radio playback paused through OEM audio focus");
        });
    }

    /** Returns true only after resuming the same V7 radio route from our own pause. */
    private boolean activateOemPlayback(
            IRadioServiceAPI current,
            boolean explicitTakeover,
            long epoch
    )
            throws RemoteException {
        return activateOemPlayback(current, explicitTakeover, epoch, false, 0L);
    }

    private boolean activateOemPlayback(IRadioServiceAPI current, boolean explicitTakeover, long epoch,
            boolean startupWheel, long sleepCycle) throws RemoteException {
        return activateOemPlayback(current, explicitTakeover, epoch, startupWheel, sleepCycle, false);
    }

    private boolean activateOemPlayback(IRadioServiceAPI current, boolean explicitTakeover, long epoch,
            boolean startupWheel, long sleepCycle, boolean v7StationTile) throws RemoteException {
        if (!isCurrentPlayback(epoch, current)) return false;
        if (current instanceof ReglinkRadioApi) {
            // Stock-assisted only: no focus request, source switch, PCM marker,
            // power/unmute or gain write, even for an explicit Play or UI open.
            oemRouteActive = ((ReglinkRadioApi) current).requestStockPlayback();
            activatedPlaybackEpoch = epoch;
            uiTakeoverRequired = false;
            return false;
        }
        boolean separateFocus = RadioApiFactory.supportsSeparateAudioFocus(current);
        if (separateFocus && OemFocusInteropPolicy.shouldReplaceFocusRequest(
                explicitTakeover,
                oemFocusState.wasFocusReleasedByRadioPlus()
        )) {
            // FMPlugService keeps mFocusRequest after its listener abandons
            // focus. Replace that exact request before selecting radio so a
            // currently playing YouTube session receives focus loss.
            current.releaseAudioFocus();
            oemFocusState.markFocusReleasedByRadioPlus();
            oemRouteActive = false;
            Log.i(TAG, "Stale OEM audio focus released for explicit radio takeover");
        }
        RadioPlaybackHealthReader.Snapshot snapshot = readPlaybackHealth();
        if (!isCurrentPlayback(epoch, current)) return false;
        boolean ownResume = isVerifiedV7(current)
                && hcnResumeEpoch.compareAndSet(epoch, -1L)
                && (!snapshot.sourceKnown || isRadioOrOwnSource(snapshot));
        if (current instanceof SyuRadioApi) {
            SyuRadioApi syu = (SyuRadioApi) current;
            BooleanSupplier active = () -> isCurrentPlayback(epoch, current);
            if (!explicitTakeover && !syu.playbackReady()) {
                throw new ConfirmedSourceRadio.CommandRejectedException("SYU playback not confirmed");
            }
            if (!syu.requestPlayAudio(active, explicitTakeover)) return false;
            syu.awaitPlayback(active);
            publishSyuPlayback(syu, epoch);
            return false;
        }
        if (current instanceof ConfirmedSourceRadio && !explicitTakeover
                && !(snapshot.radioOwnsSource() && snapshot.muteKnown && !snapshot.muted)) {
            // A rebind or app reopen is observation, not new permission to
            // switch away from another source or resume a paused stock radio.
            throw new ConfirmedSourceRadio.CommandRejectedException("Radio resume requires an explicit playback request");
        }
        boolean requestFocus = oemFocusState.shouldRequestFocus(
                snapshot.sourceKnown,
                snapshot.radioOwnsSource(),
                snapshot.muteKnown,
                snapshot.muted
        ) || (!separateFocus && explicitTakeover);
        // Legacy and ZE HCN have no separate focus endpoint. An explicit Play/takeover
        // must still request its audio route and attempt optional unmute, even
        // if the delayed pause cleanup has not yet reset oemRouteActive.
        if (OemFocusInteropPolicy.shouldRequestRoute(oemRouteActive, requestFocus)) {
            // Match the stock RadioAppManager: select the analog radio source
            // before asking FMPlugService to unmute it through audio focus.
            RadioApiFactory.Detection device = boundDetection;
            boolean tracePlay = usesProCFactoryAudio(current, device);
            if (tracePlay) SupportTestLog.event(SupportTestLog.Event.JUNSUN_PLAY_BEGIN);
            oemRouteActive = current instanceof ConfirmedSourceRadio
                    ? ((ConfirmedSourceRadio) current).requestPlayAudio(
                            () -> isCurrentPlayback(epoch, current), explicitTakeover)
                    : current.requestPlayAudio();
            if (tracePlay) SupportTestLog.event(SupportTestLog.Event.JUNSUN_PLAY_END, oemRouteActive ? 1 : 0, 0);
            if (current instanceof NwdRadioApi && !oemRouteActive) {
                throw new NwdRadioApi.CommandRejectedException("NWD source takeover is not available");
            }
            if (current instanceof ConfirmedSourceRadio && !oemRouteActive) {
                throw new ConfirmedSourceRadio.CommandRejectedException("Radio playback source was not confirmed");
            }
            oemFocusState.markRouteRequested();
            Log.i(TAG, oemRouteActive
                    ? "Stock radio audio route active"
                    : "Stock radio audio route activation was rejected");
        }
        if (requestFocus) {
            if (!isCurrentPlayback(epoch, current)) return false;
            // requestAudioFocus() is also the vendor's unmute operation. RDS
            // can keep updating while this step is missing, which is why a
            // metadata-only success must not be treated as active playback.
            if (separateFocus) {
                current.requestAudioFocus();
            }
            if (!isCurrentPlayback(epoch, current)) return false;
            setTunerMuted(false);
            oemFocusState.markFocusResumed();
            Log.i(TAG, !separateFocus
                    ? "Radio playback requested with optional unmute"
                    : snapshot.muteKnown && snapshot.muted
                            ? "Stock radio audio focus resumed from OEM mute"
                            : "Stock radio audio focus activated for this session");
        }
        // PLAYING/setActive alone does not register our UID in Android's audio
        // playback history. Wait for the stock focus handoff (including its
        // delayed unmute) before a single bounded pulse, never a keep-alive loop.
        if (!isCurrentPlayback(epoch, current)) return false;
        activatedPlaybackEpoch = epoch;
        if (explicitTakeover) {
            uiTakeoverRequired = false;
            // The V7 PCM routing handoff is hardware-tested only on HCN.
            // On TS, Android PCM may itself switch the analog source to mode 0.
            // Do not apply that workaround before a TS device test verifies it.
            if (!startupWheel && radioUiResumed && isVerifiedV7(current)
                    && oemRouteActive && (ownResume || requestFocus)) {
                // Stock can take the media buttons when it unmutes FM, even though
                // our session survives. Wait for the handoff before claiming keys.
                scheduleRoutingClaim(current, epoch, RoutingReason.UI_PLAY, uiBackgroundGeneration);
            } else if (ownResume) {
                routingPulseStatus = "reused-after-pause";
            } else if (startupWheel) {
                scheduleRoutingClaim(current, epoch, RoutingReason.STARTUP, sleepCycle);
            } else if (!v7StationTile && RadioApiFactory.usesHcnFramework(current)) {
                scheduleRoutingClaim(current, epoch);
            }
        }
        scheduleStartupVolumePolicy(requestFocus);
        return ownResume && oemRouteActive;
    }

    private boolean isCurrentPlayback(long epoch, IRadioServiceAPI current) {
        return !stopping && playbackRequested && playbackEpoch == epoch && radio == current;
    }

    private boolean isRadioOrOwnSource(RadioPlaybackHealthReader.Snapshot health) {
        // Some ROMs report the client package while our finite PCM marker is
        // open. Never mistake it for another app; do NOT allow the other flavor.
        return (isVerifiedV7(radio) ? health.hcnOwnsSource() : health.radioOwnsSource())
                || getPackageName().equals(health.sourcePackage)
                || health.sourcePackage.startsWith(getPackageName() + "/");
    }

    private void cancelRoutingClaim(int cause) {
        routingClaimId++;
        releaseForegroundFmKeys();
        if (pendingRoutingClaim != null && BuildConfig.AF_TEST) {
            SupportTestLog.event(SupportTestLog.Event.HCN_REPAIR_CANCEL, cause, 0);
            if (WheelFieldTrace.INSTANCE.active()) WheelFieldTrace.INSTANCE.line("pending-route-cancelled cause=" + cause);
        }
        if (pendingRoutingClaim != null) mainHandler.removeCallbacks(pendingRoutingClaim);
        pendingRoutingClaim = null;
    }

    private enum RoutingReason {
        PLAY(0), REPAIR(0), STARTUP(2), UI_REOPEN(4), UI_PLAY(5);
        final int traceCode;
        RoutingReason(int traceCode) { this.traceCode = traceCode; }
    }

    // Missing getRadioMute() is common on V7. It is not evidence that a cold radio
    // is playing. But it is also not a reason to restart a live, accepted HCN route.
    private boolean hasLiveHcnSource(IRadioServiceAPI current, long epoch, RadioPlaybackHealthReader.Snapshot health) {
        return isVerifiedV7(current) && isCurrentPlayback(epoch, current)
                && oemRouteActive && activatedPlaybackEpoch == epoch && !oemFocusState.wasFocusReleasedByRadioPlus()
                && health.sourceKnown && health.hcnOwnsSource() && !(health.muteKnown && health.muted);
    }

    private boolean androidMediaPlaying() {
        return audioManager != null && !audioManager.getActivePlaybackConfigurations().isEmpty();
    }

    private synchronized void releaseForegroundFmKeys() {
        AudioTrack previous = foregroundFmKeys;
        foregroundFmKeys = null;
        ForegroundFmKeyTrack.close(previous);
        if (previous != null) {
            routingPulseStatus = "foreground-fm-released";
            logForegroundFmTrack(2, routingPulseStatus);
        }
    }

    private void logForegroundFmTrack(int state, String label) {
        SupportTestLog.event(SupportTestLog.Event.HCN_FM_KEY_TRACK, state, 0);
        SteeringDiagnosticTrace.get().event("routing-pulse", label);
        if (WheelFieldTrace.INSTANCE.active()) WheelFieldTrace.INSTANCE.line("key-track=" + label);
    }

    private void holdForegroundFmKeys(IRadioServiceAPI endpoint, long epoch, BooleanSupplier live,
            RoutingReason reason) {
        // AudioTrack construction stays off the main thread. A pause/background event
        // during construction invalidates the claim before we publish the new track.
        AudioTrack track = ForegroundFmKeyTrack.open();
        synchronized (this) {
            if (!live.getAsBoolean()) { ForegroundFmKeyTrack.close(track); return; }
            if (track == null) {
                routingPulseStatus = "foreground-fm-failed";
                logForegroundFmTrack(0, routingPulseStatus);
                return;
            }
            foregroundFmKeys = track;
            routingPulseStatus = "holding-foreground-fm";
            logForegroundFmTrack(1, routingPulseStatus);
        }
        if (reason == RoutingReason.REPAIR) AutoStartPreferences.rememberWheelRestore(this);
        // Observe only; never play the track again to take the keys away from a newer player.
        mainHandler.postDelayed(new Runnable() {
            @Override public void run() {
                synchronized (RadioPlaybackService.this) {
                    if (foregroundFmKeys != track) return;
                    if (!live.getAsBoolean()) { releaseForegroundFmKeys(); return; }
                }
                executeRadioCommand("foreground FM key check", (current, activeEpoch) -> {
                    if (foregroundFmKeys != track) return;
                    boolean keep = false;
                    try {
                        keep = live.getAsBoolean() && current == endpoint && activeEpoch == epoch
                                && hasLiveHcnSource(current, epoch, readPlaybackHealth())
                                && audioManager.getActivePlaybackConfigurations().size() > 1;
                    } finally {
                        synchronized (RadioPlaybackService.this) {
                            if (foregroundFmKeys == track) {
                                if (keep) mainHandler.postDelayed(this, 1_000L);
                                else releaseForegroundFmKeys();
                            }
                        }
                    }
                });
            }
        }, 1_000L);
    }

    static boolean usesProCFactoryAudio(IRadioServiceAPI current, RadioApiFactory.Detection device) {
        return current instanceof LegacyHcnRadioApi && device != null && device.isJunsunV1ProC2024();
    }

    static boolean usesAtotoFactoryAudio(IRadioServiceAPI current, RadioApiFactory.Detection device) {
        return current instanceof LegacyHcnRadioApi && device != null && device.isAtotoA5L();
    }

    private void scheduleRoutingClaim(IRadioServiceAPI current, long epoch) {
        scheduleRoutingClaim(current, epoch, RoutingReason.PLAY, 0L);
    }

    private void scheduleRoutingClaim(IRadioServiceAPI current, long epoch, RoutingReason reason, long generation) {
        // The inspected UIS8581A services queue the analog route request.
        // Leave media keys to the normal session while the factory radio starts.
        if (RadioApiFactory.Detection.isUis8581(current, boundDetection)) return;
        // The September 2024 PRO.C renders FM through the factory app's own
        // AudioTrack. SourceService force-stops Radio+ if we play a second
        // track for the media keys and then ask stock to restore FM.
        if (usesProCFactoryAudio(current, boundDetection)) {
            routingPulseStatus = "factory-fm";
            SupportTestLog.event(SupportTestLog.Event.JUNSUN_STOCK_AUDIO);
            return;
        }
        // The A5L queues Play on the stock service. A silent media-key track
        // can displace that route or leave its owner unreadable, causing a
        // second Play before the first request has settled. Keep the normal
        // MediaSession and let the factory app handle audio on this APK.
        if (usesAtotoFactoryAudio(current, boundDetection)) {
            routingPulseStatus = "factory-fm";
            SupportTestLog.event(SupportTestLog.Event.ATOTO_STOCK_AUDIO);
            return;
        }
        boolean repair = reason != RoutingReason.PLAY;
        boolean startup = reason == RoutingReason.STARTUP;
        boolean foreground = reason == RoutingReason.UI_REOPEN || reason == RoutingReason.UI_PLAY;
        long sleepAtRequest = screenSleepGeneration;
        int trigger = reason.traceCode;
        BooleanSupplier eligible = () -> isCurrentPlayback(epoch, current)
                && (!foreground || (radioUiResumed && screenSleepGeneration == sleepAtRequest
                        && oemRouteActive && activatedPlaybackEpoch == epoch))
                && (!isVerifiedV7(current) || screenSleepGeneration == sleepAtRequest)
                && (!repair || (isVerifiedV7(current) && (startup
                        ? screenSleepGeneration == generation && oemRouteActive && activatedPlaybackEpoch == epoch
                        : uiBackgroundGeneration == generation)));
        mainHandler.post(() -> {
            if (!eligible.getAsBoolean()) return;
            if (startup && radioUiResumed) {
                // Cold return: onResume may have run before adoption/activation of the FM route.
                scheduleRoutingClaim(current, epoch, RoutingReason.UI_REOPEN, uiBackgroundGeneration);
                return;
            }
            if (foreground) {
                if (reason == RoutingReason.UI_REOPEN && restoredUiEndpoint == current && restoredUiEpoch == epoch
                        && restoredUiSleep == sleepAtRequest && restoredUiGeneration == generation) return;
                restoredUiEndpoint = current;
                restoredUiEpoch = epoch;
                restoredUiSleep = sleepAtRequest;
                restoredUiGeneration = generation;
            }
            if (startup) {
                long now = SystemClock.elapsedRealtime();
                if (lastStartupWheelEndpoint == current && lastStartupWheelEpoch == epoch
                        && lastStartupWheelCycle == generation
                        && now - lastStartupWheelAt < HCN_WHEEL_STARTUP_WINDOW_MS) return;
                lastStartupWheelEndpoint = current;
                lastStartupWheelEpoch = epoch;
                lastStartupWheelCycle = generation;
                lastStartupWheelAt = now;
            }
            cancelRoutingClaim(1);
            long claim = routingClaimId;
            BooleanSupplier live = () -> eligible.getAsBoolean() && routingClaimId == claim;
            if (repair) SupportTestLog.event(SupportTestLog.Event.HCN_ROUTE_REPAIR, 1, trigger);
            if (WheelFieldTrace.INSTANCE.active()) WheelFieldTrace.INSTANCE.line("route=" + reason + " scheduled");
            routingPulseStatus = "scheduled";
            class Attempt implements Runnable {
                private int previousConditions = -1;
                private int sourceReadsLeft = 4;
                private boolean waitedForHcn;
                private final long deadline = SystemClock.elapsedRealtime() + HCN_WHEEL_STARTUP_WINDOW_MS;

                @Override public void run() {
                    pendingRoutingClaim = null;
                    if (live.getAsBoolean()) executeRadioCommand("media routing", this::check);
                }

                private void check(IRadioServiceAPI connected, long commandEpoch) throws RemoteException {
                    if (!live.getAsBoolean() || connected != current || commandEpoch != epoch) return;
                    RadioPlaybackHealthReader.Snapshot health = readPlaybackHealth();
                    boolean otherSource = health.sourceKnown && !isRadioOrOwnSource(health);
                    boolean v7Play = reason == RoutingReason.PLAY && isVerifiedV7(current);
                    boolean muted = (repair || v7Play) && health.muteKnown && health.muted;
                    boolean liveHcn = hasLiveHcnSource(current, epoch, health);
                    if ((foreground || waitedForHcn) && !liveHcn) {
                        // Some V7s publish their FM source after the screen resumes. Recheck
                        // briefly; never play a track, retune or switch source based on a guess.
                        if (reason == RoutingReason.UI_REOPEN && !health.sourceKnown && !muted && sourceReadsLeft-- > 0) {
                            routingPulseStatus = "waiting-for-fm-source";
                            mainHandler.post(() -> {
                                if (!live.getAsBoolean()) return;
                                pendingRoutingClaim = this;
                                mainHandler.postDelayed(this, 400L);
                            });
                            return;
                        }
                        routingPulseStatus = otherSource ? "skipped-external-source" : muted ? "skipped-muted" : "skipped-unconfirmed-source";
                        if (repair) SupportTestLog.event(SupportTestLog.Event.HCN_ROUTE_REPAIR, 0, trigger);
                        return;
                    }
                    // The factory service can still be playing its own short media
                    // track before the OEM source getter is ready. Don't race it
                    // with our marker merely because the source is unknown.
                    boolean waitForHcn = v7Play && liveHcn;
                    boolean busy = (repair || waitForHcn) && androidMediaPlaying();
                    // The factory radio itself can keep an Android audio track running
                    // while its analog tuner plays. For a wheel repair, only override
                    // that wait on confirmed live HCN, never for startup or generic Play.
                    boolean foregroundHcn = repair && !startup && liveHcn;
                    boolean waitForPcm = busy && !foregroundHcn;
                    if (repair) {
                        int conditions = (health.sourceKnown ? 1 : 0) | (otherSource ? 2 : 0) | (muted ? 4 : 0)
                                | (busy ? 8 : 0) | (health.muteKnown ? 16 : 0);
                        if (previousConditions != conditions) {
                            previousConditions = conditions;
                            SupportTestLog.event(SupportTestLog.Event.HCN_REPAIR_CHECK, conditions, trigger);
                            if (WheelFieldTrace.INSTANCE.active()) WheelFieldTrace.INSTANCE.line("route=" + reason
                                    + " sourceKnown=" + health.sourceKnown + " otherSource=" + otherSource
                                    + " muteKnown=" + health.muteKnown + " muted=" + muted + " startupPcmBusy=" + busy);
                        }
                    }
                    if (!otherSource && (waitForPcm || (startup && muted))) {
                        // The normal app cannot identify the owner of anonymous PCM. Never
                        // preempt it in the background.
                        long remaining = deadline - SystemClock.elapsedRealtime();
                        if (remaining > 0) {
                            if (waitForHcn) waitedForHcn = true;
                            routingPulseStatus = "waiting-for-quiet";
                            mainHandler.post(() -> {
                                if (!live.getAsBoolean()) return;
                                pendingRoutingClaim = this;
                                mainHandler.postDelayed(this, Math.min(1_000L, remaining));
                            });
                            return;
                        }
                    }
                    if (otherSource || muted || waitForPcm) {
                        routingPulseStatus = otherSource ? "skipped-external-source" : muted ? "skipped-muted" : "skipped-active-media";
                        if (WheelFieldTrace.INSTANCE.active()) WheelFieldTrace.INSTANCE.line("route=" + reason + " result=" + routingPulseStatus);
                        if (repair) SupportTestLog.event(SupportTestLog.Event.HCN_ROUTE_REPAIR, 0, trigger);
                        return; // Never reclaim radio from another app in a delayed callback.
                    }
                    if (busy && foregroundHcn) {
                        SupportTestLog.event(SupportTestLog.Event.HCN_BUSY_TILE_CLAIM, 1, trigger);
                        if (WheelFieldTrace.INSTANCE.active()) WheelFieldTrace.INSTANCE.line("route=" + reason
                                + " busy-pcm=confirmed-fm-user-request");
                        holdForegroundFmKeys(current, epoch, live, reason);
                        return;
                    }
                    routingPulseStatus = "running";
                    MediaKeyRoutingPulse.Result result = MediaKeyRoutingPulse.run(
                            () -> !live.getAsBoolean(), isVerifiedV7(current));
                    routingPulseStatus = result.status.name().toLowerCase(Locale.ROOT);
                    if (WheelFieldTrace.INSTANCE.active()) WheelFieldTrace.INSTANCE.line("route=" + reason
                            + " localMarker=" + result.status + " systemKeyTarget=unknown");
                    SteeringDiagnosticTrace.get().event("routing-pulse", result.diagnostic());
                    if (repair) SupportTestLog.event(SupportTestLog.Event.HCN_ROUTE_REPAIR,
                            result.status == MediaKeyRoutingPulse.Status.COMPLETED ? 2 : 0, trigger);
                    if (!live.getAsBoolean() || !result.trackCreated || !result.trackReleased) return;
                    if (reason == RoutingReason.REPAIR && result.status == MediaKeyRoutingPulse.Status.COMPLETED)
                        AutoStartPreferences.rememberWheelRestore(RadioPlaybackService.this);
                    // The marker is released. Asking an already audible HCN radio for
                    // its source again can put stock back in charge of the very next key.
                    RadioPlaybackHealthReader.Snapshot after = readPlaybackHealth();
                    if (!live.getAsBoolean()) return;
                    if (repair) {
                        // This was a wheel request, not Play. The only analog route
                        // to restore is a known HCN source displaced by *our own*
                        // marker. An unreadable owner is never evidence of that.
                        boolean displaced = liveHcn && after.sourceKnown
                                && !after.hcnOwnsSource() && isRadioOrOwnSource(after)
                                && !(after.muteKnown && after.muted);
                        int decision = (displaced ? 1 : 0) | (health.sourceKnown ? 2 : 0)
                                | (after.sourceKnown ? 4 : 0);
                        SupportTestLog.event(SupportTestLog.Event.HCN_REPAIR_TAIL, decision, trigger);
                        if (WheelFieldTrace.INSTANCE.active()) WheelFieldTrace.INSTANCE.line("route=" + reason
                                + " after-marker=" + (displaced ? "restore-displaced-fm" : "leave-source-alone"));
                        if (!displaced) return;
                    } else if ((after.sourceKnown && !isRadioOrOwnSource(after))
                            || (isVerifiedV7(current) && after.audibleHcnRoute())
                            || hasLiveHcnSource(current, epoch, after)) return;
                    if (!live.getAsBoolean()) return;
                    oemRouteActive = current.requestPlayAudio();
                    SteeringDiagnosticTrace.get().event("routing-pulse",
                            "route-restored=" + oemRouteActive);
                }
            }
            pendingRoutingClaim = new Attempt();
            mainHandler.postDelayed(pendingRoutingClaim, startup ? HCN_STARTUP_SETTLE_MS : OEM_GAIN_SETTLE_MS);
        });
    }

    private void reconcilePlaybackOwnership() {
        IRadioServiceAPI current = radio;
        if (current == null || stopping || !playbackRequested) return;
        long epoch = playbackEpoch;
        long requestRevision = playbackRequestRevision;
        executeRadioCommand("playback ownership", (connected, commandEpoch) -> {
            RadioPlaybackHealthReader.Snapshot health = readPlaybackHealth();
            if (connected instanceof SyuRadioApi && oemRouteActive
                    && !((SyuRadioApi) connected).playbackReady()) {
                mainHandler.post(() -> {
                    if (!isCurrentPlayback(epoch, current) || playbackRequestRevision != requestRevision
                            || ((SyuRadioApi) connected).playbackReady()) return;
                    oemRouteActive = false;
                    setPlaybackRequested(false, InputGain.DISABLE);
                });
                return;
            }
            if (connected instanceof NwdRadioApi) {
                if (!isCurrentNwdRequest(connected, commandEpoch, requestRevision)
                        || !playbackOwnership.shouldYield(SystemClock.elapsedRealtime(),
                                health.sourceKnown, health.radioOwnsSource())) return;
                // A pending MCU source=4 request can still arrive after the
                // source snapshot. Cancel only that owned start before yielding;
                // an already handed-off external source is never switched.
                if (!prepareNwdAdvertisedPause((NwdRadioApi) connected,
                        commandEpoch, requestRevision)) return;
                mainHandler.post(() -> {
                    if (!isCurrentNwdRequest(connected, commandEpoch, requestRevision)) return;
                    setPlaybackRequested(false);
                    oemRouteActive = false;
                    SteeringDiagnosticTrace.get().event("playback", "external-source-paused");
                });
                return;
            }
            mainHandler.post(() -> {
                if (!isCurrentPlayback(epoch, current)) return;
                if (!playbackOwnership.shouldYield(SystemClock.elapsedRealtime(),
                        health.sourceKnown, isRadioOrOwnSource(health))) return;
                // Only correct OUR advertised state. Do not mute/release focus
                // belonging to the user's newly selected app or restart FM.
                setPlaybackRequested(false);
                oemRouteActive = false;
                SteeringDiagnosticTrace.get().event("playback", "external-source-paused");
            });
        });
    }

    private void scheduleStartupVolumePolicy(boolean focusRequested) {
        // The stock V7 radio restores the shared FM input path to 100% in its
        // delayed 500 ms focus callback. Restore normal gain once after that
        // route transition. There is no first-step attenuation anymore.
        mainHandler.removeCallbacks(startupVolumePolicyTask);
        if (radioVolumeGuard != null) {
            // The input-gain workaround belongs to the V7 HCN contract, not TS
            // or an unidentified backend, even if similarly named classes exist.
            radioVolumeGuard.setActive(playbackRequested
                    && RadioApiFactory.supportsSeparateAudioFocus(radio));
        }
        if (!RadioApiFactory.supportsSeparateAudioFocus(radio)) return;
        if (focusRequested) {
            mainHandler.postDelayed(startupVolumePolicyTask, OEM_GAIN_SETTLE_MS);
        } else {
            mainHandler.post(startupVolumePolicyTask);
        }
    }

    private void reassertRadioVolumePolicy() {
        if (radioVolumeGuard != null && playbackRequested && !stopping
                && RadioApiFactory.supportsSeparateAudioFocus(radio)) {
            radioVolumeGuard.reassertNow();
        }
    }

    private void applyRadioVolumePolicy() {
        if (radioVolumeGuard != null && playbackRequested && !stopping
                && RadioApiFactory.supportsSeparateAudioFocus(radio)) {
            radioVolumeGuard.applyNow();
        }
    }

    private boolean stationNavigationNeedsTakeover() {
        RadioPlaybackHealthReader.Snapshot health = readPlaybackHealth();
        return OemFocusInteropPolicy.shouldTakeOverForTuning(
                activatedPlaybackEpoch == playbackEpoch,
                oemRouteActive,
                oemFocusState.wasFocusReleasedByRadioPlus(),
                health.sourceKnown && !isRadioOrOwnSource(health),
                health.muteKnown && health.muted
        );
    }

    private boolean activateForStationNavigation(IRadioServiceAPI current, long epoch)
            throws RemoteException {
        // Keep cold start, resume and observed source changes on the original
        // takeover path. A healthy next/previous needs only tuning, not another
        // delayed PCM marker. In-app station taps use this same path while the
        // radio screen stays open. Returning from another app, widgets and
        // external media-ID commands retain explicit takeover on unknown ROMs.
        return activateOemPlayback(current, stationNavigationNeedsTakeover(), epoch);
    }

    private void resetOemPlaybackOwnership() {
        hcnWheelHistory = new HcnWheelHistory();
        lastStartupWheelEndpoint = null;
        hcnResumeEpoch.set(-1L);
        cancelRoutingClaim(2);
        activatedPlaybackEpoch = -1L;
        oemRouteActive = false;
        oemFocusState.onServiceDisconnected();
    }

    private boolean usesSourceExitBackend() {
        return radio instanceof TsRadioApi || radio instanceof NwdRadioApi || radio instanceof ConfirmedSourceRadio || radio instanceof ReglinkRadioApi
                || (boundDetection != null && (boundDetection.profile.isTs()
                    || boundDetection.profile.isNwd() || boundDetection.profile.usesConfirmedSource() || boundDetection.profile.isReglink()));
    }

    private RadioPlaybackHealthReader.Snapshot readPlaybackHealth() {
        IRadioServiceAPI current = radio;
        if (current == null) return new RadioPlaybackHealthReader.Snapshot(false, "", false, false);
        long revision = playbackRequestRevision;
        RadioPlaybackHealthReader.Snapshot snapshot = readPlaybackHealth(current);
        if (BuildConfig.REGLINK_STOCK_ASSISTED && snapshot != null && !stopping && playbackRequested
                && current == radio && revision == playbackRequestRevision) {
            audioTrace.observe(SystemClock.elapsedRealtime(), snapshot.sourceKnown,
                    isRadioOrOwnSource(snapshot), snapshot.muteKnown, snapshot.muted);
        }
        return snapshot;
    }

    private RadioPlaybackHealthReader.Snapshot readPlaybackHealth(IRadioServiceAPI current) {
        if (current instanceof ReglinkRadioApi) return ((ReglinkRadioApi) current).readHealth();
        if (current instanceof NwdRadioApi) return ((NwdRadioApi) current).readHealth();
        if (current instanceof ConfirmedSourceRadio) {
            try { return ((ConfirmedSourceRadio) current).readHealth(); }
            catch (RuntimeException error) {
                return new RadioPlaybackHealthReader.Snapshot(false, "", false, false);
            }
        }
        if (!(current instanceof TsRadioApi)) {
            if (usesSourceExitBackend()) return new RadioPlaybackHealthReader.Snapshot(false, "", false, false);
            return playbackHealthReader.read();
        }
        try {
            return ((TsRadioApi) current).readHealth();
        } catch (RemoteException | RuntimeException error) {
            Log.w(TAG, "TS source state unavailable", error);
            return new RadioPlaybackHealthReader.Snapshot(false, "", false, false);
        }
    }

    private boolean setTunerMuted(boolean muted) {
        IRadioServiceAPI current = radio;
        if (current == null) return false;
        if (current instanceof ReglinkRadioApi) return false;
        if (current instanceof ConfirmedSourceRadio) {
            if (!muted || playbackRequested) return false;
            if (Looper.myLooper() == Looper.getMainLooper()) {
                executeRadioCommand("pause radio source", (connected, epoch) -> {
                    if (!playbackRequested && connected == current && playbackEpoch == epoch) {
                        ((ConfirmedSourceRadio) connected).pauseRadioSource(
                                () -> !playbackRequested && connected == radio && playbackEpoch == epoch);
                    }
                });
                return false;
            }
            try { return ((ConfirmedSourceRadio) current).pauseRadioSource(() -> !playbackRequested && current == radio); }
            catch (RemoteException | RuntimeException error) { return false; }
        }
        if (current instanceof NwdRadioApi) {
            if (!muted || playbackRequested) return false;
            if (Looper.myLooper() == Looper.getMainLooper()) {
                executeRadioCommand("pause NWD source", (connected, epoch) -> {
                    if (!playbackRequested && connected == current && playbackEpoch == epoch
                            && radio == connected) ((NwdRadioApi) connected).pauseRadioSource();
                });
                return false;
            }
            return ((NwdRadioApi) current).pauseRadioSource();
        }
        if (!(current instanceof TsRadioApi)) return !usesSourceExitBackend() && playbackHealthReader.setMuted(muted);
        // TS has a verified source exit but no verified idempotent tuner mute.
        // Do not toggle global mute, run HCN reflection, or block the main thread.
        if (!muted || playbackRequested) return false;
        if (Looper.myLooper() == Looper.getMainLooper()) {
            executeRadioCommand("pause TS source", (connected, epoch) -> {
                if (!playbackRequested && connected instanceof TsRadioApi && playbackEpoch == epoch
                        && radio == connected) {
                    ((TsRadioApi) connected).pauseRadioSource();
                }
            });
            return false;
        }
        try { return ((TsRadioApi) current).pauseRadioSource(); }
        catch (RemoteException | RuntimeException error) {
            Log.w(TAG, "TS source exit failed", error);
            return false;
        }
    }

    private void togglePlayback() {
        Log.i(TAG, "Media command: play/pause");
        if (playbackRequested) {
            pausePlayback();
        } else {
            requestPlayback(true);
        }
    }

    private void selectAdjacentStation(boolean next) {
        selectAdjacentStation(next, null);
    }

    private void selectAdjacentStation(boolean next, ReglinkRadioApi launcherRadio) {
        selectAdjacentStation(next, launcherRadio, null, () -> true);
    }

    private void selectAdjacentStation(boolean next, ReglinkRadioApi launcherRadio,
            Boolean wheelFavorites, BooleanSupplier stillVisible) {
        selectAdjacentStation(next, launcherRadio, wheelFavorites, stillVisible, -1L);
    }

    private boolean isVerifiedV7(IRadioServiceAPI current) {
        RadioApiFactory.Detection detection = boundDetection;
        return current != null && current == radio && detection != null
                && detection.profile == RadioBackendProfile.HCN_CURRENT_31;
    }

    private boolean isVerifiedZe(IRadioServiceAPI current) {
        RadioApiFactory.Detection detection = boundDetection;
        return current instanceof ZeHcnRadioApi && current == radio && detection != null
                && detection.listenerMode() == RadioMetadataReader.ListenerMode.JUNSUN_ZE;
    }

    private HcnWheelHistory wheelHistoryFor(IRadioServiceAPI current) {
        return isVerifiedV7(current) || isVerifiedZe(current) ? hcnWheelHistory : null;
    }

    static void pinHcnWheelDown(KeyEvent event, int keyCode) {
        RadioPlaybackService service = runningInstance;
        if (service == null || event.getAction() != KeyEvent.ACTION_DOWN || event.getRepeatCount() != 0
                || event.isLongPress() || event.isCanceled() || (!isNextMediaKey(keyCode) && !isPreviousMediaKey(keyCode))) return;
        HcnWheelHistory history = service.wheelHistoryFor(service.radio);
        if (history != null) history.pinBeforeDown(event.getDownTime(), SystemClock.uptimeMillis());
    }

    private void fieldObservation(String stage, int band, int frequency) {
        WheelFieldTrace trace = WheelFieldTrace.INSTANCE;
        if (!trace.active()) return;
        boolean favorites = stationNavigationStore.favoritesSelected();
        List<FavoriteStation> list = stationNavigationStore.load(favorites);
        trace.line(stage + " list=" + (favorites ? "favorites" : "stations") + " slot="
                + WheelFieldTrace.slot(list, band, frequency) + " count=" + list.size());
    }

    private void observeHcn(HcnWheelHistory history, int band, int frequency) {
        if (history.record(band, frequency, SystemClock.uptimeMillis(), false)) {
            // A changed tuner with no KEY is useful device evidence, never a
            // navigation command. No frequencies, station names or identifiers.
            SteeringDiagnosticTrace.get().event("tuner", "observed-station-change");
            if (BuildConfig.REGLINK_STOCK_ASSISTED) {
                boolean favorites = stationNavigationStore.favoritesSelected();
                SupportTestLog.event(SupportTestLog.Event.HCN_RF_CHANGE,
                        WheelFieldTrace.slot(stationNavigationStore.load(favorites), band, frequency), favorites ? 2 : 1);
            }
            fieldObservation("tuner-change", band, frequency);
        }
    }

    // The screen may observe a real manual tune between service metadata polls.
    // Accept only the same verified Binder endpoint; do not use UI preview or
    // speculative MediaSession metadata as evidence of the station playing.
    static void observeVisibleFrequency(IRadioServiceAPI endpoint, int band, int frequency) {
        RadioPlaybackService service = runningInstance;
        if (service == null || endpoint == null) return;
        IRadioServiceAPI boundApi = service.radio;
        HcnWheelHistory history = service.wheelHistoryFor(boundApi);
        if (history != null && boundApi.asBinder() == endpoint.asBinder()) {
            service.observeHcn(history, band, frequency);
        }
    }

    private void selectAdjacentStation(boolean next, ReglinkRadioApi launcherRadio,
            Boolean wheelFavorites, BooleanSupplier stillVisible, long keyDown) {
        HcnWheelHistory atReceipt = keyDown > 0 ? wheelHistoryFor(radio) : null;
        // Snapshot the list when the command arrives. A later tab change must
        // not redirect a queued press, and no list must ever fall back to seek.
        boolean visibleFavorites = stationNavigationStore.favoritesSelected();
        if (wheelHistoryFor(radio) != null) {
            // Device-test log works from the normal station screen; no raw key,
            // frequency, station name or diagnostic dialog is needed.
            SupportTestLog.event(SupportTestLog.Event.HCN_LIST_STEP, next ? 1 : -1,
                    (visibleFavorites ? 1 : 0) | (atReceipt != null ? 2 : 0));
        }
        List<FavoriteStation> visibleStations = launcherRadio == null ? stationNavigationStore.load(visibleFavorites) : null;
        if (visibleStations != null && visibleStations.isEmpty()) {
            WheelFieldTrace.INSTANCE.line("list-step=ignored-empty-list");
            Log.i(TAG, "Media skip ignored: selected station list is empty");
            return;
        }
        StationNameResolutionPolicy.userSelectedPlayback();
        Log.i(TAG, next
                ? "Media command: next preset"
                : "Media command: previous preset");
        boolean previouslyRequested = playbackRequested;
        if (launcherRadio == null) setPlaybackRequested(true);
        long requestRevision = playbackRequestRevision;
        executeRadioCommand(next ? "next preset" : "previous preset", (current, epoch) -> {
            if (!stillVisible.getAsBoolean()) return;
            if (launcherRadio != null && (current != launcherRadio || !isCurrentPlayback(epoch, current)
                    || !launcherRadio.requestStockPlayback())) return;
            // Resolve launcher origin after earlier station selections on this executor.
            boolean fromFavorites = wheelFavorites != null ? wheelFavorites
                    : launcherRadio == null ? visibleFavorites : stationNavigationStore.playbackFromFavorites();
            List<FavoriteStation> stations = launcherRadio == null ? visibleStations : stationNavigationStore.load(fromFavorites);
            SteeringDiagnosticTrace.get().event("navigation", (next ? "next" : "previous")
                    + " list=" + (fromFavorites ? "favorites" : "stations") + " count=" + stations.size());
            if (stations.isEmpty()) return;
            ConfirmedSourceRadio.Station stationSnapshot = current instanceof ConfirmedSourceRadio
                    ? ((ConfirmedSourceRadio) current).station() : null;
            int band = stationSnapshot == null ? normalizeBand(current.getCurrentBand()) : stationSnapshot.band;
            int frequency = stationSnapshot == null ? current.getCurrentFreq() : stationSnapshot.frequency;
            int liveBand = band, liveFrequency = frequency;
            HcnWheelHistory.Point origin = null;
            HcnWheelHistory wheel = atReceipt != null && atReceipt == wheelHistoryFor(current) ? atReceipt : null;
            if (wheel != null) {
                long now = SystemClock.uptimeMillis();
                origin = isVerifiedZe(current)
                        ? wheel.originForZeTuner(keyDown, now, liveBand, liveFrequency)
                        : wheel.originForTuner(keyDown, now, liveBand, liveFrequency);
                if (origin == null && wheel.observedMoveDuring(keyDown, now)) {
                    // E.g. UP-only after a rebind: the tuner already moved, but
                    // we cannot reconstruct its starting point. Never add a second step.
                    SteeringDiagnosticTrace.get().event("navigation", "native-move-without-origin");
                    if (WheelFieldTrace.INSTANCE.active()) WheelFieldTrace.INSTANCE.line("stroke="
                            + WheelFieldTrace.INSTANCE.stroke(keyDown) + " result=native-move-without-origin");
                    SupportTestLog.event(SupportTestLog.Event.HCN_WHEEL_RESULT, -1, 0);
                    mainHandler.post(this::refreshMediaMetadataFromRadio);
                    return;
                }
                SteeringDiagnosticTrace.get().event("navigation", origin == null ? "origin=live" : "origin=before-key");
                if (origin != null) {
                    band = origin.band;
                    frequency = origin.frequency;
                }
            }
            FavoriteStation target = FavoriteNavigator.selectInStoredOrder(
                    stations,
                    band,
                    frequency,
                    next
            );
            if (BuildConfig.REGLINK_STOCK_ASSISTED && wheelHistoryFor(current) != null && target != null) {
                SupportTestLog.event(SupportTestLog.Event.HCN_LIST_SLOTS,
                        WheelFieldTrace.slot(stations, band, frequency),
                        WheelFieldTrace.slot(stations, target.band, target.frequency));
                if (wheel != null && isVerifiedZe(current)) {
                    SupportTestLog.event(SupportTestLog.Event.ZE_KEY,
                            WheelFieldTrace.slot(stations, liveBand, liveFrequency), origin != null ? 1 : 0);
                }
            }
            WheelFieldTrace trace = WheelFieldTrace.INSTANCE;
            if (trace.active()) trace.line("list-step=" + (next ? "next" : "prev") + " stroke=" + trace.stroke(keyDown)
                    + " list=" + (fromFavorites ? "favorites" : "stations") + " count=" + stations.size()
                    + " origin=" + WheelFieldTrace.slot(stations, band, frequency)
                    + " live=" + WheelFieldTrace.slot(stations, liveBand, liveFrequency)
                    + " expected=" + (target == null ? 0 : WheelFieldTrace.slot(stations, target.band, target.frequency)));
            if (target == null) {
                SteeringDiagnosticTrace.get().event("navigation", "no-target");
                return;
            } else {
                if (!validateStationTarget(current, target, epoch, requestRevision, previouslyRequested)) return;
                boolean reuseV7Route = launcherRadio == null && isVerifiedV7(current) && previouslyRequested
                        && isCurrentPlayback(epoch, current) && !stationNavigationNeedsTakeover();
                boolean zePlaying = wheel != null && isVerifiedZe(current) && previouslyRequested
                        && isCurrentPlayback(epoch, current) && !stationNavigationNeedsTakeover();
                if (origin != null && (reuseV7Route || zePlaying)
                        && RadioTuneConfirmation.matches(normalizeBand(target.band), target.frequency,
                                liveBand, liveFrequency)) {
                    // This exact physical press already landed on the correct
                    // neighbour through the stock receiver. Don't tune twice.
                    wheel.confirmWheel(liveBand, liveFrequency, SystemClock.uptimeMillis());
                    SteeringDiagnosticTrace.get().event("navigation", "already-on-neighbour");
                    SupportTestLog.event(SupportTestLog.Event.HCN_WHEEL_RESULT, 1, 0);
                    if (trace.active()) trace.line("stroke=" + trace.stroke(keyDown) + " result=already-on-neighbour");
                    mainHandler.post(this::refreshMediaMetadataFromRadio);
                    return;
                }
                if (launcherRadio == null && !reuseV7Route && !(current instanceof SyuRadioApi))
                    activateForStationNavigation(current, epoch);
                boolean tuned = wheelFavorites != null
                        ? launcherRadio.tuneToBand(normalizeBand(target.band), target.frequency,
                                () -> isCurrentPlayback(epoch, current) && stillVisible.getAsBoolean())
                        : tuneTo(current, target, epoch, wheel);
                SteeringDiagnosticTrace.get().event("tuner", "frequency-confirmed=" + tuned);
                if (trace.active()) trace.line("stroke=" + trace.stroke(keyDown) + " tuneConfirmed=" + tuned);
                if (wheel != null) SupportTestLog.event(SupportTestLog.Event.HCN_WHEEL_RESULT, tuned ? 2 : 0, 0);
                if (tuned && isCurrentPlayback(epoch, current)) {
                    // Selecting the stock FM source again on every key can also
                    // hand media handling back to stock. An owned V7 route only
                    // needs the frequency write. Cold/resume still establish audio.
                    if (!reuseV7Route) oemRouteActive = finishConfirmedTuneRoute(current, epoch);
                    if (launcherRadio == null || wheelFavorites != null) rememberConfirmedList(current, fromFavorites);
                    SteeringDiagnosticTrace.get().event("tuner", "route-reported=" + oemRouteActive);
                    mainHandler.post(this::refreshMediaMetadataFromRadio);
                    Log.i(TAG, "Media preset confirmed: " + target.key());
                } else {
                    mainHandler.post(this::refreshMediaMetadataFromRadio);
                    Log.w(TAG, "Media preset was not confirmed: " + target.key());
                }
            }
        });
    }

    private void queueWidgetStation(Intent intent) {
        queueWidgetStation(intent, false);
    }

    private void queueWidgetStation(Intent intent, boolean reusePlayback) {
        int band = intent.getIntExtra(EXTRA_STATION_BAND, -1);
        int frequency = intent.getIntExtra(EXTRA_STATION_FREQUENCY, -1);
        if (!FrequencyRules.isValid(band, frequency)) {
            Log.w(TAG, "Widget supplied an invalid station");
            return;
        }
        queueStation(new FavoriteStation(
                band,
                frequency,
                intent.getStringExtra(EXTRA_STATION_NAME)
        ), reusePlayback, ACTION_TUNE_UI_STATION.equals(intent.getAction()) && intent.hasExtra(EXTRA_UI_FROM_FAVORITES)
                ? intent.getBooleanExtra(EXTRA_UI_FROM_FAVORITES, true) : null);
    }

    private void queueStation(FavoriteStation station) {
        queueStation(station, false, null);
    }

    private void queueStation(FavoriteStation station, boolean reusePlayback, Boolean fromFavorites) {
        if (station == null
                || !FrequencyRules.isValid(station.band, station.frequency)) {
            return;
        }
        FavoriteStation stored = findStoredStation(station.band, station.frequency);
        StationNameResolutionPolicy.userSelectedPlayback();
        pendingWidgetStation = stored == null ? station : stored;
        pendingStationReusesPlayback = reusePlayback;
        pendingStationFromFavorites = fromFavorites;
        pendingStationPreviousPlaybackRequested = playbackRequested;
        // A tile on an already audible V7 must not activate the shared input gain
        // merely to record playback intent. An actual cold start/takeover below
        // applies its gain policy after selecting the audio route.
        setPlaybackRequested(true, fromFavorites != null && isVerifiedV7(radio)
                ? InputGain.PRESERVE : InputGain.FOLLOW_PLAYBACK);
        pendingStationPlaybackRevision = playbackRequestRevision;
        if (!bound && !stopping) {
            bindOemRadio();
        }
        tunePendingWidgetStation();
    }

    private void tunePendingWidgetStation() {
        FavoriteStation target = pendingWidgetStation;
        boolean reusePlayback = pendingStationReusesPlayback;
        Boolean fromFavorites = pendingStationFromFavorites;
        boolean previouslyRequested = pendingStationPreviousPlaybackRequested;
        long requestRevision = pendingStationPlaybackRevision;
        long selectionUi = uiBackgroundGeneration;
        if (target == null) {
            return;
        }
        executeRadioCommand("widget station", (current, epoch) -> {
            if (!validateStationTarget(current, target, epoch, requestRevision, previouslyRequested)) return;
            // onPause also fires for our log-export picker. Returning to the UI
            // doesn't itself mean that either FM playback or focus was lost.
            boolean returningToHcn = !reusePlayback && fromFavorites != null && previouslyRequested
                    && selectionUi == uiBackgroundGeneration && isVerifiedV7(current)
                    && hasLiveHcnSource(current, epoch, readPlaybackHealth());
            boolean reuseV7Route = returningToHcn || (reusePlayback && previouslyRequested && isVerifiedV7(current)
                    && isCurrentPlayback(epoch, current) && !stationNavigationNeedsTakeover());
            boolean takeOver = !reuseV7Route && (!reusePlayback || stationNavigationNeedsTakeover());
            // Resuming from pause gives the factory app the keys again. Restore
            // them once on resume, without issuing a new claim on warm tile taps.
            boolean v7Tile = fromFavorites != null && isVerifiedV7(current);
            boolean resumed = !reuseV7Route && !(current instanceof SyuRadioApi)
                    && activateOemPlayback(current, takeOver, epoch,
                    false, 0L, v7Tile);
            boolean stillOnStation = resumed && isCurrentPlayback(epoch, current)
                    && RadioTuneConfirmation.matches(normalizeBand(target.band), target.frequency,
                            normalizeBand(current.getCurrentBand()), current.getCurrentFreq());
            boolean tuned = stillOnStation || tuneTo(current, target, epoch);
            if (v7Tile && BuildConfig.REGLINK_STOCK_ASSISTED) {
                SupportTestLog.event(SupportTestLog.Event.HCN_UI_TILE,
                        WheelFieldTrace.slot(stationNavigationStore.load(fromFavorites), target.band, target.frequency),
                        (fromFavorites ? 1 : 0) | (tuned ? 2 : 0));
            }
            if (tuned && isCurrentPlayback(epoch, current)) {
                if (stillOnStation) {
                    HcnWheelHistory history = wheelHistoryFor(current);
                    if (history != null) history.record(normalizeBand(target.band), target.frequency,
                            SystemClock.uptimeMillis(), true);
                } else if (!reuseV7Route) {
                    oemRouteActive = finishConfirmedTuneRoute(current, epoch);
                }
                rememberConfirmedList(current, fromFavorites);
                if (returningToHcn) {
                    mainHandler.post(() -> {
                        if (!isCurrentPlayback(epoch, current) || selectionUi != uiBackgroundGeneration
                                || !uiTakeoverRequired) return;
                        uiTakeoverRequired = false;
                    });
                }
            }
            mainHandler.post(this::refreshMediaMetadataFromRadio);
            mainHandler.post(() -> {
                if (radio != current || playbackEpoch != epoch
                        || playbackRequestRevision != requestRevision) return;
                FavoriteStation pending = pendingWidgetStation;
                if (target.equals(pending)) {
                    pendingWidgetStation = null;
                }
            });
            Log.i(TAG, tuned
                    ? "Station tune confirmed: " + target.key()
                    : "Station tune was not confirmed: " + target.key());
        });
    }

    private void rememberConfirmedList(IRadioServiceAPI current, Boolean fromFavorites) {
        if (fromFavorites != null && current instanceof ReglinkRadioApi
                && ((ReglinkRadioApi) current).isS602External4754()) {
            stationNavigationStore.rememberPlaybackList(fromFavorites);
        }
    }

    private void publishSyuPlayback(SyuRadioApi syu, long epoch) throws RemoteException {
        if (!isCurrentPlayback(epoch, syu)) return;
        if (!syu.playbackReady()) throw new ConfirmedSourceRadio.CommandRejectedException(
                "SYU tuner readiness not confirmed");
        activatedPlaybackEpoch = epoch;
        oemRouteActive = true;
        uiTakeoverRequired = false;
        mainHandler.post(() -> {
            if (!isCurrentPlayback(epoch, syu)) return;
            updatePlaybackState();
            if (foregroundStarted) refreshNotification();
        });
    }

    private boolean finishConfirmedTuneRoute(IRadioServiceAPI current, long epoch) throws RemoteException {
        if (current instanceof SyuRadioApi) {
            publishSyuPlayback((SyuRadioApi) current, epoch);
            return isCurrentPlayback(epoch, current);
        }
        if (isVerifiedV7(current) && hasLiveHcnSource(current, epoch, readPlaybackHealth())) return true;
        if (current instanceof ConfirmedSourceRadio) {
            RadioPlaybackHealthReader.Snapshot health = ((ConfirmedSourceRadio) current).readHealth();
            return health.radioOwnsSource() && health.muteKnown && !health.muted;
        }
        if (current instanceof NwdRadioApi) {
            // NWD selected and checked source 4 before/during its tune. A later
            // source handoff must not be undone by a redundant tail Play.
            return ((NwdRadioApi) current).readHealth().radioOwnsSource();
        }
        return current.requestPlayAudio();
    }

    private boolean tuneTo(IRadioServiceAPI current, FavoriteStation target, long epoch)
            throws RemoteException {
        return tuneTo(current, target, epoch, null);
    }

    private boolean tuneTo(IRadioServiceAPI current, FavoriteStation target, long epoch,
            HcnWheelHistory physicalWheel) throws RemoteException {
        if (!isCurrentPlayback(epoch, current)) return false;
        HcnWheelHistory history = wheelHistoryFor(current);
        int normalizedTarget = normalizeBand(target.band);
        if (current instanceof ReglinkRadioApi) {
            return ((ReglinkRadioApi) current).tuneToBand(normalizedTarget, target.frequency,
                    () -> isCurrentPlayback(epoch, current));
        }
        if (current instanceof SyuRadioApi) {
            SyuRadioApi syu = (SyuRadioApi) current;
            BooleanSupplier active = () -> isCurrentPlayback(epoch, current);
            return syu.selectStation(normalizedTarget, target.frequency, active);
        }
        if (current instanceof ConfirmedSourceRadio) {
            return ((ConfirmedSourceRadio) current).tuneToBand(normalizedTarget, target.frequency,
                    () -> isCurrentPlayback(epoch, current));
        }
        if (current instanceof NwdRadioApi) {
            ((NwdRadioApi) current).validateTuningTarget(normalizedTarget, target.frequency);
            // NWD owns asynchronous confirmation and unresolved-command state.
            // Replaying a confirmed tune here can fight a later OEM key/seek.
            return ((NwdRadioApi) current).tuneToBand(normalizedTarget, target.frequency,
                    () -> isCurrentPlayback(epoch, current));
        }
        int currentBand = normalizeBand(current.getCurrentBand());
        if (!isCurrentPlayback(epoch, current)) return false;
        boolean commandIssued;
        if (current instanceof TsRadioApi) {
            commandIssued = ((TsRadioApi) current).tuneToBand(normalizedTarget, target.frequency,
                    () -> isCurrentPlayback(epoch, current));
        } else if (currentBand == normalizedTarget) {
            current.gotoFreq(target.frequency);
            commandIssued = true;
        } else {
            // New-skin Junsun ROMs toggle onBandEvent only between FM and AM,
            // so it cannot reliably select FM1/FM2/FM3. Prefer the vendor's
            // atomic band+frequency API when changing bands.
            commandIssued = tunerMetadataReader.tuneToBand(
                    normalizedTarget,
                    target.frequency
            );
            if (!commandIssued) {
                int guard = 0;
                int observedBand = current.getCurrentBand();
                while (normalizeBand(observedBand) != normalizedTarget && guard < 5) {
                    if (!isCurrentPlayback(epoch, current)) return false;
                    current.onBandEvent();
                    observedBand = current.getCurrentBand();
                    guard++;
                }
                if (normalizeBand(observedBand) == normalizedTarget) {
                    if (!isCurrentPlayback(epoch, current)) return false;
                    current.gotoFreq(target.frequency);
                    commandIssued = true;
                }
            }
        }

        if (!commandIssued) {
            Log.w(TAG, "Media preset band could not be selected: " + target.band);
            return false;
        }

        for (int attempt = 1; attempt <= RadioTuneConfirmation.MAX_ATTEMPTS; attempt++) {
            // V7 can still report the old frequency during its hardware mute window.
            int readsRemaining = attempt == 1 && isVerifiedV7(current) ? 2 : 1;
            int observedBand;
            int observedFrequency;
            do {
                SystemClock.sleep(TUNE_CONFIRM_DELAY_MS);
                if (!isCurrentPlayback(epoch, current)) return false;
                observedBand = normalizeBand(current.getCurrentBand());
                observedFrequency = current.getCurrentFreq();
                if (history != null) fieldObservation("tune-readback", observedBand, observedFrequency);
                if (RadioTuneConfirmation.matches(normalizedTarget, target.frequency, observedBand, observedFrequency)) {
                    if (history != null) {
                        long now = SystemClock.uptimeMillis();
                        if (history == physicalWheel) history.confirmWheel(observedBand, observedFrequency, now);
                        else history.record(observedBand, observedFrequency, now, true);
                    }
                    return true;
                }
            } while (--readsRemaining > 0);
            if (attempt < RadioTuneConfirmation.MAX_ATTEMPTS) {
                if (!isCurrentPlayback(epoch, current)) return false;
                Log.w(TAG, "Tuner did not confirm " + target.key()
                        + "; retry " + (attempt + 1)
                        + " (actual=" + observedBand + ":" + observedFrequency + ")");
                if (current instanceof TsRadioApi) {
                    ((TsRadioApi) current).tuneToBand(normalizedTarget, target.frequency,
                            () -> isCurrentPlayback(epoch, current));
                } else if (!tunerMetadataReader.tuneToBand(
                        normalizedTarget,
                        target.frequency
                )) {
                    current.gotoFreq(target.frequency);
                }
            }
        }
        return false;
    }

    /** Invalid NWD targets must not trigger source takeover, or a rebind that later takes over. */
    private boolean validateStationTarget(IRadioServiceAPI current, FavoriteStation target,
            long epoch, long requestRevision, boolean previouslyRequested) {
        if (!isCurrentPlayback(epoch, current)) return false;
        if (!(current instanceof NwdRadioApi) && !(current instanceof ConfirmedSourceRadio)
                && !(current instanceof ReglinkRadioApi)) return true;
        try {
            if (current instanceof ReglinkRadioApi) {
                ((ReglinkRadioApi) current).validateTuningTarget(normalizeBand(target.band), target.frequency);
            } else if (current instanceof ConfirmedSourceRadio) {
                ((ConfirmedSourceRadio) current).validateTuningTarget(normalizeBand(target.band), target.frequency);
            } else {
                ((NwdRadioApi) current).validateTuningTarget(normalizeBand(target.band), target.frequency);
            }
            return isCurrentPlayback(epoch, current);
        } catch (RemoteException | RuntimeException error) {
            Log.w(TAG, "Radio station target is not available; playback source left unchanged", error);
            mainHandler.post(() -> {
                if (!isCurrentPlayback(epoch, current)
                        || playbackRequestRevision != requestRevision) return;
                FavoriteStation pending = pendingWidgetStation;
                if (pending != null && !target.equals(pending)) return;
                if (target.equals(pending)) pendingWidgetStation = null;
                if (!previouslyRequested) setPlaybackRequested(false);
                refreshMediaMetadataFromRadio();
            });
            return false;
        }
    }

    private int normalizeBand(int band) {
        return band >= 3 ? 3 : Math.max(0, band);
    }

    private void executeRadioCommand(String command, RadioCommand action) {
        IRadioServiceAPI current = radio;
        if (current == null || stopping) {
            SteeringDiagnosticTrace.get().event("oem", "waiting: " + command);
            if (!stopping && playbackRequested) {
                // A cold media-button or widget command can arrive before the
                // asynchronous OEM binding completes. Preserve only the newest
                // command and execute it as soon as FMPlugService connects.
                pendingRadioCommandName = command;
                pendingRadioCommand = action;
                bindOemRadio();
            }
            Log.i(TAG, "Media command waiting for stock radio: " + command);
            return;
        }
        pendingRadioCommandName = "";
        pendingRadioCommand = null;
        long epoch = playbackEpoch;
        long requestRevision = playbackRequestRevision;
        try {
            executor.submit(() -> {
                if (stopping || playbackEpoch != epoch || radio != current) return;
                try {
                    action.run(current, epoch);
                } catch (ReglinkRadioApi.BandTransitionReadback transientState) {
                    // A background metadata read can overlap the UI's explicit band recall.
                    // Wait for the next read instead of discarding a healthy binding.
                } catch (ReglinkRadioApi.CommandRejectedException error) {
                    // Drop the request; a stock source change is not permission
                    // to rebind and replay a tune or steal audio back.
                    RadioPlaybackHealthReader.Snapshot health = ((ReglinkRadioApi) current).readHealth();
                    boolean audible = health.radioOwnsSource() && health.muteKnown && !health.muted;
                    mainHandler.post(() -> {
                        if (stopping || radio != current || playbackEpoch != epoch
                                || playbackRequestRevision != requestRevision) return;
                        pendingWidgetStation = null;
                        pendingRadioCommand = null;
                        pendingRadioCommandName = "";
                        oemRouteActive = audible;
                        if (!audible) setPlaybackRequested(false);
                        Toast.makeText(this, health.radioOwnsSource() ? AppLanguage.text(this,
                                "Radio-ohjaus epäonnistui", "Radio control failed") : AppLanguage.text(this,
                                "Käynnistä vakioradio ensin ja jätä se taustalle.",
                                "Start the stock radio first and leave it running in the background."), Toast.LENGTH_LONG).show();
                    });
                } catch (NwdRadioApi.CommandRejectedException error) {
                    // Busy/readiness/source rejection is not Binder death. A
                    // rebind would replay the pending target and could steal
                    // audio back from the source the user selected meanwhile.
                    Log.w(TAG, "NWD command unavailable: " + command, error);
                    settleRejectedNwdCommand(current, epoch, requestRevision);
                } catch (ConfirmedSourceRadio.CommandRejectedException error) {
                    Log.w(TAG, "Source command unavailable: " + command, error);
                    settleRejectedSourceCommand((ConfirmedSourceRadio) current, epoch, requestRevision);
                } catch (RemoteException | RuntimeException | LinkageError error) {
                    SupportTestLog.failure(SupportTestLog.Event.ENDPOINT_ERROR, error);
                    SteeringDiagnosticTrace.get().event("oem", "command-failed: " + command);
                    Log.w(TAG, "Stock radio command failed: " + command, error);
                    mainHandler.post(() -> {
                        if (radio == current && !stopping
                                && (!(current instanceof NwdRadioApi || current instanceof ConfirmedSourceRadio || current instanceof ReglinkRadioApi)
                                        || playbackEpoch == epoch)) {
                            handleOemConnectionLoss("command failed: " + command);
                        }
                    });
                }
            });
        } catch (RejectedExecutionException ignored) {
            // Service shutdown raced with a vendor callback.
        }
    }

    private void settleRejectedNwdCommand(IRadioServiceAPI current, long epoch, long requestRevision) {
        if (!isCurrentNwdRequest(current, epoch, requestRevision)) return;
        RadioPlaybackHealthReader.Snapshot health = current instanceof NwdRadioApi
                ? ((NwdRadioApi) current).readHealth() : null;
        boolean shouldPause = health != null && !health.radioOwnsSource()
                && prepareNwdAdvertisedPause((NwdRadioApi) current, epoch, requestRevision);
        mainHandler.post(() -> {
            if (!isCurrentNwdRequest(current, epoch, requestRevision)) return;
            pendingWidgetStation = null;
            pendingRadioCommand = null;
            pendingRadioCommandName = "";
            if (shouldPause) {
                oemRouteActive = false;
                // Any owned pending MCU start was canceled above. Do not mute
                // another source, reacquire it or replay the rejected command.
                setPlaybackRequested(false);
            }
        });
    }

    private void settleRejectedSourceCommand(ConfirmedSourceRadio current, long epoch, long requestRevision) {
        if (!isCurrentPlayback(epoch, current) || playbackRequestRevision != requestRevision) return;
        RadioPlaybackHealthReader.Snapshot health;
        try { health = current.readHealth(); }
        catch (RuntimeException error) { health = null; }
        if (current.hasPendingAudioStart()
                && !(health != null && health.radioOwnsSource() && health.muteKnown && !health.muted)) {
            // A timed-out PLAY can still be accepted in the OEM queue. Queue
            // only our own source-specific PAUSE behind it, provided the
            // captured owner is still stable. Never replay PLAY or a tune.
            current.cancelPendingAudioStart();
            try {
                current.pauseRadioSource(() -> isCurrentPlayback(epoch, current)
                        && playbackRequestRevision == requestRevision);
                health = current.readHealth();
            } catch (RemoteException | RuntimeException error) { health = null; }
        }
        boolean stillPlaying = current instanceof SyuRadioApi
                ? ((SyuRadioApi) current).playbackReady()
                : health != null && health.radioOwnsSource() && health.muteKnown && !health.muted;
        mainHandler.post(() -> {
            if (stopping || radio != current || playbackEpoch != epoch || playbackRequestRevision != requestRevision) return;
            pendingWidgetStation = null;
            pendingRadioCommand = null;
            pendingRadioCommandName = "";
            oemRouteActive = stillPlaying;
            if (current instanceof SyuRadioApi && radioUiResumed && playbackRequested
                    && ((SyuRadioApi) current).type != 1 && current.readHealth().radioOwnsSource()) {
                Toast.makeText(this, R.string.reglink_start_stock, Toast.LENGTH_LONG).show();
            }
            if (!stillPlaying) setPlaybackRequested(false);
            else if (current instanceof SyuRadioApi) updatePlaybackState();
        });
    }

    private boolean isCurrentNwdRequest(IRadioServiceAPI current, long epoch, long requestRevision) {
        return !stopping && radio == current && playbackEpoch == epoch
                && playbackRequestRevision == requestRevision;
    }

    private boolean prepareNwdAdvertisedPause(NwdRadioApi current, long epoch, long requestRevision) {
        if (!isCurrentNwdRequest(current, epoch, requestRevision)) return false;
        boolean canceled = current.cancelPendingAudioStart();
        RadioPlaybackHealthReader.Snapshot freshHealth = current.readHealth();
        if (!isCurrentNwdRequest(current, epoch, requestRevision)) return false;
        // Unknown source ownership leaves the pending start unresolved. Keep
        // observing instead of saying paused while our source=4 can still land.
        // A fresh source=4 with no cancellation is already acknowledged playback.
        return canceled || (!current.hasPendingAudioStart() && !freshHealth.radioOwnsSource());
    }

    private void refreshMediaMetadataFromRadio() {
        if (radio == null || stopping) {
            return;
        }
        executeRadioCommand("media metadata", (current, epoch) -> {
            HcnWheelHistory history = wheelHistoryFor(current);
            ConfirmedSourceRadio.Station stationSnapshot = current instanceof ConfirmedSourceRadio
                    ? ((ConfirmedSourceRadio) current).station() : null;
            ReglinkRadioApi.Snapshot reglink = current instanceof ReglinkRadioApi
                    ? ((ReglinkRadioApi) current).snapshotForPoll() : null;
            int band = reglink != null ? reglink.band : stationSnapshot == null ? normalizeBand(current.getCurrentBand()) : stationSnapshot.band;
            int frequency = reglink != null ? reglink.khz : stationSnapshot == null ? current.getCurrentFreq() : stationSnapshot.frequency;
            if (!FrequencyRules.isValidReadback(band, frequency, RadioApiFactory.readsHalfSteps(current))) {
                return;
            }
            if (history != null) observeHcn(history, band, frequency);
            String rdsName = RadioMetadataReader.clean(
                    reglink != null ? ((ReglinkRadioApi) current).cachedStationName(band, frequency)
                            : stationSnapshot == null ? current.getCurrentFreqRdsPs() : stationSnapshot.ps
            );
            mainHandler.post(() -> {
                if (!stopping && radio == current && playbackEpoch == epoch) {
                    // SYU supplies PS and RT together. Other profiles only read PS here.
                    updateMediaMetadata(band, frequency, rdsName, current instanceof SyuRadioApi
                            ? stationSnapshot.radioText : null);
                }
            });
        });
    }

    private void updateMediaMetadata(
            int band,
            int frequency,
            String stationName,
            String radioText
    ) {
        if (mediaSession == null
                || !FrequencyRules.isValidReadback(band, frequency, RadioApiFactory.readsHalfSteps(radio))) {
            return;
        }
        FavoriteStation stored = findStoredStation(band, frequency);
        FavoriteStation station = stored == null
                ? new FavoriteStation(band, frequency, stationName)
                : stored;
        String cleanRdsName = RadioMetadataReader.clean(stationName);
        String displayName = station.name.isEmpty()
                ? cleanRdsName
                : AppLanguage.stationName(this, station.name);
        if (displayName.isEmpty()) {
            displayName = station.frequencyLabel();
        }
        String cleanRadioText = RadioMetadataReader.clean(radioText);
        boolean sameStation = band == publishedMediaBand
                && frequency == publishedMediaFrequency;
        if (sameStation && radioText == null) {
            cleanRadioText = publishedRadioText;
        }
        if (sameStation
                && displayName.equals(publishedMediaName)
                && cleanRadioText.equals(publishedRadioText)
                && station.logo.equals(publishedLogo)) {
            return;
        }

        MediaMetadata.Builder metadata = new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_MEDIA_ID, MediaStationId.encode(station))
                .putString(MediaMetadata.METADATA_KEY_TITLE, displayName)
                .putString(
                        MediaMetadata.METADATA_KEY_ARTIST,
                        cleanRadioText.isEmpty() ? "Radio+" : cleanRadioText
                )
                .putString(MediaMetadata.METADATA_KEY_ALBUM, station.frequencyLabel())
                .putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, displayName)
                .putString(
                        MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE,
                        cleanRadioText.isEmpty()
                                ? station.frequencyLabel()
                                : cleanRadioText
                )
                .putString(
                        MediaMetadata.METADATA_KEY_DISPLAY_DESCRIPTION,
                        station.bandLabel() + " \u2022 " + station.frequencyLabel()
                );
        Bitmap artwork = loadMediaArtwork(station, displayName);
        if (artwork != null) {
            metadata.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, artwork);
            metadata.putBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON, artwork);
        }
        mediaSession.setMetadata(metadata.build());
        publishedMediaBand = band;
        publishedMediaFrequency = frequency;
        publishedMediaName = displayName;
        publishedRadioText = cleanRadioText;
        publishedLogo = station.logo;
        if (foregroundStarted) {
            refreshNotification();
        }
    }

    private Bitmap loadMediaArtwork(
            FavoriteStation station,
            String displayName
    ) {
        Bitmap source = null;
        File customLogo = FavoriteLogoStore.fileForToken(this, station.logo);
        if (customLogo != null && customLogo.isFile()) {
            source = BitmapFactory.decodeFile(customLogo.getAbsolutePath());
        }
        if (source == null) {
            int resource = StationLogoResolver.resolveForStation(
                    station.logo, false, false, displayName);
            if (resource != 0) {
                source = BitmapFactory.decodeResource(getResources(), resource);
            }
        }
        if (source == null) {
            return null;
        }
        int largest = Math.max(source.getWidth(), source.getHeight());
        if (largest <= MEDIA_ARTWORK_SIZE_PX) {
            return source;
        }
        float scale = MEDIA_ARTWORK_SIZE_PX / (float) largest;
        Bitmap scaled = Bitmap.createScaledBitmap(
                source,
                Math.max(1, Math.round(source.getWidth() * scale)),
                Math.max(1, Math.round(source.getHeight() * scale)),
                true
        );
        if (scaled != source) {
            source.recycle();
        }
        return scaled;
    }

    private FavoriteStation findStoredStation(int band, int frequency) {
        FavoriteStation favorite = favoriteStore.find(band, frequency);
        if (favorite != null) {
            return favorite;
        }
        return stationStore.find(band, frequency);
    }

    private FavoriteStation findStationByName(String query) {
        String cleanQuery = RadioMetadataReader.clean(query)
                .toLowerCase(Locale.ROOT);
        if (cleanQuery.isEmpty()) {
            return null;
        }
        ArrayList<FavoriteStation> candidates = new ArrayList<>(
                favoriteStore.load()
        );
        for (FavoriteStation station : stationStore.load()) {
            if (!candidates.contains(station)) {
                candidates.add(station);
            }
        }
        FavoriteStation partial = null;
        for (FavoriteStation station : candidates) {
            String name = station.name.toLowerCase(Locale.ROOT);
            if (name.equals(cleanQuery)) {
                return station;
            }
            if (partial == null && name.contains(cleanQuery)) {
                partial = station;
            }
        }
        return partial;
    }

    private MediaItem createBrowsableItem(
            String mediaId,
            String title,
            String subtitle
    ) {
        MediaDescription description = new MediaDescription.Builder()
                .setMediaId(mediaId)
                .setTitle(title)
                .setSubtitle(subtitle)
                .setIconUri(resourceUri(R.drawable.ic_radio_launcher_art))
                .build();
        return new MediaItem(description, MediaItem.FLAG_BROWSABLE);
    }

    private MediaItem createPlayableItem(FavoriteStation station) {
        return new MediaItem(
                createStationDescription(station),
                MediaItem.FLAG_PLAYABLE
        );
    }

    private MediaDescription createStationDescription(FavoriteStation station) {
        String name = station.name.isEmpty()
                ? station.frequencyLabel()
                : AppLanguage.stationName(this, station.name);
        MediaDescription.Builder description = new MediaDescription.Builder()
                .setMediaId(MediaStationId.encode(station))
                .setTitle(name)
                .setSubtitle(station.bandLabel() + " \u2022 " + station.frequencyLabel());
        int logo = StationLogoResolver.resolveForStation(station.logo, false, false, name);
        description.setIconUri(resourceUri(logo == 0 ? R.drawable.ic_radio : logo));
        return description.build();
    }

    private Uri resourceUri(int resource) {
        return Uri.parse(
                "android.resource://" + getPackageName() + "/" + resource
        );
    }

    private void notifyMediaLibraryChangedInternal() {
        notifyChildrenChanged(MEDIA_FAVORITES_ID);
        notifyChildrenChanged(MEDIA_STATIONS_ID);
        refreshMediaQueue();
        if (publishedMediaBand >= 0) {
            updateMediaMetadata(
                    publishedMediaBand,
                    publishedMediaFrequency,
                    publishedMediaName,
                    publishedRadioText
            );
        }
    }

    private void refreshMediaQueue() {
        if (mediaSession == null) {
            return;
        }
        List<FavoriteStation> favorites = stationNavigationStore.load();
        ArrayList<MediaSession.QueueItem> queue = new ArrayList<>(
                favorites.size()
        );
        for (FavoriteStation station : favorites) {
            queue.add(new MediaSession.QueueItem(
                    createStationDescription(station),
                    stationQueueId(station)
            ));
        }
        mediaSession.setQueue(queue);
        mediaSession.setQueueTitle(stationNavigationStore.favoritesSelected()
                ? tr("Suosikit", "Favorites") : tr("Asemalista", "Station list"));
    }

    private long stationQueueId(FavoriteStation station) {
        return ((long) station.band << 32)
                | (station.frequency & 0xffffffffL);
    }

    private FavoriteStation stationForQueueId(long queueId) {
        for (FavoriteStation station : stationNavigationStore.load()) {
            if (stationQueueId(station) == queueId) {
                return station;
            }
        }
        return null;
    }

    private void createMediaSession() {
        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent open = PendingIntent.getActivity(
                this,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Intent mediaButtonIntent = new Intent(Intent.ACTION_MEDIA_BUTTON);
        mediaButtonIntent.setComponent(new ComponentName(
                this,
                RadioMediaButtonReceiver.class
        ));
        int mediaButtonFlags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Android fills the KeyEvent extra when it sends this PendingIntent.
            mediaButtonFlags |= PendingIntent.FLAG_MUTABLE;
        }
        PendingIntent mediaButton = PendingIntent.getBroadcast(
                this,
                2,
                mediaButtonIntent,
                mediaButtonFlags
        );

        mediaSession = new MediaSession(this, "RadioPlusSteeringControls");
        mediaSession.setSessionActivity(open);
        mediaSession.setMediaButtonReceiver(mediaButton);
        mediaSession.setFlags(
                MediaSession.FLAG_HANDLES_MEDIA_BUTTONS
                        | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS
        );
        mediaSession.setPlaybackToLocal(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build());
        mediaSession.setCallback(new MediaSession.Callback() {
            @Override
            public boolean onMediaButtonEvent(Intent mediaButtonIntent) {
                KeyEvent event = mediaButtonIntent == null
                        ? null
                        : mediaButtonIntent.getParcelableExtra(Intent.EXTRA_KEY_EVENT);
                WheelFieldTrace.INSTANCE.input(WheelFieldTrace.Input.MEDIA_SESSION, event);
                if (event != null) SteeringDiagnosticTrace.get().key("media-session", event.getKeyCode(),
                        event.getAction(), event.getMetaState(), event.getRepeatCount(),
                        event.getScanCode(), event.getFlags(), event.getSource(), event.getDownTime(), event.getEventTime());
                if (AgamaLauncherControls.isUntimedArrow(event) && isVerifiedV7(radio)
                        && handleHcnLauncherArrow(AgamaLauncherControls.caller(mediaSession), event)) return true;
                if (event != null && shouldIgnoreRawMediaKeys()) {
                    resetRawMediaKeyDecisions();
                    boolean launcherProfile = radio instanceof ReglinkRadioApi && ((ReglinkRadioApi) radio).isS602External4754();
                    String caller = launcherProfile ? AgamaLauncherControls.caller(mediaSession) : null;
                    if (launcherProfile && (event.getKeyCode() == KeyEvent.KEYCODE_MEDIA_NEXT
                            || event.getKeyCode() == KeyEvent.KEYCODE_MEDIA_PREVIOUS)) {
                        int flags = (AgamaLauncherControls.AGAMA.equals(caller) ? 1 : 0)
                                | (event.getDeviceId() == -1 ? 2 : 0) | (event.getDownTime() == 0 ? 4 : 0)
                                | (event.getEventTime() == 0 ? 8 : 0) | (playbackRequested && !stopping ? 16 : 0);
                        SupportTestLog.event(SupportTestLog.Event.SESSION_ARROW, event.getKeyCode(), flags);
                    }
                    if (launcherProfile && playbackRequested && !stopping && AgamaLauncherControls.accepts(caller, event)) {
                        if (event.getAction() == KeyEvent.ACTION_DOWN) {
                            SupportTestLog.event(SupportTestLog.Event.LAUNCHER_PRESET, event.getKeyCode(), 0);
                            selectAdjacentStation(event.getKeyCode() == KeyEvent.KEYCODE_MEDIA_NEXT, (ReglinkRadioApi) radio);
                        }
                        return true; // UP belongs to the same tap; never retune twice.
                    }
                    // Do not call super: it translates raw STOP/NEXT into transport
                    // callbacks. NWD emits STOP itself while selecting source 4.
                    return false;
                }
                if (handleMediaKeyEvent(event)) {
                    return true;
                }
                return super.onMediaButtonEvent(mediaButtonIntent);
            }

            @Override
            public void onPlay() {
                requestPlayback(true);
            }

            @Override
            public void onPause() {
                pausePlayback();
            }

            @Override
            public void onStop() {
                pausePlayback();
            }

            @Override
            public void onSkipToNext() {
                if (RadioApiFactory.selectedUsesReglink() || radio instanceof ReglinkRadioApi) return;
                SteeringDiagnosticTrace.get().event("transport", "next");
                WheelFieldTrace.INSTANCE.line("transport=next (no key timestamp)");
                selectAdjacentStation(true);
            }

            @Override
            public void onSkipToPrevious() {
                if (RadioApiFactory.selectedUsesReglink() || radio instanceof ReglinkRadioApi) return;
                SteeringDiagnosticTrace.get().event("transport", "previous");
                WheelFieldTrace.INSTANCE.line("transport=prev (no key timestamp)");
                selectAdjacentStation(false);
            }

            @Override
            public void onSkipToQueueItem(long id) {
                FavoriteStation station = stationForQueueId(id);
                if (station != null) {
                    queueStation(station);
                }
            }

            @Override
            public void onFastForward() {
                if (RadioApiFactory.selectedUsesReglink() || radio instanceof ReglinkRadioApi) return;
                SteeringDiagnosticTrace.get().event("transport", "fast-forward");
                selectAdjacentStation(true);
            }

            @Override
            public void onRewind() {
                if (RadioApiFactory.selectedUsesReglink() || radio instanceof ReglinkRadioApi) return;
                SteeringDiagnosticTrace.get().event("transport", "rewind");
                selectAdjacentStation(false);
            }

            @Override
            public void onPlayFromMediaId(String mediaId, Bundle extras) {
                FavoriteStation station = MediaStationId.decode(mediaId);
                if (station != null) {
                    queueStation(station);
                }
            }

            @Override
            public void onPrepareFromMediaId(String mediaId, Bundle extras) {
                FavoriteStation station = MediaStationId.decode(mediaId);
                if (station != null) {
                    FavoriteStation stored = findStoredStation(
                            station.band,
                            station.frequency
                    );
                    FavoriteStation target = stored == null ? station : stored;
                    updateMediaMetadata(
                            target.band,
                            target.frequency,
                            target.name,
                            ""
                    );
                }
            }

            @Override
            public void onPlayFromSearch(String query, Bundle extras) {
                FavoriteStation station = findStationByName(query);
                if (station != null) {
                    queueStation(station);
                }
            }
        }, mainHandler);
        setSessionToken(mediaSession.getSessionToken());
        mediaSession.setMetadata(new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, "Radio+")
                .putString(MediaMetadata.METADATA_KEY_ARTIST, "Autoradio")
                .build());
        mediaSession.setActive(true);
        // Publish our state after activation. This does not prove the ROM
        // routes steering-wheel media buttons to this session.
        updatePlaybackState();
        refreshMediaQueue();
    }

    boolean handleHcnLauncherArrow(String caller, KeyEvent event) {
        // AGAMA 6.1.3 sends a fresh virtual DOWN with time=0 on every tap,
        // and sends UP only when DOWN was refused. A physical press tracker
        // would wait for a release and remember all later taps as duplicates.
        if (stopping || !isVerifiedV7(radio) || !AgamaLauncherControls.isUntimedArrow(event)
                || !AgamaLauncherControls.accepts(caller, event)) return false;
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            SteeringDiagnosticTrace.get().event("launcher", "preset");
            WheelFieldTrace.INSTANCE.line("launcher=untimed-arrow-accepted");
            selectAdjacentStation(event.getKeyCode() == KeyEvent.KEYCODE_MEDIA_NEXT);
        }
        return true;
    }

    private boolean handleMediaKeyEvent(KeyEvent event) {
        if (event == null) {
            return false;
        }
        if (shouldIgnoreRawMediaKeys()) {
            resetRawMediaKeyDecisions();
            return false;
        }
        if (radio == null) {
            // A cold raw-key start must identify the backend BEFORE changing
            // playback state. In particular, a vendor startup STOP is not Pause.
            long epoch = playbackEpoch;
            RadioApiFactory.detect(this, detection -> {
                if (stopping || playbackEpoch != epoch) return;
                if (detection.profile == RadioBackendProfile.UNKNOWN || shouldIgnoreRawMediaKeys()) {
                    resetRawMediaKeyDecisions();
                    return;
                }
                handleResolvedMediaKeyEvent(event);
            });
            return true;
        }
        return handleResolvedMediaKeyEvent(event);
    }

    static boolean shouldIgnoreRawMediaKeys() {
        if (RadioApiFactory.selectedUsesImotor()) return false;
        RadioPlaybackService current = runningInstance;
        return RadioApiFactory.selectedUsesQf() || RadioApiFactory.selectedUsesNwd()
                || RadioApiFactory.selectedUsesConfirmedSource() || RadioApiFactory.selectedUsesReglink()
                || (current != null && (current.radio instanceof NwdRadioApi || current.radio instanceof ConfirmedSourceRadio || current.radio instanceof ReglinkRadioApi
                || (current.boundDetection != null && (current.boundDetection.profile.isNwd()
                        || current.boundDetection.profile.usesConfirmedSource() || current.boundDetection.profile.isReglink()))));
    }

    private void resetRawMediaKeyDecisions() {
        mainHandler.removeCallbacks(pendingShortMediaTask);
        mediaKeyPressTracker.reset();
    }

    private boolean handleResolvedMediaKeyEvent(KeyEvent event) {
        if (shouldIgnoreRawMediaKeys()) {
            resetRawMediaKeyDecisions();
            return false;
        }
        // Called only by the MEDIA_BUTTON intent or MediaSession callback.
        // Window/accessibility input keeps the strict supportsMediaKey filter.
        int keyCode = MediaButtonKeyMapping.commandKeyCode(
                event.getKeyCode(), event.getMetaState());
        SteeringDiagnosticTrace.get().key("handler", event.getKeyCode(),
                event.getAction(), event.getMetaState(), event.getRepeatCount(),
                event.getScanCode(), event.getFlags(), event.getSource(), event.getDownTime(), event.getEventTime());
        Log.i(TAG, "Media button received: raw=" + event.getKeyCode()
                + " meta=" + event.getMetaState() + " command=" + keyCode
                + " action=" + event.getAction() + " repeat=" + event.getRepeatCount());
        if (!supportsMediaKey(keyCode)) {
            SteeringDiagnosticTrace.get().event("handler", "unsupported=" + keyCode);
            return false;
        }
        if (event.isCanceled()) {
            fieldKeyDecision(keyCode, event.getDownTime(), "cancelled");
            SteeringDiagnosticTrace.get().event("handler", "canceled");
            mediaKeyPressTracker.cancel(keyCode, event.getDownTime());
            scheduleShortMediaKey();
            return true;
        }
        if (!mediaKeyEvents.accept(keyCode, event.getAction(), event.getDownTime(),
                event.getEventTime(), event.getRepeatCount())) {
            SteeringDiagnosticTrace.get().event("handler", "duplicate");
            fieldKeyDecision(keyCode, event.getDownTime(), "duplicate-ignored");
            return true;
        }
        Log.i(TAG, "Media key received: code=" + keyCode
                + " action=" + event.getAction()
                + " repeat=" + event.getRepeatCount());
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            boolean longPress = event.isLongPress() || event.getRepeatCount() > 0;
            pinHcnWheelDown(event, keyCode);
            MediaKeyPressTracker.Decision decision = mediaKeyPressTracker.onDown(
                    keyCode, longPress, event.getRepeatCount(),
                    SystemClock.elapsedRealtime(), event.getDownTime());
            handleTrackedMediaDecision(decision);
            scheduleShortMediaKey();
            return true;
        }
        if (event.getAction() != KeyEvent.ACTION_UP) {
            return true;
        }
        handleTrackedMediaDecision(mediaKeyPressTracker.onUp(
                keyCode, SystemClock.elapsedRealtime(), event.getDownTime()));
        scheduleShortMediaKey();
        return true;
    }

    private void scheduleShortMediaKey() {
        if (shouldIgnoreRawMediaKeys()) {
            resetRawMediaKeyDecisions();
            return;
        }
        mainHandler.removeCallbacks(pendingShortMediaTask);
        long delay = mediaKeyPressTracker.nextFallbackDelay(
                SystemClock.elapsedRealtime(), mediaKeyFallbackTimeout());
        if (delay >= 0L) mainHandler.postDelayed(pendingShortMediaTask, delay);
    }

    private static void fieldKeyDecision(int command, long down, String result) {
        WheelFieldTrace trace = WheelFieldTrace.INSTANCE;
        if (trace.active() && (isNextMediaKey(command) || isPreviousMediaKey(command))) {
            trace.line("stroke=" + trace.stroke(down) + " decision=" + result);
        }
    }

    private long mediaKeyFallbackTimeout() {
        return ViewConfiguration.getLongPressTimeout() + MEDIA_LONG_PRESS_GRACE_MS;
    }

    private void handleTrackedMediaDecision(MediaKeyPressTracker.Decision decision) {
        if (shouldIgnoreRawMediaKeys()) {
            resetRawMediaKeyDecisions();
            return;
        }
        if (decision == null || decision.action == MediaKeyPressTracker.Action.NONE) {
            return;
        }
        SteeringDiagnosticTrace.get().event("tracker", decision.action.name() + " code=" + decision.keyCode);
        fieldKeyDecision(decision.keyCode, decision.downTime, decision.action.name());
        if (decision.action == MediaKeyPressTracker.Action.DISPATCH_LONG) {
            // CAN adapters may flag even brief presses as repeats. Media skip
            // always means an adjacent saved station, never a frequency search.
            dispatchShortMediaKey(decision.keyCode, decision.downTime);
            return;
        }
        if (decision.action == MediaKeyPressTracker.Action.DISPATCH_SHORT) {
            dispatchShortMediaKey(decision.keyCode, decision.downTime);
        }
    }

    private void dispatchShortMediaKey(int keyCode, long downTime) {
        SteeringDiagnosticTrace.get().event("command", "code=" + keyCode);
        switch (keyCode) {
            case KeyEvent.KEYCODE_MEDIA_NEXT:
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
            case KEYCODE_JUNSUN_TUNER_NEXT:
            case KEYCODE_JUNSUN_SKIP_NEXT:
                selectAdjacentStation(true, null, null, () -> true, downTime);
                break;
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
            case KeyEvent.KEYCODE_MEDIA_REWIND:
            case KEYCODE_JUNSUN_TUNER_PREVIOUS:
            case KEYCODE_JUNSUN_SKIP_PREVIOUS:
                selectAdjacentStation(false, null, null, () -> true, downTime);
                break;
            case KeyEvent.KEYCODE_MEDIA_PLAY:
                requestPlayback(true);
                break;
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
            case KeyEvent.KEYCODE_MEDIA_STOP:
                pausePlayback();
                break;
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
            case KeyEvent.KEYCODE_HEADSETHOOK:
            case KeyEvent.KEYCODE_VOLUME_MUTE:
                togglePlayback();
                break;
            default:
                return;
        }
    }

    static boolean supportsMediaKey(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_MEDIA_NEXT:
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
            case KEYCODE_JUNSUN_TUNER_NEXT:
            case KEYCODE_JUNSUN_TUNER_PREVIOUS:
            case KEYCODE_JUNSUN_SKIP_NEXT:
            case KEYCODE_JUNSUN_SKIP_PREVIOUS:
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
            case KeyEvent.KEYCODE_MEDIA_REWIND:
            case KeyEvent.KEYCODE_MEDIA_PLAY:
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
            case KeyEvent.KEYCODE_MEDIA_STOP:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
            case KeyEvent.KEYCODE_HEADSETHOOK:
            case KeyEvent.KEYCODE_VOLUME_MUTE:
                return true;
            default:
                return false;
        }
    }

    static boolean isNextMediaKey(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_MEDIA_NEXT
                || keyCode == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD
                || keyCode == KEYCODE_JUNSUN_TUNER_NEXT
                || keyCode == KEYCODE_JUNSUN_SKIP_NEXT;
    }

    static boolean isPreviousMediaKey(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_MEDIA_PREVIOUS
                || keyCode == KeyEvent.KEYCODE_MEDIA_REWIND
                || keyCode == KEYCODE_JUNSUN_TUNER_PREVIOUS
                || keyCode == KEYCODE_JUNSUN_SKIP_PREVIOUS;
    }

    private enum InputGain { FOLLOW_PLAYBACK, DISABLE, PRESERVE }

    private void setPlaybackRequested(boolean requested) {
        setPlaybackRequested(requested, InputGain.FOLLOW_PLAYBACK);
    }

    private void setPlaybackRequested(boolean requested, InputGain gain) {
        playbackRequestRevision++;
        if (requested) {
            pendingNwdPause = null;
            stopAfterNwdPause = false;
            abandonPauseAudioFocus();
        }
        if (playbackRequested != requested) playbackEpoch++;
        playbackRequested = requested;
        audioTrace.playback(requested);
        playbackOwnership.reset(SystemClock.elapsedRealtime());
        if (!requested) {
            hcnWheelHistory = new HcnWheelHistory();
            hcnResumeEpoch.set(-1L);
            cancelRoutingClaim(3);
            mainHandler.removeCallbacks(startupVolumePolicyTask);
            pendingWidgetStation = null;
            pendingRadioCommandName = "";
            pendingRadioCommand = null;
        }
        if (radioVolumeGuard != null && gain != InputGain.PRESERVE) {
            radioVolumeGuard.setActive(requested && gain == InputGain.FOLLOW_PLAYBACK
                    && RadioApiFactory.supportsSeparateAudioFocus(radio));
        }
        updatePlaybackState();
        if (foregroundStarted) {
            refreshNotification();
        }
    }

    private void updatePlaybackState() {
        if (mediaSession == null) {
            return;
        }
        long actions = PlaybackState.ACTION_PLAY
                | PlaybackState.ACTION_PAUSE
                | PlaybackState.ACTION_PLAY_PAUSE
                | PlaybackState.ACTION_STOP
                | PlaybackState.ACTION_SKIP_TO_NEXT
                | PlaybackState.ACTION_SKIP_TO_PREVIOUS
                | PlaybackState.ACTION_SKIP_TO_QUEUE_ITEM
                | PlaybackState.ACTION_FAST_FORWARD
                | PlaybackState.ACTION_REWIND;
        int advertised = advertisedPlaybackState();
        mediaSession.setPlaybackState(new PlaybackState.Builder()
                .setActions(actions)
                .setState(
                        advertised,
                        PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                        advertised == PlaybackState.STATE_PLAYING ? 1f : 0f,
                        SystemClock.elapsedRealtime()
                )
                .build());
    }

    private int advertisedPlaybackState() {
        if (playbackRequested && !hasConfirmedSyuPlayback()) return PlaybackState.STATE_BUFFERING;
        return playbackRequested ? PlaybackState.STATE_PLAYING
                : pendingNwdPause != null ? PlaybackState.STATE_BUFFERING
                : PlaybackState.STATE_PAUSED;
    }

    private void refreshNotification() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.notify(NOTIFICATION_ID, createNotification());
        }
    }

    private void createNotificationChannel() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager == null) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                tr("Radion taustatoisto", "Radio background playback"),
                NotificationManager.IMPORTANCE_LOW
        );
        channel.setDescription(tr(
                "Pitää autoradion äänen käynnissä sovelluksen taustalla",
                "Keeps the car radio playing while the app is in the background"
        ));
        channel.setSound(null, null);
        manager.createNotificationChannel(channel);
    }

    private Notification createNotification() {
        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent open = PendingIntent.getActivity(
                this,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        Notification.Builder builder = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_radio)
                .setContentTitle(publishedMediaName.isEmpty()
                        ? "Radio+"
                        : publishedMediaName)
                .setContentText(notificationSubtitle())
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_TRANSPORT)
                .addAction(notificationAction(
                        R.drawable.ic_previous,
                        tr("Edellinen asema", "Previous station"),
                        ACTION_MEDIA_PREVIOUS,
                        10
                ))
                .addAction(notificationAction(
                        playbackRequested ? R.drawable.ic_pause : R.drawable.ic_play,
                        playbackRequested
                                ? tr("Tauko", "Pause")
                                : tr("Toista", "Play"),
                        ACTION_MEDIA_TOGGLE,
                        11
                ))
                .addAction(notificationAction(
                        R.drawable.ic_next,
                        tr("Seuraava asema", "Next station"),
                        ACTION_MEDIA_NEXT,
                        12
                ))
                .addAction(notificationAction(
                        R.drawable.ic_radio,
                        tr("Lopeta", "Stop"),
                        ACTION_STOP,
                        13
                ));
        if (mediaSession != null) {
            builder.setStyle(new Notification.MediaStyle()
                    .setMediaSession(mediaSession.getSessionToken())
                    .setShowActionsInCompactView(0, 1, 2));
        }
        return builder.build();
    }

    private String tr(String finnish, String english) {
        return AppLanguage.text(this, finnish, english);
    }

    private String notificationSubtitle() {
        if (!publishedRadioText.isEmpty()) {
            return publishedRadioText;
        }
        boolean halfSteps = RadioApiFactory.readsHalfSteps(radio);
        if (FrequencyRules.isValidReadback(publishedMediaBand, publishedMediaFrequency, halfSteps)) {
            if (!FrequencyRules.isFm(publishedMediaBand)) {
                return String.format(
                        Locale.US,
                        "AM - %d kHz",
                        publishedMediaFrequency
                );
            }
            if (halfSteps) return "FM - " + FavoriteStation.formatFmFrequency(publishedMediaFrequency) + " MHz";
            return String.format(
                    Locale.US,
                    "FM - %.1f MHz",
                    publishedMediaFrequency / 100f
            );
        }
        return playbackRequested
                ? tr("Radio soi taustalla", "Radio is playing in the background")
                : tr("Radio on tauolla", "Radio is paused");
    }

    private Notification.Action notificationAction(
            int icon,
            String title,
            String action,
            int requestCode
    ) {
        Intent intent = new Intent(this, RadioPlaybackService.class);
        intent.setAction(action);
        PendingIntent pendingIntent = PendingIntent.getService(
                this,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        return new Notification.Action.Builder(icon, title, pendingIntent).build();
    }

    private interface RadioCommand {
        void run(IRadioServiceAPI service, long epoch) throws RemoteException;
    }
}
