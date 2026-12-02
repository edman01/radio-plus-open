package fi.radioplus.app;

import static fi.radioplus.app.RadioBackendProfile.*;
import static org.junit.Assert.*;
import org.junit.Test;

public final class ReglinkS618ProfileTest {
    @Test public void recognizesTheReportedServiceOnlyInAnAssistedBuildWithAllThreeNewApks() {
        String services = "fe459f1be7a7da493cac016897f59c223df1ce46bcd6c7963d9d0569f6f925b4";
        String radio = "b9540692ad6f22df4113fba7f8b085eec7afb08a5dbb5d14e2756129ec641b4c";
        String tuner = "9ee4780316641db5a8cea46612f224975421b73b2e6ac87fce22b29f1fcab1be";
        RadioBackendProfile profile = forApkSha256(services);
        assertEquals(REGLINK_S618_ASSISTED, profile);
        assertEquals(BuildConfig.REGLINK_STOCK_ASSISTED, profile.isEnabledForDeviceControl());
        assertEquals("com.reglink.services", profile.stockPackage());
        assertEquals(UNKNOWN, forApkSha256(radio));
        assertEquals(UNKNOWN, forApkSha256(tuner));
        for (String s : new String[]{services, REGLINK_S602_SERVICE_SHA256})
            for (String r : new String[]{radio, REGLINK_S602_RADIO_SHA256})
                for (String t : new String[]{tuner, REGLINK_S540_TUNER_SHA256}) {
                    boolean complete618 = services.equals(s) && radio.equals(r) && tuner.equals(t);
                    boolean complete602 = !services.equals(s) && !radio.equals(r) && !tuner.equals(t);
                    assertEquals(complete618 || complete602, verifiedReglinkTriplet(s, r, t));
                }
        assertFalse(verifiedReglinkTriplet(services, null, tuner));
        assertFalse(verifiedReglinkTriplet(services, radio, null));
    }
}
