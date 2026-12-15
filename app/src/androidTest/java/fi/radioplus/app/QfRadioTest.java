package fi.radioplus.app;

import android.content.Intent;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

public final class QfRadioTest {
    private static final String STATUS = "com.qf.radio.update_action";

    private static Intent status(int band, int dial, boolean scanning) {
        return new Intent(STATUS).putExtra(STATUS + "_band_key", band)
                .putExtra(STATUS + "_freq_key", dial).putExtra(STATUS + "_searching_key", scanning);
    }

    @Test public void exactProfileIsOptInAndHasNoServiceOrAfContract() {
        String hash = RadioBackendProfile.QF_SHA256;
        RadioBackendProfile profile = RadioBackendProfile.forApkSha256(hash);
        assertEquals(RadioBackendProfile.QF_EXT, profile);
        assertEquals(RadioBackendProfile.UNKNOWN, RadioBackendProfile.forApkSha256(hash + "0"));
        assertTrue(profile.experimental);
        assertEquals(BuildConfig.QF_TEST, profile.isEnabledForDeviceControl());
        RadioApiFactory.Detection valid = new RadioApiFactory.Detection(profile, "", hash, "");
        assertEquals(BuildConfig.QF_TEST, QfRadio.verified(valid));
        assertEquals(AlternativeFrequencies.Kind.NONE, AlternativeFrequencies.kind(valid));
        assertFalse(QfRadio.verified(new RadioApiFactory.Detection(profile, "another.package", "", hash, "")));
        assertFalse(QfRadio.verified(new RadioApiFactory.Detection(profile, "", "unknown", "")));
        assertFalse(QfRadio.verified(null));
        assertThrows(IllegalArgumentException.class, () -> RadioBackendContract.serviceIntent(profile));
    }

    @Test public void onlyAddressesRegisteredStockActivityAndSendsDecimalMhz() {
        Intent cmd = QfRadio.stationIntent(0, 98_700);
        assertNotNull(cmd);
        assertEquals("com.android.fmradio.ext", cmd.getPackage());
        assertEquals("/customize/radio/station", cmd.getAction());
        assertEquals(Intent.FLAG_RECEIVER_REGISTERED_ONLY, cmd.getFlags());
        assertEquals("98.7", cmd.getStringExtra(STATUS + "_key"));
        assertEquals(1, cmd.getExtras().size());
        assertNull(QfRadio.stationIntent(3, 999));
        assertNull(QfRadio.stationIntent(0, 87_450));
    }

    @Test public void rejectsWrongOrIncompleteUpdates() {
        assertEquals(-1, QfRadio.readStatus(null));
        assertEquals(-1, QfRadio.readStatus(status(0, 9970, false).setAction("another.action")));
        for (String key : new String[]{"_band_key", "_freq_key", "_searching_key"}) {
            Intent i = status(0, 9970, false);
            i.removeExtra(STATUS + key);
            assertEquals(-1, QfRadio.readStatus(i));
        }
        assertEquals(-1, QfRadio.readStatus(status(3, 9970, false)));
        assertEquals(-1, QfRadio.readStatus(status(0, 9970, true)));
        assertEquals(99_700, QfRadio.readStatus(status(2, 9970, false)
                .putExtra(STATUS + "_name_key", "Saved name, not RDS")));
    }

