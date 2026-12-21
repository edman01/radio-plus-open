package fi.radioplus.app;

import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.os.SystemClock;

import org.junit.Test;

import fi.radioplus.app.SyuRadioInteropTest.Toolkit;

import static fi.radioplus.app.SyuToolkit.*;
import static org.junit.Assert.*;

/** Source changes, late Binder notifications and the OEM's initial cached snapshot. */
public class SyuMetadataTest {
    private static void queuedText(IBinder callback, int id, String value) throws RemoteException {
        Parcel p = Parcel.obtain();
        try {
            p.writeInterfaceToken(CALLBACK);
            p.writeInt(id);
            p.writeIntArray(null);
            p.writeFloatArray(null);
            p.writeStringArray(new String[]{value});
            assertTrue(callback.transact(1, p, null, IBinder.FLAG_ONEWAY));
        } finally { p.recycle(); }
    }

    @Test public void rejectedPsRegistrationRecoversWithoutLosingTrackOrRetuning() throws Exception {
        Toolkit t = new Toolkit();
        t.type = 3;
        t.radio.rejectRegistrations[PS] = 1;
        SyuRadioApi api = t.api();
        try {
            IBinder rt = t.radio.callbacks.get(RADIO_TEXT);
            assertNotNull(rt);
            t.radio.publishText(RADIO_TEXT, "Current track");
            assertEquals("Current track", api.station().radioText);
            assertNull(t.radio.callbacks.get(PS));
            SystemClock.sleep(600);
            assertEquals(98100, api.station().frequency);
            assertSame(rt, t.radio.callbacks.get(RADIO_TEXT));
            assertEquals(1, t.radio.registrations[RADIO_TEXT]);
            assertEquals(2, t.radio.registrations[PS]);
            t.radio.publishText(PS, "Recovered");
            assertEquals("Recovered", api.station().ps);
            assertEquals("Current track", api.station().radioText);
            assertTrue(t.radio.commands.isEmpty() && t.main.commands.isEmpty());
        } finally { api.close(); }
        assertTrue(t.radio.callbacks.isEmpty());
    }

    @Test public void emptyAcceptedTextDoesNotTriggerAnotherRegistration() throws Exception {
        Toolkit t = new Toolkit();
        SyuRadioApi api = t.api();
        try {
            SystemClock.sleep(600);
            assertEquals("", api.station().ps);
            assertEquals("", api.station().radioText);
            assertEquals(1, t.radio.registrations[PS]);
            assertEquals(1, t.radio.registrations[RADIO_TEXT]);
        } finally { api.close(); }
    }

    @Test public void persistentRejectionStopsAfterOneRetryAndKeepsStationName() throws Exception {
        Toolkit t = new Toolkit();
        t.type = 4;
        t.radio.rejectRegistrations[RADIO_TEXT] = Integer.MAX_VALUE;
        SyuRadioApi api = t.api();
        try {
            t.radio.publishText(PS, "Station");
            for (int i = 0; i < 2; i++) {
                SystemClock.sleep(600);
                assertEquals("Station", api.station().ps);
                assertEquals("", api.station().radioText);
            }
            assertEquals(1, t.radio.registrations[PS]);
            assertEquals(2, t.radio.registrations[RADIO_TEXT]);
            assertTrue(t.radio.commands.isEmpty() && t.main.commands.isEmpty());
        } finally { api.close(); }
    }

    @Test public void sourceChangeRetiresPendingRegistrationRetry() throws Exception {
        Toolkit t = new Toolkit();
        t.type = 3;
        t.radio.rejectRegistrations[PS] = 1;
        SyuRadioApi api = t.api();
        try {
            IBinder old = t.radio.callbacks.get(RADIO_TEXT);
            t.main.publish(0, 0);
            SystemClock.sleep(600);
            assertEquals("", api.station().ps);
            assertEquals(1, t.radio.registrations[PS]);
            t.main.publish(0, 1);
            t.radio.publish(FREQUENCY, 9730);
            assertEquals(97300, api.station().frequency);
            assertNotSame(old, t.radio.callbacks.get(RADIO_TEXT));
            assertEquals(2, t.radio.registrations[PS]);
            assertEquals(2, t.radio.registrations[RADIO_TEXT]);
            queuedText(old, RADIO_TEXT, "Stale");
            assertEquals("", api.station().radioText);
            assertTrue(t.radio.commands.isEmpty() && t.main.commands.isEmpty());
        } finally { api.close(); }
    }

    @Test public void rdsOffRejectsBothTextChannelsAndOldCallbacksStayRetired() throws Exception {
        Toolkit t = new Toolkit();
        SyuRadioApi api = t.api();
        try {
            IBinder original = t.radio.callbacks.get(PS);
            assertNotNull(original);
            t.radio.publishText(PS, "Before");
            t.radio.publishText(RADIO_TEXT, "Old track");
            t.radio.publish(RDS, 0);
            t.radio.publishText(PS, "Late name");
            t.radio.publishText(RADIO_TEXT, "Late title");
            assertEquals("", api.station().ps);
            assertEquals("", api.station().radioText);

            t.radio.publish(RDS, 1);
            assertEquals("", api.station().ps);
            assertNotSame(original, t.radio.callbacks.get(PS));
            t.radio.publishText(PS, "PS: After");
            t.radio.publishText(RADIO_TEXT, "RT: New track");
            queuedText(original, PS, "Before");
            queuedText(original, RADIO_TEXT, "Old track");
            assertEquals("After", api.station().ps);
            assertEquals("New track", api.station().radioText);
            assertTrue(t.radio.commands.isEmpty() && t.main.commands.isEmpty());
        } finally { api.close(); }
        assertTrue(t.radio.callbacks.isEmpty());
    }

