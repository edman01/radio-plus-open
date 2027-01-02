package fi.radioplus.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.Log;
import android.util.LruCache;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Manages logo repositories, then matches their logos with the saved stations.
 *
 * <p>Nothing changes until the user saves the reviewed matches. Saved logos go
 * through {@link FavoriteLogoStore}, so they work offline like imported ones.</p>
 */
final class LogoRepositoryDialog extends Dialog {
    private static final String TAG = "JunsunRadioPlus";
    private static final int PREVIEW_DIMENSION = 256;

    private final Activity activity;
    private final List<FavoriteStation> stations;
    private final LogoDownloader downloader;
    private final Consumer<Map<FavoriteStation, String>> saved;
    private final LogoRepositoryStore store;
    private final ExecutorService executor = Executors.newFixedThreadPool(4);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final LruCache<String, Bitmap> previews = new LruCache<>(48);
    private final Map<String, Integer> loadingPreviews = new LinkedHashMap<>();
    private final Set<String> failedPreviews = new HashSet<>();
    private final int accent;

    private final TextView heading, intro, status;
    private final ListView list;
    private final View busy;
    private final Button add, primary;

    private List<LogoRepositoryStore.Repository> repositories;
    /** Null while the repository list is shown. */
    private List<LogoMatcher.Row> rows;
    private AlertDialog child;
    /** Results of older work are dropped after Back, Cancel or closing. */
    private volatile int work;
    /** Guarded by {@code this}: keeps {@link #onStop()} from clearing files mid-import. */
    private boolean importing;
    private boolean closed;

    LogoRepositoryDialog(Activity activity, List<FavoriteStation> stations, LogoDownloader downloader,
            Consumer<Map<FavoriteStation, String>> saved) {
        super(activity, R.style.RadioDialogTheme);
        this.activity = activity;
        this.stations = stations;
        this.downloader = downloader;
        this.saved = saved;
        store = new LogoRepositoryStore(activity);
        accent = new RadioPalette(activity).menuAccent;
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setTitle(R.string.logo_repos_title);
        setContentView(R.layout.dialog_logo_repository);
        setCanceledOnTouchOutside(false);
        heading = findViewById(R.id.logos_heading);
        if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        intro = findViewById(R.id.logos_intro);
        status = findViewById(R.id.logos_status);
        busy = findViewById(R.id.logos_busy);
        list = findViewById(R.id.logos_list);
        add = findViewById(R.id.logos_add);
        primary = findViewById(R.id.logos_primary);
        add.setBackground(buttonBackground());
        primary.setBackground(buttonBackground());
        findViewById(R.id.logos_back).setOnClickListener(v -> back());
        add.setOnClickListener(v -> askAddress(""));
        primary.setOnClickListener(v -> {
            if (rows == null) findLogos();
            else saveLogos();
        });
        list.setOnItemClickListener((parent, view, position, id) -> {
            if (busy.getVisibility() == View.VISIBLE) return;
            if (rows == null) confirmRemoval(repositories.get(position));
            else chooseLogo(rows.get(position));
        });
        Window window = getWindow();
        if (window != null) {
            View viewport = activity.findViewById(android.R.id.content);
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setLayout(Math.max(1, Math.min(dp(920), viewport.getWidth() - dp(28))),
                    Math.max(1, Math.min(dp(640), viewport.getHeight() - dp(24))));
            window.setDimAmount(.72f);
        }
        showRepositories();
    }

    private void showRepositories() {
        rows = null;
        repositories = store.load();
        heading.setText(R.string.logo_repos_title);
        intro.setText(R.string.logo_repos_intro);
        List<LogoRepositoryStore.Repository> shown = repositories;
        list.setAdapter(new Rows(shown.size()) {
            @Override void bind(int position, View row) {
                LogoRepositoryStore.Repository item = shown.get(position);
                row.findViewById(R.id.match_logo).setVisibility(View.GONE);
                text(row, item.name, item.url);
                ImageView remove = row.findViewById(android.R.id.icon);
                remove.setImageResource(R.drawable.ic_delete);
                remove.setContentDescription(activity.getString(R.string.logo_repos_remove));
            }
        });
        add.setVisibility(View.VISIBLE);
        primary.setText(R.string.logo_match_find);
        setBusy(null);
    }

