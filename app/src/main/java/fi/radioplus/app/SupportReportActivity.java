package fi.radioplus.app;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Separate reader process in the same APK. No player, service, tuner or log writer. */
public final class SupportReportActivity extends Activity {
    private static final int EXPORT = 1;
    private final ExecutorService io = Executors.newSingleThreadExecutor();

    @Override protected void attachBaseContext(Context base) {
        Context display;
        try {
            display = AppLanguage.wrap(DisplayPreferences.withTextSize(base));
        } catch (RuntimeException unreadablePreferences) {
            // A broken UI preference must not prevent recovery after a crash.
            display = base;
        }
        super.attachBaseContext(display);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!BuildConfig.REGLINK_STOCK_ASSISTED) {
            finish();
            return;
        }
        setContentView(R.layout.activity_support_report);
        findViewById(R.id.report_close).setOnClickListener(v -> finish());
        findViewById(R.id.report_export).setOnClickListener(v -> {
            if (!SupportLogExport.chooseFile(this, EXPORT)) message(R.string.support_log_picker_unavailable);
        });
    }

    @Override protected void onResume() {
        super.onResume();
        if (isFinishing()) return;
        io.execute(() -> {
            SupportTestLog.acknowledgeCrash(getFilesDir());
            String body = new SupportTestLog(getFilesDir()).read();
            // A selectable excerpt also works on ROMs with no document picker.
            int start = Math.max(0, body.length() - 4096);
            if (start > 0) start = Math.max(start, body.indexOf('\n', start) + 1);
            String preview = BuildConfig.VERSION_NAME + "\n" + SupportLogExport.lastExit(this) + body.substring(start);
            runOnUiThread(() -> {
                if (!isDestroyed()) ((TextView) findViewById(R.id.report_preview)).setText(preview);
            });
        });
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != EXPORT || resultCode != RESULT_OK || data == null) return;
        Uri destination = data.getData();
        io.execute(() -> {
            String snapshot = SupportTestLog.savedSnapshot(getFilesDir()) + "\n" + SupportLogExport.lastExit(this);
            boolean saved = SupportLogExport.save(getContentResolver(), destination, snapshot);
            runOnUiThread(() -> message(saved ? R.string.support_log_saved : R.string.support_log_save_failed));
        });
    }

    private void message(int message) {
        if (!isDestroyed()) Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    @Override protected void onDestroy() {
        io.shutdown();
        super.onDestroy();
    }
}
