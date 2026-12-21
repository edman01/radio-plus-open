package fi.radioplus.app;

import org.junit.Test;
import java.util.Locale;
import static org.junit.Assert.*;

public final class RadioBackendProfileTest {
    @Test public void spdRequiresExactRadioAndBothSourceFrameworkDependencies() {
        RadioBackendProfile spd = RadioBackendProfile.SPD_V9_34;
        assertEquals(spd, RadioBackendProfile.forApkSha256(RadioBackendProfile.SPD_RADIO_SHA256));
        assertTrue(spd.isSpd());
        assertTrue(spd.experimental);
        assertTrue(spd.isEnabledForDeviceControl());
        assertFalse(spd.isNwd());
        assertFalse(spd.isTs());
        assertEquals("com.spd.radio", spd.stockPackage());
        assertTrue(RadioBackendProfile.verifiedSpdDependencies(
                RadioBackendProfile.SPD_FRAMEWORK_SHA256.toUpperCase(Locale.ROOT),
                RadioBackendProfile.SPD_SERVICES_SHA256.toUpperCase(Locale.ROOT)));
        for (String wrong : new String[]{null, "", "com.spd.radio", "Junsun V9 Plus", "14",
                RadioBackendProfile.SPD_RADIO_SHA256}) {
            assertFalse(RadioBackendProfile.verifiedSpdDependencies(wrong,
                    RadioBackendProfile.SPD_SERVICES_SHA256));
            assertFalse(RadioBackendProfile.verifiedSpdDependencies(
                    RadioBackendProfile.SPD_FRAMEWORK_SHA256, wrong));
        }
        assertEquals(RadioBackendProfile.UNKNOWN, RadioBackendProfile.forApkSha256("com.spd.radio"));
        assertEquals(RadioBackendProfile.UNKNOWN, RadioBackendProfile.forApkSha256("Junsun V9 Plus"));
        assertEquals(RadioBackendProfile.UNKNOWN,
                RadioBackendProfile.forApkSha256(RadioBackendProfile.SPD_FRAMEWORK_SHA256));
        assertEquals(RadioBackendProfile.UNKNOWN,
                RadioBackendProfile.forApkSha256(RadioBackendProfile.SPD_SERVICES_SHA256));
    }