    private void askAddress(String initial) {
        EditText input = new EditText(activity);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setHint(R.string.logo_repos_address);
        input.setText(initial);
        input.setSelection(input.length());
        input.setTextSize(21);
        input.setMinHeight(dp(66));
        int padding = activity.getResources().getDimensionPixelSize(R.dimen.dialog_input_padding);
        input.setPadding(padding, padding, padding, padding);
        AlertDialog dialog = new AlertDialog.Builder(activity).setTitle(R.string.logo_repos_add).setView(input)
                .setNegativeButton(R.string.message_017, null)
                .setPositiveButton(R.string.message_077, null).create();
        showChild(dialog);
        // Keep the dialog open while the address is invalid.
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String url = LogoIndex.repositoryUrl(input.getText().toString());
            if (url == null) {
                input.setError(activity.getString(R.string.logo_repos_invalid));
                return;
            }
            dialog.dismiss();
            addRepository(url);
        });
    }

    private void addRepository(String url) {
        int task = start(activity.getString(R.string.logo_match_loading));
        executor.execute(() -> {
            LogoIndex index = load(url);
            post(task, () -> {
                if (index == null) {
                    setBusy(null);
                    toast(activity.getString(R.string.logo_repos_failed));
                    askAddress(url);
                    return;
                }
                store.save(new LogoRepositoryStore.Repository(url, index.name));
                showRepositories();
                toast(index.name + " · " + activity.getString(R.string.logo_repos_count, index.logos.size()));
            });
        });
    }

    private void confirmRemoval(LogoRepositoryStore.Repository repository) {
        showChild(new AlertDialog.Builder(activity).setTitle(R.string.logo_repos_remove)
                .setMessage(repository.name + "\n" + repository.url)
                .setNegativeButton(R.string.message_017, null)
                .setPositiveButton(R.string.message_075, (dialog, which) -> {
                    store.remove(repository.url);
                    showRepositories();
                }).create());
    }

    private void findLogos() {
        if (stations.isEmpty()) {
            toast(activity.getString(R.string.message_055));
            return;
        }
        previews.evictAll();
        failedPreviews.clear();
        loadingPreviews.clear();
        List<LogoRepositoryStore.Repository> sources = repositories;
        int task = start(activity.getString(R.string.logo_match_loading));
        executor.execute(() -> {
            downloader.clear();
            List<LogoIndex.Logo> logos = new ArrayList<>();
            List<String> unavailable = new ArrayList<>();
            for (LogoRepositoryStore.Repository source : sources) {
                if (task != work) return;
                LogoIndex index = load(source.url);
                if (index == null) unavailable.add(source.name);
                else logos.addAll(index.logos);
            }
            List<LogoMatcher.Row> found = logos.isEmpty() ? null : match(logos);
            post(task, () -> {
                if (!unavailable.isEmpty()) toast(String.join(", ", unavailable) + "\n"
                        + activity.getString(R.string.logo_repos_failed));
                if (found == null) setBusy(null);
                else showMatches(found);
            });
        });
    }

    private List<LogoMatcher.Row> match(List<LogoIndex.Logo> logos) {
        LogoMatcher matcher = new LogoMatcher(logos);
        List<LogoMatcher.Row> result = new ArrayList<>();
        for (FavoriteStation station : stations) {
            // A frequency is not a name to search for.
            String name = station.hasGeneratedFrequencyName() ? "" : station.name;
            File logo = FavoriteLogoStore.fileForToken(activity, station.logo);
            result.add(new LogoMatcher.Row(station, matcher.match(name), logo != null && logo.isFile(),
                    store.choiceId(station), store.skipped(station)));
        }
        Collections.sort(result, (a, b) -> Integer.compare(a.rank(), b.rank()));
        return result;
    }

    private void showMatches(List<LogoMatcher.Row> found) {
        rows = found;
        heading.setText(R.string.logo_match_title);
        intro.setText(R.string.logo_match_hint);
        list.setAdapter(new Rows(found.size()) {
            @Override public boolean areAllItemsEnabled() { return false; }
            @Override public boolean isEnabled(int position) { return !found.get(position).matches.isEmpty(); }

            @Override void bind(int position, View view) {
                LogoMatcher.Row row = found.get(position);
                text(view, stationTitle(row.station), describe(row));
                view.setAlpha(row.matches.isEmpty() ? .55f : 1f);
                TextView detail = view.findViewById(android.R.id.text2);
                detail.setTextColor(row.undecided ? accent : 0xffadbed0);
                LogoIndex.Logo shown = row.shown();
                preview(view.findViewById(R.id.match_logo), shown);
                ImageView icon = view.findViewById(android.R.id.icon);
                icon.setVisibility(row.matches.isEmpty() ? View.INVISIBLE : View.VISIBLE);
                icon.setImageResource(shown != null ? R.drawable.ic_station_check : R.drawable.simple_chevron);
                // Only logos that will be downloaded stand out.
                icon.setColorFilter(row.chosen != null ? accent : 0xffadbed0);
                icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            }
        });
        add.setVisibility(View.GONE);
        setBusy(null);
    }

    private String describe(LogoMatcher.Row row) {
        LogoIndex.Logo shown = row.shown();
        if (shown != null) return shown.name() + " · " + shown.repository;
        if (row.undecided) return activity.getString(R.string.logo_repos_count, row.matches.size())
                + " · " + activity.getString(R.string.logo_match_choose);
        return activity.getString(row.matches.isEmpty() ? R.string.logo_match_none : R.string.logo_match_skip);
    }

    private void chooseLogo(LogoMatcher.Row row) {
        Rows options = new Rows(row.matches.size() + 1) {
            @Override void bind(int position, View view) {
                LogoIndex.Logo logo = position == 0 ? null : row.matches.get(position - 1).logo;
                text(view, logo == null ? activity.getString(R.string.logo_match_skip) : logo.name(),
                        logo == null ? "" : logo.repository);
                preview(view.findViewById(R.id.match_logo), logo);
                ImageView icon = view.findViewById(android.R.id.icon);
                icon.setImageResource(R.drawable.ic_station_check);
                icon.setColorFilter(accent);
                icon.setVisibility(logo == row.shown() && !row.undecided ? View.VISIBLE : View.INVISIBLE);
                icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            }
        };
        showChild(new AlertDialog.Builder(activity).setTitle(stationTitle(row.station))
                .setAdapter(options, (dialog, position) -> {
                    row.select(position == 0 ? null : row.matches.get(position - 1).logo);
                    // With a logo in place, the choice only counts once it has replaced that logo.
                    if (!row.hasLogo && row.chosen == null) store.skip(row.station);
                    else if (!row.hasLogo) store.choose(row.station, row.chosen);
                    ((BaseAdapter) list.getAdapter()).notifyDataSetChanged();
                    updateButtons(true);
                }).setNegativeButton(R.string.message_017, null).create());
    }

    private void saveLogos() {
        Map<FavoriteStation, LogoIndex.Logo> selection = new LinkedHashMap<>();
        for (LogoMatcher.Row row : rows) if (row.chosen != null) selection.put(row.station, row.chosen);
        int total = selection.size();
        int task = start(activity.getString(R.string.logo_match_saving, 0, total));
        executor.execute(() -> {
            // Finish the slow part first: Back can still cancel without changing any logo.
            Map<FavoriteStation, File> files = new LinkedHashMap<>();
            int done = 0;
            for (Map.Entry<FavoriteStation, LogoIndex.Logo> entry : selection.entrySet()) {
                if (task != work) return;
                try {
                    files.put(entry.getKey(), downloader.image(entry.getValue().url));
                } catch (Exception error) {
                    logFailure("Station logo download failed", error);
                }
                int progress = ++done;
                post(task, () -> status.setText(activity.getString(R.string.logo_match_saving, progress, total)));
            }
            synchronized (this) {
                if (task != work || closed) return;
                importing = true;
            }
            Map<FavoriteStation, String> tokens = new LinkedHashMap<>();
            boolean clearAfterImport;
            try {
                SupportTestLog.event(SupportTestLog.Event.LOGO_IMPORT);
                files.forEach((station, file) -> {
                    try {
                        tokens.put(station, FavoriteLogoStore.importLogo(activity, station, Uri.fromFile(file)));
                    } catch (Exception error) {
                        logFailure("Station logo import failed", error);
                    }
                });
            } finally {
                synchronized (this) {
                    importing = false;
                    clearAfterImport = closed;
                }
                if (clearAfterImport) {
                    downloader.clear();
                    executor.shutdownNow();
                }
            }
            // The files are already replaced, so apply them even if the dialog just closed.
            mainHandler.post(() -> {
                for (FavoriteStation station : tokens.keySet()) {
                    store.choose(station, selection.get(station));
                }
                saved.accept(tokens);
                if (!activity.isFinishing() && !activity.isDestroyed()) {
                    int failed = total - tokens.size();
                    toast(activity.getString(R.string.logo_match_saved, tokens.size()) + (failed == 0 ? ""
                            : " · " + activity.getString(R.string.logo_match_failed, failed)));
                }
                if (task == work) dismiss();
            });
        });
    }

    private static void logFailure(String message, Exception error) {
        // Network and JSON exceptions may include private URLs or parts of the index.
        Log.w(TAG, message + " (" + error.getClass().getSimpleName() + ")");
    }

    /** Blocks; returns null when the repository cannot be used. */
    private LogoIndex load(String url) {
        try {
            return downloader.index(url);
        } catch (Exception error) {
            logFailure("Logo repository could not be loaded", error);
            return null;
        }
    }

    private void preview(ImageView view, LogoIndex.Logo logo) {
        String url = logo == null ? null : logo.url;
        Bitmap cached = url == null ? null : previews.get(url);
        showPreview(view, cached);
        if (url == null || cached != null || failedPreviews.contains(url)) return;
        int task = work;
        if (loadingPreviews.putIfAbsent(url, task) != null) return;
        executor.execute(() -> {
            if (task != work) {
                mainHandler.post(() -> loadingPreviews.remove(url, task));
                return;
            }
            Bitmap bitmap = null;
            try {
                bitmap = FavoriteLogoStore.decodeFile(downloader.image(url), PREVIEW_DIMENSION);
            } catch (Exception error) {
                logFailure("Logo preview could not be loaded", error);
            }
            Bitmap result = bitmap;
            mainHandler.post(() -> {
                loadingPreviews.remove(url, task);
                if (task != work) return;
                if (result == null) {
                    failedPreviews.add(url);
                    return;
                }
                previews.put(url, result);
                if (list.getAdapter() instanceof BaseAdapter) ((BaseAdapter) list.getAdapter()).notifyDataSetChanged();
                if (child != null && child.isShowing() && child.getListView() != null
                        && child.getListView().getAdapter() instanceof BaseAdapter) {
                    ((BaseAdapter) child.getListView().getAdapter()).notifyDataSetChanged();
                }
            });
        });
    }

    private void showPreview(ImageView view, Bitmap bitmap) {
        StationLogoDrawable logo = bitmap == null ? null
                : new StationLogoDrawable(bitmap, activity.getResources().getDisplayMetrics().density);
        view.setImageDrawable(logo);
        view.setBackgroundColor(logo == null ? 0xff171f2a : logo.backdrop());
    }

    private int start(String message) {
        setBusy(message);
        return ++work;
    }

    private void post(int task, Runnable action) {
        mainHandler.post(() -> { if (task == work) action.run(); });
    }

    private void setBusy(String message) {
        busy.setVisibility(message == null ? View.GONE : View.VISIBLE);
        if (message != null) status.setText(message);
        updateButtons(message == null);
    }

    private void updateButtons(boolean idle) {
        int count = 0;
        if (rows != null) {
            for (LogoMatcher.Row row : rows) if (row.chosen != null) count++;
            primary.setText(activity.getString(R.string.logo_match_save, count));
        }
        add.setEnabled(idle);
        primary.setEnabled(idle && (rows == null ? !repositories.isEmpty() : count > 0));
    }

    private synchronized boolean isImporting() { return importing; }

    private void back() {
        if (isImporting()) return;
        boolean working = busy.getVisibility() == View.VISIBLE;
        work++;
        if (working) {
            setBusy(null);
            if (rows != null) {
                loadingPreviews.clear();
                ((BaseAdapter) list.getAdapter()).notifyDataSetChanged();
            }
        } else if (rows != null) showRepositories();
        else dismiss();
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() { back(); }

    @Override protected void onStop() {
        boolean activeImport;
        synchronized (this) {
            closed = true;
            activeImport = importing;
        }
        work++;
        if (child != null) child.dismiss();
        if (activeImport) {
            executor.shutdown();
        } else {
            executor.shutdownNow();
            downloader.clear();
        }
        super.onStop();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) DisplayPreferences.applyBars(getWindow(), DisplayPreferences.fullScreen(activity));
    }

    @SuppressLint("DiscouragedApi")
    private void showChild(AlertDialog dialog) {
        if (child != null && child.isShowing()) return;
        child = dialog;
        dialog.show();
        int titleId = activity.getResources().getIdentifier("alertTitle", "id", "android");
        if (titleId != 0) {
            TextView title = dialog.findViewById(titleId);
            if (title != null) title.setTextSize(26f);
        }
        TextView message = dialog.findViewById(android.R.id.message);
        if (message != null) {
            message.setTextSize(21f);
            message.setLineSpacing(0f, 1.12f);
        }
        for (int id : new int[]{AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_POSITIVE}) {
            Button button = dialog.getButton(id);
            if (button == null) continue;
            button.setAllCaps(false);
            button.setTextSize(19);
            button.setTextColor(accent);
            button.setMinHeight(dp(56));
        }
        DisplayPreferences.applyBars(dialog.getWindow(), DisplayPreferences.fullScreen(activity));
    }

    private StateListDrawable buttonBackground() {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, buttonShape(0xff26313c, accent));
        states.addState(new int[]{android.R.attr.state_focused}, buttonShape(0xff171f2a, accent));
        states.addState(new int[]{}, buttonShape(0xff171f2a, 0xff364354));
        return states;
    }

    private GradientDrawable buttonShape(int fill, int stroke) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setStroke(dp(1), stroke);
        shape.setCornerRadius(dp(8));
        return shape;
    }

    private String stationTitle(FavoriteStation station) {
        String name = AppLanguage.stationName(activity, station.name);
        String frequency = station.frequencyLabel();
        return name.isEmpty() ? frequency : name + " · " + frequency;
    }

    private void toast(String message) {
        Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private static void text(View row, String title, String detail) {
        ((TextView) row.findViewById(android.R.id.text1)).setText(title);
        TextView second = row.findViewById(android.R.id.text2);
        second.setText(detail);
        second.setVisibility(detail.isEmpty() ? View.GONE : View.VISIBLE);
    }

    /** All three lists share one row layout. */
    private abstract class Rows extends BaseAdapter {
        private final int count;

        Rows(int count) { this.count = count; }

        abstract void bind(int position, View row);

        @Override public int getCount() { return count; }
        @Override public Object getItem(int position) { return position; }
        @Override public long getItemId(int position) { return position; }

        @Override public View getView(int position, View recycled, ViewGroup parent) {
            View row = recycled != null ? recycled
                    : getLayoutInflater().inflate(R.layout.row_logo_match, parent, false);
            bind(position, row);
            return row;
        }
    }
}
