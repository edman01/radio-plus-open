package fi.radioplus.app;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.*;

public final class StockRadioUpdateTest {
    @Rule public final TemporaryFolder files = new TemporaryFolder();

    private File archive(int dex, int nativeLib, int icon) throws Exception {
        File file = files.newFile();
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(file))) {
            for (String name : new String[]{"classes.dex", "lib/arm64-v8a/libfm.so", "res/icon.png"}) {
                zip.putNextEntry(new ZipEntry(name));
                zip.write(name.startsWith("res/") ? icon : name.endsWith("dex") ? dex : nativeLib);
                zip.closeEntry();
            }
        }
        return file;
    }

    @Test public void cosmeticUpdatesRetainOnlyTheVerifiedPackageAndCode() throws Exception {
        byte[] signer = {1};
        String identity = StockRadioUpdate.identity(archive(1, 2, 3), signer);
        assertFalse(identity.isEmpty());
        String updated = StockRadioUpdate.identity(archive(1, 2, 4), signer);
        assertEquals(identity, updated);
        for (String hash : new String[]{RadioBackendProfile.V7_APK_SHA256,
                RadioBackendProfile.V7_20260918_APK_SHA256, RadioBackendProfile.MT8163_APK_SHA256,
                RadioBackendProfile.MT8163_20240912_APK_SHA256,
                RadioBackendProfile.MT8163_20250919_APK_SHA256, RadioBackendProfile.MT8163_20260617_APK_SHA256,
                RadioBackendProfile.MT8163_20260915_APK_SHA256,
                RadioBackendProfile.NWD_230_RADIO_SHA256, RadioBackendProfile.NWD_G5_RADIO_SHA256,
                RadioBackendProfile.NWD_QS8_RADIO_SHA256, RadioBackendProfile.SPD_RADIO_SHA256,
                RadioBackendProfile.REGLINK_S574_SERVICE_SHA256, RadioBackendProfile.REGLINK_S602_SERVICE_SHA256,
                RadioBackendProfile.REGLINK_S618_SERVICE_SHA256}) {
            String pkg = RadioBackendProfile.forApkSha256(hash).stockPackage();
            String saved = identity + ":" + hash;
            assertEquals(hash, StockRadioUpdate.match(pkg, updated, saved));
            assertEquals("", StockRadioUpdate.match("another.package", updated, saved));
            assertEquals("", StockRadioUpdate.match(pkg, updated, ""));
        }
        for (RadioBackendProfile profile : RadioBackendProfile.values()) {
            if (!profile.isTs()) continue;
            String saved = identity + ":" + profile.mainUiSha256;
            assertEquals(profile.mainUiSha256, StockRadioUpdate.match("com.ts.MainUI", updated, saved));
            assertEquals("", StockRadioUpdate.match("another.package", updated, saved));
            assertEquals("", StockRadioUpdate.match("com.ts.MainUI", updated, ""));
        }
        String v7 = identity + ":" + RadioBackendProfile.V7_APK_SHA256;
        for (String changed : new String[]{StockRadioUpdate.identity(archive(2, 2, 3), signer),
                StockRadioUpdate.identity(archive(1, 3, 3), signer),
                StockRadioUpdate.identity(archive(1, 2, 3), new byte[]{2}), ""})
            assertEquals("", StockRadioUpdate.match("com.hcn.autoradio", changed, v7));
    }

    @Test public void companionUpdatesStillRequireTheCorrectPair() {
        for (String known : new String[]{RadioBackendProfile.NWD_230_KERNEL_SHA256,
                RadioBackendProfile.NWD_230_KERNEL_263_SHA256}) {
            String saved = "code:" + known;
            String hash = StockRadioUpdate.match("com.nwd.kernel", "code", saved);
            assertEquals(known, hash);
            assertTrue(RadioBackendProfile.verifiedNwdPair(RadioBackendProfile.NWD_230_RADIO_SHA256, hash));
            assertFalse(RadioBackendProfile.verifiedNwdPair(RadioBackendProfile.NWD_G5_RADIO_SHA256, hash));
            assertEquals("", StockRadioUpdate.match("com.nwd.kernel", "changed", saved));
            assertEquals("", StockRadioUpdate.match("com.nwd.radio.service", "code", saved));
            assertEquals("", StockRadioUpdate.match("com.reglink.apps.radio", "code", saved));
        }
        assertEquals("", StockRadioUpdate.match("com.ts.MainUI", "code", "code:" + "0".repeat(64)));
    }
}
