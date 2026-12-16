package fi.radioplus.app;

import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import org.junit.Test;
import static fi.radioplus.app.RadioBackendProfile.*;
import static org.junit.Assert.*;

public class DuduRadioInteropTest {
    @Test public void requiresTheWholeInspectedDuduSet() {
        RadioBackendProfile profile = forApkSha256(DUDU_SERVER_SHA256);
        assertSame(DUDU_7862_261118, profile);
        assertSame(UNKNOWN, forApkSha256(DUDU_RADIO_SHA256));
        assertSame(UNKNOWN, forApkSha256(DUDU_MEDIA_SHA256));
        assertTrue(profile.verifiedSyuPackages(DUDU_SERVER_SHA256, DUDU_RADIO_SHA256, DUDU_MEDIA_SHA256));
        assertFalse(profile.verifiedSyuPackages(DUDU_SERVER_SHA256, DUDU_RADIO_SHA256, null));
        assertFalse(profile.verifiedSyuPackages(DUDU_SERVER_SHA256, null, DUDU_MEDIA_SHA256));
        assertFalse(profile.verifiedSyuPackages(DUDU_SERVER_SHA256, DUDU_RADIO_SHA256, "other"));
        assertFalse(profile.verifiedSyuPackages(DUDU_SERVER_SHA256, SYU_RADIO_SHA256, DUDU_MEDIA_SHA256));
        assertFalse(profile.verifiedSyuPackages(SYU_SERVER_SHA256, DUDU_RADIO_SHA256, DUDU_MEDIA_SHA256));
        assertFalse(SYU_250613.verifiedSyuPackages(SYU_SERVER_SHA256, DUDU_RADIO_SHA256, null));
        assertTrue(SYU_250613.verifiedSyuPackages(SYU_SERVER_SHA256, SYU_RADIO_SHA256, null));
        assertEquals(BuildConfig.SYU_TEST, profile.isEnabledForDeviceControl());
        if (BuildConfig.SYU_TEST) {
            Intent toolkit = RadioBackendContract.serviceIntent(profile);
            assertEquals("com.syu.ms.toolkit", toolkit.getAction());
            assertEquals(new ComponentName("com.syu.ms", "app.ToolkitService"), toolkit.getComponent());
        }
    }

    @Test public void keepsCarFmAliveButOpensOnlyTheRadioShortcut() {
        Intent host = SyuRadioHost.serviceIntent(DUDU_7862_261118);
        assertEquals("com.syu.music.keepAlive", host.getAction());
        assertEquals(new ComponentName("com.syu.music",
                "com.wow.fyt7862.duduos_media.service.MainService"), host.getComponent());
        Intent original = SyuRadioHost.serviceIntent(SYU_250613);
        assertEquals("com.syu.radio.keepAlive", original.getAction());
        assertEquals(new ComponentName("com.syu.radio", "com.syu.radio.broadcast.MyService"),
                original.getComponent());
        ActivityInfo info = new ActivityInfo();
        info.packageName = "com.syu.radio";
        info.name = "com.syu.radio.MainActivity";
        info.applicationInfo = new ApplicationInfo();
        info.enabled = info.applicationInfo.enabled = info.exported = true;
        Intent launch = Intent.makeMainActivity(new ComponentName(info.packageName, info.name));
        assertTrue(MainActivity.isSyuLauncher(DUDU_7862_261118, launch, info));
        assertFalse(MainActivity.isSyuLauncher(SYU_250613, launch, info));
        assertFalse(MainActivity.isSyuLauncher(UNKNOWN, launch, info));
        info.exported = false;
        assertFalse(MainActivity.isSyuLauncher(DUDU_7862_261118, launch, info));
    }

    @Test public void changingFirmwareDiscardsTheOldHostAndSubscriptions() throws Exception {
        SyuRadioInteropTest.Toolkit toolkit = new SyuRadioInteropTest.Toolkit();
        SyuRadioApi.Connections connections = new SyuRadioApi.Connections();
        SyuRadioApi original = connections.acquire(toolkit, () -> 1);
        SyuRadioApi dudu = connections.acquire(toolkit, () -> 1, null, DUDU_7862_261118);
        assertNotSame(original, dudu);
        assertSame(DUDU_7862_261118, dudu.profile);
        connections.release(original);
        assertEquals(98100, dudu.getCurrentFreq());
        connections.release(dudu);
        assertTrue(toolkit.main.callbacks.isEmpty() && toolkit.radio.callbacks.isEmpty());
        assertTrue(toolkit.main.commands.isEmpty() && toolkit.radio.commands.isEmpty());
    }
}
