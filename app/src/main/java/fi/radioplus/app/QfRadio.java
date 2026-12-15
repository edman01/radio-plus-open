package fi.radioplus.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * FM remote for the inspected QF factory activity. It owns audio and the tuner.
 * The receiver stays registered across Home because the factory app broadcasts
 * its dial on pause, before Radio+ is necessarily back in the foreground.
 */
final class QfRadio extends BroadcastReceiver {
    static final String STATUS = "com.qf.radio.update_action";
    static final String STATION = "/customize/radio/station";
    static final long TIMEOUT_MS = 3500;
    private static final long SESSION_MS = 5 * 60_000L;

    interface Listener {
        void onFrequency(int khz);
        void onUnavailable(boolean timeout);
    }

    private final Context app;
    private final Listener listener;
    private final Consumer<RadioApiFactory.DetectionCallback> inspect;
    private final Handler main = new Handler(Looper.getMainLooper());
    // A sender permission, not a permission requested by Radio+. The inspected
    // system radio declares it. Ordinary third-party broadcasts must not update the dial.
    private static final String SENDER_PERMISSION = "android.permission.MODIFY_AUDIO_ROUTING";
    private boolean registered;
    private boolean sent;
    private boolean foreground;
    private int frequency = -1;
    private long observedAt;
    private String savedName = "";
    private int pending = -1;
    private int bank = -1;
    private FmSeekScan scan;
    private IntConsumer seekResult;
    private int candidate = -1;
    private Intent candidateStatus;
    private final Runnable settled = () -> {
        if (scan != null && scan.getAsBoolean() && candidateStatus != null) {
            accept(candidate, candidateStatus);
        }
    };
    private int generation;
    private final Runnable timeout = () -> reset(true);

    QfRadio(Context context, Listener listener) {
        this(context.getApplicationContext(), listener,
                callback -> RadioApiFactory.detect(context.getApplicationContext(), callback));
    }

    QfRadio(Context application, Listener listener, Consumer<RadioApiFactory.DetectionCallback> inspect) {
        this.app = application;
        this.listener = listener;
        this.inspect = inspect;
    }

    static boolean verified(RadioApiFactory.Detection d) {
        return BuildConfig.QF_TEST && d != null && d.profile == RadioBackendProfile.QF_EXT
                && RadioBackendProfile.QF_PACKAGE.equals(d.stockPackage)
                && RadioBackendProfile.QF_SHA256.equals(d.sha256);
    }

    void start() {
        foreground = true;
        if (!registered) {
            IntentFilter filter = new IntentFilter(STATUS);
            try {
                int flags = Build.VERSION.SDK_INT >= 33 ? Context.RECEIVER_EXPORTED : 0;
                app.registerReceiver(this, filter, SENDER_PERMISSION, main, flags);
                registered = true;
            } catch (RuntimeException unavailable) {
                reset(false);
                return;
            }
        }
        // The radio reports changes, not periodic heartbeats. Expire an old
        // snapshot only on return, never in the middle of a listening session.
        if (frequency >= 0 && SystemClock.elapsedRealtime() - observedAt < SESSION_MS) {
            listener.onFrequency(frequency);
        } else {
            reset(false);
        }
    }

    void stop() {
        foreground = false;
        // A trip to Maps need not interrupt the radio. An unfinished request,
        // however, must never be retried or considered confirmed on resume.
        if (pending >= 0) reset(false);
    }

    void close() {
        stop();
        if (registered) app.unregisterReceiver(this);
        registered = false;
    }

    private void reset(boolean timedOut) {
        ++generation;
        main.removeCallbacks(timeout);
        sent = false;
        clearSeek();
        bank = frequency = pending = -1;
        savedName = "";
        if (timedOut) SupportTestLog.problem(SupportTestLog.Problem.TUNE_UNCONFIRMED);
        if (foreground) listener.onUnavailable(timedOut);
    }

    static int readStatus(Intent intent) {
        if (intent == null || !STATUS.equals(intent.getAction())) return -1;
        try {
            return QfTuning.decode(intent.getIntExtra(STATUS + "_band_key", -1),
                    intent.getIntExtra(STATUS + "_freq_key", -1),
                    intent.getBooleanExtra(STATUS + "_searching_key", true));
        } catch (RuntimeException invalid) {
            return -1;
        }
    }

    private static boolean isFmSearchUpdate(Intent intent) {
        try {
            return intent.getBooleanExtra(STATUS + "_searching_key", false)
                    && QfTuning.decode(intent.getIntExtra(STATUS + "_band_key", -1),
                            intent.getIntExtra(STATUS + "_freq_key", -1), false) >= 0;
        } catch (RuntimeException invalid) {
            return false;
        }
    }

