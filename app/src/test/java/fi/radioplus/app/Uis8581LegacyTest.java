package fi.radioplus.app;

import static org.junit.Assert.*;
import org.junit.Test;

public class Uis8581LegacyTest {
    private static final String[] APKS = {
            "c97ca67521e9ce590eabc2dfbb9cb27a9ad5ed2d23a094bc8a3b0cc3689b170c",
            "6ba352346f6a4309a213922c8f9262b656cce38fbe72b5a22516105dc8ac34e5",
            "042fc8c376ed0fffcd7ab002f3ca7fc894a77a578184e447d0b2fe3eb7688b64"
    };

    @Test public void onlyInspectedLegacyApksUseThe25MethodMap() {
        for (String hash : APKS) {
            RadioBackendProfile profile = RadioBackendProfile.forApkSha256(hash);
            assertEquals(RadioBackendProfile.HCN_LEGACY_25, profile);
            assertTrue(profile.experimental);
            assertTrue(StockRadioUpdate.known("com.hcn.autoradio", hash));
            assertFalse(StockRadioUpdate.known("other.package", hash));
            assertEquals("", StockRadioUpdate.match(profile.stockPackage(), "payload", "payload:" + hash));
            assertEquals(profile, RadioBackendProfile.forApkSha256(hash.toUpperCase(java.util.Locale.ROOT)));
            assertEquals(RadioBackendProfile.UNKNOWN, RadioBackendProfile.forApkSha256(hash.substring(0, 63) + "0"));
            RadioApiFactory.Detection d = new RadioApiFactory.Detection(profile, "", hash, "");
            assertTrue(d.isUis8581Legacy());
            assertEquals(RadioMetadataReader.ListenerMode.UIS8581_LEGACY, d.listenerMode());
            assertTrue(d.listenerMode().usesCachedEvents());
            assertEquals(AlternativeFrequencies.Kind.FACTORY_HCN, AlternativeFrequencies.kind(d));
            assertTrue(RadioApiFactory.Detection.isUis8581(new LegacyHcnRadioApi(null), d));
        }
    }

    @Test public void neitherDeviceNamesNorTheLaterZeSelectThe25MethodMap() {
        assertFalse(RadioBackendProfile.isUis8581Legacy(RadioBackendProfile.ZE_20260317_APK_SHA256));
        assertEquals(RadioBackendProfile.HCN_ZE_31,
                RadioBackendProfile.forApkSha256(RadioBackendProfile.ZE_20260317_APK_SHA256));
        for (String text : new String[]{"Za_2025.07.25.10_6_6826", "V.1.0.2507241042",
                "V.1.0.2508051140", "V.1.0.2511061418", "uis8581a2h10", "", null}) {
            assertFalse(RadioBackendProfile.isUis8581Legacy(text));
            assertEquals(RadioBackendProfile.UNKNOWN, RadioBackendProfile.forApkSha256(text));
        }
    }

    @Test public void mismatchedPackageProfileOrFingerprintCannotChangeTheSession() {
        for (String hash : APKS) {
            for (RadioApiFactory.Detection device : new RadioApiFactory.Detection[]{
                    new RadioApiFactory.Detection(RadioBackendProfile.HCN_LEGACY_25, "other", "", hash, ""),
                    new RadioApiFactory.Detection(RadioBackendProfile.HCN_CURRENT_31, "", hash, ""),
                    new RadioApiFactory.Detection(RadioBackendProfile.HCN_LEGACY_25, "", hash.substring(1), "")}) {
                assertFalse(device.isUis8581Legacy());
                assertEquals(RadioMetadataReader.ListenerMode.STANDARD, device.listenerMode());
                assertFalse(RadioApiFactory.Detection.isUis8581(new LegacyHcnRadioApi(null), device));
            }
        }
    }

    @Test public void preserveScanFallbackOnOtherHcnRadios() {
        LegacyHcnRadioApi legacy = new LegacyHcnRadioApi(null);
        RadioApiFactory.Detection other = new RadioApiFactory.Detection(RadioBackendProfile.HCN_LEGACY_25,
                "", RadioBackendProfile.MT8163_20240912_APK_SHA256, "");
        assertFalse(RadioApiFactory.Detection.isUis8581(legacy, other));
    }
}
