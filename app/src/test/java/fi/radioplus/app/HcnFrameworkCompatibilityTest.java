package fi.radioplus.app;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.*;

/** Synthetic framework types, no vendor binaries or head-unit access. */
public final class HcnFrameworkCompatibilityTest {
    public enum Band { FM1, FM2, FM3, AM1 }
    public interface Events { void onEvent(int kind, String data); }
    public interface OtherEvents { boolean onEvent(int kind, String data); }
    public static final class BasicInfo {
        public int mFreq = 95500;
        public String mPSname = "Station";
    }
    public static final class PresetsOnly {
        public int[] getPreset(Band band) {
            return band == Band.FM1 ? new int[]{95500, 101700} : new int[0];
        }
    }
    public static final class BasicPlayer {
        public BasicInfo getRadioInfo() { return new BasicInfo(); }
    }

    public static final class UnsupportedAf {
        public boolean setAF(boolean enabled) { throw new AssertionError("Wrong result type"); }
    }

    public static final class SessionPlayer {
        int requests;
        boolean last;
        public void setAF(boolean enabled) {
            if (++requests == 3) throw new SecurityException("Unavailable on this ROM");
            last = enabled;
        }
    }

    @Test public void sessionAfUsesOnlyAnExplicitBooleanSetterAndNeverInventsReadback() {
        RadioMetadataReader reader = new RadioMetadataReader();
        reader.configurePlayer(new BasicPlayer(), BasicPlayer.class, null, null, null);
        assertFalse(reader.sessionAf(true, () -> true));
        reader.configurePlayer(new UnsupportedAf(), UnsupportedAf.class, null, null, null);
        assertFalse(reader.sessionAf(true, () -> true));
        SessionPlayer player = new SessionPlayer();
        reader.configurePlayer(player, SessionPlayer.class, null, null, null);
        assertTrue(reader.sessionAf(null, () -> true));
        assertFalse(reader.sessionAf(true, () -> false));
        assertEquals(0, player.requests);
        assertTrue(reader.sessionAf(true, () -> true));
        assertTrue(player.last);
        assertTrue(reader.sessionAf(false, () -> true));
        assertFalse(player.last);
        assertFalse(reader.sessionAf(true, () -> true));
        assertEquals(3, player.requests);
    }

    @Test public void frameworkCanKeepListenersInASetAndRemoveThem() {
        RadioMetadataReader reader = new RadioMetadataReader();
        Events listener = (Events) reader.eventListener(Events.class);
        Set<Events> retained = new HashSet<>();
        assertTrue(retained.add(listener));
        assertEquals(System.identityHashCode(listener), listener.hashCode());
        assertTrue(listener.equals(listener));
        assertFalse(listener.equals(null));
        assertFalse(listener.equals(reader.eventListener(Events.class)));
        assertNotNull(listener.toString());
        listener.onEvent(1, "ignored before initialization");
        assertTrue(retained.remove(listener));
    }

    @Test public void unexpectedPrimitiveCallbackFallsBackToPolling() {
        assertNull(new RadioMetadataReader().eventListener(OtherEvents.class));
    }

    @Test public void legacyPresetReadsSurviveMissingRadioInfoAndListener() {
        RadioMetadataReader reader = new RadioMetadataReader();
        reader.configurePlayer(new PresetsOnly(), PresetsOnly.class, null, Band.class, null);
        assertEquals(1, reader.featureMask());
        assertTrue(reader.canReadPresets());
        assertArrayEquals(new int[]{95500, 101700}, reader.readPresets(0));
        assertEquals(0, reader.readPresets(3).length);
        assertEquals(0, reader.readPresets(-1).length);
        assertNull(reader.read());
        assertFalse(reader.tuneToBand(0, 95500));
    }

    @Test public void partialRadioInfoWithoutRadioTextOrPresetsStillSuppliesStationName() {
        RadioMetadataReader reader = new RadioMetadataReader();
        reader.configurePlayer(new BasicPlayer(), BasicPlayer.class, BasicInfo.class, null, null);
        assertEquals(6, reader.featureMask());
        assertFalse(reader.canReadPresets());
        assertEquals(0, reader.readPresets(0).length);
        RadioMetadataReader.Metadata metadata = reader.read();
        assertNotNull(metadata);
        assertEquals(95500, metadata.frequency);
        assertEquals("Station", metadata.stationName);
        assertEquals("", metadata.radioText);
        assertEquals("", metadata.programType);
        assertTrue(metadata.rdsAvailable);
    }
}
