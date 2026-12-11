package fi.radioplus.app;

import android.os.SystemClock;
import android.view.KeyEvent;
import java.util.ArrayDeque;
import java.util.List;
import java.util.function.LongSupplier;

/** Separate from the raw-key dialog: this trace may remain armed over other windows.
 * Only navigation keys cross its input boundary; never retain raw key data, station
 * objects, controller identities, user text, or absolute timestamps. */
final class WheelFieldTrace {
    static final WheelFieldTrace INSTANCE = new WheelFieldTrace(SystemClock::elapsedRealtime);
    static final int LIMIT = 256;
    enum Input { WINDOW, ACCESSIBILITY, RECEIVER, MEDIA_SESSION, SERVICE }
    private final LongSupplier clock;
    private final ArrayDeque<String> lines = new ArrayDeque<>();
    private long started, uptimeBase;
    private int dropped, inputs;
    private String state = "not-started";

    WheelFieldTrace(LongSupplier clock) { this.clock = clock; }

    synchronized void begin(long uptime) {
        started = clock.getAsLong();
        uptimeBase = uptime;
        dropped = inputs = 0;
        lines.clear();
        state = "recording";
    }

    synchronized boolean active() {
        if ("recording".equals(state) && clock.getAsLong() - started >= 60_000L) state = "expired";
        return "recording".equals(state);
    }

    synchronized void stop() { if (active()) state = "stopped"; }

    // A stroke tag is the DOWN timestamp relative to capture start, not a count of
    // physical presses. Equal tags help join one stroke across callbacks.
    synchronized String stroke(long downTime) {
        return downTime <= 0 ? "untimed" : downTime < uptimeBase ? "before-test" : Long.toString(downTime - uptimeBase);
    }

    void input(Input path, KeyEvent key) {
        if (key == null || !active()) return;
        int code = key.getKeyCode();
        if (path == Input.MEDIA_SESSION || path == Input.RECEIVER || path == Input.SERVICE)
            code = MediaButtonKeyMapping.commandKeyCode(code, key.getMetaState());
        input(path, code, key.getAction(), key.getRepeatCount(), key.getDownTime());
    }

    synchronized void input(Input path, int command, int action, int repeat, long down) {
        if (!active()) return;
        boolean next = RadioPlaybackService.isNextMediaKey(command);
        if ((!next && !RadioPlaybackService.isPreviousMediaKey(command))
                || (action != KeyEvent.ACTION_DOWN && action != KeyEvent.ACTION_UP)) return;
        inputs++;
        line("input=" + path + " dir=" + (next ? "next" : "prev") + " edge="
                + (action == KeyEvent.ACTION_DOWN ? "down" : "up") + " repeat=" + repeat + " stroke=" + stroke(down));
    }

    /** Fixed internal labels and counts only. No raw Intents, exception messages or station names. */
    synchronized void line(String technical) {
        if (!active()) return;
        if (lines.size() == LIMIT) { lines.removeFirst(); dropped++; }
        lines.addLast("+" + (clock.getAsLong() - started) + "ms " + technical);
    }

    static int slot(List<FavoriteStation> list, int band, int frequency) {
        for (int i = 0; i < list.size(); i++) {
            FavoriteStation s = list.get(i);
            if (s.band == band && s.frequency == frequency) return i + 1;
        }
        return 0;
    }

    synchronized String report() {
        active();
        if ("not-started".equals(state)) return "";
        StringBuilder out = new StringBuilder("\n--- Optional 60 s wheel test (current RAM capture) ---\n")
                .append("state=").append(state).append(" input_path_events=").append(inputs)
                .append(" dropped=").append(dropped).append('\n')
                .append("Slots are 1-based; 0=not in list. Input edges/paths are not a physical press count. ")
                .append("Tuner changes alone do not identify a key or its owner.\n");
        if (inputs == 0) out.append("Radio+ observed no Next/Previous key edges in this capture; the system target is unknown.\n");
        for (String line : lines) out.append(line).append('\n');
        return out.toString();
    }
}