    @Test public void subscribeOnlyWhenFmIsReadyAndDoNotRefreshOnEveryPollOrTune() throws Exception {
        for (int type : new int[]{1, 3, 4}) {
            Toolkit t = new Toolkit();
            t.type = type;
            t.main.data[0] = 0;
            t.radio.data[FREQUENCY] = 0;
            SyuRadioApi api = t.api();
            try {
                assertNull(t.radio.callbacks.get(PS));
                assertNull(t.radio.callbacks.get(RADIO_TEXT));
                t.main.publish(0, 1);
                assertEquals(0, api.station().frequency);
                assertNull(t.radio.callbacks.get(PS));
                t.radio.publish(FREQUENCY, 9730);
                assertEquals(97300, api.station().frequency);
                IBinder live = t.radio.callbacks.get(PS);
                assertNotNull(live);
                t.radio.publishText(PS, "Name");
                t.radio.publishText(RADIO_TEXT, "Track");
                for (int i = 0; i < 3; i++) {
                    assertEquals("Name", api.station().ps);
                    assertEquals("Track", api.station().radioText);
                    assertSame(live, t.radio.callbacks.get(PS));
                }
                assertTrue(api.tuneToBand(0, 93200, () -> true));
                assertSame(live, t.radio.callbacks.get(PS));
                assertEquals("", api.station().radioText);
                assertEquals("", api.station().ps);
            } finally { api.close(); }
        }
    }

    @Test public void handoffRejectsQueuedEventsAndStaleCachedTrackOnDifferentStation() throws Exception {
        Toolkit t = new Toolkit();
        SyuRadioApi api = t.api();
        try {
            IBinder old = t.radio.callbacks.get(PS);
            t.radio.publishText(RADIO_TEXT, "Old track");
            t.main.publish(0, 2);
            t.radio.publish(FREQUENCY, 9320);
            // Deliver the next registration's initial text separately, as on a remote Binder.
            t.radio.missing = true;
            t.main.publish(0, 1);
            t.radio.publish(FREQUENCY, 9320);
            assertEquals(93200, api.station().frequency);
            assertNotSame(old, t.radio.callbacks.get(PS));
            queuedText(old, PS, "Old station");
            t.radio.publishText(RADIO_TEXT, "RT: Old track");
            assertEquals("", api.station().ps);
            assertEquals("", api.station().radioText);
            t.radio.publishText(PS, "New station");
            t.radio.publishText(RADIO_TEXT, "New track");
            assertEquals("New station", api.station().ps);
            assertEquals("New track", api.station().radioText);
        } finally { api.close(); }
    }

    @Test public void sameStationCanRestoreItsOwnUnchangedTextAfterRadioReturns() throws Exception {
        Toolkit t = new Toolkit();
        SyuRadioApi api = t.api();
        try {
            t.radio.publishText(PS, "Yle");
            t.radio.publishText(RADIO_TEXT, "Current programme");
            t.main.publish(0, 0);
            assertEquals("", api.station().radioText);
            t.radio.missing = true;
            t.main.publish(0, 1);
            t.radio.publish(FREQUENCY, 9810);
            assertEquals("", api.station().ps);
            t.radio.publishText(PS, "Yle");
            t.radio.publishText(RADIO_TEXT, "Current programme");
            assertEquals("Yle", api.station().ps);
            assertEquals("Current programme", api.station().radioText);
            t.radio.publish(POWER, 1);
            t.radio.publish(POWER, 0);
            t.radio.publishText(RADIO_TEXT, "Late after power off");
            assertEquals("", api.station().radioText);
            assertEquals("", api.station().ps);
            assertTrue(t.radio.commands.isEmpty() && t.main.commands.isEmpty());
        } finally { api.close(); }
    }

    @Test public void firstTextInsideTheTuneReplyIsPreservedButEarlierTextIsRejected() throws Exception {
        for (int type : new int[]{3, 4}) {
            Toolkit t = new Toolkit();
            t.type = type;
            t.main.data[0] = 0;
            SyuRadioApi api = t.api();
            try {
                t.main.publish(0, 1);
                t.radio.onWrite = () -> {
                    try {
                        t.radio.publishText(PS, "Stale");
                        t.radio.publishText(RADIO_TEXT, "Earlier");
                        t.radio.publish(FREQUENCY, 9330);
                        t.radio.publishText(PS, "Fresh");
                        t.radio.publishText(RADIO_TEXT, "Now");
                    } catch (RemoteException e) { throw new AssertionError(e); }
                };
                assertTrue(api.tuneToBand(0, 93300, () -> true));
                assertEquals("Fresh", api.station().ps);
                assertEquals("Now", api.station().radioText);
            } finally { api.close(); }
        }
    }
}