    @Test public void reglinkInspectionNeverEnablesUnresolvedAudioOwnership() {
        assertEquals(RadioBackendProfile.REGLINK_S540,
                RadioBackendProfile.forApkSha256(RadioBackendProfile.REGLINK_S540_SERVICE_SHA256));
        assertTrue(RadioBackendProfile.REGLINK_S540.isReglink());
        assertFalse(RadioBackendProfile.REGLINK_S540.isNwd());
        assertFalse(RadioBackendProfile.REGLINK_S540.isTs());
        assertFalse(RadioBackendProfile.REGLINK_S540.isEnabledForDeviceControl());
        assertEquals("com.reglink.services", RadioBackendProfile.REGLINK_S540.stockPackage());
        assertTrue(RadioBackendProfile.verifiedReglinkTriplet(
                RadioBackendProfile.REGLINK_S540_SERVICE_SHA256.toUpperCase(Locale.ROOT),
                RadioBackendProfile.REGLINK_S540_RADIO_SHA256,
                RadioBackendProfile.REGLINK_S540_TUNER_SHA256));
        for (String wrong : new String[]{null, "", "S5.40", "com.reglink.apps.radio", "Srnubi",
                RadioBackendProfile.NWD_230_RADIO_SHA256}) {
            assertFalse(RadioBackendProfile.verifiedReglinkTriplet(wrong,
                    RadioBackendProfile.REGLINK_S540_RADIO_SHA256,
                    RadioBackendProfile.REGLINK_S540_TUNER_SHA256));
            assertFalse(RadioBackendProfile.verifiedReglinkTriplet(
                    RadioBackendProfile.REGLINK_S540_SERVICE_SHA256, wrong,
                    RadioBackendProfile.REGLINK_S540_TUNER_SHA256));
            assertFalse(RadioBackendProfile.verifiedReglinkTriplet(
                    RadioBackendProfile.REGLINK_S540_SERVICE_SHA256,
                    RadioBackendProfile.REGLINK_S540_RADIO_SHA256, wrong));
        }
        assertEquals(RadioBackendProfile.UNKNOWN,
                RadioBackendProfile.forApkSha256(RadioBackendProfile.REGLINK_S540_RADIO_SHA256));
        assertEquals(RadioBackendProfile.UNKNOWN,
                RadioBackendProfile.forApkSha256(RadioBackendProfile.REGLINK_S540_TUNER_SHA256));
    }
    @Test public void k4811RequiresAnInspectedKernelWithRadio230() {
        assertEquals(RadioBackendProfile.NWD_230,
                RadioBackendProfile.forApkSha256(RadioBackendProfile.NWD_230_RADIO_SHA256));
        assertTrue(RadioBackendProfile.NWD_230.isNwd());
        assertTrue(RadioBackendProfile.NWD_230.isEnabledForDeviceControl());
        assertFalse(RadioBackendProfile.NWD_222.isEnabledForDeviceControl());
        assertFalse(RadioBackendProfile.UNKNOWN.isEnabledForDeviceControl());
        assertTrue(RadioBackendProfile.NWD_222.isNwd());
        assertFalse(RadioBackendProfile.UNKNOWN.isNwd());
        assertEquals("com.nwd.radio.service", RadioBackendProfile.NWD_230.stockPackage());
        assertTrue(RadioBackendProfile.verifiedNwdPair(RadioBackendProfile.NWD_230_RADIO_SHA256,
                RadioBackendProfile.NWD_230_KERNEL_SHA256.toUpperCase(Locale.ROOT)));
        assertFalse(RadioBackendProfile.verifiedNwdPair(RadioBackendProfile.NWD_230_RADIO_SHA256,
                RadioBackendProfile.NWD_KERNEL_SHA256));
        assertFalse(RadioBackendProfile.verifiedNwdPair(RadioBackendProfile.NWD_RADIO_SHA256,
                RadioBackendProfile.NWD_230_KERNEL_SHA256));
        assertFalse(RadioBackendProfile.verifiedNwdPair("K4811", RadioBackendProfile.NWD_230_KERNEL_SHA256));
    }
    @Test public void novemberK4811KernelOnlyMatchesTheInspectedRadio230() {
        String radio = "0bd82481535166987f37d1d876d2d697393afcef3b46f979ec1a60209ac1fcf8";
        String kernel = "6a6e0343f387b81c560c76727b11c85feeb06dc433229f046b753c12616cb610";
        assertTrue(RadioBackendProfile.verifiedNwdPair(radio, kernel));
        assertTrue(RadioBackendProfile.verifiedNwdPair(radio, kernel.toUpperCase(Locale.ROOT)));
        assertEquals(RadioBackendProfile.UNKNOWN, RadioBackendProfile.forApkSha256(kernel));
        for (String other : new String[]{null, "", RadioBackendProfile.NWD_RADIO_SHA256,
                RadioBackendProfile.NWD_QS8_RADIO_SHA256, RadioBackendProfile.NWD_G5_RADIO_SHA256,
                kernel, radio.substring(1)}) {
            assertFalse(RadioBackendProfile.verifiedNwdPair(other, kernel));
        }
        for (String other : new String[]{null, "", "2.6.3", kernel.substring(1), kernel + "0"}) {
            assertFalse(RadioBackendProfile.verifiedNwdPair(radio, other));
        }
    }
    @Test public void nwdRequiresBothExactServiceFingerprints() {
        assertEquals(RadioBackendProfile.NWD_222,
                RadioBackendProfile.forApkSha256(RadioBackendProfile.NWD_RADIO_SHA256));
        assertTrue(RadioBackendProfile.NWD_222.experimental);
        assertFalse(RadioBackendProfile.NWD_222.isTs());
        assertEquals("com.nwd.radio.service", RadioBackendProfile.NWD_222.stockPackage());
        assertTrue(RadioBackendProfile.verifiedNwdPair(RadioBackendProfile.NWD_RADIO_SHA256,
                RadioBackendProfile.NWD_KERNEL_SHA256.toUpperCase(Locale.ROOT)));
        for (String wrong : new String[]{null, "", "com.nwd.radio", "2.2.6", "K4811", "Hizpo",
                RadioBackendProfile.NWD_RADIO_SHA256}) {
            assertFalse(RadioBackendProfile.verifiedNwdPair(RadioBackendProfile.NWD_RADIO_SHA256, wrong));
        }
        assertFalse(RadioBackendProfile.verifiedNwdPair("com.nwd.radio", RadioBackendProfile.NWD_KERNEL_SHA256));
        // The stock UI alone never authorizes service or kernel commands.
        assertEquals(RadioBackendProfile.UNKNOWN, RadioBackendProfile.forApkSha256(
                "dd8d8ea3531af41b5420f3ccf4d783d3d72e5cef22c7c7bfb12be7bc133f4bce"));
    }
    @Test public void inspectedV7SelectsCurrentContract() {
        assertEquals(RadioBackendProfile.HCN_CURRENT_31,
                RadioBackendProfile.forApkSha256(RadioBackendProfile.V7_APK_SHA256));
        assertFalse(RadioBackendProfile.HCN_CURRENT_31.experimental);
    }
    @Test public void september2026V7UpdateRetainsTheOriginalFirmwareContract() {
        assertEquals("985143a87eb4ad7bcd0f8763c240a013ccba695a1c64e2cc09ff3a0cfa56870b",
                RadioBackendProfile.V7_20260918_APK_SHA256);
        for (String hash : new String[]{RadioBackendProfile.V7_APK_SHA256,
                RadioBackendProfile.V7_20260918_APK_SHA256}) {
            RadioBackendProfile profile = RadioBackendProfile.forApkSha256(hash);
            assertEquals(RadioBackendProfile.HCN_CURRENT_31, profile);
            assertEquals("com.hcn.autoradio", profile.stockPackage());
            assertTrue(profile.isEnabledForDeviceControl());
            assertEquals(profile, RadioBackendProfile.forApkSha256(hash.toUpperCase(Locale.ROOT)));
        }
    }
    @Test public void updatedV7StillRequiresAnExactInspectedApkFingerprint() {
        String hash = RadioBackendProfile.V7_20260918_APK_SHA256;
        for (String unknown : new String[]{" " + hash, hash + " ", hash.substring(1), hash + "0",
                "V.1.0.202609181544-mt8768-beta", "MQ001_2026.09.18.19.50"}) {
            assertEquals(RadioBackendProfile.UNKNOWN, RadioBackendProfile.forApkSha256(unknown));
        }
    }
    @Test public void inspectedMt8163SelectsLegacyNotV7() {
        assertEquals(RadioBackendProfile.HCN_LEGACY_25,
                RadioBackendProfile.forApkSha256(RadioBackendProfile.MT8163_APK_SHA256));
        assertTrue(RadioBackendProfile.HCN_LEGACY_25.experimental);
        String reportedApk = "43f1a458b3c741b8d0e2896e678cce064740ff6d240c5de8116826951dc059c0";
        assertEquals(RadioBackendProfile.HCN_LEGACY_25, RadioBackendProfile.forApkSha256(reportedApk));
        assertEquals(RadioBackendProfile.UNKNOWN, RadioBackendProfile.forApkSha256(reportedApk.substring(1)));
        assertEquals(RadioBackendProfile.UNKNOWN, RadioBackendProfile.forApkSha256("V.1.0.2409121625"));
    }

