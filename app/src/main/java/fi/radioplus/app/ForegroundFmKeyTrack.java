package fi.radioplus.app;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

/** Represents a user-selected, audible analog FM source to Android's media-key router.
 * The samples are all zero. It never requests focus, changes volume or selects a source.
 * Owned by RadioPlaybackService only for the lifetime of a confirmed foreground FM claim. */
final class ForegroundFmKeyTrack {
    private ForegroundFmKeyTrack() {}

    static AudioTrack open() { return open(MediaKeyRoutingPulse.routingAttributes(true)); }

    static AudioTrack openForMedia() { return open(MediaKeyRoutingPulse.routingAttributes(false)); }

    private static AudioTrack open(AudioAttributes attributes) {
        AudioTrack track = null;
        try {
            int frames = 4800;
            track = new AudioTrack.Builder()
                    .setAudioAttributes(attributes)
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(48000)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                    .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(frames * 2).build();
            if (track.write(new short[frames], 0, frames) == frames
                    && track.setLoopPoints(0, frames, -1) == AudioTrack.SUCCESS) {
                track.play();
                if (track.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) return track;
            }
        } catch (RuntimeException | LinkageError ignored) { }
        close(track);
        return null;
    }

    static void close(AudioTrack track) {
        if (track != null) {
            try { track.release(); } catch (RuntimeException | LinkageError ignored) { }
        }
    }
}
