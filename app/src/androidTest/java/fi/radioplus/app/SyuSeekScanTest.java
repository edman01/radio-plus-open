package fi.radioplus.app;

import android.os.RemoteException;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;
import static fi.radioplus.app.SyuToolkit.*;
import static fi.radioplus.app.SyuRadioInteropTest.Toolkit;

public class SyuSeekScanTest {
    private static void reply(Toolkit t, int dial) {
        try {
            t.radio.publish(SEARCH, 2);
            t.radio.publish(FREQUENCY, 9950);
            t.radio.publish(FREQUENCY, dial);
            t.radio.publish(SEARCH, 0);
        } catch (RemoteException e) { throw new AssertionError(e); }
    }

    @Test public void allThreeTunersSeekUpWithoutPresetWrites() throws Exception {
        checkSeek(RadioBackendProfile.SYU_250613);
        checkSeek(RadioBackendProfile.DUDU_7862_261118);
    }

    private void checkSeek(RadioBackendProfile profile) throws Exception {
        for (int type : new int[]{1,3,4}) {
            Toolkit t = new Toolkit();
            t.type = type;
            SyuRadioApi api = t.api(profile);
            try {
                t.radio.drop = true;
                FmSeekScan scan = new FmSeekScan(0, 98_100, () -> true);
                for (int dial : new int[]{10150, 9130, 9810}) {
                    t.radio.onWrite = () -> reply(t, dial);
                    int hit = api.seekNext(scan, () -> true);
                    assertEquals(dial * 10, hit);
                    scan.accept(hit);
                }
                assertArrayEquals(new int[]{91_300, 98_100, 101_500}, scan.additions(Collections.emptyList(), false));
                assertEquals(Arrays.asList("5null","5null","5null"), t.radio.commands);
                assertTrue(t.main.commands.isEmpty());
            } finally { api.close(); }
        }
    }

    @Test public void rejectsWrongSourceBandTypeOrBusyTunerBeforeWriting() throws Exception {
        Toolkit t = new Toolkit();
        SyuRadioApi api = t.api();
        try {
            FmSeekScan scan = new FmSeekScan(0, 98_100, () -> true);
            assertThrows(RemoteException.class, () -> api.seekNext(scan, () -> false));
            t.type = 3;
            assertThrows(RemoteException.class, () -> api.seekNext(scan, () -> true));
            t.type = 1;
            t.main.publish(0, 8);
            assertThrows(RemoteException.class, () -> api.seekNext(scan, () -> true));
            t.main.publish(0, 1);
            t.radio.publish(SCAN, 1);
            assertThrows(RemoteException.class, () -> api.seekNext(scan, () -> true));
            t.radio.publish(SCAN, 0);
            t.radio.publish(BAND, 65537);
            assertThrows(RemoteException.class, () -> api.seekNext(scan, () -> true));
            assertTrue(t.main.commands.isEmpty() && t.radio.commands.isEmpty());
        } finally { api.close(); }
    }

    @Test public void handoffAndCancellationDiscardLateResults() throws Exception {
        for (int race : new int[]{0,1,2}) {
            Toolkit t = new Toolkit();
            SyuRadioApi api = t.api();
            try {
                FmSeekScan scan = new FmSeekScan(0, 98_100, () -> true);
                t.radio.drop = true;
                t.radio.onWrite = () -> {
                    if (race == 0) scan.cancel();
                    else if (race == 1) {
                        api.receive(true, 0, 8);
                        api.receive(true, 0, 1);
                    } else {
                        api.receive(false, BAND, 65537);
                        api.receive(false, BAND, 65536);
                    }
                    reply(t, 10150);
                };
                assertThrows(RemoteException.class, () -> api.seekNext(scan, () -> true));
                assertEquals(1, t.radio.commands.size());
                assertEquals(0, scan.additions(Collections.emptyList(), false).length);
            } finally { api.close(); }
        }
    }

    @Test public void noReplyTimesOutWithoutAnotherCommand() throws Exception {
        Toolkit t = new Toolkit();
        SyuRadioApi api = t.api();
        try {
            FmSeekScan scan = new FmSeekScan(0, 98_100, () -> true);
            t.radio.drop = true;
            assertThrows(RemoteException.class, () -> api.seekNext(scan, () -> true));
            assertEquals(Collections.singletonList("5null"), t.radio.commands);
            assertEquals(0, scan.count());
        } finally { api.close(); }
    }
}
