package fi.radioplus.app;

import android.os.RemoteException;
import fi.radioplus.app.SyuRadioInteropTest.Toolkit;
import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

/** Recovery after ambiguous one-way writes. All replies come from the simulated SYU modules. */
public class SyuRecoveryTest {
    @Test public void wrongFrequencyRejectsDuplicateButAcceptsDifferentStationOnAllTuners() throws Exception {
        for (int type : new int[]{1, 3, 4}) {
            Toolkit t = new Toolkit();
            t.type = type;
            SyuRadioApi api = t.api();
            try {
                t.radio.wrong = true;
                assertThrows(RemoteException.class, () -> api.tuneToBand(0, 100000, () -> true));
                assertEquals(100100, api.getCurrentFreq());
                t.radio.wrong = false;
                assertThrows(RemoteException.class, () -> api.tuneToBand(0, 100000, () -> true));
                assertTrue(api.tuneToBand(0, 93200, () -> true));
                assertEquals(93200, api.getCurrentFreq());
                assertEquals(2, t.radio.commands.size());
                assertTrue(t.main.commands.isEmpty());
            } finally { api.close(); }
        }
    }

    @Test public void lostTuneDoesNotBlockFreshMetadataOrExplicitPause() throws Exception {
        Toolkit t = new Toolkit();
        SyuRadioApi api = t.api();
        try {
            t.radio.drop = true;
            assertThrows(RemoteException.class, () -> api.tuneToBand(0, 100000, () -> true));
            t.radio.publish(1, 9830);
            t.radio.publishText(26, "PS: New FM");
            t.radio.publishText(13, "RT: New song");
            assertEquals("New FM", api.station().ps);
            assertEquals("New song", api.station().radioText);
            assertTrue(api.pauseRadioSource(() -> true));
            assertEquals(Arrays.asList("13[3, 10000]"), t.radio.commands);
            assertEquals(Arrays.asList("0[0]"), t.main.commands);
        } finally { api.close(); }
    }

    @Test public void lateReplyCannotConfirmTheNextTarget() throws Exception {
        Toolkit t = new Toolkit();
        SyuRadioApi api = t.api();
        try {
            t.radio.drop = true;
            assertThrows(RemoteException.class, () -> api.tuneToBand(0, 100000, () -> true));
            t.radio.onWrite = () -> {
                try { t.radio.publish(1, 10000); }
                catch (RemoteException failure) { throw new AssertionError(failure); }
            };
            assertThrows(RemoteException.class, () -> api.tuneToBand(0, 93200, () -> true));
            assertEquals(100000, api.getCurrentFreq());
            t.radio.onWrite = null;
            t.radio.drop = false;
            assertTrue(api.tuneToBand(0, 95500, () -> true));
            assertEquals(95500, api.getCurrentFreq());
            assertEquals(Arrays.asList("13[3, 10000]", "13[3, 9320]", "13[3, 9550]"), t.radio.commands);
        } finally { api.close(); }
    }

    @Test public void lostAfToggleIsIsolatedUntilMatchingFeedbackEvenAcrossSourceChanges() throws Exception {
        Toolkit t = new Toolkit();
        SyuRadioApi api = t.api();
        try {
            t.radio.drop = true;
            assertThrows(RemoteException.class, () -> api.af(true, () -> true));
            t.radio.drop = false;
            assertNull(api.af(null, () -> true));
            assertTrue(api.tuneToBand(0, 92300, () -> true));
            assertTrue(api.pauseRadioSource(() -> true));
            t.main.publish(0, 1);
            t.radio.publish(6, 0);
            assertThrows(RemoteException.class, () -> api.af(true, () -> true));
            assertEquals(Arrays.asList("20[2]", "13[3, 9230]"), t.radio.commands);
            t.radio.publish(6, 1);
            assertEquals(Boolean.TRUE, api.af(true, () -> true));
            assertEquals(2, t.radio.commands.size());
            assertEquals(Boolean.FALSE, api.af(false, () -> true));
            assertEquals(3, t.radio.commands.size());
        } finally { api.close(); }
    }

    @Test public void unconfirmedBandDoesNotTrapTheOriginalBank() throws Exception {
        Toolkit t = new Toolkit();
        SyuRadioApi api = t.api();
        try {
            t.radio.drop = true;
            assertThrows(RemoteException.class, () -> api.tuneToBand(1, 95100, () -> true));
            t.radio.drop = false;
            assertTrue(api.tuneToBand(0, 96800, () -> true));
            assertEquals(Arrays.asList("11[65537]", "13[3, 9680]"), t.radio.commands);
        } finally { api.close(); }
    }

    @Test public void cancellationAndSourceHandoffCannotReclaimAnotherSource() throws Exception {
        Toolkit t = new Toolkit();
        SyuRadioApi api = t.api();
        try {
            t.radio.drop = true;
            t.radio.onWrite = api::cancelPendingAudioStart;
            assertThrows(RemoteException.class, () -> api.tuneToBand(0, 100000, () -> true));
            t.radio.onWrite = null;
            t.radio.drop = false;
            t.main.publish(0, 2);
            t.radio.publish(1, 10000);
            assertThrows(RemoteException.class, () -> api.tuneToBand(0, 96800, () -> true));
            assertFalse(api.pauseRadioSource(() -> true));
            assertEquals(1, t.radio.commands.size());
            assertTrue(t.main.commands.isEmpty());
            t.main.publish(0, 1);
            assertTrue(api.tuneToBand(0, 96800, () -> true));
            assertEquals(2, t.radio.commands.size());
        } finally { api.close(); }
    }

    @Test public void latePlayAfterCancellationDoesNotReplayOrBlockExplicitPause() throws Exception {
        Toolkit t = new Toolkit();
        t.main.data[0] = 0;
        SyuRadioApi api = t.api();
        try {
            t.main.drop = true;
            t.main.onWrite = api::cancelPendingAudioStart;
            assertThrows(RemoteException.class, api::requestPlayAudio);
            t.main.onWrite = null;
            t.main.drop = false;
            assertThrows(RemoteException.class, api::requestPlayAudio);
            assertEquals(Arrays.asList("0[1]"), t.main.commands);
            t.main.publish(0, 1);
            assertTrue(api.pauseRadioSource(() -> true));
            assertEquals(Arrays.asList("0[1]", "0[0]"), t.main.commands);
        } finally { api.close(); }
    }
}