    @Test public void atotoA5lRequiresTheInspectedLegacyRadioApk() {
        String hash = "ffecf326da79c5d64e794f9cca4418e80f80eb30d341b4e173a8ddf36d8c6d1e";
        RadioBackendProfile profile = RadioBackendProfile.forApkSha256(hash);
        assertEquals(RadioBackendProfile.HCN_LEGACY_25, profile);
        assertTrue(profile.experimental);
        assertTrue(profile.isEnabledForDeviceControl());
        assertTrue(StockRadioUpdate.known("com.hcn.autoradio", hash));
        assertFalse(StockRadioUpdate.known("com.ts.MainUI", hash));
        for (String other : new String[]{"ATOTO A5L", "V.1.0.2504251037", "com.hcn.autoradio",
                hash.substring(0, 63) + "f"}) {
            assertEquals(RadioBackendProfile.UNKNOWN, RadioBackendProfile.forApkSha256(other));
        }
    }

    @Test public void ajUpdateChangesServiceContractWithoutEnablingV7Behavior() {
        String oldApk = "928dbcf773acefbddb778014a0a017768d593f2ede0d1557df225f85ab9ee53e";
        String newApk = "cfd33701bef5876949f1b3abcdadb3d488f34c870088d9290d9d031f7fafc46d";
        assertEquals(RadioBackendProfile.HCN_LEGACY_25, RadioBackendProfile.forApkSha256(oldApk));
        assertEquals(RadioBackendProfile.HCN_AJ_31, RadioBackendProfile.forApkSha256(newApk));
        String octoberApk = "d879ae8c67f6e917b86632e070e454418ab42bf7c9e4a1c1df15d6d0472b3764";
        assertEquals(RadioBackendProfile.HCN_AJ_31, RadioBackendProfile.forApkSha256(octoberApk));
        assertEquals(RadioBackendProfile.UNKNOWN, RadioBackendProfile.forApkSha256(octoberApk.substring(0, 63) + "0"));
        assertEquals(RadioBackendProfile.UNKNOWN, RadioBackendProfile.forApkSha256("AJ_2026.10.16.18_3_2424"));
        for (String hash : new String[]{oldApk, newApk, octoberApk}) {
            RadioBackendProfile profile = RadioBackendProfile.forApkSha256(hash);
            assertTrue(profile.experimental);
            assertTrue(profile.isHcn());
            assertTrue(profile.isEnabledForDeviceControl());
            assertTrue(StockRadioUpdate.known("com.hcn.autoradio", hash));
            assertFalse(StockRadioUpdate.known("com.ts.MainUI", hash));
            assertEquals(RadioBackendProfile.UNKNOWN, RadioBackendProfile.forApkSha256(hash.substring(1)));
        }
        assertEquals(RadioBackendProfile.UNKNOWN, RadioBackendProfile.forApkSha256("AJ_2026.07.15.20"));
        assertFalse(RadioBackendProfile.UNKNOWN.isHcn());
    }

