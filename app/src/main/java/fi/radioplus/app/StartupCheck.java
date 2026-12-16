package fi.radioplus.app;

import android.os.Handler;
import java.util.Timer;
import java.util.TimerTask;
import java.util.function.Consumer;
import static fi.radioplus.app.SupportTestLog.Event;

/** Two bounded UI probes. Neither probe queries the tuner or restarts the activity. */
final class StartupCheck {
    private final Consumer<Event> output;
    private Timer timer;
    private int reached;
    private boolean closed;

    StartupCheck(Consumer<Event> output) { this.output = output; }

    static StartupCheck start(Handler main) {
        StartupCheck check = new StartupCheck(SupportTestLog::event);
        // Keep only the check, not an Activity, on the watchdog thread.
        check.timer = new Timer("RadioStartup", true);
        check.schedule(main, 1);
        check.schedule(main, 5);
        return check;
    }

    private void schedule(Handler main, int seconds) {
        main.postDelayed(() -> onMain(seconds), seconds * 1000L);
        timer.schedule(new TimerTask() {
            @Override public void run() { onDeadline(seconds); }
        }, seconds * 1000L + 1500L);
    }

    synchronized void onMain(int seconds) {
        if (closed || reached >= seconds) return;
        reached = seconds;
        output.accept(seconds == 1 ? Event.UI_1S : Event.UI_5S);
        if (seconds == 5) close();
    }

    synchronized void onDeadline(int seconds) {
        if (!closed && reached < seconds) {
            output.accept(seconds == 1 ? Event.UI_1S_LATE : Event.UI_5S_LATE);
        }
        // A late main callback can still record recovery after the last deadline.
        if (seconds == 5 && timer != null) timer.cancel();
    }

    synchronized void close() {
        closed = true;
        if (timer != null) timer.cancel();
    }
}
