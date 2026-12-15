package fi.radioplus.app;

import android.app.Instrumentation;
import android.content.Context;
import android.content.ContextWrapper;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Handler;
import androidx.test.platform.app.InstrumentationRegistry;
import fi.radioplus.app.SyuRadioInteropTest.Toolkit;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import static org.junit.Assert.*;

/** A favorite is tuned by playback, but the foreground client polls the shared SYU endpoint. */
public class SyuSavedRecoveryTest {
    private static final Instrumentation INST = InstrumentationRegistry.getInstrumentation();

    private static final class Screen implements RadioServiceClient.Listener {
        int offers, frequency;
        SyuFactoryTune offer;
        @Override public void onSyuFactoryTune(SyuFactoryTune value) { offers++; offer = value; }
        @Override public void onStateChanged(RadioServiceClient.RadioState state) { frequency = state.frequency; }
        @Override public void onConnectionChanged(boolean connected, String message) {}
        @Override public void onRadioError(String message) { fail(message); }
    }

    private static Object field(Object owner, String name, Object... value) {
        try {
            Field f = owner.getClass().getDeclaredField(name);
            f.setAccessible(true);
            if (value.length > 0) f.set(owner, value[0]);
            return f.get(owner);
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    private static void select(RadioPlaybackService service, int khz) throws Exception {
        Method queue = RadioPlaybackService.class.getDeclaredMethod(
                "queueStation", FavoriteStation.class, boolean.class, Boolean.class);
        queue.setAccessible(true);
        INST.runOnMainSync(() -> {
            try { queue.invoke(service, new FavoriteStation(0, khz, "Favorite"), true, Boolean.TRUE); }
            catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        });
        // Drain the command, its main-thread settlement, and any resulting metadata work.
        for (int i = 0; i < 2; i++) {
            ((ExecutorService) field(service, "executor")).submit(() -> {}).get(4, TimeUnit.SECONDS);
            INST.waitForIdleSync();
        }
        assertNull(field(service, "pendingWidgetStation"));
    }

    @Test public void lostFavoriteReachesUiOnceAndASecondFavoriteRecoversWithoutReplay() throws Exception {
        Method poll = RadioServiceClient.class.getDeclaredMethod("pollNow");
        poll.setAccessible(true);
        for (int type : new int[]{3, 4}) {
            Toolkit t = new Toolkit();
            t.type = type;
            t.radio.drop = true;
            SyuRadioApi api = new SyuRadioApi(t, () -> type, type, 120);
            Screen screen = new Screen();
            RadioServiceClient client = new RadioServiceClient(INST.getTargetContext(), screen);
            field(client, "service", api);
            RadioPlaybackService[] holder = new RadioPlaybackService[1];
            INST.runOnMainSync(() -> {
                RadioPlaybackService service = holder[0] = new RadioPlaybackService();
                try {
                    Method attach = ContextWrapper.class.getDeclaredMethod("attachBaseContext", Context.class);
                    attach.setAccessible(true);
                    attach.invoke(service, INST.getTargetContext());
                } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
                field(service, "mediaSession", new MediaSession(service, "SYU favorite recovery"));
                field(service, "radio", api);
                field(service, "bound", true);
                field(service, "favoriteStore", new FavoriteStore(service));
                field(service, "stationStore", new StationStore(service));
                field(service, "stationNavigationStore", new StationNavigationStore(service));
            });
            RadioPlaybackService service = holder[0];
            MediaSession session = (MediaSession) field(service, "mediaSession");
            try {
                select(service, 95_700);
                poll.invoke(client);
                poll.invoke(client);
                INST.waitForIdleSync();
                assertEquals(1, screen.offers);
                assertEquals(0, screen.offer.band);
                assertEquals(95_700, screen.offer.khz);
                assertEquals(98_100, screen.frequency);
                assertEquals(PlaybackState.STATE_PAUSED, session.getController().getPlaybackState().getState());
                assertEquals(Arrays.asList("13[1, 9570]"), t.radio.commands);

                // A late factory reply must invalidate the already displayed handoff.
                t.radio.publish(1, 9570);
                assertFalse(api.confirmHandoff(screen.offer));
                assertFalse(api.consumeOffer(screen.offer));
                t.radio.drop = false;
                select(service, 101_700);
                poll.invoke(client);
                INST.waitForIdleSync();
                assertEquals(1, screen.offers);
                assertEquals(101_700, screen.frequency);
                assertEquals(PlaybackState.STATE_PLAYING, session.getController().getPlaybackState().getState());
                assertEquals(Arrays.asList("13[1, 9570]", "13[1, 10170]"), t.radio.commands);
                assertTrue(t.main.commands.isEmpty());
            } finally {
                INST.runOnMainSync(() -> {
                    client.close();
                    ((Handler) field(service, "mainHandler")).removeCallbacksAndMessages(null);
                    session.release();
                });
                ((ExecutorService) field(service, "executor")).shutdownNow();
                api.close();
            }
        }
    }
}
