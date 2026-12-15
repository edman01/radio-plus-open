package fi.radioplus.app;

import android.app.Instrumentation;
import android.os.RemoteException;
import androidx.test.platform.app.InstrumentationRegistry;
import fi.radioplus.app.SyuRadioInteropTest.Toolkit;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import org.junit.Test;
import static org.junit.Assert.*;

public final class SyuFmReadbackTest {
    private static final class Screen implements RadioServiceClient.Listener {
        volatile RadioServiceClient.RadioState latest;
        volatile String error;
        @Override public void onConnectionChanged(boolean connected, String message) { }
        @Override public void onRadioError(String message) { error = message; }
        @Override public void onStateChanged(RadioServiceClient.RadioState state) { latest = state; }
    }

    @Test public void initialHalfStepDeliversFrequencyAndRdsWithoutWriting() throws Exception {
        Instrumentation inst = InstrumentationRegistry.getInstrumentation();
        Field service = RadioServiceClient.class.getDeclaredField("service");
        service.setAccessible(true);
        Method poll = RadioServiceClient.class.getDeclaredMethod("pollNow");
        poll.setAccessible(true);
        for (int type : new int[]{1, 3, 4}) {
            Toolkit t = new Toolkit();
            t.type = type;
            t.radio.data[0] = SyuRadioApi.FM_BASE + 1;
            t.radio.data[1] = 9815;
            SyuRadioApi api = t.api();
            Screen screen = new Screen();
            RadioServiceClient client = new RadioServiceClient(inst.getTargetContext(), screen);
            try {
                service.set(client, api);
                t.radio.publishText(26, "PS: Radio Suomi");
                t.radio.publishText(13, "RT: Artist - Song");
                for (int i = 0; i < 4; i++) poll.invoke(client);
                inst.waitForIdleSync();
                assertNull(screen.error);
                assertNotNull(screen.latest);
                assertEquals(1, screen.latest.band);
                assertEquals(98_150, screen.latest.frequency);
                assertEquals("Radio Suomi", screen.latest.rdsName);
                assertEquals("Artist - Song", screen.latest.radioText);
                assertTrue(t.main.commands.isEmpty() && t.radio.commands.isEmpty());
            } finally {
                inst.runOnMainSync(client::close);
                api.close();
            }
        }
    }

    @Test public void manualStepsLeaveHalfStepOnlyForAdjacentHundredKhzChannels() throws Exception {
        for (int type : new int[]{1, 3, 4}) {
            Toolkit t = new Toolkit();
            t.type = type;
            t.radio.data[1] = 9815;
            SyuRadioApi api = t.api();
            try {
                assertThrows(RemoteException.class, () -> api.tuneToBand(0, 98_150, () -> true));
                assertTrue(t.radio.commands.isEmpty());
                api.onManualDownEvent();
                assertEquals(98_200, api.getCurrentFreq());
                t.radio.publish(1, 9815);
                api.onManualUpEvent();
                assertEquals(98_100, api.getCurrentFreq());
                t.radio.publish(1, 9816);
                assertThrows(RemoteException.class, api::onManualUpEvent);
                assertEquals(2, t.radio.commands.size());
                assertTrue(t.main.commands.isEmpty());
            } finally {
                api.close();
            }
        }
    }
}
