package fi.radioplus.app;

import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;

import org.junit.*;
import java.util.ArrayList;

import static org.junit.Assert.*;

public class CarouselNavigationTest extends CarouselTestBase {
    @Test public void finnishFrequencyAndStationWrap() throws Exception {
        launch(4,"fi");
        assertCurrent(2);
        assertEquals("FM  88,7 MHz",label(R.id.dial_frequency));
        click(R.id.stations_button);
        waitFrame(330);
        list();
        assertCurrent(2);
        // Select a cover with a transformed hit area rather than tapping its unscaled center.
        ViewGroup ribbon=activity.findViewById(R.id.station_ribbon);
        inst.runOnMainSync(()->{
            for(int i=0;i<ribbon.getChildCount();i++) {
                View c=ribbon.getChildAt(i);
                if(c.isShown() && c.getContentDescription().toString().startsWith(names[4] + ",")) {
                    tap(ribbon,c.getX()+c.getWidth()/2f,c.getY()+c.getHeight()/2f,0);
                    return;
                }
            }
        });
        waitFrame(440);
        assertCurrent(4);
        state(10,"");
        waitFrame(400);
        assertEquals(names[10],label(R.id.station_text));
        click(R.id.saved_button);
        waitFrame(380);
        assertCurrent(10);
        click(R.id.seek_up_button);
        waitFrame(380);
        assertCurrent(11);
        click(R.id.seek_up_button);
        waitFrame(380);
        assertCurrent(0);
        assertEquals(View.GONE,activity.findViewById(R.id.radio_text).getVisibility());
    }

    @Test public void rapidStationChangesAndPlaybackToggle() throws Exception {
        launch(6,"fi");
        View strip=activity.findViewById(R.id.station_ribbon);
        inst.runOnMainSync(()->tap(strip,strip.getWidth()*.5f,strip.getHeight()*.5f,-strip.getWidth()*.23f));
        waitFrame(390);
        assertEquals(names[2],label(R.id.station_text));
        click(R.id.seek_up_button);
        waitFrame(390);
        assertCurrent(3);
        for(int n=0;n<14;n++) {
            click(n%4==0 ? R.id.seek_down_button : R.id.seek_up_button);
            SystemClock.sleep(44);
        }
        waitFrame(430);
        assertCurrent(9);
        state(9,"Ensimmäinen pitkä kappaleen nimi ja esittäjä, jota ei voi näyttää yhdellä rivillä");
        waitFrame(160);
        assertCurrent(9);
        // The large logo retains the original station tap-to-pause behavior.
        inst.runOnMainSync(()->tap(strip,strip.getWidth()*.5f,strip.getHeight()*.5f,0));
        waitFrame(140);
        for (int i=0;i<((ViewGroup)strip).getChildCount();i++)
            assertFalse(((ViewGroup)strip).getChildAt(i).isActivated());
        inst.runOnMainSync(()->tap(strip,strip.getWidth()*.5f,strip.getHeight()*.5f,0));
        waitFrame(340);
        assertCurrent(9);
        inst.runOnMainSync(()->activity.onToggleFavorite(stations.get(9)));
        waitFrame(200);
        assertEquals(11,new FavoriteStore(ctx).load().size());
        for(int i=0;i<((ViewGroup)strip).getChildCount();i++) {
            View item = ((ViewGroup)strip).getChildAt(i);
            if (item.isShown()) assertFalse(item.isActivated());
        }
        inst.runOnMainSync(()->activity.onToggleFavorite(stations.get(9)));
        waitFrame(390);
        assertEquals(12,new FavoriteStore(ctx).load().size());
        assertCurrent(9);
        assertEquals(stations,new StationStore(ctx).load());
    }

    @Test public void englishFrequencyOnBothTabs() throws Exception {
        launch(2,"en");
        assertCurrent(2);
        assertEquals("FM  88.7 MHz",label(R.id.dial_frequency));
        click(R.id.stations_button);
        waitFrame(340);
        list();
    }

