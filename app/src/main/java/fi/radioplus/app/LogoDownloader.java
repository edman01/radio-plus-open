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

/**
 * The only network access in Radio+. It fetches the repositories the user added.
 *
 * <p>Previews stay cached for one search. Confirming a match reuses the
 * preview, while a new search can pick up updated artwork at the same URL.</p>
 */
class LogoDownloader {
    private static final int TIMEOUT_MS = 15_000;
    private static final int MAX_INDEX_BYTES = 4 * 1024 * 1024;
    private static final int MAX_IMAGE_BYTES = 5 * 1024 * 1024;

    private final File directory;
    private volatile int generation;

    LogoDownloader(Context context) {
        directory = new File(context.getCacheDir(), "logo_downloads");
    }

    /** Blocks; call from a worker thread. */
    LogoIndex index(String url) throws IOException, JSONException {
        return LogoIndex.parse(url, new String(fetch(url, MAX_INDEX_BYTES), StandardCharsets.UTF_8));
    }

    /** Blocks; call from a worker thread. */
    File image(String url) throws IOException {
        int search = generation;
        File file = new File(directory, LogoIndex.urlId(url));
        if (file.isFile()) return file;
        byte[] data = fetch(url, MAX_IMAGE_BYTES);
        Files.createDirectories(directory.toPath());
        File temporary = File.createTempFile("logo", ".tmp", directory);
        try {
            Files.write(temporary.toPath(), data);
            synchronized (this) {
                // A download can finish after Back, a new search or closing the dialog.
                if (search != generation) throw new IOException("Logo search ended");
                if (!file.isFile()) Files.move(temporary.toPath(), file.toPath());
            }
        } finally {
            Files.deleteIfExists(temporary.toPath());
        }
        return file;
    }

    synchronized void clear() {
        generation++;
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
            connection.setUseCaches(false);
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
}
