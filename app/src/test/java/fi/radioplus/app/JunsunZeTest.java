package fi.radioplus.app;

import org.junit.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.hcn.autoradio.IRadioServiceAPI;
import java.lang.reflect.Proxy;
import static org.junit.Assert.*;

public final class JunsunZeTest {
    private static final String APK = "a79036a1722cda179228e56fc563682ebed9773ef883654e2d8273f3f10d3019";
    private static final RadioBackendProfile ZE = RadioBackendProfile.HCN_ZE_31;

    @Test public void onlyInspectedAutoRadioEnablesZe() {
        assertEquals(ZE, RadioBackendProfile.forApkSha256(APK));
        assertEquals("com.hcn.autoradio", ZE.stockPackage());
        assertTrue(ZE.experimental);
        assertTrue(ZE.isHcn());
        assertTrue(ZE.isEnabledForDeviceControl());
        assertEquals(24, RadioBackendProfile.DUDU_7862_261118.ordinal());
        assertEquals(25, ZE.ordinal());
        for (String other : new String[]{APK.substring(0, 63) + "0", "UIS8581_ZE_2026.03.17.12_6",
                "V.1.0.2512171412", "com.hcn.autoradio", ""}) {
            assertEquals(RadioBackendProfile.UNKNOWN, RadioBackendProfile.forApkSha256(other));
        }
        assertEquals("", StockRadioUpdate.match(ZE.stockPackage(), "payload", "payload:" + APK));
    }

    @Test public void usesItsOwnCachedReaderAndLeavesAfToTheFactoryApp() {
        RadioApiFactory.Detection detected = new RadioApiFactory.Detection(ZE, "V.1.0.2512171412", APK, "");
        assertEquals(RadioMetadataReader.ListenerMode.JUNSUN_ZE, detected.listenerMode());
        assertTrue(detected.listenerMode().usesCachedEvents());
        assertFalse(detected.isJunsunV1ProC2024());
        assertFalse(detected.isAtotoA5L());
        assertEquals(AlternativeFrequencies.Kind.FACTORY_HCN, AlternativeFrequencies.kind(detected));
        assertEquals(RadioMetadataReader.ListenerMode.STANDARD,
                new RadioApiFactory.Detection(ZE, "other.package", "", APK, "").listenerMode());
        assertEquals(AlternativeFrequencies.Kind.NONE,
                AlternativeFrequencies.kind(new RadioApiFactory.Detection(ZE, "", APK.substring(1), "")));
    }

    @Test public void forwardsOnlyWorkingOperationsAndPreservesRejectedPlay() throws Exception {
        List<String> calls = new ArrayList<>();
        IRadioServiceAPI stock = (IRadioServiceAPI) Proxy.newProxyInstance(
                IRadioServiceAPI.class.getClassLoader(), new Class<?>[]{IRadioServiceAPI.class},
                (proxy, method, args) -> {
                    calls.add(method.getName());
                    switch (method.getName()) {
                        case "gotoFreq": assertEquals(98_100, args[0]); return null;
                        case "getCurrentFreq": return 98_100;
                        case "getCurrentBand": return 0;
                        case "requestPlayAudio": return false;
                        default: throw new AssertionError(method.getName());
                    }
                });
        IRadioServiceAPI api = new ZeHcnRadioApi(stock);
        assertEquals("", api.getCurrentFreqRdsPs());
        assertFalse(api.currentFreqIsFavorite());
        assertFalse(api.getFreqIsFavorite(0, 98_100));
        api.gotoFreq(98_100);
        assertEquals(0, api.getCurrentBand());
        assertEquals(98_100, api.getCurrentFreq());
        assertFalse(api.requestPlayAudio());
        assertEquals(Arrays.asList("gotoFreq", "getCurrentBand", "getCurrentFreq", "requestPlayAudio"), calls);
    }
}
