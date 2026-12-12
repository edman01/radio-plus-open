package fi.radioplus.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class RdsEventCacheTest {
    @Test public void placeholdersAreNotStationNamesOrTrackTitles() {
        for (String value : new String[]{"-", " -- ", "–", "—", "−", "\u0000- \u00a0– —\t"}) {
            RadioMetadataReader.Metadata metadata =
                    new RadioMetadataReader.Metadata(95_500, value, value, "", false);
            assertEquals(value, "", metadata.stationName);
            assertEquals(value, "", metadata.radioText);
            assertFalse(metadata.rdsAvailable);
        }
        assertEquals("BEHM — Frida", RadioMetadataReader.clean(" BEHM — Frida "));
        assertEquals("A-HA - Take On Me", RadioMetadataReader.clean("A-HA - Take On Me"));
    }

    @Test public void explicitDashesRetireOldTextWithoutErasingStationOrBlockingNewText() {
        RdsEventCache cache = new RdsEventCache();
        int f = 95_500;
        cache.recordSnapshot(f, "YleX", "Artist - Song", "4");
        cache.record(RdsEventCache.EVENT_RT_MESSAGE, " — ", f);
        assertEquals("", cache.radioText(f));
        assertEquals("YleX", cache.stationName(f));
        assertTrue(cache.rdsAvailable(f));
        cache.record(RdsEventCache.EVENT_RT_MESSAGE, "Following track", f);
        assertEquals("Following track", cache.radioText(f));
        cache.recordSnapshot(f, "", "-", "4");
        assertEquals("", cache.radioText(f));
        assertEquals("YleX", cache.stationName(f));
    }

    @Test public void movingHcnWindowsNeverGlueTextAcrossMissingGroups() {
        RdsEventCache cache = new RdsEventCache();
        int f = 102_400;
        String gap = "                    ";
        cache.record(RdsEventCache.EVENT_RT_MESSAGE, "Gym Class He" + gap + "Feat. Adam", f);
        assertEquals("Gym Class He", cache.radioText(f));
        cache.recordSnapshot(f, "LOOP", "Gym Class Heroes" + gap + "t. Adam Levi", "5");
        for (String part : new String[]{"Clas", "Class He", "Class Heroes", "s He", "s Heroes",
                "s Heroes - S", "roes", "roes - Stere", "- Stereo He", "tereo Hearts"})
            cache.record(RdsEventCache.EVENT_RT_MESSAGE, part, f);
        assertEquals("Gym Class Heroes - Stereo Hearts", cache.radioText(f));
        cache.record(RdsEventCache.EVENT_RT_MESSAGE, "Gym", f);
        assertEquals("Gym Class Heroes - Stereo Hearts", cache.radioText(f));
        cache.record(RdsEventCache.EVENT_RT_MESSAGE, "New Artist - Next Title", f);
        assertEquals("New Artist - Next Title", cache.radioText(f));
        cache.record(RdsEventCache.EVENT_RT_MESSAGE, "Next Title on another station", 97_100);
        assertEquals("Next Title on another station", cache.radioText(97_100));
        assertEquals("", cache.radioText(f));
    }

    @Test public void fullSnapshotDoesNotCollapseWideHoles() {
        assertEquals("Artist", HcnRadioText.contiguous("Artist                    song"));
        assertEquals("Artist - Song", HcnRadioText.contiguous("  Artist  -  Song     "));
    }

    @Test
    public void capturesPsAndRadioTextStringEvents() {
        RdsEventCache cache = new RdsEventCache();

        cache.record(RdsEventCache.EVENT_RDS_STATE, "4", 97_100);
        cache.record(RdsEventCache.EVENT_PS_MESSAGE, "  NOVA\u0000 ", 97_100);
        cache.record(RdsEventCache.EVENT_RT_MESSAGE, "Artist  -  Song", 97_100);

        assertEquals("NOVA", cache.stationName(97_100));
        assertEquals("Artist - Song", cache.radioText(97_100));
        assertTrue(cache.rdsAvailable(97_100));
    }

    @Test
    public void neverLeaksMetadataToAnotherFrequency() {
        RdsEventCache cache = new RdsEventCache();
        cache.record(RdsEventCache.EVENT_PS_MESSAGE, "YleX", 95_500);

        cache.onFrequencyObserved(97_100);

        assertEquals("", cache.stationName(95_500));
        assertEquals("", cache.stationName(97_100));
        assertFalse(cache.rdsAvailable(97_100));
    }

    @Test
    public void rdsOffEventClearsCurrentMetadata() {
        RdsEventCache cache = new RdsEventCache();
        cache.record(RdsEventCache.EVENT_PS_MESSAGE, "Suomipop", 98_100);

        cache.record(RdsEventCache.EVENT_RDS_STATE, "0", 98_100);

        assertEquals("", cache.stationName(98_100));
        assertEquals("", cache.radioText(98_100));
        assertFalse(cache.rdsAvailable(98_100));
    }

    @Test
    public void incompleteRadioTextDoesNotReplaceCompleteMessage() {
        RdsEventCache cache = new RdsEventCache();
        cache.record(
                RdsEventCache.EVENT_RT_MESSAGE,
                "Radio Nova paras sekoitus klassikoita",
                106_200
        );

        cache.record(
                RdsEventCache.EVENT_RT_MESSAGE,
                "Radio Nova paras sek assikoita",
                106_200
        );

        assertEquals(
                "Radio Nova paras sekoitus klassikoita",
                cache.radioText(106_200)
        );
    }

    @Test
    public void completeRadioTextReplacesEarlierIncompleteMessage() {
        RdsEventCache cache = new RdsEventCache();
        cache.record(
                RdsEventCache.EVENT_RT_MESSAGE,
                "Radio Nova paras sek assikoita",
                106_200
        );

        cache.record(
                RdsEventCache.EVENT_RT_MESSAGE,
                "Radio Nova paras sekoitus klassikoita",
                106_200
        );

        assertEquals(
                "Radio Nova paras sekoitus klassikoita",
                cache.radioText(106_200)
        );
    }

    @Test
    public void capturesPsAndRadioTextFromRadioInfoSnapshot() {
        RdsEventCache cache = new RdsEventCache();

        cache.recordSnapshot(
                98_100,
                "  SUOMIPOP\u0000 ",
                "BEHM  -  Frida",
                "4"
        );

        assertEquals("SUOMIPOP", cache.stationName(98_100));
        assertEquals("BEHM - Frida", cache.radioText(98_100));
        assertTrue(cache.rdsAvailable(98_100));
    }

    @Test
    public void emptySnapshotFieldsDoNotEraseEarlierEventMetadata() {
        RdsEventCache cache = new RdsEventCache();
        cache.record(RdsEventCache.EVENT_PS_MESSAGE, "YleX", 95_500);
        cache.record(RdsEventCache.EVENT_RT_MESSAGE, "Artist - Song", 95_500);

        cache.recordSnapshot(95_500, "", "", "4");

        assertEquals("YleX", cache.stationName(95_500));
        assertEquals("Artist - Song", cache.radioText(95_500));
        assertTrue(cache.rdsAvailable(95_500));
    }

    @Test
    public void validSnapshotMetadataWinsOverStaleRdsOffState() {
        RdsEventCache cache = new RdsEventCache();

        cache.recordSnapshot(104_400, "NOVA", "", "0");

        assertEquals("NOVA", cache.stationName(104_400));
        assertTrue(cache.rdsAvailable(104_400));
    }
}
