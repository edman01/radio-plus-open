package fi.radioplus.app;

import android.app.Instrumentation;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.RemoteException;
import androidx.test.platform.app.InstrumentationRegistry;
import fi.radioplus.app.SyuRadioInteropTest.Toolkit;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.junit.Test;
import static org.junit.Assert.*;

/** Exercise the real playback service and Android MediaSession against controlled FM replies. */
public class SyuPlaybackTest {
    private static final Instrumentation INST = InstrumentationRegistry.getInstrumentation();

    private static final class Host implements SyuRadioApi.Host {
        boolean connected = true, granted = true;
        public boolean prepare(BooleanSupplier current) { return connected; }
        public void focusMcu(BooleanSupplier current, boolean selected) {}
        public boolean mcuFocusReady() { return granted; }
        public void sourceLeft() {}
        public void close() {}
    }

    private static final class Playback implements AutoCloseable {
        RadioPlaybackService service;
        MediaSession session;
        final SyuRadioApi api;
        Playback(Toolkit t, int type, Host host) throws Exception {
            api = new SyuRadioApi(t, () -> type, type, 120, host);
            INST.runOnMainSync(() -> {
                service = new RadioPlaybackService();
                try {
                    Method attach = android.content.ContextWrapper.class.getDeclaredMethod(
                            "attachBaseContext", android.content.Context.class);
                    attach.setAccessible(true);
                    attach.invoke(service, INST.getTargetContext());
                } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
                session = new MediaSession(service, "SYU test");
                field("mediaSession", session);
                field("radio", api);
                field("bound", true);
                field("favoriteStore", new FavoriteStore(service));
                field("stationStore", new StationStore(service));
                field("stationNavigationStore", new StationNavigationStore(service));
            });
        }
        Object field(String name, Object... value) {
            try {
                Field f = RadioPlaybackService.class.getDeclaredField(name);
                f.setAccessible(true);
                if (value.length > 0) f.set(service, value[0]);
                return f.get(service);
            } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        }
        void run(String name, Class<?>[] types, Object... args) throws Exception {
            INST.runOnMainSync(() -> {
                try {
                    Method m = RadioPlaybackService.class.getDeclaredMethod(name, types);
                    m.setAccessible(true);
                    m.invoke(service, args);
                } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
            });
            for (int i = 0; i < 2; i++) {
                ((ExecutorService) field("executor")).submit(() -> {}).get(4, TimeUnit.SECONDS);
                INST.waitForIdleSync();
            }
        }
        void play() throws Exception { run("requestPlayback", new Class<?>[]{boolean.class}, true); }
        void select(int khz) throws Exception {
            run("queueStation", new Class<?>[]{FavoriteStation.class}, new FavoriteStation(0, khz, "FM"));
        }
        void state(boolean playing) {
            assertEquals(playing, api.playbackReady());
            assertEquals(playing, field("playbackRequested"));
            assertEquals(playing, field("oemRouteActive"));
            assertEquals(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED,
                    session.getController().getPlaybackState().getState());
        }
        @Override public void close() {
            INST.runOnMainSync(() -> {
                ((Handler) field("mainHandler")).removeCallbacksAndMessages(null);
                session.release();
            });
            ((ExecutorService) field("executor")).shutdownNow();
            api.close();
        }
    }

    @Test public void delayedOrStaleFrequencyNeverMarksPlayingAndNewPresetRecovers() throws Exception {
        for (int type : new int[]{3, 4}) {
            Toolkit t = new Toolkit();
            t.main.data[0] = 0;
            try (Playback p = new Playback(t, type, new Host())) {
                p.play();
                p.state(false);
                p.select(98100);
                p.state(false);
                assertTrue(t.radio.commands.isEmpty());
                p.select(94700);
                p.state(true);
                assertEquals(94700, p.api.getCurrentFreq());
                assertEquals(1, t.radio.commands.size());
                assertEquals(1, t.main.commands.size());
            }
        }
    }

    @Test public void selectedSourceAndFailedHostCannotAdvertiseSilenceAsPlaying() throws Exception {
        for (int frequency : new int[]{0, 9810}) {
            Toolkit t = new Toolkit();
            t.radio.data[1] = frequency;
            Host host = new Host();
            host.connected = false;
            try (Playback p = new Playback(t, 3, host)) {
                p.play();
                p.state(false);
                assertTrue(t.main.commands.isEmpty());
                assertTrue(t.radio.commands.isEmpty());
                if (frequency != 0) {
                    p.select(91300);
                    p.state(true);
                }
            }
        }
    }

    @Test public void noFrequencyTimeoutSettlesAsPausedAndCanRecover() throws Exception {
        Toolkit t = new Toolkit();
        t.main.data[0] = 0;
        t.radio.data[1] = 0;
        try (Playback p = new Playback(t, 4, new Host())) {
            p.play();
            p.state(false);
            t.radio.publish(1, 9800);
            p.play();
            p.state(true);
        }
    }

    @Test public void cachedPowerIsNotALiveTransition() throws Exception {
        Toolkit t = new Toolkit();
        t.main.data[0] = 0;
        t.radio.data[27] = 1;
        try (Playback p = new Playback(t, 4, new Host())) {
            p.play();
            p.state(false);
            t.radio.publish(27, 0);
            t.radio.publish(27, 1);
            p.play();
            p.state(true);
            t.radio.publish(27, 0);
            p.run("reconcilePlaybackOwnership", new Class<?>[0]);
            p.state(false);
            assertTrue(t.radio.commands.isEmpty());
        }
    }

    @Test public void mcuFocusRefusalAndPermanentLossNeverReportPlaying() throws Exception {
        Toolkit t = new Toolkit();
        t.main.data[0] = 0;
        Host host = new Host();
        host.granted = false;
        try (Playback p = new Playback(t, 1, host)) {
            p.play();
            p.state(false);
            host.granted = true;
            p.play();
            p.state(true);
            host.granted = false;
            p.run("reconcilePlaybackOwnership", new Class<?>[0]);
            p.state(false);
            assertEquals(1, t.main.commands.size());
        }
    }
}
