package fi.radioplus.app;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.*;
import java.util.ArrayList;
import java.lang.reflect.Field;

import static org.junit.Assert.*;

/** Isolated preview data. Never exercise preference resets on a physical radio. */
public abstract class CarouselTestBase {
    @Before public void requireEmulator() {
        Assume.assumeTrue(BuildConfig.DEBUG && "ranchu".equals(android.os.Build.HARDWARE));
    }
    final Instrumentation inst = InstrumentationRegistry.getInstrumentation();
    final Context ctx = inst.getTargetContext();
    MainActivity activity;
    final ArrayList<FavoriteStation> stations = new ArrayList<>();
    final String[] names = {"Alpha", "Bravo", "Charlie", "Delta FM", "Echo", "Foxtrot",
            "Golf", "Hotel", "India", "Juliet", "Kilo", "Lima"};
    final int[] freq = {87700,88200,88700,89200,89700,90200,90700,91200,91700,92200,92700,93200};
    private Field detection;
    private Object previousDetection;

    void launch(int scale, String language) throws Exception {
        detection = RadioApiFactory.class.getDeclaredField("latest");
        detection.setAccessible(true);
        previousDetection = detection.get(null);
        detection.set(null, new RadioApiFactory.Detection(RadioBackendProfile.HCN_CURRENT_31, "", "", ""));
        for (String p : new String[]{"radio_plus_favorites","radio_plus_station_catalog","radio_plus_ui","radio_plus_navigation"})
            ctx.getSharedPreferences(p,0).edit().clear().commit();
        ctx.getSharedPreferences("radio_plus_migrations",0).edit()
                .putBoolean("split_station_catalog_and_favorites_095",true).commit();
        for (int i=0;i<names.length;i++) stations.add(new FavoriteStation(0,freq[i],names[i]));
        new StationStore(ctx).replaceOrder(stations);
        new FavoriteStore(ctx).replaceOrder(stations);
        new StationNavigationStore(ctx).setFavoritesSelected(true);
        RadioTextPreferences.setEnabled(ctx,true);
        DisplayPreferences.setTheme(ctx, DisplayPreferences.Theme.SIMPLE);
        DisplayPreferences.setFullScreen(ctx,true);
        DisplayPreferences.Level.TEXT.set(ctx,scale);
        AppLanguage.set(ctx,language);
        activity=(MainActivity)inst.startActivitySync(new Intent(ctx, MainActivity.class)
                .putExtra("preview",true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
        waitFrame(440);
        state(2,"Example artist – First track");
        waitFrame(420);
    }

    void state(int idx,String meta) {
        inst.runOnMainSync(()->activity.onStateChanged(new RadioServiceClient.RadioState(0,freq[idx],
                names[idx],meta,"",true,true,false,false,false,false,true)));
    }

    void waitFrame(long ms) {
        SystemClock.sleep(ms);
        inst.waitForIdleSync();
    }

    @After public void close() throws IllegalAccessException {
        if (activity != null) inst.runOnMainSync(() -> activity.finish());
        if (detection != null) detection.set(null, previousDetection);
    }

    String label(int id) { return ((TextView) activity.findViewById(id)).getText().toString(); }
    void click(int id) {
        inst.runOnMainSync(()->{
            View v = activity.findViewById(id);
            if(!v.isShown()||!v.isEnabled()) throw new IllegalStateException("Disabled "+v);
            v.performClick();
        });
    }

    void assertCurrent(int index) {
        assertEquals(names[index],label(R.id.station_text));
        ViewGroup strip = activity.findViewById(R.id.station_ribbon);
        int selected = 0, visible = 0;
        for(int i=0;i<strip.getChildCount();i++) {
            View item = strip.getChildAt(i);
            if (!item.isShown()) continue;
            visible++;
            if (item.isActivated()) {
                selected++;
                assertTrue(item.getContentDescription().toString(),item.getContentDescription().toString().startsWith(names[index]+","));
                assertEquals(0,item.getTranslationX(),1f);
                assertEquals(1f,item.getScaleX(),.01f);
                assertEquals(1f,item.getAlpha(),.01f);
            }
        }
        assertEquals(5,visible);
        assertEquals(1,selected);
    }

    void list() {
        assertTrue(activity.findViewById(R.id.station_ribbon).isShown());
        assertFalse(activity.findViewById(R.id.favorites_list).isShown());
        assertTrue(activity.findViewById(R.id.stations_button).isSelected());
        assertFalse(new StationNavigationStore(ctx).favoritesSelected());
    }


    void tap(View v,float x,float y,float move) {
        long now=SystemClock.uptimeMillis();
        for(int a:new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP}) {
            MotionEvent event = MotionEvent.obtain(now,SystemClock.uptimeMillis(),a,x+(a==0?0:move),y,0);
            v.dispatchTouchEvent(event);
            event.recycle();
        }
    }
}
