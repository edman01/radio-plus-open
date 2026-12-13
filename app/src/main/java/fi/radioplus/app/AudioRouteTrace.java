package fi.radioplus.app;

import java.util.function.Consumer;

/** Changes in already available tuner observations. No additional device reads. */
final class AudioRouteTrace {
    private final Consumer<String> output;
    private boolean playing;
    private long disconnectedAt = -1;
    private long mutedAt = -1;
    private long otherAt = -1;
    private int last = -1;

    AudioRouteTrace(Consumer<String> output) { this.output = output; }

    synchronized void playback(boolean requested) {
        if (playing == requested) return;
        playing = requested;
        disconnectedAt = -1;
        resetObservations();
        output.accept(requested ? "PLAY_REQUESTED" : "PLAY_ENDED");
    }

    synchronized void connection(long now, boolean connected) {
        if (!playing) return;
        if (!connected && disconnectedAt < 0) {
            disconnectedAt = now;
            resetObservations();
            output.accept("SERVICE_LOST");
        } else if (connected && disconnectedAt >= 0) {
            output.accept("SERVICE_RECONNECTED afterMs=" + (now - disconnectedAt));
            disconnectedAt = -1;
        }
    }

    synchronized void observe(long now, boolean sourceKnown, boolean radio, boolean muteKnown, boolean muted) {
        if (!playing || disconnectedAt >= 0) return;
        int source = !sourceKnown ? 0 : radio ? 1 : 2;
        int mute = !muteKnown ? 0 : muted ? 2 : 1;
        int state = source * 3 + mute;
        if (state == last) return;
        last = state;
        String change = "ROUTE source=" + (source == 0 ? "unknown" : radio ? "radio" : "other")
                + " mute=" + (mute == 0 ? "unknown" : muted ? "on" : "off");
        // Unknown ends the interval without inferring recovery. These are sample
        // intervals, not a measurement of silence at the speakers.
        if (mute == 1 && mutedAt >= 0) change += " muteSampleGapMs=" + (now - mutedAt);
        if (source == 1 && otherAt >= 0) change += " sourceSampleGapMs=" + (now - otherAt);
        if (mute != 2) mutedAt = -1;
        else if (mutedAt < 0) mutedAt = now;
        if (source != 2) otherAt = -1;
        else if (otherAt < 0) otherAt = now;
        output.accept(change);
    }

    private void resetObservations() {
        last = -1;
        mutedAt = -1;
        otherAt = -1;
    }
}
