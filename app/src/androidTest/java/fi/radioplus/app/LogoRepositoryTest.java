package fi.radioplus.app;

import android.app.AlertDialog;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.os.SystemClock;
import android.view.View;
import android.widget.Button;
import android.widget.ListView;
import android.widget.TextView;

import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONException;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import static org.junit.Assert.*;

/** Generated artwork and an in-memory repository; these tests never go online. */
public final class LogoRepositoryTest {
    private static final String BASE = "https://example.org/logos/index.json";
    private static final String OTHER = "https://example.com/index.json";

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final Context context = instrumentation.getTargetContext();
    private final SharedPreferences preferences =
            context.getSharedPreferences("radio_plus_logo_repositories", Context.MODE_PRIVATE);
    private final LogoRepositoryStore store = new LogoRepositoryStore(context);
    private final FakeDownloader downloader = new FakeDownloader(context);
    // Bands outside the tuner range keep the fixtures apart from real stations.
    private final FavoriteStation nova = new FavoriteStation(90, 1, "NOVA");
    private final FavoriteStation nrj = new FavoriteStation(90, 2, "NRJ");
    private final FavoriteStation custom = new FavoriteStation(90, 3, "Skyrock", "file:station_90_3.png");
    private final FavoriteStation unnamed = new FavoriteStation(90, 4, "");
    private final FavoriteStation broken = new FavoriteStation(90, 5, "Broken FM");
    private volatile Map<FavoriteStation, String> saved;
    private MainActivity activity;
    private LogoRepositoryDialog dialog;
    private String previous;