    @Test public void metadataAndMotion() throws Exception {
        launch(4,"fi");
        ViewGroup strip=activity.findViewById(R.id.station_ribbon);
        int[] center={0};
        inst.runOnMainSync(()->{
            View name = activity.findViewById(R.id.station_text);
            center[0] = name.getTop() + name.getHeight()/2;
        });
        state(2,"");
        waitFrame(140);
        View name = activity.findViewById(R.id.station_text);
        assertEquals(center[0],name.getTop()+name.getHeight()/2);
        assertCurrent(2);
        click(R.id.seek_up_button);
        if (android.animation.ValueAnimator.areAnimatorsEnabled()) {
            boolean moved = false;
            for(int frame=0;frame<12;frame++) {
                SystemClock.sleep(12);
                for (int i=0;i<strip.getChildCount();i++) {
                    View v = strip.getChildAt(i);
                    if (v.isActivated() && v.isShown() && v.getScaleX()>.836f &&
                            v.getScaleX()<.996f && v.getTranslationX()>1f) moved=true;
                }
            }
            assertTrue("An intermediate slide frame must be rendered",moved);
        }
        waitFrame(400);
        assertCurrent(3);
        state(3,"Kuuntelet testiä");
        waitFrame(55);
        assertCurrent(3);
        inst.runOnMainSync(()->activity.onStateChanged(new RadioServiceClient.RadioState(0,89900,
                "","","",false,true,false,false,false,false,false)));
        waitFrame(360);
        assertEquals("89,9 MHz",label(R.id.station_text));
        assertEquals("FM",label(R.id.dial_frequency));
        for (int i=0;i<strip.getChildCount();i++) if(strip.getChildAt(i).isShown())
            assertFalse(strip.getChildAt(i).isActivated());
        click(R.id.seek_up_button);
        waitFrame(360);
        assertCurrent(0);
    }

    @Test public void emptyAndSmallLists() throws Exception {
        launch(4, "fi");
        for (int n=0;n<=6;n++) {
            final int count=n;
            inst.runOnMainSync(()->{
                new FavoriteStore(ctx).replaceOrder(stations.subList(0,count));
                activity.findViewById(R.id.saved_button).performClick();
            });
            state(0,"");
            waitFrame(360);
            assertEquals(count==0,activity.findViewById(R.id.empty_favorites).isShown());
            ViewGroup strip=activity.findViewById(R.id.station_ribbon);
            java.util.Set<String> visible=new java.util.HashSet<>();
            for (int i=0;i<strip.getChildCount();i++) {
                View item = strip.getChildAt(i);
                if (item.isShown()) assertTrue(visible.add(item.getContentDescription().toString()));
            }
            assertEquals(Math.min(5,count),visible.size());
        }
    }

    @Test public void separateTabOrdersAndPanelSwitch() throws Exception {
        launch(4,"fi");
        java.util.ArrayList<FavoriteStation> reversed = new java.util.ArrayList<>(stations);
        java.util.Collections.reverse(reversed);
        inst.runOnMainSync(()->new StationStore(ctx).replaceOrder(reversed));
        click(R.id.stations_button);
        waitFrame(320);
        click(R.id.seek_up_button);
        waitFrame(380);
        assertCurrent(1);
        click(R.id.saved_button);
        waitFrame(330);
        click(R.id.seek_up_button);
        waitFrame(380);
        assertCurrent(2);
        assertEquals(stations,new FavoriteStore(ctx).load());
        assertEquals(reversed,new StationStore(ctx).load());
        java.lang.reflect.Method method=MainActivity.class.getDeclaredMethod("switchPanel");
        method.setAccessible(true);
        for (boolean second : new boolean[]{false,true,false,true}) {
            inst.runOnMainSync(()->{
                DisplayPreferences.setTheme(ctx, second ? DisplayPreferences.Theme.SIMPLE : DisplayPreferences.Theme.CLASSIC);
                try {method.invoke(activity);} catch(Exception e){throw new AssertionError(e);}
            });
            waitFrame(260);
            assertEquals("Simple",activity.getString(R.string.theme_two));
            if (second) assertCurrent(2);
            else assertTrue(activity.findViewById(R.id.favorites_list).isShown());
        }
        click(R.id.seek_down_button);
        waitFrame(370);
        assertCurrent(1);
        assertEquals(stations,new FavoriteStore(ctx).load());
        assertEquals(reversed,new StationStore(ctx).load());
    }
}
