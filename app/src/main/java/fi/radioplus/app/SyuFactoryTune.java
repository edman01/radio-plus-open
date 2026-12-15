package fi.radioplus.app;

import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.net.Uri;
import android.os.SystemClock;

/** Offer a foreground handoff only for an explicit, unanswered FM selection. */
final class SyuFactoryTune {
    static final ComponentName ACTIVITY =
            new ComponentName("com.syu.radio", "com.syu.radio.act.ActRadio");
    final int band;
    final int khz;
    final long created = SystemClock.elapsedRealtime();
    boolean offered;

    SyuFactoryTune(int band, int khz) {
        this.band = band;
        this.khz = khz;
    }

    boolean recent() {
        return SystemClock.elapsedRealtime() - created < 30_000L;
    }

    Intent intent(ActivityInfo info) {
        if (!recent() || !FrequencyRules.isFm(band) || !FrequencyRules.isValid(band, khz)
                || info == null || !info.exported || !info.enabled || info.permission != null
                || !ACTIVITY.getPackageName().equals(info.packageName)
                || !ACTIVITY.getClassName().equals(info.name)
                || info.applicationInfo == null || !info.applicationInfo.enabled) return null;
        Uri uri = new Uri.Builder().scheme("radio").authority("tune")
                .appendQueryParameter("freq", Integer.toString(khz / 10)).build();
        return new Intent(Intent.ACTION_VIEW, uri).setComponent(ACTIVITY);
    }
}