    @Before public void setUp() throws Exception {
        previous = preferences.getString("repositories", null);
        preferences.edit().remove("repositories").commit();
        for (FavoriteStation station : Arrays.asList(nova, nrj, custom, unnamed, broken)) store.forgetChoice(station);
        downloader.files.put(BASE, text("{\"name\":\"First\",\"logos\":["
                + "{\"name\":\"Radio Nova\",\"url\":\"nova.png\"},{\"name\":\"NRJ\",\"url\":\"nrj.png\"},"
                + "{\"name\":\"Skyrock\",\"url\":\"skyrock.png\"},{\"name\":\"Broken FM\",\"url\":\"missing.png\"}]}"));
        downloader.files.put(OTHER, text("{\"logos\":[{\"name\":\"NRJ\",\"url\":\"nrj.png\"}]}"));
        downloader.files.put("https://example.org/logos/nova.png", image(Color.RED));
        downloader.files.put("https://example.org/logos/nrj.png", image(Color.GREEN));
        downloader.files.put("https://example.com/nrj.png", image(Color.BLUE));
        downloader.files.put("https://example.org/logos/skyrock.png", image(Color.CYAN));
        File source = File.createTempFile("custom", ".png", context.getCacheDir());
        try (FileOutputStream output = new FileOutputStream(source)) { output.write(image(Color.BLACK)); }
        FavoriteLogoStore.importLogo(context, custom, Uri.fromFile(source));
        source.delete();
        store.save(new LogoRepositoryStore.Repository(BASE, "First"));
        store.save(new LogoRepositoryStore.Repository(OTHER, "Second"));
        activity = (MainActivity) instrumentation.startActivitySync(new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK).putExtra("preview", true));
    }

    @After public void tearDown() {
        for (FavoriteStation station : Arrays.asList(nova, nrj, custom, unnamed, broken)) store.forgetChoice(station);
        downloader.release.countDown();
        instrumentation.runOnMainSync(() -> {
            if (dialog != null) dialog.dismiss();
            activity.finish();
        });
        for (int i = 1; i <= 5; i++) FavoriteLogoStore.delete(context, "file:station_90_" + i + ".png");
        preferences.edit().putString("repositories", previous).commit();
    }

    @Test public void indexKeepsOnlyUsableHttpsImages() throws Exception {
        LogoIndex index = LogoIndex.parse(BASE, "\uFEFF{\"name\":null,\"logos\":["
                + "{\"name\":\" ici \",\"aliases\":[\"France Bleu\",null,\"\",\"ici\"],\"url\":\"img/ici 1.png\"},"
                + "{\"name\":\"CDN\",\"url\":\"https://cdn.example.org/a.webp?v=2\"},"
                + "{\"name\":null,\"url\":\"null-name.png\"},"
                + "{\"name\":\"NullUrl\",\"url\":null},"
                + "{\"name\":\"Cleartext\",\"url\":\"http://example.org/a.png\"},"
                + "{\"name\":\"Vector\",\"url\":\"a.SVG\"},{\"name\":\"No image\"},{\"url\":\"unnamed.png\"},"
                + "{\"name\":\"Local\",\"url\":\"file:///data/a.png\"},null,3]}");
        assertEquals("The host stands in for a missing name", "example.org", index.name);
        assertEquals(2, index.logos.size());
        assertEquals(Arrays.asList("ici", "France Bleu"), index.logos.get(0).names);
        assertEquals("https://example.org/logos/img/ici%201.png", index.logos.get(0).url);
        assertEquals("https://cdn.example.org/a.webp?v=2", index.logos.get(1).url);
    }

    @Test public void unusableIndexesAreRejected() {
        for (String json : new String[]{"", "<html></html>", "[]", "{}", "{\"logos\":[]}",
                "{\"logos\":[{\"name\":\"A\",\"url\":\"http://example.org/a.png\"}]}",
                "{\"logos\":" + String.join("", Collections.nCopies(200_000, "["))}) {
            try {
                LogoIndex.parse(BASE, json);
                fail("Accepted " + json.substring(0, Math.min(40, json.length())));
            } catch (JSONException expected) {
                // The dialog reports that the repository could not be loaded.
            }
        }
    }

    @Test public void repositoriesKeepTheirOrderWithoutDuplicates() {
        store.save(new LogoRepositoryStore.Repository(BASE, "Renamed"));
        List<LogoRepositoryStore.Repository> stored = store.load();
        assertEquals(2, stored.size());
        assertEquals("Renamed", stored.get(0).name);
        store.remove(BASE);
        assertEquals(1, store.load().size());
        assertEquals(OTHER, store.load().get(0).url);
    }

    @Test public void reviewedMatchesAreSavedForOfflineUse() throws Exception {
        showMatches();
        assertEquals("Ties come first", "NRJ · " + nrj.frequencyLabel(), rowText(0, android.R.id.text1));
        assertEquals("Radio Nova · First", detail("NOVA"));
        assertEquals("Artwork the user already has is kept",
                activity.getString(R.string.logo_match_skip), detail("Skyrock"));
        assertEquals(activity.getString(R.string.logo_match_none), rowText(4, android.R.id.text2));
        assertEquals(activity.getString(R.string.logo_match_save, 2), primary().getText().toString());

        click(R.id.logos_primary);
        waitFor(() -> saved != null);
        assertEquals("The missing image fails without affecting the others",
                Collections.singleton(nova), saved.keySet());
        File logo = FavoriteLogoStore.fileForToken(context, saved.get(nova));
        assertEquals(Color.RED, BitmapFactory.decodeFile(logo.getPath()).getPixel(10, 10));
        File kept = FavoriteLogoStore.fileForToken(context, custom.logo);
        assertEquals(Color.BLACK, BitmapFactory.decodeFile(kept.getPath()).getPixel(10, 10));
        waitFor(() -> !dialog.isShowing());
        String[] left = new File(context.getCacheDir(), "logo_downloads").list();
        assertTrue("Previews are temporary", left == null || left.length == 0);
    }

    @Test public void backCancelsADownloadWithoutChangingLogos() throws Exception {
        downloader.block = true;
        showMatches();
        click(R.id.logos_primary);
        assertTrue(downloader.blocked.await(5, TimeUnit.SECONDS));
        click(R.id.logos_back);
        downloader.release.countDown();
        SystemClock.sleep(500);
        assertTrue(dialog.isShowing());
        assertEquals("The matches are still there", 5, list().getAdapter().getCount());
        assertNull(saved);
        assertFalse(FavoriteLogoStore.fileForToken(context, "file:station_90_1.png").exists());
    }

    @Test public void cancelledPreviewCannotRepopulateTheCache() throws Exception {
        String url = "https://example.com/nrj.png";
        downloader.clear();
        downloader.block = true;
        java.util.concurrent.FutureTask<File> preview = new java.util.concurrent.FutureTask<>(
                () -> downloader.image(url));
        new Thread(preview).start();
        assertTrue(downloader.blocked.await(5, TimeUnit.SECONDS));
        downloader.clear();
        downloader.release.countDown();
        try {
            preview.get(5, TimeUnit.SECONDS);
            fail("A stale preview was cached");
        } catch (java.util.concurrent.ExecutionException expected) {
            assertTrue(expected.getCause() instanceof IOException);
        }
        downloader.files.put(url, image(Color.YELLOW));
        File fresh = downloader.image(url);
        assertEquals(Color.YELLOW, BitmapFactory.decodeFile(fresh.getPath()).getPixel(10, 10));
        downloader.clear();
    }

    @Test public void aSavedChoiceIsShownInsteadOfAskingAgain() {
        showMatches();
        choose("NRJ", 2);
        assertEquals("NRJ · example.com", detail("NRJ"));
        click(R.id.logos_primary);
        waitFor(() -> saved != null && !dialog.isShowing());

        FavoriteStation withLogo = nrj.withLogo(saved.get(nrj));
        FavoriteStation novaWithLogo = nova.withLogo(saved.get(nova));
        showMatches(novaWithLogo, withLogo, custom, unnamed, broken);
        assertEquals("NRJ · example.com", detail("NRJ"));
        assertEquals("Radio Nova · First", detail("NOVA"));
        assertEquals("Imported artwork has no repository name",
                activity.getString(R.string.logo_match_skip), detail("Skyrock"));
        assertEquals("Logos already in use are not downloaded again",
                activity.getString(R.string.logo_match_save, 1), primary().getText().toString());

        choose("NRJ", 2);
        assertEquals("Re-selecting the active logo refreshes its contents",
                activity.getString(R.string.logo_match_save, 2), primary().getText().toString());
        choose("NRJ", 1);
        assertEquals("NRJ · First", detail("NRJ"));
        assertEquals(activity.getString(R.string.logo_match_save, 2), primary().getText().toString());
        choose("NRJ", 0);
        assertEquals("The saved logo is still in use", "NRJ · example.com", detail("NRJ"));
        assertEquals(activity.getString(R.string.logo_match_save, 1), primary().getText().toString());
    }

    @Test public void sameAddressRefreshesOnlyAfterExplicitSelectionAndSave() throws Exception {
        showMatches();
        choose("NRJ", 2);
        click(R.id.logos_primary);
        waitFor(() -> saved != null && !dialog.isShowing());
        FavoriteStation existing = nrj.withLogo(saved.get(nrj));
        File file = FavoriteLogoStore.fileForToken(context, existing.logo);
        assertEquals(Color.BLUE, BitmapFactory.decodeFile(file.getPath()).getPixel(10, 10));

        saved = null;
        downloader.files.put("https://example.com/nrj.png", image(Color.YELLOW));
        showMatches(nova, existing, custom, unnamed, broken);
        choose("NRJ", 2);
        assertEquals(Color.BLUE, BitmapFactory.decodeFile(file.getPath()).getPixel(10, 10));
        click(R.id.logos_primary);
        waitFor(() -> saved != null && !dialog.isShowing());
        assertEquals(existing.logo, saved.get(existing));
        assertEquals(Color.YELLOW, BitmapFactory.decodeFile(file.getPath()).getPixel(10, 10));
    }

    @Test public void removingARepositoryForgetsOnlyItsChoices() {
        String image = "https://images.example.org/p.png?token=private-test-marker";
        store.choose(nova, choice(BASE, image));
        store.choose(nrj, choice(OTHER, image));
        assertFalse(preferences.getAll().toString().contains("private-test-marker"));
        store.remove(BASE);
        assertNull(store.choiceId(nova));
        assertEquals(LogoIndex.urlId(image), store.choiceId(nrj));
    }

    private static LogoIndex.Logo choice(String repository, String image) {
        return new LogoIndex.Logo(image, Collections.singletonList("Test"), "Test", LogoIndex.urlId(repository));
    }

    @Test public void aChoiceSurvivesClosingWithoutSaving() {
        showMatches();
        choose("NRJ", 2);
        instrumentation.runOnMainSync(dialog::dismiss);
        showMatches();
        assertEquals("NRJ · example.com", detail("NRJ"));
        assertEquals(activity.getString(R.string.logo_match_save, 3), primary().getText().toString());
    }

    @Test public void keepingAStationWithoutALogoIsRemembered() {
        String skipped = activity.getString(R.string.logo_match_skip);
        showMatches();
        choose("NRJ", 0);
        choose("NOVA", 0);
        instrumentation.runOnMainSync(dialog::dismiss);
        showMatches();
        assertEquals(skipped, detail("NRJ"));
        assertEquals("Also when the match is certain", skipped, detail("NOVA"));
        instrumentation.runOnMainSync(dialog::dismiss);
        store.forgetChoice(nrj);
        showMatches();
        assertNotEquals("Forgetting asks again", skipped, detail("NRJ"));
    }

    @Test public void aRenamedStationIsMatchedAgain() {
        store.skip(nova);
        assertTrue(store.skipped(nova));
        assertFalse(store.skipped(nova.withName("Radio Nova")));
        store.choose(nova, choice(BASE, BASE));
        assertFalse(store.skipped(nova));
        assertEquals(LogoIndex.urlId(BASE), store.choiceId(nova));
    }

    @Test public void removingALogoByHandForgetsTheChoice() throws Exception {
        FavoriteStation station = new StationStore(context).load().get(0);
        store.choose(station, choice(BASE, BASE));
        java.lang.reflect.Method remove = MainActivity.class.getDeclaredMethod(
                "setFavoriteLogo", FavoriteStation.class, String.class);
        remove.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                remove.invoke(activity, station, StationLogoResolver.NO_LOGO);
            } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
        });
        assertNull(store.choiceId(station));
        new StationStore(context).save(station);
    }

    private void choose(String station, int option) {
        instrumentation.runOnMainSync(() -> {
            for (int i = 0; i < list().getAdapter().getCount(); i++) {
                View row = list().getAdapter().getView(i, null, list());
                if (!((TextView) row.findViewById(android.R.id.text1)).getText().toString().startsWith(station)) continue;
                list().performItemClick(row, i, i);
                ListView options = picker().getListView();
                options.performItemClick(options.getAdapter().getView(option, null, options), option, option);
                return;
            }
            throw new AssertionError("No row for " + station);
        });
        instrumentation.waitForIdleSync();
    }

    private AlertDialog picker() {
        try {
            java.lang.reflect.Field child = LogoRepositoryDialog.class.getDeclaredField("child");
            child.setAccessible(true);
            return (AlertDialog) child.get(dialog);
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private void showMatches() { showMatches(nova, nrj, custom, unnamed, broken); }

    private void showMatches(FavoriteStation... stations) {
        instrumentation.runOnMainSync(() -> {
            dialog = new LogoRepositoryDialog(activity, Arrays.asList(stations),
                    downloader, tokens -> saved = new HashMap<>(tokens));
            dialog.show();
        });
        assertEquals(2, list().getAdapter().getCount());
        click(R.id.logos_primary);
        waitFor(() -> list().getAdapter().getCount() == 5);
    }

    private ListView list() { return dialog.findViewById(R.id.logos_list); }
    private Button primary() { return dialog.findViewById(R.id.logos_primary); }

    private void click(int id) {
        instrumentation.runOnMainSync(() -> assertTrue(dialog.findViewById(id).performClick()));
    }

    private String detail(String station) {
        for (int i = 0; i < list().getAdapter().getCount(); i++) {
            if (rowText(i, android.R.id.text1).startsWith(station)) return rowText(i, android.R.id.text2);
        }
        throw new AssertionError("No row for " + station);
    }

    private String rowText(int position, int id) {
        String[] result = new String[1];
        instrumentation.runOnMainSync(() -> {
            View row = list().getAdapter().getView(position, null, list());
            result[0] = ((TextView) row.findViewById(id)).getText().toString();
        });
        return result[0];
    }

    private void waitFor(BooleanSupplier condition) {
        long deadline = SystemClock.elapsedRealtime() + 5000;
        boolean[] met = new boolean[1];
        while (!met[0] && SystemClock.elapsedRealtime() < deadline) {
            instrumentation.runOnMainSync(() -> met[0] = condition.getAsBoolean());
            SystemClock.sleep(20);
        }
        assertTrue("Timed out", met[0]);
    }

    private static byte[] text(String value) { return value.getBytes(StandardCharsets.UTF_8); }

    private static byte[] image(int color) {
        Bitmap bitmap = Bitmap.createBitmap(60, 40, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(color);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, output);
        bitmap.recycle();
        return output.toByteArray();
    }

    private static final class FakeDownloader extends LogoDownloader {
        final Map<String, byte[]> files = new ConcurrentHashMap<>();
        final CountDownLatch blocked = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        volatile boolean block;

        FakeDownloader(Context context) { super(context); }

        @Override byte[] fetch(String url, int limit) throws IOException {
            if (block && !url.endsWith(".json")) {
                blocked.countDown();
                try {
                    release.await();
                } catch (InterruptedException closed) {
                    throw new IOException(closed);
                }
            }
            byte[] data = files.get(url);
            if (data == null) throw new IOException("HTTP 404");
            return data;
        }
    }
}