    @Test public void hashComparisonAllowsUppercaseHex() {
        assertEquals(RadioBackendProfile.HCN_CURRENT_31,
                RadioBackendProfile.forApkSha256(RadioBackendProfile.V7_APK_SHA256.toUpperCase(Locale.ROOT)));
    }
    private static void assertMainUi(RadioBackendProfile expected, String hash) {
        assertEquals(expected, RadioBackendProfile.forApkSha256(hash));
        assertEquals(expected, RadioBackendProfile.forApkSha256(hash.toUpperCase(Locale.ROOT)));
        assertTrue(expected.isTs());
        assertTrue(expected.experimental);
        assertTrue(expected.isEnabledForDeviceControl());
        assertEquals("com.ts.MainUI", expected.stockPackage());
        assertTrue(StockRadioUpdate.known("com.ts.MainUI", hash));
        assertFalse(StockRadioUpdate.known("com.hcn.autoradio", hash));
        String changed = (hash.startsWith("0") ? "1" : "0") + hash.substring(1);
        assertEquals(RadioBackendProfile.UNKNOWN, RadioBackendProfile.forApkSha256(changed));
    }

    @Test public void inspectedMainUiVersionsOnlyEnableTheirOwnTsProfile() {
        assertMainUi(RadioBackendProfile.TS_8667Q_UI01_V15,
                "9dbdf07bb15f16d06d773e14f0fff8b5a70257918f69cd534d498e49eff21003");
        assertMainUi(RadioBackendProfile.TS_8259P_UI01_V13,
                "0fe8136a86cd78c104a0c3d42b2b836ca78fadbf823e7714948cbc90a125592b");
        assertMainUi(RadioBackendProfile.TS_8259P_V113,
                "e35d4aff1b0c7dfa9510e392443455af4a1f36a830f5dbaaa09b3c42f492c5c2");
        assertMainUi(RadioBackendProfile.TS_8667Q_V22,
                "b10030b68be9413a5ca5b74f7c38220cb4fd6daf8e602315e0cf6b6d9be66b14");
        assertMainUi(RadioBackendProfile.TS_8667Q_V28,
                "c00cbf1df0b028020451449dbc84ebfd1a5081271bdf2b08e6d10cbf6800962c");
        assertMainUi(RadioBackendProfile.TS_8667Q_V48,
                "158c29a329521061e15f8df1b94533bdb13fc7a93c77b27e5ff079bd372a76ab");
        assertMainUi(RadioBackendProfile.TS_8667Q_UI05_V36,
                "0e36c7c46f0464eff57fb2ea7b2ff0754028dadf3dfbf1fe8b87500a44e5c67e");
        assertMainUi(RadioBackendProfile.TS_8667Q_UI05_V45,
                "939630a6bf96bf6d9e1c0df65bbe321edbf5e4dff5fbbab7b3c0162a7b96a87d");
        assertMainUi(RadioBackendProfile.TS_8259P_V94,
                "1e7442fa628b2d30e822620bf1e49c9dd26a7b905f1761dd3076ad9bce045b95");
        assertMainUi(RadioBackendProfile.TS_AC8259_V115,
                "0c9af15504740594734b21e472abb9edbd6875feb50e1b98a8e97e1b6cbbc4cf");
        assertMainUi(RadioBackendProfile.TS_825X_V27,
                "ad6bb86af9ec4b660e2edf38febc51ed04b4c9865aea28f841cace01fdcc6abc");
        assertMainUi(RadioBackendProfile.TS_8667Q_V23,
                "9b164f151e7d74ac1b430372a7b75533a43753298d2ac1aaef145df50dfd7918");
        assertFalse(RadioBackendProfile.HCN_CURRENT_31.isTs());
        assertFalse(RadioBackendProfile.UNKNOWN.isTs());
        assertEquals(RadioBackendProfile.UNKNOWN, RadioBackendProfile.forApkSha256("com.ts.MainUI"));
        assertEquals(RadioBackendProfile.UNKNOWN, RadioBackendProfile.forApkSha256("Xtrons IAP12CTS"));
    }
    @Test public void unknownApksNeverDefaultToV7() {
        for (String unknown : new String[]{null, "", "com.hcn.autoradio", "Junsun V1",
                "Junsun V7", "MT8768", "V.1.0.2512261203", "0".repeat(64),
                RadioBackendProfile.V7_APK_SHA256 + "0",
                " " + RadioBackendProfile.MT8163_APK_SHA256}) {
            assertEquals(RadioBackendProfile.UNKNOWN, RadioBackendProfile.forApkSha256(unknown));
        }
    }
}
