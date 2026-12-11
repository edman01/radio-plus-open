package fi.radioplus.app;

import org.junit.Test;
import static org.junit.Assert.*;

/** Issue #3: use the OEM's exported FM interface; exercise a synthetic type-0 endpoint only. */
public final class Qs8InteropTest {
    private static RadioBackendProfile inspectedPair() {
        String radio = "83a90b00ed78766888e50d75f11bcc4fe9cc9eaf557f1d42d225639fdf495dcd";
        String kernel = "f1eeda781b4d6a758e85de567363b0b4d0c412dbd06e4a4ebca47e597b77d7db";
        assertTrue(RadioBackendProfile.verifiedNwdPair(radio, kernel));
        RadioBackendProfile profile = RadioBackendProfile.forApkSha256(radio);
        assertEquals(RadioBackendProfile.NWD_QS8_235, profile);
        assertTrue(profile.experimental && profile.isEnabledForDeviceControl() && profile.isNwdMcu());
        return profile;
    }

    @Test public void manualFmIsConfirmedWithoutOverwritingAFactoryPreset() throws Exception {
        K4811InteropTest.Endpoint endpoint = new K4811InteropTest.Endpoint();
        NwdRadioApi radio = new NwdRadioApi(inspectedPair(), endpoint, endpoint.audio.routing);
        assertTrue(radio.tuneToBand(0, 101700, endpoint.current::get));
        assertEquals(101700, radio.getCurrentFreq());
        assertEquals(10170, endpoint.lastTuneFrequency);
        assertEquals(0, endpoint.lastPreset);
        assertEquals(1L, endpoint.count(1));
    }

    @Test public void unknownAndNonMcuTunersAreNeverOperated() {
        for (int type : new int[]{-1, 1, 2, 3, 4}) {
            K4811InteropTest.Endpoint endpoint = new K4811InteropTest.Endpoint();
            endpoint.type = type;
            NwdRadioApi.UnsupportedTunerException error = assertThrows(NwdRadioApi.UnsupportedTunerException.class,
                    () -> new NwdRadioApi(inspectedPair(), endpoint, endpoint.audio.routing));
            assertEquals(type, error.tunerType);
            assertEquals(java.util.Collections.singletonList(29), endpoint.calls);
        }
    }
}
