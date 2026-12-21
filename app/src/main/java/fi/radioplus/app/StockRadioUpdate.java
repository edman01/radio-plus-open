package fi.radioplus.app;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Enumeration;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Compare installed data only. Never load a vendor class or try a command to guess a profile. */
final class StockRadioUpdate {
    private static final long PAYLOAD_LIMIT = 128L * 1024 * 1024;
    private static final String V7_ID =
            "c8a2e9bccf597c2fb6dc66bee293fc13f2fc47ec77bc6b2b0d52c11f51192ab8:"
            + "885ff930db7d657e8f74863d52add5ff325df6a7e0a9b4b1f7fc1db886dc53cd";

    private StockRadioUpdate() {}

    static boolean known(String pkg, String hash) {
        RadioBackendProfile profile = RadioBackendProfile.forApkSha256(hash);
        if (profile != RadioBackendProfile.UNKNOWN) return pkg.equals(profile.stockPackage());
        switch (pkg) {
            case "com.nwd.kernel":
                return RadioBackendProfile.NWD_KERNEL_SHA256.equals(hash)
                        || RadioBackendProfile.NWD_230_KERNEL_SHA256.equals(hash)
                        || RadioBackendProfile.NWD_230_KERNEL_263_SHA256.equals(hash)
                        || RadioBackendProfile.NWD_QS8_KERNEL_SHA256.equals(hash)
                        || RadioBackendProfile.NWD_G5_KERNEL_SHA256.equals(hash);
            case "com.reglink.apps.radio":
                return RadioBackendProfile.REGLINK_S540_RADIO_SHA256.equals(hash)
                        || RadioBackendProfile.REGLINK_S574_RADIO_SHA256.equals(hash)
                        || RadioBackendProfile.REGLINK_S602_RADIO_SHA256.equals(hash)
                        || RadioBackendProfile.REGLINK_S618_RADIO_SHA256.equals(hash);
            case "com.reglink.apps.mtkradio":
                return RadioBackendProfile.REGLINK_S540_TUNER_SHA256.equals(hash)
                        || RadioBackendProfile.REGLINK_S618_TUNER_SHA256.equals(hash);
            default:
                return false;
        }
    }

    // Only an exact, allowlisted APK may establish a baseline. A match never
    // becomes a new baseline, so a sequence of updates cannot widen the checks.
    static String match(String pkg, String identity, String baseline) {
        if (identity.isEmpty()) return "";
        if (RadioBackendContract.PACKAGE_NAME.equals(pkg) && V7_ID.equals(identity))
            return RadioBackendProfile.V7_20260918_APK_SHA256;
        if (baseline.length() != 65 + identity.length() || !baseline.startsWith(identity + ":")) return "";
        String original = baseline.substring(identity.length() + 1);
        // UIS8581A versions have incompatible service maps. Require exact APKs.
        if (RadioBackendProfile.isUis8581Legacy(original)
                || RadioBackendProfile.ZE_20260317_APK_SHA256.equalsIgnoreCase(original)) return "";
        return known(pkg, original) ? original : "";
    }

    static String identity(File apk, byte[] signer) throws IOException, NoSuchAlgorithmException {
        if (signer == null || signer.length == 0) return "";
        MessageDigest payload = MessageDigest.getInstance("SHA-256");
        MessageDigest entryHash = MessageDigest.getInstance("SHA-256");
        // Canonical entry order makes zip alignment, compression, and timestamps irrelevant.
        try (ZipFile zip = new ZipFile(apk)) {
            if (zip.size() > 32768) return "";
            TreeMap<String, ZipEntry> files = new TreeMap<>();
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (entry.isDirectory() || name.startsWith("res/") || name.startsWith("META-INF/")
                        || name.equals("AndroidManifest.xml") || name.equals("resources.arsc")) continue;
                if (name.indexOf(0) >= 0 || files.put(name, entry) != null) return "";
            }
            if (!files.containsKey("classes.dex")) return "";
            byte[] buffer = new byte[32768];
            long total = 0;
            for (ZipEntry entry : files.values()) {
                payload.update(entry.getName().getBytes(StandardCharsets.UTF_8));
                payload.update((byte) 0);
                try (InputStream input = zip.getInputStream(entry)) {
                    int n;
                    while ((n = input.read(buffer)) != -1) {
                        total += n;
                        if (total > PAYLOAD_LIMIT) return "";
                        entryHash.update(buffer, 0, n);
                    }
                }
                payload.update(entryHash.digest());
            }
        }
        return hex(entryHash.digest(signer)) + ":" + hex(payload.digest());
    }

    static String hex(byte[] bytes) {
        StringBuilder hex = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            hex.append(Character.forDigit((value >>> 4) & 15, 16));
            hex.append(Character.forDigit(value & 15, 16));
        }
        return hex.toString();
    }
}
