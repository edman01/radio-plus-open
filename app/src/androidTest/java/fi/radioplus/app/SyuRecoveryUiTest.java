package fi.radioplus.app;

import android.app.AlertDialog;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

/** Exercise the foreground dialog on a stock emulator. No hardware or vendor APK is needed. */
public class SyuRecoveryUiTest {
    private static Field access(Class<?> owner, String name) throws Exception {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    @Test public void manualFailureOffersFactoryOnlyAfterNonresponseNoRetryOnCancel() throws Exception {
        assumeTrue(BuildConfig.DEBUG && BuildConfig.SYU_TEST && "ranchu".equals(android.os.Build.HARDWARE));
        Instrumentation inst = InstrumentationRegistry.getInstrumentation();
        Context context = inst.getTargetContext();
        MainActivity activity = (MainActivity) inst.startActivitySync(new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra("preview",true));
        inst.waitForIdleSync();
        SyuRadioInteropTest.Toolkit toolkit = new SyuRadioInteropTest.Toolkit();
        toolkit.type = 3;
        toolkit.radio.drop = true;
        SyuRadioApi api = new SyuRadioApi(toolkit,() -> 3,3,200);
        RadioServiceClient client = (RadioServiceClient) access(MainActivity.class,"radioClient").get(activity);
        Field service = access(RadioServiceClient.class,"service");
        Field preview = access(MainActivity.class,"debugPreview");
        Field recovery = access(MainActivity.class,"syuRecovery");
        Field pending = access(MainActivity.class,"pendingManualCatalogFrequency");
        Field pendingBand = access(MainActivity.class,"pendingManualCatalogBand");
        Method tune = MainActivity.class.getDeclaredMethod("liveTuneManualFrequency",int.class,int.class);
        tune.setAccessible(true);
        try {
            inst.runOnMainSync(() -> {
                try {
                    service.set(client,api);
                    preview.setBoolean(activity,false);
                    pendingBand.setInt(activity,0);
                    pending.setInt(activity,95700);
                    assertEquals(true,tune.invoke(activity,0,95700));
                    assertNull(recovery.get(activity));
                } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
            });
            long end = SystemClock.elapsedRealtime()+5000;
            while (SystemClock.elapsedRealtime()<end && recovery.get(activity)==null) {
                SystemClock.sleep(50);
                inst.waitForIdleSync();
            }
            AlertDialog dialog = (AlertDialog)recovery.get(activity);
            assertNotNull("Missing handoff dialog",dialog);
            assertTrue(dialog.isShowing());
            assertEquals(-1,pending.getInt(activity));
            assertEquals(-1,pendingBand.getInt(activity));
            assertEquals(98100,api.getCurrentFreq());
            inst.runOnMainSync(() -> dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick());
            inst.waitForIdleSync();
            assertFalse(dialog.isShowing());
            assertEquals(1,toolkit.radio.commands.size());
            assertNull(api.takeOffer());
        } finally {
            preview.setBoolean(activity,true);
            service.set(client,null);
            api.close();
            inst.runOnMainSync(activity::finish);
            inst.waitForIdleSync();
        }
    }
}