    @Test public void listensAcrossHomeAndDropsScansAndClosedCallbacks() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            List<Integer> events = new ArrayList<>();
            QfRadio radio = new QfRadio(InstrumentationRegistry.getInstrumentation().getTargetContext(),
                    new QfRadio.Listener() {
                        @Override public void onFrequency(int khz) { events.add(khz); }
                        @Override public void onUnavailable(boolean timeout) { events.add(-1); }
                    });
            try {
                radio.start();
                radio.stop();
                radio.onReceive(null, status(0, 9450, false)
                        .putExtra(STATUS + "_name_key", "  Saved FM  "));
                assertEquals("Saved FM", radio.nameAt(94_500));
                assertEquals("", radio.nameAt(94_600));
                assertFalse(radio.tune(0, 97_700));
                assertEquals(Arrays.asList(-1), events);
                radio.start();
                radio.onReceive(null, status(0, 9460, true));
                assertEquals("", radio.nameAt(94_500));
                radio.onReceive(null, status(1, 9730, false));
                radio.onReceive(null, status(2, 9740, false).setAction("other"));
                radio.close();
                radio.onReceive(null, status(2, 9750, false));
                assertEquals(Arrays.asList(-1, 94_500, -1, 97_300), events);
            } finally {
                radio.close();
            }
        });
    }

    private static java.lang.reflect.Field field(String name) {
        try {
            java.lang.reflect.Field f = QfRadio.class.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static QfRadio active(List<Integer> events) {
        QfRadio radio = new QfRadio(InstrumentationRegistry.getInstrumentation().getTargetContext(),
                new QfRadio.Listener() {
                    @Override public void onFrequency(int khz) { events.add(khz); }
                    @Override public void onUnavailable(boolean timeout) { events.add(timeout ? -2 : -1); }
                });
        radio.start();
        radio.onReceive(null, status(1, 9815, false));
        return radio;
    }

    // Keep the main queue paused until close so no real command can reach a device.
    private static int markSent(QfRadio radio) {
        try {
            field("sent").setBoolean(radio, true);
            return field("generation").getInt(radio);
        } catch (IllegalAccessException e) {
            throw new AssertionError(e);
        }
    }

    @Test public void inFlightSearchWaitsForFinalMatchingDialWithoutRestarting() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            List<Integer> events = new ArrayList<>();
            QfRadio radio = active(events);
            try {
                assertEquals(98_150, radio.navigationFrequency());
                assertTrue(radio.tune(0, 100_300));
                int before = markSent(radio);
                assertTrue(radio.tune(1, 100_300));
                assertEquals(before, markSent(radio));
                radio.onReceive(null, status(1, 10030, true));
                radio.onReceive(null, status(1, 10020, false));
                assertEquals(Arrays.asList(-1, 98_150), events);
                assertTrue(radio.isTuning());
                radio.onReceive(null, status(1, 10030, false));
                assertFalse(radio.isTuning());
                assertEquals(Arrays.asList(-1, 98_150, 100_300), events);
            } finally {
                radio.close();
            }
        });
    }

    @Test public void rapidSelectionsFollowLastRequestAndIgnoreEarlierReply() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            List<Integer> events = new ArrayList<>();
            QfRadio radio = active(events);
            try {
                radio.onReceive(null, status(0, 9950, false));
                assertTrue(radio.tune(1, 100_500));
                markSent(radio);
                assertEquals(100_500, radio.navigationFrequency());
                assertTrue(radio.tune(0, 99_500));
                assertTrue(radio.isTuning());
                assertEquals(99_500, radio.navigationFrequency());
                radio.onReceive(null, status(1, 9950, false));
                assertTrue(radio.isTuning());
                markSent(radio);
                radio.onReceive(null, status(1, 10050, false));
                assertTrue(radio.isTuning());
                assertEquals(Arrays.asList(-1, 98_150, 99_500), events);
                radio.onReceive(null, status(0, 9950, false));
                assertFalse(radio.isTuning());
                assertEquals(Arrays.asList(-1, 98_150, 99_500, 99_500), events);
            } finally {
                radio.close();
            }
        });
    }

    @Test public void missingScanFlagInvalidBandAndHomeCancelPendingTune() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            List<Integer> events = new ArrayList<>();
            QfRadio radio = active(events);
            try {
                Intent incomplete = status(0, 10000, false);
                incomplete.removeExtra(STATUS + "_searching_key");
                for (Intent invalid : new Intent[]{incomplete, status(3, 10000, true), status(1, 0, true)}) {
                    radio.onReceive(null, status(1, 9815, false));
                    assertTrue(radio.tune(0, 100_000));
                    markSent(radio);
                    radio.onReceive(null, invalid);
                    assertFalse(radio.isTuning());
                    assertEquals(-1, radio.navigationFrequency());
                    assertEquals(Integer.valueOf(-1), events.get(events.size() - 1));
                }
                radio.onReceive(null, status(0, 9815, false));
                assertTrue(radio.tune(0, 100_000));
                markSent(radio);
                radio.stop();
                assertFalse(radio.isTuning());
                assertEquals(-1, radio.navigationFrequency());
                radio.onReceive(null, status(2, 10000, false));
                assertFalse(events.contains(100_000));
                radio.start();
                assertEquals(Integer.valueOf(100_000), events.get(events.size() - 1));
            } finally {
                radio.close();
            }
        });
    }
}
