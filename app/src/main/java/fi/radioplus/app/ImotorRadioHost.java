package fi.radioplus.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Parcel;
import java.util.function.IntConsumer;

/** Android media focus and media-key registration for the tuner that system_server plays. */
final class ImotorRadioHost implements ImotorRadioApi.Host {
    private static final String AUDIO_DESCRIPTOR = "com.imotor.framework.media.IIMAudioService";
    private static final int TOP_FOCUS_PACKAGE = 103;
    // Vendor USAGE_RADIO. The firmware uses it only for the captured tuner signal.
    private static final int USAGE_RADIO = 18;
    private final Context app;
    private final AudioManager audio;
    private final SharedPreferences saved;
    private final HandlerThread thread = new HandlerThread("ImotorFocus");
    private final Handler handler;
    private Focus focus;
    private AudioTrack keys;

    ImotorRadioHost(Context app) {
        this.app = app;
        audio = app.getSystemService(AudioManager.class);
        saved = app.getSharedPreferences("imotor_radio", Context.MODE_PRIVATE);
        thread.start();
        handler = new Handler(thread.getLooper());
    }

    private final class Focus implements AudioManager.OnAudioFocusChangeListener {
        final long session;
        final IntConsumer changes;
        final AudioFocusRequest request;

        Focus(long session, IntConsumer changes) {
            this.session = session;
            this.changes = changes;
            request = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setWillPauseWhenDucked(false)
                    .setOnAudioFocusChangeListener(this, handler).build();
        }

        @Override public void onAudioFocusChange(int change) {
            synchronized (ImotorRadioHost.this) { if (focus != this) return; }
            changes.accept(change);
        }
    }

    @Override public synchronized boolean requestFocus(long session, Runnable granted, IntConsumer changes) {
        Focus next = new Focus(session, changes);
        Focus previous = focus;
        focus = next;
        boolean accepted = false;
        try { accepted = audio.requestAudioFocus(next.request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED; }
        catch (RuntimeException unavailable) { /* The caller reports the rejected Play. */ }
        if (!accepted) {
            focus = previous;
            return false;
        }
        granted.run();
        if (previous != null) abandon(previous);
        // Like the factory app, register silent media playback. Android sends
        // Next and Previous to the app that most recently started a track.
        ForegroundFmKeyTrack.close(keys);
        keys = ForegroundFmKeyTrack.openForMedia();
        return true;
    }

    @Override public synchronized void abandonFocus(long session) {
        if (focus != null && focus.session == session) release();
    }

    private synchronized void release() {
        ForegroundFmKeyTrack.close(keys);
        keys = null;
        Focus previous = focus;
        focus = null;
        if (previous != null) abandon(previous);
    }

    private void abandon(Focus old) {
        try { audio.abandonAudioFocusRequest(old.request); }
        catch (RuntimeException ignored) { }
    }

    @Override public boolean tunerAudible() {
        try {
            for (AudioPlaybackConfiguration playing : audio.getActivePlaybackConfigurations()) {
                if (playing.getAudioAttributes().getUsage() == USAGE_RADIO) return true;
            }
        } catch (RuntimeException unavailable) { /* Not evidence of sound. */ }
        return false;
    }

    @Override public String focusOwner() {
        IBinder service = ImotorBridgeService.systemService("im_audio_service", AUDIO_DESCRIPTOR);
        if (service == null) return null;
        Parcel data = Parcel.obtain(), reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(AUDIO_DESCRIPTOR);
            if (!service.transact(TOP_FOCUS_PACKAGE, data, reply, 0)) return null;
            reply.readException();
            String owner = reply.readString();
            return owner == null ? "" : owner;
        } catch (android.os.RemoteException | RuntimeException unavailable) {
            return null;
        } finally { reply.recycle(); data.recycle(); }
    }

    @Override public String packageName() { return app.getPackageName(); }
    @Override public void post(Runnable task, long delayMs) { handler.postDelayed(task, delayMs); }
    @Override public boolean leftPlaying() { return saved.getBoolean("playing", false); }
    @Override public void rememberPlaying(boolean playing) {
        if (leftPlaying() != playing) saved.edit().putBoolean("playing", playing).commit();
    }

    @Override public void close() {
        release();
        thread.quitSafely();
    }
}
