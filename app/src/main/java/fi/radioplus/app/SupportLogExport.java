package fi.radioplus.app;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

final class SupportLogExport {
    private SupportLogExport() {}

    // Older builds and ROMs can lack this history. A main process exit may
    // have been intentional. Never read or share a trace or exit description.
    static String lastExit(Context context) {
        if (Build.VERSION.SDK_INT < 30) return "";
        try {
            String pkg = context.getPackageName();
            ActivityManager manager = context.getSystemService(ActivityManager.class);
            if (manager != null) {
                for (ApplicationExitInfo exit : manager.getHistoricalProcessExitReasons(pkg, 0, 8)) {
                    if (!pkg.equals(exit.getProcessName())) continue;
                    int reason = exit.getReason();
                    String label;
                    switch (reason) {
                        case ApplicationExitInfo.REASON_CRASH: label = "Java crash"; break;
                        case ApplicationExitInfo.REASON_CRASH_NATIVE: label = "native crash"; break;
                        case ApplicationExitInfo.REASON_ANR: label = "not responding"; break;
                        case ApplicationExitInfo.REASON_LOW_MEMORY: label = "low memory"; break;
                        case ApplicationExitInfo.REASON_USER_REQUESTED: label = "user requested"; break;
                        case ApplicationExitInfo.REASON_SIGNALED: label = "signal"; break;
                        default: label = "other or unknown";
                    }
                    return "Last main process exit (Android) = " + reason + " (" + label + ")\n";
                }
            }
        } catch (RuntimeException | LinkageError ignored) { /* The saved Radio+ log still works. */ }
        return "";
    }

    static boolean chooseFile(Activity activity, int request) {
        try {
            activity.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain")
                    .putExtra(Intent.EXTRA_TITLE, "RadioPlus-" + BuildConfig.VERSION_NAME + "-support.txt"),
                    request);
            return true;
        } catch (android.content.ActivityNotFoundException | SecurityException unavailable) {
            return false;
        }
    }

    static boolean save(ContentResolver resolver, Uri destination, String text) {
        if (destination == null || !ContentResolver.SCHEME_CONTENT.equals(destination.getScheme())) return false;
        try (OutputStream output = resolver.openOutputStream(destination, "wt")) {
            if (output == null) return false;
            output.write(text.getBytes(StandardCharsets.UTF_8));
            return true;
        } catch (IOException | RuntimeException failure) {
            return false;
        }
    }
}
