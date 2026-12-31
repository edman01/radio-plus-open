package fi.radioplus.app;

import android.content.Context;

import org.json.JSONException;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * The only network access in Radio+. It fetches the repositories the user added.
 *
 * <p>Previews stay in the cache until the dialog closes, so confirming a match
 * does not download the same image again.</p>
 */
class LogoDownloader {
    private static final int TIMEOUT_MS = 15_000;
    private static final int MAX_INDEX_BYTES = 4 * 1024 * 1024;
    private static final int MAX_IMAGE_BYTES = 5 * 1024 * 1024;

    private final File directory;

    LogoDownloader(Context context) {
        directory = new File(context.getCacheDir(), "logo_downloads");
    }

    /** Blocks; call from a worker thread. */
    LogoIndex index(String url) throws IOException, JSONException {
        return LogoIndex.parse(url, new String(fetch(url, MAX_INDEX_BYTES), StandardCharsets.UTF_8));
    }

    /** Blocks; call from a worker thread. */
    File image(String url) throws IOException {
        File file = new File(directory, fileName(url));
        if (file.isFile()) return file;
        byte[] data = fetch(url, MAX_IMAGE_BYTES);
        Files.createDirectories(directory.toPath());
        File temporary = File.createTempFile("logo", ".tmp", directory);
        try {
            Files.write(temporary.toPath(), data);
            Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary.toPath());
        }
        return file;
    }

    void clear() {
        File[] files = directory.listFiles();
        if (files == null) return;
        for (File file : files) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    byte[] fetch(String url, int limit) throws IOException {
        URL address = new URL(url);
        if (!"https".equals(address.getProtocol())) throw new IOException("Only HTTPS is allowed");
        HttpURLConnection connection = (HttpURLConnection) address.openConnection();
        try {
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            // Android's default value would reveal the head unit model and firmware.
            connection.setRequestProperty("User-Agent", "RadioPlus");
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) throw new IOException("HTTP " + status);
            try (InputStream input = connection.getInputStream()) {
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                byte[] buffer = new byte[16 * 1024];
                for (int count; (count = input.read(buffer)) != -1; ) {
                    if (output.size() + count > limit) throw new IOException("Download is too large");
                    output.write(buffer, 0, count);
                }
                return output.toByteArray();
            }
        } finally {
            connection.disconnect();
        }
    }

    private static String fileName(String url) {
        try {
            StringBuilder name = new StringBuilder();
            for (byte value : MessageDigest.getInstance("SHA-256").digest(url.getBytes(StandardCharsets.UTF_8))) {
                name.append(Character.forDigit((value >> 4) & 0xf, 16)).append(Character.forDigit(value & 0xf, 16));
            }
            return name.toString();
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
