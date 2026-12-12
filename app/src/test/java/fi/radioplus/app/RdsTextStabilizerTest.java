package fi.radioplus.app;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public final class RdsTextStabilizerTest {
    private static final long SUOMIPOP = (1L << 32) | 98_100L;
    private static final long NOVA = (1L << 32) | 106_200L;

    @Test public void voimaFragmentsDoNotAppearBeforeTheCompleteUrl() {
        RdsTextStabilizer stabilizer = new RdsTextStabilizer();
        RdsEventCache cache = new RdsEventCache();
        int f = 98_600;
        String url = "www.radiovoima.fi";
        String[] frames = {"i", "i", "i", "i", "i", "ovoi    i", "ovoima.fi", "ovoima.fi",
                "ovoima.fi", "ovoima.fi", "www.    ovoima.fi", url, url};
        for (int i = 0; i < frames.length; i++) {
            cache.record(RdsEventCache.EVENT_RT_MESSAGE, frames[i], f);
            String text = HcnRadioText.displayCandidate(cache.radioText(f), frames[i]);
            assertEquals("Frame " + i, i == frames.length - 1 ? url : "",
                    stabilizer.observeHcn(f, text, i * 810L));
        }
        assertEquals("", HcnRadioText.displayCandidate("", "www.radiovoi"));
        assertEquals("", HcnRadioText.displayCandidate("www.radiovoima.f", ""));
        assertEquals("", HcnRadioText.displayCandidate("o Suomen", "o Suomen    konloppu"));
        assertEquals(url, HcnRadioText.displayCandidate(url, "www.    ovoima.fi"));
    }

    @Test public void partialArtistAndTrackEndWaitForTheMissingBeginning() {
        RdsTextStabilizer stabilizer = new RdsTextStabilizer();
        int nrj = 96_600;
        for (String text : new String[]{"& Jaxstyle & Jon", "wer Intro)", "Artist - Track (Radio"}) {
            stabilizer.reset();
            for (int i = 0; i < 8; i++) assertEquals("", stabilizer.observeHcn(nrj, text, i * 810L));
            String complete = "Artist & Guest - Track (Power Intro)";
            assertEquals("", stabilizer.observeHcn(nrj, complete, 6480L));
            assertEquals(complete, stabilizer.observeHcn(nrj, complete, 9000L));
        }
        stabilizer.reset();
        assertEquals("", stabilizer.observeHcn(nrj, "Hello :)", 0));
        assertEquals("", stabilizer.observeHcn(nrj, "Hello :)", 900L));
        assertEquals("Hello :)", stabilizer.observeHcn(nrj, "Hello :)", 6700L));
    }

    @Test public void shortMessagesNeedElapsedTimeEvenIfPolledRapidly() {
        RdsTextStabilizer stabilizer = new RdsTextStabilizer();
        for (String message : new String[]{"LIVE", "radio.fi", "12:30"}) {
            stabilizer.reset();
            for (int i = 0; i < 10; i++) assertEquals("", stabilizer.observeHcn(NOVA, message, i * 100L));
            assertEquals("", stabilizer.observeHcn(SUOMIPOP, message, 5000L));
            assertEquals("", stabilizer.observeHcn(SUOMIPOP, message, 5900L));
            assertEquals("", stabilizer.observeHcn(SUOMIPOP, message, 6800L));
            assertEquals(message, stabilizer.observeHcn(SUOMIPOP, message, 9500L));
        }
    }

    @Test public void newBlocksRestartTheWaitAndCompleteTextCanStillAppearQuickly() {
        RdsTextStabilizer stabilizer = new RdsTextStabilizer();
        assertEquals("", stabilizer.observeHcn(NOVA, "Artist - Lon", 0));
        assertEquals("", stabilizer.observeHcn(NOVA, "Artist - Lon", 810));
        assertEquals("", stabilizer.observeHcn(NOVA, "Artist - Long Ti", 1620));
        assertEquals("", stabilizer.observeHcn(NOVA, "Artist - Long Ti", 2430));
        assertEquals("", stabilizer.observeHcn(NOVA, "Artist - Long Title", 3240));
        assertEquals("Artist - Long Title", stabilizer.observeHcn(NOVA, "Artist - Long Title", 4050));
    }

    @Test
    public void requiresTwoMatchingReadsBeforePublishingInitialTitle() {
        RdsTextStabilizer stabilizer = new RdsTextStabilizer();

        assertEquals("", stabilizer.observe(SUOMIPOP, "BEHM - Frida"));
        assertEquals("BEHM - Frida", stabilizer.observe(SUOMIPOP, "BEHM - Frida"));
    }

    @Test
    public void incompleteRepeatsNeverReplaceCompleteTitle() {
        RdsTextStabilizer stabilizer = new RdsTextStabilizer();
        stabilizer.observe(SUOMIPOP, "BEHM - Frida");
        stabilizer.observe(SUOMIPOP, "BEHM - Frida");

        assertEquals("BEHM - Frida", stabilizer.observe(SUOMIPOP, "BEH - Frida"));
        assertEquals("BEHM - Frida", stabilizer.observe(SUOMIPOP, "BEH - Frida"));
        assertEquals("BEHM - Frida", stabilizer.observe(SUOMIPOP, "BEH - Frida"));
    }

    @Test
    public void newTrackRequiresThreeMatchingReads() {
        RdsTextStabilizer stabilizer = new RdsTextStabilizer();
        stabilizer.observe(SUOMIPOP, "BEHM - Frida");
        stabilizer.observe(SUOMIPOP, "BEHM - Frida");

        assertEquals("BEHM - Frida", stabilizer.observe(SUOMIPOP, "KUUMAA - Ylivoimainen"));
        assertEquals("BEHM - Frida", stabilizer.observe(SUOMIPOP, "KUUMAA - Ylivoimainen"));
        assertEquals(
                "KUUMAA - Ylivoimainen",
                stabilizer.observe(SUOMIPOP, "KUUMAA - Ylivoimainen")
        );
    }

    @Test
    public void changingStationClearsPreviousTitle() {
        RdsTextStabilizer stabilizer = new RdsTextStabilizer();
        stabilizer.observe(SUOMIPOP, "BEHM - Frida");
        stabilizer.observe(SUOMIPOP, "BEHM - Frida");

        assertEquals("", stabilizer.observe(NOVA, "JVG - Tarkenee"));
        assertEquals("JVG - Tarkenee", stabilizer.observe(NOVA, "JVG - Tarkenee"));
    }
}