    @Override public void onReceive(Context context, Intent intent) {
        if (!registered || intent == null || !STATUS.equals(intent.getAction())) return;
        // Never interpret external status as a command, RDS, or proof of speaker audio.
        int khz = readStatus(intent);
        if (khz < 0) {
            // A transient FM scan cannot confirm a request or extend its deadline.
            if (sent && isFmSearchUpdate(intent)) {
                if (scan != null && bank != intent.getIntExtra(STATUS + "_band_key", -1)) {
                    reset(false);
                    return;
                }
                clearCandidate();
                return;
            }
            reset(false);
            return;
        }
        if (scan != null) {
            if (bank != intent.getIntExtra(STATUS + "_band_key", -1)) {
                reset(false);
                return;
            }
            if (!sent || !scan.getAsBoolean() || khz == pending) {
                clearCandidate();
                return;
            }
            if (candidate != khz) {
                clearCandidate();
                candidate = khz;
                candidateStatus = intent;
                main.postDelayed(settled, FmSeekScan.SETTLE_MS);
            }
            return;
        }
        if (pending >= 0) {
            if (!sent || khz != pending) return;
            SupportTestLog.event(SupportTestLog.Event.TUNE_CONFIRMED, 0, khz);
        }
        accept(khz, intent);
    }

    private void accept(int khz, Intent intent) {
        IntConsumer done = seekResult;
        clearSeek();
        sent = false;
        main.removeCallbacks(timeout);
        pending = -1;
        bank = intent.getIntExtra(STATUS + "_band_key", -1);
        frequency = khz;
        try {
            // This is the factory app's user-editable label, not live RDS.
            savedName = RadioMetadataReader.clean(intent.getStringExtra(STATUS + "_name_key"));
            if (savedName.codePointCount(0, savedName.length()) > 64) savedName = "";
        } catch (RuntimeException invalidName) {
            savedName = "";
        }
        observedAt = SystemClock.elapsedRealtime();
        if (foreground) listener.onFrequency(frequency);
        if (foreground && done != null) done.accept(khz);
    }

    private void clearCandidate() {
        main.removeCallbacks(settled);
        candidate = -1;
        candidateStatus = null;
    }

    private void clearSeek() {
        clearCandidate();
        scan = null;
        seekResult = null;
    }

    void cancelSeek() {
        if (scan == null) return;
        ++generation;
        main.removeCallbacks(timeout);
        clearSeek();
        pending = -1;
        sent = false;
    }

    static Intent seekIntent() {
        return new Intent("/customize/radio/seek_up").setPackage(RadioBackendProfile.QF_PACKAGE)
                .addFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY);
    }

    boolean seekNext(FmSeekScan sweep, IntConsumer done) {
        if (!foreground || !registered || isTuning() || !sweep.getAsBoolean()
                || frequency != sweep.from() || !FrequencyRules.isFm(bank)) return false;
        scan = sweep;
        seekResult = done;
        return issue(seekIntent(), frequency);
    }

    String nameAt(int khz) {
        return frequency == khz ? savedName : "";
    }

    static Intent stationIntent(int band, int khz) {
        String mhz = QfTuning.encode(band, khz);
        if (mhz == null) return null;
        return new Intent(STATION).setPackage(RadioBackendProfile.QF_PACKAGE)
                .addFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY)
                .putExtra(STATUS + "_key", mhz);
    }

    boolean isTuning() {
        return pending >= 0;
    }

    // Only navigation follows the last tap. Labels and storage use confirmed reports.
    int navigationFrequency() {
        return isTuning() ? pending : frequency;
    }

    boolean tune(int band, int khz) {
        Intent request = stationIntent(band, khz);
        if (request == null || !foreground || scan != null) return false;
        if (!registered || frequency < 0) {
            reset(true);
            return false;
        }
        if (pending == khz) return true;
        if (!isTuning() && frequency == khz) {
            listener.onFrequency(khz);
            return true;
        }
        return issue(request, khz);
    }

    private boolean issue(Intent request, int khz) {
        int id = ++generation;
        sent = false;
        pending = khz;
        main.removeCallbacks(timeout);
        main.postDelayed(timeout, scan == null ? TIMEOUT_MS : FmSeekScan.SEEK_TIMEOUT_MS);
        inspect.accept(d -> {
            if (!foreground || generation != id || pending != khz) return;
            if (scan != null && !scan.getAsBoolean()) {
                reset(false);
                return;
            }
            if (!verified(d) || !registered || frequency < 0) {
                reset(true);
                return;
            }
            try {
                if (scan == null) SupportTestLog.event(SupportTestLog.Event.TUNE_REQUEST, 0, khz);
                sent = true;
                app.sendBroadcast(request);
            } catch (RuntimeException unavailable) {
                reset(true);
            }
        });
        return true;
    }
}
