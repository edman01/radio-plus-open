package fi.radioplus.app;

import org.junit.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;
import static fi.radioplus.app.AlternativeFrequencies.*;

public class AlternativeFrequenciesTest {
    static int[] out(int... a) { return a; }
    @Test public void gatesByExactFirmwareNotTheSharedHcnDescriptor() {
        assertEquals(Kind.HCN, classify(RadioBackendProfile.V7_20260918_APK_SHA256));
        assertEquals(Kind.FACTORY_HCN, classify(RadioBackendProfile.V7_APK_SHA256));
        assertEquals(Kind.HCN_SESSION,
                classify(RadioBackendProfile.MT8163_20240912_APK_SHA256));
        assertEquals(Kind.FACTORY_HCN, classify(RadioBackendProfile.MT8163_APK_SHA256));
        assertEquals(Kind.FACTORY_HCN, classify(RadioBackendProfile.MT8163_20250919_APK_SHA256));
        assertEquals(Kind.FACTORY_HCN, classify(RadioBackendProfile.ATOTO_A5L_APK_SHA256));
        assertEquals(Kind.HCN, classify(RadioBackendProfile.MT8163_20260617_APK_SHA256));
        assertEquals(Kind.HCN, classify(RadioBackendProfile.MT8163_20260915_APK_SHA256));
        assertEquals(Kind.NONE, kind(new RadioApiFactory.Detection(RadioBackendProfile.HCN_LEGACY_25,
                "", RadioBackendProfile.MT8163_20260915_APK_SHA256, "")));
        assertEquals(Kind.NONE, kind(new RadioApiFactory.Detection(RadioBackendProfile.HCN_LEGACY_25,
                "", RadioBackendProfile.MT8163_20260617_APK_SHA256, "")));
        assertEquals(Kind.FACTORY_REGLINK, classify(RadioBackendProfile.REGLINK_S618_SERVICE_SHA256));
        assertEquals(Kind.NONE, classify("unknown"));
        assertEquals(Kind.NONE, kind(new RadioApiFactory.Detection(RadioBackendProfile.HCN_CURRENT_31,
                "similar", "different", "")));
        assertEquals(Kind.NONE, kind(null));
    }
    @Test public void septemberV1ProCNeverUsesGenericBinderCalls() throws Exception {
        String hash = RadioBackendProfile.MT8163_20240912_APK_SHA256;
        assertEquals(RadioBackendProfile.HCN_LEGACY_25, RadioBackendProfile.forApkSha256(hash));
        Kind session = classify(hash.toUpperCase(java.util.Locale.ROOT));
        assertEquals(Kind.HCN_SESSION, session);
        assertEquals(Kind.NONE, kind(new RadioApiFactory.Detection(
                RadioBackendProfile.HCN_LEGACY_25, "other", "", hash, "")));
        Wire unexpected = (code, args) -> { throw new AssertionError("Unexpected AF call " + code); };
        assertNull(access(session, unexpected, null));
        assertNull(access(session, unexpected, true));
        assertNull(access(session, unexpected, false));
    }

    private static Kind classify(String hash) {
        return kind(new RadioApiFactory.Detection(RadioBackendProfile.forApkSha256(hash), "", hash, ""));
    }
    @Test public void hcnChecksCapabilityAndReturnsActualStateNotRequestedState() throws Exception {
        List<Integer> calls = new ArrayList<>();
        Wire refused = (c,a) -> { calls.add(c);
            if (c == 53) return out(1);
            if (c == 66) return out(0);
            assertEquals(65,c); assertArrayEquals(out(1),a); return out();
        };
        assertEquals(Boolean.FALSE, access(Kind.HCN,refused,true));
        assertEquals(Arrays.asList(53,66,65,53,66), calls);
        assertNull(access(Kind.HCN,(c,a)->{ assertEquals(53,c); return out(0); },true));
    }
    @Test public void tsUsesFlagNotChangeMaskAndTogglesOnlyOnce() throws Exception {
        for (RadioBackendProfile profile : RadioBackendProfile.values()) {
            if (profile.isTs()) assertEquals(Kind.TS, classify(profile.mainUiSha256));
        }
        int[] toggles = {0};
        Wire ts = (c,a) -> {
            if (c==3) return out(0);
            if (c==37) return out(1);
            if (c==27) return out(0x200000 | ((toggles[0]%2)*0x20));
            assertEquals(22,c); assertEquals(0,a.length); toggles[0]++; return out();
        };
        assertEquals(Boolean.FALSE,access(Kind.TS,ts,null));
        assertEquals(Boolean.TRUE,access(Kind.TS,ts,true));
        assertEquals(Boolean.TRUE,access(Kind.TS,ts,true));
        assertEquals(1,toggles[0]);
        assertEquals(Boolean.FALSE,access(Kind.TS,ts,false));
        assertEquals(2,toggles[0]);
        assertNull(access(Kind.TS,(c,a)->{assertEquals(3,c); return out(4);},true));
    }
    @Test public void nwdDoesNotEnableMasterRdsOrChangeTa() throws Exception {
        for (String hash : new String[]{RadioBackendProfile.NWD_RADIO_SHA256, RadioBackendProfile.NWD_230_RADIO_SHA256,
                RadioBackendProfile.NWD_G5_RADIO_SHA256, RadioBackendProfile.NWD_QS8_RADIO_SHA256})
            assertEquals(Kind.NWD, classify(hash));
        int[] bits = {130};
        Wire nwd = (c,a) -> {
            if (c==16) return out((bits[0] & a[0]) != 0 ? 1 : 0);
            assertEquals(15,c); assertEquals(1,a[0]); bits[0]=(bits[0]&~1)|a[1]; return out();
        };
        assertEquals(Boolean.TRUE,access(Kind.NWD,nwd,true)); assertEquals(131,bits[0]);
        assertEquals(Boolean.FALSE,access(Kind.NWD,nwd,false)); assertEquals(130,bits[0]);
        bits[0]=2; assertNull(access(Kind.NWD,nwd,true)); assertEquals(2,bits[0]);
    }
    @Test public void spdPreservesRestOfLatestParcelable() throws Exception {
        assertEquals(Kind.SPD,classify(RadioBackendProfile.SPD_RADIO_SHA256));
        int[][] stock = {out(1,2,0,1,0,1,1,8)};
        Wire spd = (c,a) -> { if(c==8) return stock[0].clone();
            assertEquals(7,c); stock[0]=a.clone(); return out(); };
        assertEquals(Boolean.TRUE,access(Kind.SPD,spd,true));
        assertArrayEquals(out(1,2,1,1,0,1,1,8),stock[0]);
        for (int[] bad:new int[][]{out(0),out(1,1),out(1,0,0,0,0,0,0,2),out(1,2,0,1,7,0,0,2)})
            assertNull(access(Kind.SPD,(c,a)->{assertEquals(8,c); return bad;},true));
    }
}
