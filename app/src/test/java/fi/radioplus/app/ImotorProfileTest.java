package fi.radioplus.app;

import static fi.radioplus.app.RadioBackendProfile.*;
import static org.junit.Assert.*;
import java.util.Locale;
import org.junit.Test;

public final class ImotorProfileTest {
    private static final String RADIO = "f3182266f8b562f0f21898d860a54703e3eb86a2b779832ed6a1bf02ea9c1a80";
    private static final String FRAMEWORK = "be8d78994a898fbfd97690fe689b080822d0c58a0d098ff5726bb55d59015757";
    private static final String SERVICES = "22c57f1a25a376259464510487f35bef96d0df6b834f5fee3b456ed6d11f0318";

    @Test public void recognizesTheInspectedFactoryRadio() {
        RadioBackendProfile profile = forApkSha256(RADIO.toUpperCase(Locale.ROOT));
        assertEquals(IMOTOR_GKL089, profile);
        assertEquals("com.imotor.fmam", profile.stockPackage());
        assertTrue(profile.isImotor() && profile.experimental && profile.isEnabledForDeviceControl());
        assertTrue(profile.usesConfirmedSource());
        assertFalse(profile.ignoresRawMediaKeys());
        assertTrue(profile.supportsStationSeek());
        assertTrue(SPD_V9_34.ignoresRawMediaKeys() && SYU_250613.ignoresRawMediaKeys());
        assertFalse(SPD_V9_34.supportsStationSeek() || SYU_250613.supportsStationSeek());
        assertFalse(profile.isHcn() || profile.isTs() || profile.isNwd() || profile.isSpd()
                || profile.isSyu() || profile.isReglink());
    }

    @Test public void requiresBothInspectedFrameworkFiles() {
        assertTrue(verifiedImotorFramework(FRAMEWORK, SERVICES));
        for (String wrong : new String[]{null, "", RADIO, "V1.09.01-20250907", FRAMEWORK.substring(1)}) {
            assertFalse(verifiedImotorFramework(wrong, SERVICES));
            assertFalse(verifiedImotorFramework(FRAMEWORK, wrong));
        }
        assertFalse(verifiedImotorFramework(SERVICES, FRAMEWORK));
    }

    @Test public void rejectsOtherVersionsAndNames() {
        for (String other : new String[]{FRAMEWORK, SERVICES, RADIO.substring(1), RADIO + "0",
                "com.imotor.fmam", "auto_rk_t20", "GKL089"}) {
            assertEquals(UNKNOWN, forApkSha256(other));
        }
    }

    @Test public void appendingTheProfileKeepsExportedOrdinals() {
        assertEquals(TS_8259P_V113.ordinal() + 1, IMOTOR_GKL089.ordinal());
    }
}
