package fi.radioplus.app;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.junit.*;
import java.util.ArrayList;
import java.io.FileOutputStream;
import java.lang.reflect.Field;

import fi.radioplus.app.DisplayPreferences.Level;
import fi.radioplus.app.DisplayPreferences.Tone;
import fi.radioplus.app.StationArrows.Shade;

import static org.junit.Assert.*;

public class CarouselInteractionTest extends CarouselTestBase {
    private void fire(View strip, long start, int type, float x, float y) {
        inst.runOnMainSync(() -> {
            MotionEvent event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), type, x, y, 0);
            try { strip.dispatchTouchEvent(event); } finally { event.recycle(); }
        });
    }

    private View cover(ViewGroup group, String name) {
        for (int i=0; i<group.getChildCount(); i++) {
            View v = group.getChildAt(i);
            if (v.isShown() && v.getContentDescription().toString().startsWith(name + ",")) return v;
        }
        throw new AssertionError("Missing card " + name);
    }

    private void stroke(float step, float dx, float dy, int delay, boolean cancel) {
        ViewGroup strip = activity.findViewById(R.id.station_ribbon);
        float x = strip.getWidth() * .5f, y = strip.getHeight() * .5f;
        // A simulated 24 ms finger flick must stay 24 ms even if the host misses a frame.
        // Android time-stamps touch samples before they reach the UI thread.
        long start = SystemClock.uptimeMillis();
        inst.runOnMainSync(() -> {
            for (int i=0; i<=6; i++) {
                int action = i==0 ? MotionEvent.ACTION_DOWN : i<6 ? MotionEvent.ACTION_MOVE
                        : cancel ? MotionEvent.ACTION_CANCEL : MotionEvent.ACTION_UP;
                float fraction = Math.min(i,5)/5f;
                MotionEvent event = MotionEvent.obtain(start, start+delay*i, action,
                        x+step*dx*fraction, y+step*dy*fraction,0);
                try { strip.dispatchTouchEvent(event); } finally { event.recycle(); }
            }
        });
    }

    private String centreName(ViewGroup s) {
        for (int i=0;i<s.getChildCount();i++) {
            View c = s.getChildAt(i);
            if (c.isShown() && Math.abs(c.getTranslationX())<1.01f) {
                assertEquals(0f,c.getRotationY(),0f);
                return c.getContentDescription().toString().split(",")[0];
            }
        }
        throw new AssertionError("Carousel not settled");
    }

    private void assertPlaying(int song) {
        assertEquals(names[song],label(R.id.station_text));
        ViewGroup s = activity.findViewById(R.id.station_ribbon);
        for (int i=0;i<s.getChildCount();i++) {
            View c=s.getChildAt(i);
            if (!c.isShown()) continue;
            assertEquals(c.getContentDescription().toString().startsWith(names[song]+","), c.isActivated());
            assertEquals(0,c.getRotationY(),0);
            assertEquals(c.getScaleX(),c.getScaleY(),0);
        }
    }

    private void throughScreen(int id, float fraction, int duration) {
        View target = activity.findViewById(id);
        int[] loc = new int[2];
        inst.runOnMainSync(()->target.getLocationOnScreen(loc));
        float x = loc[0]+target.getWidth()*.5f, y=loc[1]+target.getHeight()*.5f;
        float step = activity.findViewById(R.id.station_ribbon).getWidth()*.22f;
        long start = SystemClock.uptimeMillis();
        // A tap sends only DOWN/UP. Seven synchronous zero-distance MOVE events
        // were turning a short tap into a long press on a busy emulator.
        int count = fraction == 0 ? 1 : 7;
        for (int i=0;i<=count;i++) {
            int a=i==0?MotionEvent.ACTION_DOWN:i==count?MotionEvent.ACTION_UP:MotionEvent.ACTION_MOVE;
            MotionEvent event = MotionEvent.obtain(start,SystemClock.uptimeMillis(),a,
                    x+step*fraction*i/count,y,0);
            event.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
            try { inst.sendPointerSync(event); } finally { event.recycle(); }
            if (i<count) SystemClock.sleep(Math.max(0, start + (long)duration*(i+1)/count
                    - SystemClock.uptimeMillis()));
        }
        waitFrame(310);
    }

    @Test public void captionAndRibbonBrowseOnlyUntilTap() throws Exception {
        launch(4, "fi");
        ViewGroup s = activity.findViewById(R.id.station_ribbon);
        throughScreen(R.id.station_text,-.62f,300);
        assertEquals(names[3],centreName(s));
        assertPlaying(2);
        assertEquals("FM  88,7 MHz",label(R.id.dial_frequency));
        assertEquals("Example artist – First track",label(R.id.radio_text));
        throughScreen(R.id.station_ribbon,-.6f,310);
        assertEquals(names[4],centreName(s));
        assertPlaying(2);
        state(2,"Uusi RDS");
        waitFrame(220);
        assertEquals(names[4],centreName(s));
        assertEquals("Uusi RDS",label(R.id.radio_text));
        throughScreen(R.id.radio_text,.61f,310);
        assertEquals(names[3],centreName(s));
        assertPlaying(2);
        throughScreen(R.id.station_text,0,45);
        assertEquals(names[3],centreName(s));
        assertPlaying(2);
        throughScreen(R.id.station_ribbon,0,50);
        assertCurrent(3);
        click(R.id.stations_button);
        waitFrame(300);
        throughScreen(R.id.station_text,-.6f,350);
        assertEquals(names[4],centreName(s));
        assertPlaying(3);
        throughScreen(R.id.station_ribbon,-.6f,320);
        assertEquals(names[5],centreName(s));
        assertPlaying(3);
        click(R.id.seek_down_button);
        waitFrame(440);
        assertCurrent(2);
        assertEquals(stations,new StationStore(ctx).load());
        assertEquals(stations,new FavoriteStore(ctx).load());
    }

    @Test public void holdDoesNotTuneAfterBrowsing() throws Exception {
        launch(4,"fi");
        ViewGroup s=activity.findViewById(R.id.station_ribbon);
        throughScreen(R.id.station_text,-.6f,280);
        throughScreen(R.id.station_ribbon,0,790);
        assertPlaying(2);
        pressText("Sulje");
        waitFrame(260);
        assertPlaying(2);
    }

    @Test public void interruptedOrReversedDrag() throws Exception {
        launch(4, "fi");
        ViewGroup s = activity.findViewById(R.id.station_ribbon);
        float x=s.getWidth()/2f, y=s.getHeight()/2f;
        float step=cover(s,names[3]).getTranslationX();
        long t=SystemClock.uptimeMillis();
        fire(s,t,0,x,y);
        fire(s,t,2,x-step*.48f,y);
        waitFrame(90);
        assertEquals(names[2],label(R.id.station_text));
        assertEquals(-step*.48f,cover(s,names[2]).getTranslationX(),step*.1f);
        assertTrue(cover(s,names[3]).getTranslationX()<step*.75f);
        fire(s,t,2,x,y);
        fire(s,t,1,x,y);
        waitFrame(310);
        assertCurrent(2);
        stroke(step,.8f,0,15,true);
        waitFrame(290);
        assertCurrent(2);
        stroke(step,.12f,0,32,false);
        waitFrame(290);
        assertCurrent(2);
        stroke(step,-.2f,.32f,24,false);
        waitFrame(290);
        assertCurrent(2);
        stroke(step,-1.75f,.08f,46,false);
        waitFrame(370);
        assertPlaying(2);
        assertEquals(names[4],centreName(s));
        stroke(step,.45f,.01f,40,false);
        waitFrame(370);
        assertPlaying(2);
        assertEquals(names[3],centreName(s));
        stroke(step,-.18f,0,4,false);
        waitFrame(390);
        assertPlaying(2);
        assertEquals(names[4],centreName(s));
        assertEquals(stations,new FavoriteStore(ctx).load());
        assertEquals(stations,new StationStore(ctx).load());
    }

    @Test public void liveChangesDuringDragAndRapidSwipes() throws Exception {
        launch(6,"fi");
        ViewGroup s = activity.findViewById(R.id.station_ribbon);
        float x=s.getWidth()/2f, y=s.getHeight()/2f, step=cover(s,names[3]).getTranslationX();
        long t=SystemClock.uptimeMillis();
        fire(s,t,0,x,y);
        fire(s,t,2,x-step*.44f,y);
        state(2,"A new message");
        assertTrue(cover(s,names[2]).getTranslationX() < -step*.25f);
        state(11,"New station from the wheel");
        fire(s,t,1,x-step*.7f,y);
        waitFrame(400);
        assertCurrent(11);
        for(int i=0; i<24; i++) {
            int dir=i%5==1?-1:1;
            stroke(step,-dir*.47f,.03f,8,false);
            assertEquals(names[11],label(R.id.station_text));
            SystemClock.sleep(24);
        }
        waitFrame(500);
        assertPlaying(11);
        assertEquals("New station from the wheel",label(R.id.radio_text));
        String browsed = centreName(s);
        if (!browsed.equals(names[11])) {
            throughScreen(R.id.station_ribbon,0,48);
            assertEquals(browsed,label(R.id.station_text));
        }
        click(R.id.seek_up_button);
        waitFrame(390);
        assertCurrent((java.util.Arrays.asList(names).indexOf(browsed)+1)%names.length);
    }

    private void call(String method) {
        inst.runOnMainSync(()->{
            try {
                java.lang.reflect.Method m=MainActivity.class.getDeclaredMethod(method);
                m.setAccessible(true);
                m.invoke(activity);
            } catch(Exception e) { throw new AssertionError(e); }
        });
    }

    private void pressText(String text) {
        // Establish the automation connection before timing the dialog lookup.
        android.app.UiAutomation automation = inst.getUiAutomation();
        long end = SystemClock.uptimeMillis() + 5000L;
        while(SystemClock.uptimeMillis()<end) {
            android.view.accessibility.AccessibilityNodeInfo root = automation.getRootInActiveWindow();
            if(root!=null) {
                for(android.view.accessibility.AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByText(text)) {
                    if(!text.contentEquals(n.getText()==null?"":n.getText())
                            && !text.contentEquals(n.getContentDescription()==null?"":n.getContentDescription())) continue;
                    while(n!=null && !n.isClickable()) n=n.getParent();
                    if(n!=null && n.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)) return;
                }
            }
            SystemClock.sleep(60);
        }
        fail("No clickable item " + text);
    }

    private void pressProgress() {
        View v = activity.findViewById(R.id.scan_progress);
        assertTrue(v.isShown() && v.isEnabled() && v.isClickable());
        int[] loc = new int[2];
        inst.runOnMainSync(()->v.getLocationOnScreen(loc));
        long t = SystemClock.uptimeMillis();
        for(int a:new int[]{0,1}) {
            MotionEvent e=MotionEvent.obtain(t,SystemClock.uptimeMillis(),a,loc[0]+v.getWidth()*.5f,loc[1]+v.getHeight()*.5f,0);
            e.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
            try { inst.sendPointerSync(e); } finally { e.recycle(); }
        }
        waitFrame(310);
    }

    @Test public void stopScanFromSpinnerInBothThemes() throws Exception {
        launch(4,"fi");
        inst.getUiAutomation();
        for (boolean theme2 : new boolean[]{true,false}) {
            if(!theme2) {
                DisplayPreferences.setTheme(ctx, DisplayPreferences.Theme.CLASSIC);
                call("switchPanel");
                waitFrame(260);
            }
            call("startAutoScan");
            waitFrame(190);
            View v = activity.findViewById(R.id.scan_progress);
            assertEquals("Pysäytä automaattihaku", v.getContentDescription());
            pressProgress();
            pressText("Sulje");
            waitFrame(230);
            assertTrue(v.isShown() && v.isEnabled());
            pressProgress();
            pressText("Pysäytä automaattihaku");
            waitFrame(260);
            assertFalse(v.isShown());
            assertEquals(stations,new StationStore(ctx).load());
            assertEquals(stations,new FavoriteStore(ctx).load());
            assertTrue(activity.findViewById(R.id.seek_up_button).isEnabled());
        }
    }

    @Test public void stopNameCollectionWithoutLosingStations() throws Exception {
        launch(4,"fi");
        inst.runOnMainSync(()->{
            try {
                Field f = MainActivity.class.getDeclaredField("stationNameResolutionActive");
                f.setAccessible(true);
                f.setBoolean(activity,true);
                java.lang.reflect.Method m = MainActivity.class.getDeclaredMethod("updateScanUi",boolean.class,String.class);
                m.setAccessible(true);
                m.invoke(activity,true,"RDS");
            } catch(Exception e) { throw new AssertionError(e); }
        });
        waitFrame(220);
        View v = activity.findViewById(R.id.scan_progress);
        assertEquals("Lopeta asemien nimeäminen", v.getContentDescription());
        pressProgress();
        pressText("Lopeta asemien nimeäminen");
        waitFrame(230);
        assertFalse(v.isShown());
        assertEquals(stations,new FavoriteStore(ctx).load());
        assertEquals(stations,new StationStore(ctx).load());
    }

    private void writeTestLogo(String token) throws Exception {
        java.io.File image = FavoriteLogoStore.fileForToken(ctx, token);
        assertNotNull(image);
        Bitmap sample = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888);
        try {
            sample.eraseColor(android.graphics.Color.BLUE);
            try (FileOutputStream stream = new FileOutputStream(image)) {
                assertTrue(sample.compress(Bitmap.CompressFormat.PNG, 100, stream));
            }
        } finally {
            sample.recycle();
        }
    }

    private void assertBrowseName(ViewGroup strip, String expected) {
        TextView title = activity.findViewById(R.id.ribbon_browse_name);
        assertSame(strip.getParent(), title.getParent());
        assertEquals(expected != null, title.isShown());
        if (expected == null) return;
        assertEquals(expected, title.getText().toString());
        assertEquals(1f, title.getAlpha(), .01f);
        assertEquals(strip.getLeft() + strip.getWidth() / 2f, title.getLeft() + title.getWidth() / 2f, 1f);
        assertTrue(title.getBottom() < strip.getTop() + cover(strip, expected).getTop());
        assertTrue(title.getTop() > activity.findViewById(R.id.saved_button).getHeight() * .88f);
    }

    @Test public void browseNameFollowsLogoUntilLastSwipeSettles() throws Exception {
        launch(4, "fi");
        ViewGroup strip = activity.findViewById(R.id.station_ribbon);
        String token = StationLogoResolver.FILE_PREFIX + "browse-name.png";
        try {
            writeTestLogo(token);
            for (int i = 2; i <= 4; i++) stations.set(i, stations.get(i).withLogo(token));
            inst.runOnMainSync(() -> new FavoriteStore(ctx).replaceOrder(stations));
            click(R.id.saved_button);
            // launch() tunes Charlie with an animated move. Let that label expire first.
            waitFrame(2050);
            assertBrowseName(strip, null);
            float step = cover(strip, names[3]).getTranslationX();
            float x = strip.getWidth() / 2f, y = strip.getHeight() / 2f;
            long start = SystemClock.uptimeMillis();
            fire(strip, start, MotionEvent.ACTION_DOWN, x, y);
            fire(strip, start, MotionEvent.ACTION_MOVE, x - step * .3f, y);
            assertBrowseName(strip, names[2]);
            fire(strip, start, MotionEvent.ACTION_MOVE, x - step * .75f, y);
            assertBrowseName(strip, names[3]);
            waitFrame(160);
            fire(strip, start, MotionEvent.ACTION_UP, x - step * .75f, y);
            waitFrame(360);
            assertEquals(names[3], centreName(strip));
            state(2, "New metadata");
            waitFrame(630);
            assertBrowseName(strip, names[3]);
            stroke(step, -.65f, 0, 85, false);
            waitFrame(1150); // Past the first dismissal, before the second.
            assertEquals(names[4], centreName(strip));
            assertBrowseName(strip, names[4]);
            assertPlaying(2);
            int logoTop = strip.getTop() + cover(strip, names[4]).getTop();
            waitFrame(1050);
            assertBrowseName(strip, null);
            assertEquals(logoTop, strip.getTop() + cover(strip, names[4]).getTop());
            stroke(step, .65f, 0, 85, true);
            waitFrame(330);
            assertBrowseName(strip, null);
            assertPlaying(2);
        } finally {
            FavoriteLogoStore.delete(ctx, token);
        }
    }

    @Test public void browseNameFitsAboveLargeLogosOnLightBackground() throws Exception {
        launch(8, "fi");
        String token = StationLogoResolver.FILE_PREFIX + "browse-large.png";
        String name = "Long local station name";
        try {
            writeTestLogo(token);
            stations.set(3, stations.get(3).withName(name).withLogo(token));
            inst.runOnMainSync(() -> new FavoriteStore(ctx).replaceOrder(stations));
            Level.ICONS.set(ctx, Level.ICONS.labels(ctx).length - 1);
            DisplayPreferences.setColor(ctx, Tone.BACKGROUND, Color.WHITE);
            call("switchPanel");
            waitFrame(400);
            ViewGroup strip = activity.findViewById(R.id.station_ribbon);
            stroke(cover(strip, name).getTranslationX(), -.65f, 0, 85, false);
            waitFrame(380);
            assertBrowseName(strip, name);
            TextView title = activity.findViewById(R.id.ribbon_browse_name);
            assertEquals(Color.BLACK, title.getCurrentTextColor());
            assertEquals(1, title.getLineCount());
            assertTrue(title.getLayout().getHeight() <= title.getHeight());
            assertPlaying(2);
        } finally {
            FavoriteLogoStore.delete(ctx, token);
        }
    }

    @Test public void changeNameAndLogoAtSameFrequency() throws Exception {
        launch(4, "fi");
        ViewGroup strip = activity.findViewById(R.id.station_ribbon);
        ViewGroup tile = (ViewGroup) cover(strip, names[2]);
        assertEquals(View.GONE, tile.getChildAt(0).getVisibility());
        String token = StationLogoResolver.FILE_PREFIX + "carousel-test.png";
        try {
            writeTestLogo(token);
            stations.set(2, stations.get(2).withName("Local FM").withLogo(token));
            inst.runOnMainSync(() -> new FavoriteStore(ctx).replaceOrder(stations));
            click(R.id.saved_button);
            waitFrame(160);
            assertSame(tile, cover(strip, "Local FM"));
            assertEquals(View.VISIBLE, tile.getChildAt(0).getVisibility());
            assertEquals(View.GONE, tile.getChildAt(1).getVisibility());

            stations.set(2, stations.get(2).withName(names[2]).withLogo(""));
            inst.runOnMainSync(() -> new FavoriteStore(ctx).replaceOrder(stations));
            click(R.id.saved_button);
            waitFrame(160);
            assertSame(tile, cover(strip, names[2]));
            assertEquals(View.GONE, tile.getChildAt(0).getVisibility());
            assertEquals(names[2], ((TextView) tile.getChildAt(1)).getText().toString());
        } finally {
            FavoriteLogoStore.delete(ctx, token);
        }
    }

    @Test public void classicUnlessChosen() {
        android.content.SharedPreferences prefs=ctx.getSharedPreferences("radio_plus_ui",0);
        assertTrue(prefs.edit().clear().commit());
        assertEquals(DisplayPreferences.Theme.CLASSIC, DisplayPreferences.theme(ctx));
        DisplayPreferences.setFullScreen(ctx,true);
        DisplayPreferences.Level.TEXT.set(ctx,4);
        assertEquals(DisplayPreferences.Theme.CLASSIC, DisplayPreferences.theme(ctx));
        assertTrue(prefs.edit().putString("theme","another").commit());
        assertEquals(DisplayPreferences.Theme.CLASSIC, DisplayPreferences.theme(ctx));
        assertEquals("another",prefs.getString("theme",""));
        DisplayPreferences.setTheme(ctx, DisplayPreferences.Theme.SIMPLE);
        assertEquals(DisplayPreferences.Theme.SIMPLE, DisplayPreferences.theme(ctx));
        DisplayPreferences.setTheme(ctx, DisplayPreferences.Theme.CLASSIC);
        assertEquals(DisplayPreferences.Theme.CLASSIC, DisplayPreferences.theme(ctx));
        assertTrue(DisplayPreferences.fullScreen(ctx));
        assertEquals(4,DisplayPreferences.Level.TEXT.selected(ctx));
    }

    @Test public void sideCardsKeepTheirAspectRatio() throws Exception {
        launch(4,"fi");
        ViewGroup strip=activity.findViewById(R.id.station_ribbon);
        assertEquals(1f, cover(strip, names[2]).getScaleX(), .01f);
        assertEquals(.775f, cover(strip, names[1]).getScaleX(), .01f);
        assertEquals(.775f, cover(strip, names[3]).getScaleX(), .01f);
        state(5,"Track title");
        waitFrame(440);
        for(int i=0;i<strip.getChildCount();i++) {
            View c=strip.getChildAt(i);
            assertEquals(0,c.getRotationY(),0);
            assertEquals(c.getScaleX(),c.getScaleY(),0);
        }
    }

    // Count the actual display pixels on both edges of each rendered cover. Do not infer
    // stroke visibility from activation state, which does not include transforms or tint.
    private void checkFrame(String shot, int active) throws Exception {
        ViewGroup strip = activity.findViewById(R.id.station_ribbon);
        // Pixel tests require the final, integer-aligned frame to reach the compositor.
        // Idle input alone does not mean the last animation frame has been presented.
        Field field = StationRibbon.class.getDeclaredField("motion");
        field.setAccessible(true);
        android.animation.ValueAnimator motion = (android.animation.ValueAnimator) field.get(strip);
        java.util.concurrent.CountDownLatch settled = new java.util.concurrent.CountDownLatch(1);
        inst.runOnMainSync(() -> strip.postOnAnimation(new Runnable() {
            @Override public void run() {
                if (motion.isStarted()) strip.postOnAnimation(this);
                else if (android.os.Build.VERSION.SDK_INT >= 29 && strip.isHardwareAccelerated()) {
                    strip.getViewTreeObserver().registerFrameCommitCallback(settled::countDown);
                    strip.invalidate();
                } else strip.postOnAnimation(() -> strip.postOnAnimation(settled::countDown));
            }
        }));
        assertTrue("Carousel did not settle before " + shot,
                settled.await(3, java.util.concurrent.TimeUnit.SECONDS));
        Bitmap screen = inst.getUiAutomation().takeScreenshot();
        try {
            int[] loc = new int[2];
            inst.runOnMainSync(()->strip.getLocationOnScreen(loc));
            int marked = 0;
            for (int i=0; i<strip.getChildCount(); i++) {
                View c=strip.getChildAt(i);
                if (!c.isShown()) continue;
                String name = c.getContentDescription().toString().split(",")[0];
                boolean playing = active>=0 && names[active].equals(name);
                int x = loc[0] + Math.round(c.getX()+c.getWidth()*.5f);
                int y = loc[1] + Math.round(c.getY()+c.getHeight()*.5f);
                int left = loc[0]+Math.round(c.getX()+c.getWidth()*(1-c.getScaleX())*.5f);
                int top = loc[1]+Math.round(c.getY()+c.getHeight()*(1-c.getScaleY())*.5f);
                int right = left + Math.round(c.getWidth()*c.getScaleX());
                int bottom = top + Math.round(c.getHeight()*c.getScaleY());
                int nx=0, ny=0, nr=0, nb=0;
                int expected = playing ? Math.max(3, Math.round(c.getWidth() * .014f)) : 0;
                // Only sample the footprint of this card. On 800x480 the next
                // station's ring can be six pixels away from the adjacent card.
                int ring = Math.max(3, Math.round(c.getWidth() * .014f));
                for (int d = -ring; d <= 3; d++) {
                    if(isFrame(screen.getPixel(left+d,y))) nx++;
                    if(isFrame(screen.getPixel(x,top+d))) ny++;
                    if(isFrame(screen.getPixel(right-1-d,y))) nr++;
                    if(isFrame(screen.getPixel(x,bottom-1-d))) nb++;
                }
                if (playing) {
                    for (int d = 0; d < Math.max(1, Math.round(ring / 3f)); d++) {
                        assertTrue(android.graphics.Color.luminance(screen.getPixel(left+d,y)) < .035f);
                        assertTrue(android.graphics.Color.luminance(screen.getPixel(right-1-d,y)) < .035f);
                        assertTrue(android.graphics.Color.luminance(screen.getPixel(x,top+d)) < .035f);
                        assertTrue(android.graphics.Color.luminance(screen.getPixel(x,bottom-1-d)) < .035f);
                    }
                }
                assertEquals(shot+" left edge "+name,expected,nx);
                assertEquals(shot+" top edge "+name,expected,ny);
                assertEquals(shot+" right edge "+name,expected,nr);
                assertEquals(shot+" bottom edge "+name,expected,nb);
                if (playing) marked++;
            }
            assertEquals(active<0?0:1,marked);
        } finally {screen.recycle();}
    }

    private boolean isFrame(int color) {
        // A stroke on an integral edge is still anti-aliased on some GPUs. Check the
        // width on all four sides, allowing just over 3% variation in any color channel.
        int accent = ctx.getColor(R.color.accent);
        return Math.abs(android.graphics.Color.red(color)-android.graphics.Color.red(accent))<=8
                && Math.abs(android.graphics.Color.green(color)-android.graphics.Color.green(accent))<=8
                && Math.abs(android.graphics.Color.blue(color)-android.graphics.Color.blue(accent))<=8;
    }

    // Read the rendered colours after side shading and scaling, including at the outer edge.
    private void checkTextTile(ViewGroup strip, String name) {
        ViewGroup tile = (ViewGroup) cover(strip, name);
        TextView text = (TextView) tile.getChildAt(1);
        assertTrue(text.isShown());
        assertEquals(name, text.getText().toString());
        int[] loc = new int[2];
        inst.runOnMainSync(() -> strip.getLocationOnScreen(loc));
        int cx = loc[0] + Math.round(tile.getX() + tile.getWidth() * .5f);
        int cy = loc[1] + Math.round(tile.getY() + tile.getHeight() * .5f);
        int half = Math.round(tile.getWidth() * tile.getScaleX() * .5f);
        Bitmap screen = inst.getUiAutomation().takeScreenshot();
        try {
            // Sample beyond the playing ring and its halo, in the gap above the card.
            int gap = Math.max(12, tile.getWidth() / 15);
            float outside = android.graphics.Color.luminance(screen.getPixel(cx, cy - half - gap));
            float surface = android.graphics.Color.luminance(screen.getPixel(cx, cy - half / 2));
            float ink = surface;
            for (int x = cx - half / 2; x < cx + half / 2; x++)
                for (int y = cy - half / 5; y < cy + half / 5; y++)
                    ink = Math.min(ink, android.graphics.Color.luminance(screen.getPixel(x, y)));
            assertTrue("Tile blends into carousel", (surface + .05f) / (outside + .05f) >= 3f);
            assertTrue("Station name hard to read", (surface + .05f) / (ink + .05f) >= 4.5f);
        } finally {
            screen.recycle();
        }
    }

    @Test public void browseStationWithoutLogo() throws Exception {
        launch(4, "fi");
        state(2, "Sunnuntain ohjelma");
        click(R.id.stations_button);
        waitFrame(440);
        list();
        ViewGroup strip = activity.findViewById(R.id.station_ribbon);
        assertCurrent(2);
        checkTextTile(strip, names[4]);
        throughScreen(R.id.station_text, -.60f, 340);
        assertPlaying(2);
        checkTextTile(strip, names[4]);
        throughScreen(R.id.station_ribbon, -.60f, 340);
        assertPlaying(2);
        assertEquals(names[4], centreName(strip));
        checkTextTile(strip, names[4]);
        assertBrowseName(strip, null);
        checkFrame("no-artwork", 2);
        throughScreen(R.id.station_ribbon, 0, 60);
        assertCurrent(4);
        checkTextTile(strip, names[4]);
        checkFrame("no-artwork-playing", 4);
        click(R.id.saved_button);
        waitFrame(400);
        assertCurrent(4);
        checkTextTile(strip, names[4]);
        checkFrame("no-artwork-favorites", 4);
    }

    private void touchItem(View v, int holdMs) {
        int[] loc = new int[2];
        inst.runOnMainSync(() -> v.getLocationOnScreen(loc));
        float x = loc[0] + v.getWidth() * v.getScaleX() / 2f;
        float y = loc[1] + v.getHeight() * v.getScaleY() / 2f;
        long start = SystemClock.uptimeMillis();
        for (int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
            MotionEvent e = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, x, y, 0);
            e.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
            try { inst.sendPointerSync(e); } finally { e.recycle(); }
            if (action == MotionEvent.ACTION_DOWN) SystemClock.sleep(holdMs);
        }
        waitFrame(440);
    }

    @Test public void editFromCarouselWithoutTuning() throws Exception {
        launch(4, "fi");
        ViewGroup strip = activity.findViewById(R.id.station_ribbon);
        FavoriteStore favorites = new FavoriteStore(ctx);
        FavoriteStation other = stations.get(3);
        touchItem(cover(strip, names[3]), 790);
        pressText("Poista suosikeista");
        waitFrame(450);
        assertFalse(favorites.load().contains(other));
        assertEquals(stations, new StationStore(ctx).load());
        assertPlaying(2);

        click(R.id.stations_button);
        waitFrame(420);
        throughScreen(R.id.station_text, -.60f, 340);
        assertEquals(names[3], centreName(strip));
        touchItem(cover(strip, names[3]), 790);
        pressText("Lisää suosikiksi");
        waitFrame(450);
        assertTrue(favorites.load().contains(other));
        assertEquals(stations.size(), favorites.load().size());
        assertPlaying(2);

        click(R.id.saved_button);
        waitFrame(400);
        java.util.List<FavoriteStation> expected = favorites.load();
        touchItem(cover(strip, names[1]), 790);
        pressText("Järjestä suosikkeja");
        waitFrame(600);
        ViewGroup grid = activity.findViewById(R.id.favorites_list);
        assertFalse(grid.isShown());
        assertTrue(strip.isShown());
        assertTrue(cover(strip, names[1]).isSelected());
        dragCard(strip, names[1], expected.get(3).name);
        assertTrue(strip.isShown());
        assertFalse(grid.isShown());
        assertEquals(expected, favorites.load());
        assertTrue(activity.findViewById(R.id.save_ribbon_order).isShown());
        expected.add(3, expected.remove(1));
        dragCard(strip, expected.get(2).name, expected.get(4).name);
        expected.add(4, expected.remove(2));
        assertEquals("5 / 12", label(R.id.ribbon_position));
        assertFalse(expected.equals(favorites.load()));
        assertPlaying(2);
        click(R.id.save_ribbon_order);
        waitFrame(310);
        assertEquals(expected, favorites.load());
        assertEquals(stations, new StationStore(ctx).load());
        assertPlaying(2);
    }

    private ViewGroup editStation(int index) {
        click(R.id.stations_button);
        waitFrame(310);
        ViewGroup strip = activity.findViewById(R.id.station_ribbon);
        touchItem(cover(strip, names[index]), 790);
        pressText("Järjestä asemia");
        waitFrame(350);
        assertTrue(strip.isShown());
        assertFalse(activity.findViewById(R.id.favorites_list).isShown());
        assertTrue(activity.findViewById(R.id.cancel_ribbon_move).isShown());
        assertTrue(cover(strip, names[index]).isSelected());
        return strip;
    }

    private float cardX(View c) {
        return c.getX() + c.getWidth() * .5f;
    }

    private void dragCard(ViewGroup strip, String name, String destination) {
        float from = cardX(cover(strip, name)), to = cardX(cover(strip, destination));
        float y = strip.getHeight() * .5f;
        long start = SystemClock.uptimeMillis();
        fire(strip, start, MotionEvent.ACTION_DOWN, from, y);
        for (int i = 1; i <= 6; i++) {
            fire(strip, start, MotionEvent.ACTION_MOVE, from + (to - from) * i / 6f, y);
            SystemClock.sleep(24);
        }
        fire(strip, start, MotionEvent.ACTION_UP, to, y);
        waitFrame(270);
    }

    @Test public void pickAndDragNeighbourWhileAnotherStationPlays() throws Exception {
        launch(4, "fi");
        FavoriteStore favorites = new FavoriteStore(ctx);
        ArrayList<FavoriteStation> order = new ArrayList<>();
        for (int i : new int[]{3,8,11,10,9,5,6,7,4,0,2,1}) order.add(stations.get(i));
        for (int i = 0; i < 3; i++) order.add(new FavoriteStation(0, 101000 + 100*i, "FM " + i));
        favorites.replaceOrder(order);
        call("refreshFavorites");
        state(4,"");
        waitFrame(440);
        ViewGroup strip = activity.findViewById(R.id.station_ribbon);
        touchItem(cover(strip, names[4]), 790);
        pressText("Järjestä suosikkeja");
        waitFrame(360);
        assertEquals("9 / 15", label(R.id.ribbon_position));
        float playingX = cardX(cover(strip, names[4])), neighbourX = cardX(cover(strip, names[0]));
        touchItem(cover(strip, names[0]), 80);
        assertTrue("The tapped station should be picked", cover(strip, names[0]).isSelected());
        assertEquals(playingX, cardX(cover(strip, names[4])), 1f);
        assertEquals(neighbourX, cardX(cover(strip, names[0])), 1f);
        assertEquals("10 / 15", label(R.id.ribbon_position));
        assertPlaying(4);
        int[] loc = new int[2];
        inst.runOnMainSync(() -> strip.getLocationOnScreen(loc));
        long start = SystemClock.uptimeMillis();
        for (int i=0; i<=9; i++) {
            // Touch can drift vertically before moving sideways.
            float y = strip.getHeight() * .5f + (i == 1 ? strip.getHeight() * .13f : 0f);
            float x = neighbourX + (playingX - neighbourX) * Math.max(0, i-1) / 8;
            MotionEvent event = MotionEvent.obtain(start, SystemClock.uptimeMillis(),
                    i == 0 ? MotionEvent.ACTION_DOWN : i == 9 ? MotionEvent.ACTION_UP : MotionEvent.ACTION_MOVE,
                    x + loc[0], y + loc[1], 0);
            event.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
            try { inst.sendPointerSync(event); } finally { event.recycle(); }
            SystemClock.sleep(32);
        }
        waitFrame(290);
        assertEquals(names[0], centreName(strip));
        assertEquals(neighbourX, cardX(cover(strip, names[4])), 1f);
        assertEquals("9 / 15", label(R.id.ribbon_position));
        assertPlaying(4);
        dragCard(strip, names[2], names[4]);
        assertEquals(neighbourX, cardX(cover(strip, names[2])), 1f);
        assertTrue(cover(strip,names[2]).isSelected());
        assertPlaying(4);
        assertEquals(order, favorites.load());
        click(R.id.save_ribbon_order);
        waitFrame(360);
        order.add(8, order.remove(9));
        order.add(9, order.remove(10));
        assertEquals(order, favorites.load());
        assertEquals(stations, new StationStore(ctx).load());
        assertPlaying(4);
    }

    @Test public void batchDoneAndCancelKeepTheTwoListsSeparate() throws Exception {
        launch(4, "fi");
        StationStore catalog = new StationStore(ctx);
        ViewGroup strip = editStation(1);
        assertEquals("Valmis", label(R.id.save_ribbon_order));
        for (int attempt = 0; attempt < 2; attempt++) {
            float destination = cardX(cover(strip, names[3]));
            dragCard(strip, names[1], names[3]);
            assertEquals(destination, cardX(cover(strip, names[1])), 1f);
            assertEquals(stations, catalog.load());
            assertTrue(activity.findViewById(R.id.save_ribbon_order).isShown());
            dragCard(strip, names[4], names[2]);
            assertTrue(cover(strip, names[4]).isSelected());
            assertEquals(stations, catalog.load());
            assertPlaying(2);
            state(2, "Päivitetty kappale");
            call("refreshFavorites");
            waitFrame(150);
            assertEquals("2 / 12", label(R.id.ribbon_position));
            assertTrue(cardX(cover(strip, names[4])) < cardX(cover(strip, names[2])));
            if (attempt == 0) {
                click(R.id.cancel_ribbon_move);
                waitFrame(270);
                assertEquals(stations, catalog.load());
                assertFalse(activity.findViewById(R.id.save_ribbon_order).isShown());
                strip = editStation(1);
            }
        }
        pressText("Valmis");
        waitFrame(320);
        ArrayList<FavoriteStation> expected = new ArrayList<>(stations);
        expected.add(3, expected.remove(1));
        expected.add(1, expected.remove(4));
        assertEquals(expected, catalog.load());
        assertEquals(stations, new FavoriteStore(ctx).load());
        assertFalse(activity.findViewById(R.id.save_ribbon_order).isShown());
        assertPlaying(2);
    }

    private <T> T dialogField(Object owner, String name, Class<T> type) throws Exception {
        Field f = owner.getClass().getDeclaredField(name);
        f.setAccessible(true);
        T result = type.cast(f.get(owner));
        assertNotNull(name, result);
        return result;
    }

    private RadioSettingsDialog appearanceMenu() throws Exception {
        click(R.id.more_button);
        waitFrame(310);
        pressText("Ulkoasu");
        waitFrame(280);
        return dialogField(activity, "settingsDialog", RadioSettingsDialog.class);
    }

    private void menuClick(android.app.Dialog menu, int id) {
        inst.runOnMainSync(() -> {
            View button = menu.findViewById(id);
            if (button == null || !button.isShown() || !button.isEnabled())
                throw new AssertionError("Missing or disabled " + ctx.getResources().getResourceEntryName(id));
            // A Switch without a click listener can return false even after it toggles.
            button.performClick();
        });
        waitFrame(320);
    }

    private void verifyChoice(RadioSettingsDialog menu, boolean simple) {
        assertTrue(menu.isShowing());
        assertEquals(simple,(DisplayPreferences.theme(ctx) == DisplayPreferences.Theme.SIMPLE));
        assertNull(menu.findViewById(R.id.choose_classic));
        assertNull(menu.findViewById(R.id.choose_simple));
        TextView summary=menu.findViewById(R.id.settings_theme).findViewById(android.R.id.summary);
        assertEquals(simple ? "Simple" : "Classic", summary.getText().toString());
    }

    private android.app.Dialog themePicker(RadioSettingsDialog menu) throws Exception {
        menuClick(menu,R.id.settings_theme);
        android.app.Dialog picker=dialogField(menu,"choiceDialog",android.app.Dialog.class);
        android.graphics.Rect prior=null;
        for (int id : new int[]{R.id.choose_classic, R.id.choose_simple, R.id.choose_split}) {
            android.widget.RadioButton button = picker.findViewById(id);
            android.graphics.Rect visible = new android.graphics.Rect();
            assertTrue(button.getGlobalVisibleRect(visible));
            assertEquals(button.getHeight(),visible.height());
            if (prior!=null) assertTrue(prior.bottom < visible.top && prior.left==visible.left);
            prior=visible;
            assertEquals(DisplayPreferences.theme(ctx).id == id, button.isChecked());
            assertEquals(button.isChecked(),button.isSelected());
            assertNull(button.getCompoundDrawablesRelative()[0]);
            assertEquals(button.isChecked(),button.getCompoundDrawablesRelative()[2]!=null);
            assertTrue(button.getLineCount()==1 && button.getLayout().getEllipsisCount(0)==0);
            assertTrue(button.getLayout().getLineMax(0)<=button.getLayout().getWidth()+1);
        }
        return picker;
    }

    private void choose(RadioSettingsDialog menu, boolean simple) throws Exception {
        android.app.Dialog picker=themePicker(menu);
        touchItem(picker.findViewById(simple ? R.id.choose_simple : R.id.choose_classic),60);
        assertFalse(picker.isShowing());
        verifyChoice(menu,simple);
    }

    private SplitRows launchSplit() throws Exception {
        launch(4, "fi");
        RadioSettingsDialog menu = appearanceMenu();
        touchItem(themePicker(menu).findViewById(R.id.choose_split), 60);
        assertEquals(DisplayPreferences.Theme.SPLIT, DisplayPreferences.theme(ctx));
        assertEquals(StationArrows.SKIP, DisplayPreferences.arrows(ctx));
        assertTrue(DisplayPreferences.showFrequency(ctx));
        inst.runOnMainSync(menu::dismiss);
        waitFrame(320);
        SplitRows rows = activity.findViewById(R.id.split_rows);
        assertTrue(rows.isShown());
        return rows;
    }

    private void verticalGesture(SplitRows rows, float from, float to, boolean hold, boolean cancel) {
        float x = rows.getWidth() * .5f;
        long start = SystemClock.uptimeMillis();
        fire(rows, start, MotionEvent.ACTION_DOWN, x, from);
        if (hold) waitFrame(android.view.ViewConfiguration.getLongPressTimeout() + 220);
        for (int i = 1; i <= 12; i++) {
            fire(rows, start, MotionEvent.ACTION_MOVE, x, from + (to - from) * i / 12f);
            SystemClock.sleep(17);
        }
        waitFrame(160);
        // Give the velocity tracker a stationary sample before lifting. This gesture
        // tests a precise partial scroll, so it must not start a fling.
        if (!hold) fire(rows, start, MotionEvent.ACTION_MOVE, x, to);
        fire(rows, start, cancel ? MotionEvent.ACTION_CANCEL : MotionEvent.ACTION_UP, x, to);
        waitFrame(240);
    }

    @Test public void splitDragSavesOnlyTheSelectedListAndDoesNotTune() throws Exception {
        SplitRows rows = launchSplit();
        float h = rows.getChildAt(0).getHeight();
        FavoriteStore favorites = new FavoriteStore(ctx);
        StationStore catalog = new StationStore(ctx);
        verticalGesture(rows, 1.5f * h, 3.5f * h, true, false);
        ArrayList<FavoriteStation> expected = new ArrayList<>(stations);
        StationOrder.move(expected, 1, 3);
        assertEquals(expected, favorites.load());
        assertEquals(stations, catalog.load());
        assertEquals(names[2], label(R.id.station_text));
        verticalGesture(rows, 3.5f * h, 1.5f * h, true, true);
        assertEquals(expected, favorites.load());
        verticalGesture(rows, 3.5f * h, 1.5f * h, true, false);
        assertEquals(stations, favorites.load());
        click(R.id.stations_button);
        waitFrame(180);
        verticalGesture(rows, 1.5f * h, 3.5f * h, true, false);
        assertEquals(expected, catalog.load());
        assertEquals(stations, favorites.load());
        assertEquals(names[2], label(R.id.station_text));
    }

    @Test public void splitLongStationNameFitsInTheRightPaneAndList() throws Exception {
        names[2] = "Northern Lights Community Radio International";
        SplitRows rows = launchSplit();
        TextView title = activity.findViewById(R.id.station_text);
        TextView row = rows.getChildAt(2).findViewById(R.id.split_row_name);
        for (TextView name : new TextView[]{title, row}) {
            assertEquals(names[2], name.getText().toString());
            assertEquals(2, name.getLineCount());
            assertTrue(name.getLayout().getHeight() <= name.getHeight());
            assertEquals(name.length(), name.getLayout().getLineEnd(1));
            for (int i = 0; i < name.getLineCount(); i++) {
                assertEquals(0, name.getLayout().getEllipsisCount(i));
                assertTrue(name.getLayout().getLineMax(i) <= name.getWidth() + 1);
            }
        }
        assertEquals((rows.getRight() + ((View) rows.getParent()).getWidth()) / 2f,
                title.getLeft() + title.getWidth() / 2f, 1f);
    }

    @Test public void splitNameStaysCenteredJustBelowTheLogo() throws Exception {
        SplitPanel panel = (SplitPanel) launchSplit().getParent();
        String token = StationLogoResolver.FILE_PREFIX + "split-title.png";
        try {
            writeTestLogo(token);
            View logo = panel.findViewById(R.id.split_logo);
            TextView title = panel.findViewById(R.id.station_text);
            TextView track = panel.findViewById(R.id.radio_text);
            RadioServiceClient.RadioState station = new RadioServiceClient.RadioState(0, freq[2],
                    names[2], "", "", true, true, false, false, false, false, true);
            inst.runOnMainSync(() -> panel.bind(station, names[2], stations.get(2).withLogo(token)));
            waitFrame(180);
            assertTrue(logo.isShown());
            assertEquals(logo.getLeft() + logo.getWidth() / 2f, title.getLeft() + title.getWidth() / 2f, 1f);
            int gap = title.getTop() + title.getTotalPaddingTop() - logo.getBottom();
            assertTrue(gap > 0 && gap < .04f * panel.getHeight());
            int top = logo.getTop();
            int baseline = title.getTop() + title.getBaseline();
            float nameSize = title.getTextSize();
            inst.runOnMainSync(() -> {
                track.setText("Example artist – First track");
                track.setVisibility(View.VISIBLE);
            });
            waitFrame(180);
            assertEquals(top, logo.getTop());
            assertEquals(baseline, title.getTop() + title.getBaseline());
            assertEquals(nameSize, title.getTextSize(), 0f);
            assertTrue(title.getBottom() <= track.getTop());
            assertTrue(track.getBottom() < panel.findViewById(R.id.seek_up_button).getTop());
            inst.runOnMainSync(() -> track.setVisibility(View.GONE));
            waitFrame(180);
            assertEquals(top, logo.getTop());
            assertEquals(baseline, title.getTop() + title.getBaseline());
        } finally {
            FavoriteLogoStore.delete(ctx, token);
        }
    }

    @Test public void splitLastRowKeepsItsEntireFrameAboveTheScreenEdge() throws Exception {
        SplitRows rows = launchSplit();
        SplitPanel panel = (SplitPanel) rows.getParent();
        state(stations.size() - 1, "");
        waitFrame(900);
        View last = rows.getChildAt(rows.getChildCount() - 1);
        assertTrue(last.isActivated());
        assertEquals(rows.getHeight(), last.getBottom());
        assertTrue(panel.getHeight() - rows.getBottom() >= panel.getHeight() * .015f);
        Bitmap image = render(panel, false);
        try {
            int x = rows.getLeft() + rows.getWidth() / 2;
            int frame = image.getPixel(x, rows.getTop() + last.getTop());
            assertEquals(frame, image.getPixel(x, rows.getBottom() - 1));
            assertNotEquals(frame, image.getPixel(x, rows.getBottom() - 5));
        } finally {
            image.recycle();
        }
    }

    @Test public void splitPageButtonsScrollOnlyTheListAndHideWhenItFits() throws Exception {
        SplitRows rows = launchSplit();
        View up = activity.findViewById(R.id.split_page_up);
        View down = activity.findViewById(R.id.split_page_down);
        int capacity = rows.getChildCount();
        assertTrue(up.isShown() && down.isShown());
        assertFalse(up.isEnabled());
        assertTrue(down.isEnabled());
        click(R.id.split_page_down);
        waitFrame(440);
        // ListView may retain a child whose bottom edge is exactly at the top of the viewport.
        assertEquals(Math.min(capacity, stations.size() - capacity), rows.pointToPosition(1, 0));
        assertTrue(up.isEnabled());
        if (stations.size() > 2 * capacity) {
            click(R.id.split_page_down);
            waitFrame(440);
        }
        assertFalse(down.isEnabled());
        assertEquals(names[2], label(R.id.station_text));
        assertTrue(label(R.id.dial_frequency).contains("88,7 MHz"));
        click(R.id.split_page_up);
        waitFrame(440);
        assertTrue(down.isEnabled());
        assertEquals(names[2], label(R.id.station_text));

        SplitPanel panel = (SplitPanel) rows.getParent();
        String key = stations.get(2).key();
        inst.runOnMainSync(() -> panel.showStations(stations.subList(0, capacity), false, "", key, key));
        waitFrame(180);
        assertFalse(up.isShown());
        assertFalse(down.isShown());
        inst.runOnMainSync(() -> panel.showStations(stations.subList(0, capacity + 1), false, "", key, key));
        waitFrame(180);
        assertTrue(up.isShown() && down.isShown());
        assertFalse(up.isEnabled());
        assertTrue(down.isEnabled());
    }

    @Test public void splitCanBrowseWithoutTuningAndShowsCurrentFrequency() throws Exception {
        SplitRows rows = launchSplit();
        assertSplitRailVisible((ViewGroup) rows.getParent());
        assertTrue(rows.getChildAt(2).isActivated());
        TextView dial = rows.getChildAt(2).findViewById(R.id.split_number);
        assertTrue(dial.isShown());
        assertEquals("88,7", dial.getText().toString());
        assertEquals("MHz", label(R.id.split_unit));
        assertTrue(label(R.id.dial_frequency).contains("88,7 MHz"));
        assertFalse(activity.findViewById(R.id.radio_text).isShown());
        float h = rows.getChildAt(0).getHeight();
        verticalGesture(rows, 4.1f * h, 2.45f * h, false, false);
        int first = rows.getFirstVisiblePosition(), top = rows.getChildAt(0).getTop();
        assertEquals(1, first);
        assertTrue(top < 0 && top > -h);
        assertTrue(activity.findViewById(R.id.split_page_up).isEnabled());
        assertTrue(activity.findViewById(R.id.split_page_down).isEnabled());
        state(2, "New text");
        waitFrame(120);
        assertEquals(first, rows.getFirstVisiblePosition());
        assertEquals(top, rows.getChildAt(0).getTop());
        assertFalse(activity.findViewById(R.id.radio_text).isShown());
        assertEquals(names[2], label(R.id.station_text));
        assertEquals(stations, new FavoriteStore(ctx).load());
        click(R.id.seek_up_button);
        waitFrame(120);
        assertEquals(names[3], label(R.id.station_text));
        click(R.id.seek_down_button);
        waitFrame(120);
        assertEquals(names[2], label(R.id.station_text));
    }

    @Test public void splitRowMenuCanRemoveAndRestoreAFavoriteWithoutTuning() throws Exception {
        SplitRows rows = launchSplit();
        click(R.id.stations_button);
        waitFrame(320);
        int hold = android.view.ViewConfiguration.getLongPressTimeout() + 220;
        touchItem(rows.getChildAt(2), hold);
        pressText("Poista suosikeista");
        waitFrame(400);
        assertNull(new FavoriteStore(ctx).find(0, freq[2]));
        touchItem(rows.getChildAt(2), hold);
        pressText("Lisää suosikiksi");
        waitFrame(400);
        assertNotNull(new FavoriteStore(ctx).find(0, freq[2]));
        assertEquals(names[2], label(R.id.station_text));
    }

    private void assertSplitRailVisible(ViewGroup panel) {
        Bitmap image = render(panel, false);
        try {
            for (int id : new int[]{R.id.stations_button, R.id.saved_button,
                    R.id.auto_scan_button, R.id.more_button}) {
                View tab = panel.findViewById(id);
                int min = 255, max = 0;
                // Ignore the selected stripe and separators. Disabled icons are dimmed.
                for (int y = tab.getTop() + tab.getHeight() / 4; y < tab.getBottom() - tab.getHeight() / 4; y++) {
                    for (int x = tab.getLeft() + tab.getWidth() / 4; x < tab.getRight() - tab.getWidth() / 4; x++) {
                        int value = Color.green(image.getPixel(x, y));
                        min = Math.min(min, value);
                        max = Math.max(max, value);
                    }
                }
                assertTrue("No visible icon for " + tab.getContentDescription(), max - min > 55);
            }
        } finally {
            image.recycle();
        }
    }

    @Test public void splitLogoSizesStartFromTheOldSettingAndChangeIndependently() throws Exception {
        launchSplit();
        Level.ICONS.set(ctx, 6); // The former shared Split size was 110%.
        assertEquals(1.1f, Level.CURRENT_LOGO.scale(ctx), .001f);
        assertEquals(1.1f, DisplayPreferences.iconScale(ctx), .001f);
        RadioSettingsDialog menu = appearanceMenu();
        assertTrue(menu.findViewById(R.id.settings_current_logo_size).isShown());
        Level.LIST_LOGOS.set(ctx, 0);
        assertEquals(.8f, DisplayPreferences.iconScale(ctx), .001f);
        assertEquals(1.1f, Level.CURRENT_LOGO.scale(ctx), .001f);
        Level.CURRENT_LOGO.set(ctx, Level.CURRENT_LOGO.labels(ctx).length - 1);
        assertEquals(1.3f, Level.CURRENT_LOGO.scale(ctx), .001f);
        assertEquals(.8f, DisplayPreferences.iconScale(ctx), .001f);
        choose(menu, true);
        assertNull(menu.findViewById(R.id.settings_current_logo_size));
        assertEquals(1f, DisplayPreferences.iconScale(ctx), .001f);
        choose(menu, false);
        assertNull(menu.findViewById(R.id.settings_current_logo_size));
        DisplayPreferences.setTheme(ctx, DisplayPreferences.Theme.SPLIT);
        assertEquals(1.3f, Level.CURRENT_LOGO.scale(ctx), .001f);
        assertEquals(.8f, DisplayPreferences.iconScale(ctx), .001f);
        DisplayPreferences.resetCurrentTheme(ctx);
        assertEquals(1f, Level.CURRENT_LOGO.scale(ctx), .001f);
        assertEquals(1f, DisplayPreferences.iconScale(ctx), .001f);
    }

    @Test public void splitResetPreservesBothOlderPalettesAndSharedSettings() throws Exception {
        launch(4, "en");
        DisplayPreferences.setColor(ctx, Tone.ACCENT, 0xff6a86cf);
        DisplayPreferences.setTheme(ctx, DisplayPreferences.Theme.CLASSIC);
        DisplayPreferences.setColor(ctx, Tone.ACCENT, 0xffa4edbb);
        DisplayPreferences.setTheme(ctx, DisplayPreferences.Theme.SPLIT);
        for (Tone tone : Tone.values()) DisplayPreferences.setColor(ctx, tone, 0xff518cdf + tone.ordinal());
        DisplayPreferences.setFrequency(ctx, false);
        DisplayPreferences.setArrows(ctx, StationArrows.CIRCLE, StationArrows.Shade.LIGHT, 37);
        DisplayPreferences.setTheme(ctx, DisplayPreferences.Theme.SIMPLE);
        assertEquals(0xff6a86cf, DisplayPreferences.color(ctx, Tone.ACCENT));
        DisplayPreferences.setTheme(ctx, DisplayPreferences.Theme.SPLIT);
        assertFalse(DisplayPreferences.showFrequency(ctx));
        assertEquals(37, DisplayPreferences.arrowEdge(ctx));
        for (Tone tone : Tone.values()) assertEquals(0xff518cdf + tone.ordinal(), DisplayPreferences.color(ctx, tone));
        DisplayPreferences.resetCurrentTheme(ctx);
        assertTrue(DisplayPreferences.showFrequency(ctx));
        assertEquals(0, DisplayPreferences.arrowEdge(ctx));
        assertEquals(StationArrows.SKIP, DisplayPreferences.arrows(ctx));
        assertTrue(DisplayPreferences.fullScreen(ctx));
        for (Tone tone : Tone.values()) {
            assertEquals(tone == Tone.SETTINGS ? 0xff518cdf + tone.ordinal() : 0, DisplayPreferences.color(ctx, tone));
        }
        DisplayPreferences.setTheme(ctx, DisplayPreferences.Theme.CLASSIC);
        assertEquals(0xffa4edbb, DisplayPreferences.color(ctx, Tone.ACCENT));
        DisplayPreferences.setTheme(ctx, DisplayPreferences.Theme.SIMPLE);
        assertEquals(0xff6a86cf, DisplayPreferences.color(ctx, Tone.ACCENT));
    }

    @Test public void themeCardsAndFrequencyRemainIndependent() throws Exception {
        launch(4,"fi");
        RadioSettingsDialog menu = appearanceMenu();
        verifyChoice(menu,true);
        android.app.Dialog initial=themePicker(menu);
        pressText("Peruuta");
        waitFrame(310);
        assertFalse(initial.isShowing());
        verifyChoice(menu,true);
        assertTrue(activity.findViewById(R.id.dial_frequency).isShown());
        menuClick(menu, R.id.settings_frequency);
        assertFalse(activity.findViewById(R.id.dial_frequency).isShown());
        assertEquals("Asemalogojen koko", activity.getString(R.string.settings_icon_size));
        menuClick(menu,R.id.settings_icon_size);
        pressText(DisplayPreferences.Level.ICONS.labels(activity)[6]);
        waitFrame(400);
        assertEquals(1.1f,DisplayPreferences.iconScale(ctx),.001f);
        choose(menu,false);
        verifyChoice(menu,false);
        assertEquals(1f,DisplayPreferences.iconScale(ctx),.001f);
        assertFalse(DisplayPreferences.showFrequency(ctx));
        menuClick(menu,R.id.settings_frequency);
        assertTrue(activity.findViewById(R.id.classic_dial).isShown());
        assertTrue(label(R.id.classic_dial).contains("88,7"));
        choose(menu,true);
        verifyChoice(menu,true);
        assertFalse(activity.findViewById(R.id.dial_frequency).isShown());
        assertEquals(1.1f,DisplayPreferences.iconScale(ctx),.001f);
        choose(menu,true);
        verifyChoice(menu,true);
        menuClick(menu, R.id.settings_close);
        assertPlaying(2);
        assertEquals(stations,new FavoriteStore(ctx).load());
    }

    private void selectLevel(RadioSettingsDialog menu, Level level, int index) {
        menuClick(menu, level.id);
        if (level == Level.ARROWS) {
            android.app.Dialog picker = menu.currentChoice();
            android.widget.SeekBar seek = picker.findViewById(R.id.arrow_size);
            inst.runOnMainSync(() -> seek.setProgress(seek.getMin() + index));
            menuClick(picker, R.id.arrow_save);
        } else pressText(level.labels(activity)[index]);
        waitFrame(380);
        assertEquals(index, level.selected(activity));
    }

    private Bitmap render(View view, boolean backgroundOnly) {
        Bitmap image = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
        inst.runOnMainSync(() -> {
            Canvas canvas = new Canvas(image);
            if (backgroundOnly) view.getBackground().draw(canvas);
            else view.draw(canvas);
        });
        return image;
    }

    private int brightPixels(View view) {
        Bitmap bitmap = render(view, false);
        int count = 0;
        for (int y = 0; y < bitmap.getHeight(); y++) {
            for (int x = 0; x < bitmap.getWidth(); x++) {
                int pixel = bitmap.getPixel(x, y);
                if (Color.alpha(pixel) > 160 && Color.red(pixel) > 190) count++;
            }
        }
        bitmap.recycle();
        return count;
    }

    private int centerBlue() {
        Bitmap image = render(activity.findViewById(R.id.app_root), true);
        int blue = Color.blue(image.getPixel(image.getWidth()/2, image.getHeight()/2));
        image.recycle();
        return blue;
    }

    @Test public void arrowAndGlowLevelsOnlyAffectCurrentTheme() throws Exception {
        launch(4, "fi");
        RadioSettingsDialog menu = appearanceMenu();
        for (boolean simple : new boolean[]{true, false}) {
            if (!simple) choose(menu, false);
            RadioPalette defaults = new RadioPalette(ctx);
            assertEquals(0xffa9f536, defaults.accent);
            assertEquals(defaults.accent, defaults.menuAccent);
            assertEquals(defaults.accent, defaults.marker);
            assertEquals(1f, Level.ARROWS.scale(ctx), 0f);
            assertEquals(1f, Level.GLOW.scale(ctx), 0f);
            View normal = activity.findViewById(R.id.seek_up_button);
            int area = normal.getWidth() * normal.getHeight();
            int lit = centerBlue();
            int pixels = brightPixels(normal);
            selectLevel(menu, Level.ARROWS, simple ? 0 : 60);
            View resized = activity.findViewById(R.id.seek_up_button);
            assertEquals(area, resized.getWidth() * resized.getHeight());
            int changed = brightPixels(resized);
            assertTrue("Arrow pixels " + pixels + " to " + changed, simple ? changed < pixels : changed > pixels);
            selectLevel(menu, Level.GLOW, 0);
            assertTrue(centerBlue() < lit);
        }
        menuClick(menu, R.id.settings_reset_appearance);
        pressText("Palauta oletukset");
        waitFrame(420);
        assertEquals(1f, Level.ARROWS.scale(ctx), 0f);
        assertEquals(1f, Level.GLOW.scale(ctx), 0f);
        choose(menu, true);
        assertEquals(.7f, Level.ARROWS.scale(ctx), .001f);
        assertEquals(0f, Level.GLOW.scale(ctx), 0f);
        assertPlaying(2);
        assertEquals(stations, new FavoriteStore(ctx).load());
    }

    @Test public void resetOnlyCurrentThemeAndKeepSharedPreferences() throws Exception {
        launch(4,"fi");
        DisplayPreferences.setTheme(ctx, DisplayPreferences.Theme.CLASSIC);
        DisplayPreferences.setArrows(ctx, StationArrows.GRAPHITE, Shade.DARK, 25);
        DisplayPreferences.setColor(ctx, DisplayPreferences.Tone.FRAME,0xff8844aa);
        DisplayPreferences.setFrequency(ctx,true);
        DisplayPreferences.Level.ICONS.set(ctx,0);
        ctx.getSharedPreferences("radio_plus_ui",0).edit().putInt("text_size_percent", 95).apply();
        DisplayPreferences.setTheme(ctx, DisplayPreferences.Theme.SIMPLE);
        DisplayPreferences.setFrequency(ctx,false);
        DisplayPreferences.Level.ICONS.set(ctx,6);
        DisplayPreferences.setArrows(ctx, StationArrows.CIRCLE, Shade.LIGHT, 75);
        for (DisplayPreferences.Tone tone : DisplayPreferences.Tone.values())
            DisplayPreferences.setColor(ctx,tone,0xff91d6f1);
        call("switchPanel");
        waitFrame(310);
        RadioSettingsDialog menu = appearanceMenu();
        View theme = menu.findViewById(R.id.settings_theme);
        View reset = menu.findViewById(R.id.settings_reset_appearance);
        assertTrue("Reset belongs to the selected theme", theme.getParent() == reset.getParent());
        assertTrue("Reset must be beside or below the selector",
                theme.getRight() <= reset.getLeft() || theme.getBottom() <= reset.getTop());
        assertTrue(reset.getContentDescription().toString().contains("Simple"));
        menuClick(menu,R.id.settings_reset_appearance);
        pressText("Peruuta");
        waitFrame(310);
        assertEquals(StationArrows.CIRCLE, DisplayPreferences.arrows(ctx));
        assertEquals(Shade.LIGHT, DisplayPreferences.arrowShade(ctx));
        assertEquals(75, DisplayPreferences.arrowEdge(ctx));
        assertEquals(6, DisplayPreferences.Level.ICONS.selected(ctx));
        menuClick(menu,R.id.settings_reset_appearance);
        pressText("Palauta oletukset");
        waitFrame(500);
        verifyChoice(menu,true);
        assertEquals(0, DisplayPreferences.arrows(ctx));
        assertEquals(Shade.DEFAULT, DisplayPreferences.arrowShade(ctx));
        assertEquals(50, DisplayPreferences.arrowEdge(ctx));
        assertEquals(4, DisplayPreferences.Level.ICONS.selected(ctx));
        assertEquals(4, DisplayPreferences.Level.TEXT.selected(ctx));
        assertTrue(DisplayPreferences.showFrequency(ctx));
        for (DisplayPreferences.Tone tone : DisplayPreferences.Tone.values())
            assertEquals(tone == DisplayPreferences.Tone.SETTINGS ? 0xff91d6f1 : 0, DisplayPreferences.color(ctx,tone));
        assertTrue(DisplayPreferences.fullScreen(ctx));
        assertTrue(RadioTextPreferences.isEnabled(ctx));
        assertEquals("fi",AppLanguage.get(ctx));
        assertEquals(stations,new FavoriteStore(ctx).load());
        assertEquals(stations,new StationStore(ctx).load());
        assertPlaying(2);
        DisplayPreferences.setTheme(ctx, DisplayPreferences.Theme.CLASSIC);
        assertTrue(DisplayPreferences.showFrequency(ctx));
        assertEquals(StationArrows.GRAPHITE, DisplayPreferences.arrows(ctx));
        assertEquals(Shade.DARK, DisplayPreferences.arrowShade(ctx));
        assertEquals(25, DisplayPreferences.arrowEdge(ctx));
        assertEquals(0xff8844aa,DisplayPreferences.color(ctx,DisplayPreferences.Tone.FRAME));
        assertEquals(0, DisplayPreferences.Level.ICONS.selected(ctx));
        assertEquals(3, DisplayPreferences.Level.TEXT.selected(ctx));
        DisplayPreferences.resetCurrentTheme(ctx);
        assertEquals(4,DisplayPreferences.Level.TEXT.selected(ctx));
        assertFalse(DisplayPreferences.showFrequency(ctx));
        assertEquals(0,DisplayPreferences.arrows(ctx));
    }

    @Test public void resetFontScaleReopensAppearance() throws Exception {
        launch(8,"fi");
        RadioSettingsDialog menu=appearanceMenu();
        menuClick(menu,R.id.settings_reset_appearance);
        pressText("Palauta oletukset");
        menu=afterFontChange();
        verifyChoice(menu,true);
        assertEquals(1f,DisplayPreferences.scale(ctx),.001f);
        assertTrue(DisplayPreferences.fullScreen(ctx));
        assertEquals(stations,new FavoriteStore(ctx).load());
    }

    private void pick(View surface, float x, float y) {
        fire(surface, SystemClock.uptimeMillis(), MotionEvent.ACTION_DOWN, surface.getWidth()/2f, surface.getHeight()/2f);
        fire(surface, SystemClock.uptimeMillis(), MotionEvent.ACTION_MOVE, x*surface.getWidth(),y*surface.getHeight());
        fire(surface, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, x*surface.getWidth(),y*surface.getHeight());
        waitFrame(120);
    }

    @Test public void customColorHandlesBlackWhiteCancelAndReopen() throws Exception {
        launch(8,"fi");
        RadioSettingsDialog menu=appearanceMenu();
        DisplayPreferences.Tone tone = DisplayPreferences.Tone.FRAME;
        menuClick(menu,tone.id);
        RadioColorDialog editor=dialogField(activity,"colorDialog",RadioColorDialog.class);
        assertFalse(editor.findViewById(R.id.palette_field).isShown());
        menuClick(editor,R.id.palette_custom);
        View field=editor.findViewById(R.id.palette_field);
        View brightness=editor.findViewById(R.id.palette_brightness);
        for (View target : new View[]{field,brightness,editor.findViewById(R.id.palette_save)}) {
            android.graphics.Rect visible = new android.graphics.Rect();
            assertTrue(target.getGlobalVisibleRect(visible));
            assertEquals(target.getHeight(),visible.height());
        }
        TextView value=editor.findViewById(R.id.palette_hex);
        assertEquals("Oletus",value.getText().toString());
        pick(brightness,.5f,1);
        assertEquals("#000000",value.getText().toString());
        pick(field,.31f,1);
        assertEquals("#FFFFFF",value.getText().toString());
        pick(field,.715f,.18f);
        pick(brightness,.5f,.09f);
        int selected = android.graphics.Color.parseColor(value.getText().toString());
        assertTrue(android.graphics.Color.blue(selected)>200 && android.graphics.Color.green(selected)<90);
        assertEquals(0, DisplayPreferences.color(ctx,tone));
        menuClick(editor,R.id.palette_save);
        assertEquals(selected,DisplayPreferences.color(ctx,tone));
        menuClick(menu,tone.id);
        editor=dialogField(activity,"colorDialog",RadioColorDialog.class);
        assertTrue(editor.findViewById(R.id.palette_field).isShown());
        pick(editor.findViewById(R.id.palette_field),.05f,.1f);
        menuClick(editor,R.id.palette_cancel);
        assertEquals(selected,DisplayPreferences.color(ctx,tone));
        menuClick(menu,tone.id);
        editor=dialogField(activity,"colorDialog",RadioColorDialog.class);
        menuClick(editor,R.id.palette_reset);
        menuClick(editor,R.id.palette_save);
        assertEquals(0,DisplayPreferences.color(ctx,tone));
    }

    @Test public void eachColorSampleShowsItsOwnControlWithoutAStation() throws Exception {
        launch(4, "fi");
        RadioSettingsDialog menu = appearanceMenu();
        for (boolean simple : new boolean[]{true, false}) {
            if (!simple) choose(menu, false);
            inst.runOnMainSync(() -> {
                ((TextView) activity.findViewById(R.id.station_text)).setText(R.string.station_waiting);
                TextView dial = activity.findViewById(R.id.dial_frequency);
                if (dial != null) dial.setText("");
            });
            for (Tone tone : Tone.values()) {
                menuClick(menu, tone.id);
                RadioColorDialog editor = dialogField(activity, "colorDialog", RadioColorDialog.class);
                TextView sample = editor.findViewById(R.id.palette_preview);
                assertNotEquals(activity.getString(R.string.station_waiting), sample.getText().toString());
                View container = (View) sample.getParent();
                if (tone != Tone.SETTINGS) assertTrue(container.getBackground() instanceof RadioBackdrop);
                switch (tone) {
                    case METADATA:
                        assertEquals("RDS-radioteksti", sample.getText().toString());
                        TextView dial = editor.findViewById(R.id.palette_dial);
                        assertTrue(dial.getText().toString().contains("98,6 MHz"));
                        pressText("#FF5656");
                        waitFrame(240);
                        assertEquals(0xffff5656, dial.getCurrentTextColor());
                        assertEquals(dial.getCurrentTextColor(), sample.getCurrentTextColor());
                        break;
                    case BACKGROUND:
                        assertEquals(simple ? "Simple" : "Classic", sample.getText().toString());
                        assertNull(sample.getBackground());
                        Bitmap bg = render(container, true);
                        assertNotEquals(bg.getPixel(1,1),bg.getPixel(bg.getWidth()/2,bg.getHeight()/2));
                        bg.recycle();
                        break;
                    case ACCENT: assertEquals("Suosikit", sample.getText().toString()); break;
                    case FRAME: assertEquals("Soiva asema", sample.getText().toString()); break;
                    case SETTINGS: assertEquals("Ulkoasu", sample.getText().toString()); break;
                }
                menuClick(editor, R.id.palette_cancel);
                assertEquals(0, DisplayPreferences.color(ctx, tone));
            }
        }
    }

    private void assertPainted(View view, int color, String control) {
        Bitmap image = render(view, false);
        try {
            int[] row = new int[image.getWidth()];
            int count = 0;
            for (int y = 0; y < image.getHeight(); y++) {
                image.getPixels(row, 0, row.length, 0, y, row.length, 1);
                for (int pixel : row) if (pixel == color && ++count >= 20) return;
            }
            fail(control + " missing " + RadioPalette.hex(color) + " (pixels " + count + ")");
        } finally {
            image.recycle();
        }
    }

    private int backgroundCorner(View view) {
        Bitmap image = render(view, true);
        int color = image.getPixel(1, image.getHeight() - 2);
        image.recycle();
        return color;
    }

    private void verifySavedColor(RadioSettingsDialog menu, Tone tone, boolean simple, int selected,
                                  int previewColor) throws Exception {
        String control = (simple ? "Simple " : "Classic ") + tone;
        assertEquals(control, selected, DisplayPreferences.color(ctx, tone));
        switch (tone) {
            case BACKGROUND:
                assertEquals(control, previewColor, backgroundCorner(activity.findViewById(R.id.app_root)));
                break;
            case ACCENT:
                View tab = activity.findViewById(R.id.saved_button);
                assertTrue(tab.isSelected());
                assertPainted(simple ? (View) tab.getParent() : tab, selected, control);
                break;
            case FRAME:
                assertPainted(activity.findViewById(simple ? R.id.station_ribbon : R.id.favorites_list),
                        selected, control);
                break;
            case METADATA:
                TextView dial = activity.findViewById(simple ? R.id.dial_frequency : R.id.classic_dial);
                TextView text = activity.findViewById(R.id.radio_text);
                assertTrue(dial.isShown() && text.isShown());
                assertEquals(control, previewColor, dial.getCurrentTextColor());
                assertEquals(control, previewColor, text.getCurrentTextColor());
                break;
            case SETTINGS:
                TextView tabLabel = dialogField(menu, "categories", TextView[].class)[1];
                assertEquals(control, previewColor, tabLabel.getCurrentTextColor());
                break;
        }
    }

    @Test public void colorPresetsMatchTheAppliedControlsInBothThemes() throws Exception {
        launch(4, "fi");
        int[] colors = {0xffa9f536, 0xffa7e4ff, 0xff609aff, 0xffc299ff,
                0xffff5656, 0xffffa258, 0xffffdb58, 0xffffffff};
        int[] backgrounds = {0xff050608, 0xff172335, 0xff083b46, 0xff163d33,
                0xff443022, 0xff502332, 0xff34244b, 0xffe6edf2};
        RadioSettingsDialog menu = appearanceMenu();
        for (boolean simple : new boolean[]{true, false}) {
            if (!simple) {
                choose(menu, false);
                menuClick(menu, R.id.settings_frequency);
            }
            // Isolate the chosen surface from the separately tested center glow.
            selectLevel(menu, Level.GLOW, 0);
            for (Tone tone : Tone.values()) {
                int[] options = tone == Tone.BACKGROUND ? backgrounds : colors;
                int before = DisplayPreferences.color(ctx, tone);
                menuClick(menu, tone.id);
                RadioColorDialog editor = dialogField(activity, "colorDialog", RadioColorDialog.class);
                TextView sample = editor.findViewById(R.id.palette_preview);
                TextView dial = editor.findViewById(R.id.palette_dial);
                TextView hex = editor.findViewById(R.id.palette_hex);
                android.widget.Button[] buttons = dialogField(editor, "swatches", android.widget.Button[].class);
                assertEquals(options.length, buttons.length);
                for (int i = 0; i < options.length; i++) {
                    int color = options[i];
                    View button = buttons[i];
                    assertEquals(RadioPalette.hex(color), button.getContentDescription().toString());
                    inst.runOnMainSync(button::performClick);
                    inst.waitForIdleSync();
                    assertEquals(RadioPalette.hex(color), hex.getText().toString());
                    for (View other : buttons) assertEquals(button == other, other.isSelected());
                    assertEquals(before, DisplayPreferences.color(ctx, tone));
                    if (tone == Tone.METADATA) {
                        assertEquals(color, sample.getCurrentTextColor());
                        assertEquals(color, dial.getCurrentTextColor());
                    } else if (tone == Tone.ACCENT || tone == Tone.FRAME) {
                        assertPainted(sample, color, "Preview " + tone);
                    } else if (tone == Tone.BACKGROUND) {
                        assertEquals(color, backgroundCorner((View) sample.getParent()));
                    } else {
                        assertEquals(sample.getCurrentTextColor(), dial.getCurrentTextColor());
                        assertTrue(RadioPalette.contrast(sample.getCurrentTextColor(), 0xff182738) >= 4.5f);
                    }
                }
                // Use distinct colors to catch controls that accidentally share a preference.
                int index = tone == Tone.BACKGROUND ? 0 : (tone.ordinal() + (simple ? 1 : 2));
                inst.runOnMainSync(buttons[index]::performClick);
                inst.waitForIdleSync();
                int shown = tone == Tone.BACKGROUND ? backgroundCorner((View) sample.getParent())
                        : sample.getCurrentTextColor();
                menuClick(editor, R.id.palette_save);
                verifySavedColor(menu, tone, simple, options[index], shown);
            }
        }
        choose(menu, true);
        assertEquals(colors[2], DisplayPreferences.color(ctx, Tone.ACCENT));
        assertEquals(colors[3], DisplayPreferences.color(ctx, Tone.FRAME));
        assertEquals(colors[4], DisplayPreferences.color(ctx, Tone.METADATA));
        assertEquals(colors[6], DisplayPreferences.color(ctx, Tone.SETTINGS));
        assertPlaying(2);
    }

    @Test public void colorEditingIsPreviewOnlyUntilSaved() throws Exception {
        launch(4,"fi");
        RadioSettingsDialog menu = appearanceMenu();
        DisplayPreferences.Tone bg = DisplayPreferences.Tone.BACKGROUND;
        menuClick(menu,bg.id);
        RadioColorDialog editor = dialogField(activity,"colorDialog",RadioColorDialog.class);
        pressText("#E6EDF2");
        waitFrame(180);
        assertEquals(0,DisplayPreferences.color(ctx,bg));
        assertEquals(android.graphics.Color.BLACK,((TextView)editor.findViewById(R.id.palette_preview)).getCurrentTextColor());
        menuClick(editor,R.id.palette_cancel);
        assertEquals(0,DisplayPreferences.color(ctx,bg));
        for (DisplayPreferences.Tone tone : DisplayPreferences.Tone.values()) {
            if (tone == DisplayPreferences.Tone.SETTINGS) continue;
            menuClick(menu,tone.id);
            editor = dialogField(activity,"colorDialog",RadioColorDialog.class);
            pressText(tone == bg ? "#E6EDF2" : "#C299FF");
            waitFrame(120);
            if (tone == DisplayPreferences.Tone.FRAME) {
                menuClick(editor,R.id.palette_custom);
                touchItem(editor.findViewById(R.id.palette_field),70);
            }
            int value=android.graphics.Color.parseColor(((TextView)editor.findViewById(R.id.palette_hex)).getText().toString());
            if (tone == DisplayPreferences.Tone.FRAME) assertNotEquals(0xffc299ff,value);
            menuClick(editor,R.id.palette_save);
            assertEquals(value,DisplayPreferences.color(ctx,tone));
        }
        menuClick(menu,R.id.settings_close);
        assertPlaying(2);
        RadioPalette palette = new RadioPalette(ctx);
        assertEquals(0xffe6edf2, palette.paper);
        assertEquals(0xffc299ff, palette.accent);
        for (int id : new int[]{R.id.station_text, R.id.radio_text, R.id.dial_frequency}) {
            TextView title=activity.findViewById(id);
            assertTrue(RadioPalette.contrast(title.getCurrentTextColor(),palette.paper) >= 4.5f);
        }
        menu = appearanceMenu();
        choose(menu,false);
        for (DisplayPreferences.Tone tone : DisplayPreferences.Tone.values()) assertEquals(0,DisplayPreferences.color(ctx,tone));
        choose(menu,true);
        assertEquals(0xffe6edf2,DisplayPreferences.color(ctx,bg));
        menuClick(menu,bg.id);
        editor = dialogField(activity,"colorDialog",RadioColorDialog.class);
        menuClick(editor,R.id.palette_reset);
        menuClick(editor,R.id.palette_save);
        assertEquals(0,DisplayPreferences.color(ctx,bg));
        assertPlaying(2);
    }

    private RadioSettingsDialog afterFontChange() throws Exception {
        MainActivity[] next = new MainActivity[1];
        long deadline=SystemClock.uptimeMillis()+6000;
        while (next[0]==null && SystemClock.uptimeMillis()<deadline) {
            inst.runOnMainSync(() -> {
                for (android.app.Activity candidate : androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
                        .getInstance().getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)) {
                    if (candidate instanceof MainActivity && candidate!=activity) next[0]=(MainActivity)candidate;
                }
            });
            if (next[0]==null) SystemClock.sleep(70);
        }
        assertNotNull(next[0]);
        activity=next[0];
        waitFrame(530);
        return dialogField(activity, "settingsDialog", RadioSettingsDialog.class);
    }

    @Test public void textSizeSurvivesRoundTripWithDifferentThemeSizes() throws Exception {
        launch(4,"fi");
        RadioSettingsDialog menu=appearanceMenu();
        menuClick(menu,R.id.settings_text_size);
        pressText(DisplayPreferences.Level.TEXT.labels(activity)[5]);
        menu=afterFontChange();
        verifyChoice(menu,true);
        assertEquals(1.05f,DisplayPreferences.scale(ctx),.001f);
        android.app.Dialog picker=themePicker(menu);
        touchItem(picker.findViewById(R.id.choose_classic),55);
        menu=afterFontChange();
        verifyChoice(menu,false);
        assertEquals(1f,DisplayPreferences.scale(ctx),.001f);
        picker=themePicker(menu);
        touchItem(picker.findViewById(R.id.choose_simple),55);
        menu=afterFontChange();
        verifyChoice(menu,true);
        assertEquals(1.05f,DisplayPreferences.scale(ctx),.001f);
        assertEquals(stations,new FavoriteStore(ctx).load());
    }

    @Test public void independentSettingsAccentAppliesToBothThemes() throws Exception {
        launch(4,"fi");
        DisplayPreferences.Tone settings = DisplayPreferences.Tone.SETTINGS;
        DisplayPreferences.setColor(ctx, DisplayPreferences.Tone.ACCENT, 0xffffa258);
        call("switchPanel");
        waitFrame(310);
        RadioSettingsDialog menu=appearanceMenu();
        View strip=activity.findViewById(R.id.station_ribbon);
        menuClick(menu,settings.id);
        RadioColorDialog editor=dialogField(activity,"colorDialog",RadioColorDialog.class);
        assertEquals("Oletus",((TextView)editor.findViewById(R.id.palette_reset)).getText().toString());
        pressText("#C299FF");
        waitFrame(120);
        assertEquals(0,DisplayPreferences.color(ctx,settings));
        menuClick(editor,R.id.palette_save);
        assertSame(strip,activity.findViewById(R.id.station_ribbon));
        assertEquals(0xffc299ff, DisplayPreferences.color(ctx,settings));
        assertEquals(0xffffa258, new RadioPalette(ctx).accent);
        TextView[] tabs=dialogField(menu,"categories",TextView[].class);
        assertEquals(0xffc299ff,tabs[1].getCurrentTextColor());
        choose(menu,false);
        assertEquals(0xffc299ff, new RadioPalette(ctx).menuAccent);
        assertEquals(0, DisplayPreferences.color(ctx,DisplayPreferences.Tone.ACCENT));
        menuClick(menu,R.id.settings_arrows);
        android.app.Dialog arrows=dialogField(menu,"choiceDialog",android.app.Dialog.class);
        ViewGroup rows = arrows.findViewById(R.id.arrow_options);
        assertTrue(rows.getChildAt(0).getContentDescription().toString().contains("Classic (Oletus)"));
        assertTrue(rows.getChildAt(1).getContentDescription().toString().contains("Simple"));
        touchItem(rows.getChildAt(1),60);
        menuClick(arrows, R.id.arrow_save);
        assertEquals(StationArrows.OTHER_THEME,DisplayPreferences.arrows(ctx));
        menuClick(menu,R.id.settings_close);
        assertEquals(DisplayPreferences.Theme.CLASSIC, DisplayPreferences.theme(ctx));
        assertEquals("CHARLIE",label(R.id.station_text));
        click(R.id.seek_up_button);
        waitFrame(380);
        assertEquals("DELTA FM",label(R.id.station_text));
        menu = appearanceMenu();
        assertEquals(0xffc299ff, dialogField(menu,"categories",TextView[].class)[1].getCurrentTextColor());
        menuClick(menu,settings.id);
        editor=dialogField(activity,"colorDialog",RadioColorDialog.class);
        menuClick(editor,R.id.palette_reset);
        menuClick(editor,R.id.palette_save);
        assertEquals(0,DisplayPreferences.color(ctx,settings));
        assertEquals(StationArrows.OTHER_THEME,DisplayPreferences.arrows(ctx));
        choose(menu,true);
        assertEquals(0xffffa258, new RadioPalette(ctx).accent);
        assertEquals(0, DisplayPreferences.arrows(ctx));
        assertPlaying(3);
        for (int choice : new int[]{0xff000000,0xffffffff,0xffff0000,0xff007733,0xff886677}) {
            RadioPalette colors = new RadioPalette(ctx,settings,choice);
            assertTrue(RadioPalette.contrast(colors.menuAccent,colors.menuSelection)>=4.5f);
        }
    }

    @Test public void preciseEdgeStepsSaveOnlyWithApply() throws Exception {
        launch(4, "fi");
        RadioSettingsDialog menu = appearanceMenu();
        menuClick(menu, R.id.settings_arrows);
        android.app.Dialog picker = menu.currentChoice();
        android.widget.SeekBar slider = picker.findViewById(R.id.arrow_edge);
        assertEquals(100, slider.getMax());
        assertEquals(1, slider.getKeyProgressIncrement());
        assertEquals(50, slider.getProgress());
        inst.runOnMainSync(() -> slider.setProgress(36));
        touchItem(picker.findViewById(R.id.arrow_edge_increase), 55);
        assertEquals(37, slider.getProgress());
        assertTrue(((TextView)picker.findViewById(R.id.arrow_edge_value)).getText().toString().contains("37"));
        assertEquals(50, DisplayPreferences.arrowEdge(ctx));
        menuClick(picker, R.id.arrow_save);
        assertEquals(37, DisplayPreferences.arrowEdge(ctx));
        menuClick(menu, R.id.settings_arrows);
        picker = menu.currentChoice();
        android.widget.SeekBar reopened = picker.findViewById(R.id.arrow_edge);
        assertEquals(37, reopened.getProgress());
        touchItem(picker.findViewById(R.id.arrow_edge_decrease), 55);
        assertEquals(36, reopened.getProgress());
        inst.runOnMainSync(() -> reopened.setProgress(0));
        assertFalse(picker.findViewById(R.id.arrow_edge_decrease).isEnabled());
        inst.runOnMainSync(() -> reopened.setProgress(100));
        assertFalse(picker.findViewById(R.id.arrow_edge_increase).isEnabled());
        menuClick(picker, R.id.arrow_cancel);
        assertEquals(37, DisplayPreferences.arrowEdge(ctx));
        choose(menu, false);
        assertEquals(50, DisplayPreferences.arrowEdge(ctx));
        choose(menu, true);
        assertEquals(37, DisplayPreferences.arrowEdge(ctx));
    }

    @Test public void adjacentEdgeValuesChangeBothFramedAndPlainArrows() throws Exception {
        launch(4, "fi");
        inst.runOnMainSync(() -> {
            for (int style : new int[]{0, StationArrows.CIRCLE, StationArrows.GRAPHITE,
                    StationArrows.CHEVRON}) {
                android.widget.LinearLayout pair = StationArrows.pair(activity, style, Color.WHITE,
                        50, 1f, Shade.DEFAULT, 37);
                android.widget.ImageView glyph = (android.widget.ImageView) pair.getChildAt(0);
                Bitmap first = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888);
                Bitmap second = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888);
                try {
                    glyph.getDrawable().setBounds(0, 0, 120, 120);
                    glyph.getDrawable().draw(new Canvas(first));
                    StationArrows.updatePair(pair, style, Color.WHITE, 1f, Shade.DEFAULT, 38);
                    glyph.getDrawable().setBounds(0, 0, 120, 120);
                    glyph.getDrawable().draw(new Canvas(second));
                    assertFalse("Identical 37% and 38% for style " + style, first.sameAs(second));
                } finally {
                    first.recycle();
                    second.recycle();
                }
            }
        });
    }

    @Test public void legacyArrowButtonsKeepTheirColorsAndSkipCanUseEitherShade() throws Exception {
        launch(4, "fi");
        android.content.SharedPreferences prefs = ctx.getSharedPreferences("radio_plus_ui", 0);
        prefs.edit().putInt("theme2.arrows", 9).putInt("classic.arrows", 7).apply();
        assertEquals(StationArrows.CIRCLE, DisplayPreferences.arrows(ctx));
        assertEquals(Shade.LIGHT, DisplayPreferences.arrowShade(ctx));
        call("switchPanel");
        waitFrame(310);
        RadioSettingsDialog menu = appearanceMenu();
        menuClick(menu, R.id.settings_arrows);
        android.app.Dialog picker = menu.currentChoice();
        menuClick(picker, R.id.arrow_dark);
        android.widget.SeekBar edge = picker.findViewById(R.id.arrow_edge);
        inst.runOnMainSync(() -> edge.setProgress(0));
        menuClick(picker, R.id.arrow_cancel);
        assertEquals(9, prefs.getInt("theme2.arrows", 0));
        assertEquals(Shade.LIGHT, DisplayPreferences.arrowShade(ctx));
        assertEquals(50, DisplayPreferences.arrowEdge(ctx));

        for (Shade shade : new Shade[]{Shade.DARK, Shade.LIGHT}) {
            menuClick(menu, R.id.settings_arrows);
            picker = menu.currentChoice();
            ViewGroup rows = picker.findViewById(R.id.arrow_options);
            int i = 0;
            while (StationArrows.styleAt(i) != 4) i++;
            View skip = rows.getChildAt(i);
            inst.runOnMainSync(skip::performClick);
            menuClick(picker, shade.id);
            android.widget.SeekBar slider = picker.findViewById(R.id.arrow_edge);
            inst.runOnMainSync(() -> slider.setProgress(100));
            assertTrue(skip.isSelected());
            assertNotEquals(shade, DisplayPreferences.arrowShade(ctx));
            menuClick(picker, R.id.arrow_save);
            assertEquals(4, DisplayPreferences.arrows(ctx));
            assertEquals(shade, DisplayPreferences.arrowShade(ctx));
            assertEquals(100, DisplayPreferences.arrowEdge(ctx));
            assertPlaying(2);
        }
        choose(menu, false);
        assertEquals(StationArrows.CIRCLE, DisplayPreferences.arrows(ctx));
        assertEquals(Shade.DEFAULT, DisplayPreferences.arrowShade(ctx));
        assertEquals(50, DisplayPreferences.arrowEdge(ctx));
        choose(menu, true);
        assertEquals(4, DisplayPreferences.arrows(ctx));
        assertEquals(Shade.LIGHT, DisplayPreferences.arrowShade(ctx));
        assertEquals(100, DisplayPreferences.arrowEdge(ctx));
    }

    @Test public void allArrowStylesRenderInBothColorsAndDirections() throws Exception {
        launch(4, "fi");
        inst.runOnMainSync(() -> {
            for (boolean simple : new boolean[]{true, false}) {
                DisplayPreferences.setTheme(ctx, simple ? DisplayPreferences.Theme.SIMPLE : DisplayPreferences.Theme.CLASSIC);
                java.util.HashSet<Integer> styles = new java.util.HashSet<>();
                for (int i = 0; i < StationArrows.COUNT; i++) {
                    int style = StationArrows.styleAt(i);
                    assertTrue(styles.add(style));
                    assertEquals(style, StationArrows.storedStyle(style));
                    for (Shade shade : new Shade[]{Shade.DARK, Shade.LIGHT}) {
                        DisplayPreferences.setArrows(ctx, style, shade, 50);
                        for (int foreground : new int[]{Color.BLACK, Color.WHITE}) {
                            for (boolean previous : new boolean[]{true, false}) {
                                android.widget.ImageView button = new android.widget.ImageView(activity);
                                StationArrows.apply(button, style, previous, foreground);
                                android.graphics.drawable.Drawable drawable = button.getDrawable();
                                Bitmap image = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888);
                                drawable.setBounds(0, 0, 120, 120);
                                drawable.draw(new Canvas(image));
                                int light = 0, dark = 0;
                                for (int y = 0; y < 120; y++) {
                                    for (int x = 0; x < 120; x++) {
                                        int pixel = image.getPixel(x, y);
                                        if (Color.alpha(pixel) < 225) continue;
                                        if (Color.luminance(pixel) < .20f) dark++;
                                        if (Color.luminance(pixel) > .22f) light++;
                                    }
                                }
                                image.recycle();
                                String label = StationArrows.label(activity, style) + " " + shade;
                                assertTrue(label + " dark=" + dark + ", light=" + light,
                                        shade == Shade.DARK ? dark > light : light > dark);
                                if (StationArrows.hasFrame(style, simple))
                                    assertTrue(label + " has no visible symbol", Math.min(light, dark) > 50);
                            }
                        }
                    }
                }
            }
        });
    }

    @Test public void arrowRowsFitAfterOpeningAndScrollingAtMaxSize() throws Exception {
        launch(8, "fi");
        Level.ARROWS.set(ctx, 60);
        DisplayPreferences.setArrows(ctx, 4, Shade.DARK, 100);
        RadioSettingsDialog menu = appearanceMenu();
        menuClick(menu, R.id.settings_arrows);
        ViewGroup rows = menu.currentChoice().findViewById(R.id.arrow_options);
        android.widget.ScrollView scroll = (android.widget.ScrollView)rows.getParent();
        for (int offset : new int[]{-1, 0, 39, 93, rows.getHeight()}) {
            if (offset >= 0) inst.runOnMainSync(() -> scroll.scrollTo(0, offset));
            waitFrame(240);
            int visible = 0;
            for (int i = 0; i < rows.getChildCount(); i++) {
                View row = rows.getChildAt(i);
                int y = row.getTop() - scroll.getScrollY();
                boolean shown = y < scroll.getHeight() && y + row.getHeight() > 0;
                if (offset == -1 && row.isSelected()) assertTrue(shown);
                if (!shown) continue;
                assertTrue("Cut row " + i + " at " + y + " in " + scroll.getHeight(),
                        y >= 0 && y + row.getHeight() <= scroll.getHeight());
                visible++;
            }
            assertTrue(visible > 0);
        }
    }

    @Test public void arrowsAreIndependentAndAdvanceOnce() throws Exception {
        launch(4,"fi");
        RadioSettingsDialog menu=appearanceMenu();
        for (int i=1;i<StationArrows.COUNT;i++) {
            menuClick(menu,R.id.settings_arrows);
            android.app.Dialog dialog=dialogField(menu,"choiceDialog",android.app.Dialog.class);
            ViewGroup rows = dialog.findViewById(R.id.arrow_options);
            assertEquals(StationArrows.COUNT,rows.getChildCount());
            assertTrue(rows.getChildAt(i-1).isSelected());
            View option=rows.getChildAt(i);
            inst.runOnMainSync(option::performClick);
            menuClick(dialog, R.id.arrow_save);
            assertEquals(StationArrows.styleAt(i),DisplayPreferences.arrows(ctx));
            assertPlaying(2);
        }
        choose(menu,false);
        assertEquals(0,DisplayPreferences.arrows(ctx));
        choose(menu,true);
        assertEquals(StationArrows.styleAt(StationArrows.COUNT-1),DisplayPreferences.arrows(ctx));
        menuClick(menu,R.id.settings_close);
        click(R.id.seek_up_button);
        waitFrame(500);
        assertCurrent(3);
    }

    private void verifyRibbonGeometry() {
        ViewGroup group = activity.findViewById(R.id.station_ribbon);
        ArrayList<android.graphics.RectF> bounds = new ArrayList<>();
        for (int i=0;i<group.getChildCount();i++) {
            View child=group.getChildAt(i);
            if (!child.isShown()) continue;
            android.graphics.RectF rect = new android.graphics.RectF(0,0,child.getWidth(),child.getHeight());
            child.getMatrix().mapRect(rect);
            rect.offset(child.getLeft(),child.getTop());
            assertTrue(rect.toString(),rect.left >= -1 && rect.right <= group.getWidth()+1
                    && rect.top >= -1 && rect.bottom <= group.getHeight()+1);
            for (android.graphics.RectF other:bounds)
                assertFalse(rect+" overlaps "+other,android.graphics.RectF.intersects(rect,other));
            bounds.add(rect);
        }
        assertEquals(5,bounds.size());
    }

    private void tapAt(View parent, float x, float y) {
        long start = SystemClock.uptimeMillis();
        fire(parent, start, MotionEvent.ACTION_DOWN, x, y);
        waitFrame(65);
        fire(parent, start, MotionEvent.ACTION_UP, x, y);
        waitFrame(450);
    }

    @Test public void smallLogosKeepGenerousTouchTargets() throws Exception {
        launch(4, "fi");
        Level.ICONS.set(ctx, 0);
        call("switchPanel");
        waitFrame(400);
        ViewGroup strip = activity.findViewById(R.id.station_ribbon);
        for (int index : new int[]{3, 5, 4}) {
            View card = cover(strip, names[index]);
            float cx = card.getX() + card.getWidth() / 2f;
            float cy = card.getY() + card.getHeight() / 2f;
            float y = cy - card.getHeight() * .52f;
            assertTrue(y < cy - card.getHeight() * card.getScaleY() / 2f);
            tapAt(strip, cx, y);
            assertCurrent(index);
        }
        DisplayPreferences.setTheme(ctx, DisplayPreferences.Theme.CLASSIC);
        Level.ICONS.set(ctx, 0);
        call("switchPanel");
        waitFrame(400);
        android.widget.GridView grid = activity.findViewById(R.id.favorites_list);
        View tile = grid.getChildAt(1);
        tapAt(grid, tile.getRight() + 2, tile.getTop() + tile.getHeight() / 2f);
        assertEquals("BRAVO", label(R.id.station_text));
        DisplayPreferences.setTheme(ctx, DisplayPreferences.Theme.SPLIT);
        Level.LIST_LOGOS.set(ctx, 0);
        call("switchPanel");
        waitFrame(400);
        SplitRows list = activity.findViewById(R.id.split_rows);
        View row = list.getChildAt(2);
        tapAt(list, row.getWidth() - 8, row.getTop() + row.getHeight() / 2f);
        assertEquals(names[2], label(R.id.station_text));
    }

    private int paintedWidth(View view) {
        Bitmap bitmap = render(view, false);
        int min = bitmap.getWidth(), max = -1;
        try {
            for (int y = 0; y < bitmap.getHeight(); y++) {
                for (int x = 0; x < bitmap.getWidth(); x++) {
                    if (Color.alpha(bitmap.getPixel(x, y)) < 100) continue;
                    min = Math.min(min, x);
                    max = Math.max(max, x);
                }
            }
            assertTrue(max > min);
            return max - min + 1;
        } finally {
            bitmap.recycle();
        }
    }

    @Test public void arrowSliderResizesTheWholeFrameAndPreservesTouchArea() throws Exception {
        launch(4, "fi");
        RadioSettingsDialog menu = appearanceMenu();
        menuClick(menu, R.id.settings_arrow_size);
        android.app.Dialog picker = menu.currentChoice();
        android.widget.SeekBar seek = picker.findViewById(R.id.arrow_size);
        View preview = ((ViewGroup) picker.findViewById(R.id.arrow_size_preview)).getChildAt(0);
        assertEquals(70, seek.getMin());
        assertEquals(130, seek.getMax());
        assertEquals(100, seek.getProgress());
        int normal = paintedWidth(preview);
        inst.runOnMainSync(() -> seek.setProgress(70));
        waitFrame(100);
        assertEquals(normal * .7f, paintedWidth(preview), 2f);
        assertFalse(picker.findViewById(R.id.arrow_size_decrease).isEnabled());
        inst.runOnMainSync(() -> seek.setProgress(130));
        waitFrame(100);
        assertEquals(normal * 1.3f, paintedWidth(preview), 2f);
        assertFalse(picker.findViewById(R.id.arrow_size_increase).isEnabled());
        menuClick(picker, R.id.arrow_cancel);
        assertEquals(1f, Level.ARROWS.scale(ctx), 0f);
        menuClick(menu, R.id.settings_arrow_size);
        picker = menu.currentChoice();
        menuClick(picker, R.id.arrow_size_decrease);
        menuClick(picker, R.id.arrow_save);
        assertEquals(.99f, Level.ARROWS.scale(ctx), .001f);
        menuClick(menu, R.id.settings_close);
        for (int style : new int[]{0, StationArrows.CIRCLE, StationArrows.GRAPHITE}) {
            DisplayPreferences.setArrows(ctx, style, Shade.DEFAULT, 50);
            Level.ARROWS.set(ctx, 60);
            call("switchPanel");
            waitFrame(260);
            View large = activity.findViewById(R.id.seek_up_button);
            int width = paintedWidth(large);
            Level.ARROWS.set(ctx, 0);
            call("switchPanel");
            waitFrame(260);
            View small = activity.findViewById(R.id.seek_up_button);
            assertEquals(large.getWidth(), small.getWidth());
            assertEquals(large.getHeight(), small.getHeight());
            assertEquals(width * 70f / 130f, paintedWidth(small), 2f);
        }
        View next = activity.findViewById(R.id.seek_up_button);
        tapAt(next, 5, next.getHeight() / 2f);
        assertCurrent(3);
    }

    @Test public void sizeExtremesKeepCardsAndTextSeparate() throws Exception {
        launch(8,"fi");
        int prev = 0;
        for (int size=0; size<DisplayPreferences.Level.ICONS.labels(ctx).length;size++) {
            DisplayPreferences.Level.ICONS.set(ctx,size);
            call("switchPanel");
            waitFrame(310);
            assertPlaying(2);
            verifyRibbonGeometry();
            View selected=cover(activity.findViewById(R.id.station_ribbon),names[2]);
            assertTrue(selected.getWidth()>prev);
            prev=selected.getWidth();
            int bottom=-1;
            for (int id : new int[]{R.id.dial_frequency,R.id.station_text,R.id.radio_text}) {
                TextView text=activity.findViewById(id);
                assertTrue(text.getText().toString(),text.isShown() && text.getTop()>=bottom);
                bottom=text.getBottom();
            }
        }
        RadioSettingsDialog menu=appearanceMenu();
        verifyChoice(menu,true);
        android.app.Dialog picker = themePicker(menu);
        inst.runOnMainSync(picker::dismiss);
        waitFrame(290);
        menuClick(menu,R.id.settings_background_color);
        RadioColorDialog editor=dialogField(activity,"colorDialog",RadioColorDialog.class);
        menuClick(editor,R.id.palette_cancel);
        menuClick(menu,R.id.settings_close);
        DisplayPreferences.setTheme(ctx, DisplayPreferences.Theme.CLASSIC);
        DisplayPreferences.Level.TEXT.set(ctx,8);
        DisplayPreferences.Level.ICONS.set(ctx,6);
        DisplayPreferences.setFrequency(ctx,true);
        call("switchPanel");
        waitFrame(420);
        assertEquals(names[2].toUpperCase(java.util.Locale.ROOT),label(R.id.station_text));
    }

    @Test public void appearanceAndGeneralAreSeparate() throws Exception {
        launch(4, "fi");
        click(R.id.more_button);
        waitFrame(440);
        pressText("Ulkoasu");
        waitFrame(400);
        Field f = MainActivity.class.getDeclaredField("settingsDialog");
        f.setAccessible(true);
        RadioSettingsDialog settings = (RadioSettingsDialog) f.get(activity);
        for (int id : new int[]{R.id.settings_theme, R.id.settings_text_size, R.id.settings_full_screen}) {
            assertTrue(settings.findViewById(id).isShown());
        }
        verifyChoice(settings,true);
        View full = settings.findViewById(R.id.settings_full_screen);
        String hint = activity.getString(R.string.settings_full_screen_hint);
        assertTrue(full.getContentDescription().toString().contains(hint));
        ArrayList<View> hints = new ArrayList<>();
        settings.getWindow().getDecorView().findViewsWithText(hints, hint, View.FIND_VIEWS_WITH_TEXT);
        assertEquals(1, hints.size());
        assertTrue(hints.get(0).isShown());
        assertNull(settings.findViewById(R.id.settings_language));
        pressText("Yleiset");
        waitFrame(350);
        for (int id : new int[]{R.id.settings_language, R.id.settings_about, R.id.settings_help}) {
            assertTrue(settings.findViewById(id).isShown());
        }
        assertNull(settings.findViewById(R.id.settings_theme));
        inst.runOnMainSync(settings::dismiss);
        waitFrame(350);
        assertPlaying(2);
    }

    @Test public void reorderFromStationMenuKeepsPlayback() throws Exception {
        launch(4, "fi");
        state(4,"");
        waitFrame(400);
        ViewGroup strip = activity.findViewById(R.id.station_ribbon);
        assertEquals(0, activity.findViewById(R.id.band_button).getPaddingLeft());
        touchItem(cover(strip, names[4]), 790);
        assertPlaying(4);
        pressText("Järjestä suosikkeja");
        waitFrame(360);
        assertTrue(activity.findViewById(R.id.save_ribbon_order).isShown());
        click(R.id.cancel_ribbon_move);
        assertPlaying(4);
    }

    @Test public void catalogDragStaysInCarouselAndRetainsLatestMetadata() throws Exception {
        launch(4, "fi");
        StationStore catalog = new StationStore(ctx);
        ViewGroup strip = editStation(1);
        float from = cardX(cover(strip, names[1])), to = cardX(cover(strip, names[3]));
        float y = strip.getHeight() * .5f;
        long start = SystemClock.uptimeMillis();
        fire(strip, start, MotionEvent.ACTION_DOWN, from, y);
        fire(strip, start, MotionEvent.ACTION_MOVE, to, y);
        waitFrame(130);
        assertTrue(strip.isShown());
        assertFalse(activity.findViewById(R.id.favorites_list).isShown());
        assertEquals("4 / 12", label(R.id.ribbon_position));
        assertEquals(stations, catalog.load());
        assertPlaying(2);
        inst.runOnMainSync(() -> catalog.save(stations.get(1).withName("Oma asema")));
        state(2, "Uusi kappale");
        waitFrame(100);
        assertFalse(activity.findViewById(R.id.radio_text).isShown());
        fire(strip, start, MotionEvent.ACTION_UP, to, y);
        waitFrame(420);
        ArrayList<FavoriteStation> expected = new ArrayList<>(stations);
        expected.add(3, expected.remove(1));
        assertEquals(stations, catalog.load());
        assertTrue(activity.findViewById(R.id.save_ribbon_order).isShown());
        click(R.id.save_ribbon_order);
        waitFrame(320);
        assertEquals(expected, catalog.load());
        assertEquals("Oma asema", catalog.load().get(3).name);
        assertEquals(stations, new FavoriteStore(ctx).load());
        assertFalse(activity.findViewById(R.id.cancel_ribbon_move).isShown());
        assertTrue(activity.findViewById(R.id.radio_text).isShown());
        assertEquals("Oma asema", centreName(strip));
        assertPlaying(2);
        click(R.id.saved_button);
        click(R.id.stations_button);
        assertEquals(expected, catalog.load());
        assertPlaying(2);
    }

    @Test public void interruptedDragAndBackNeverCommit() throws Exception {
        launch(4, "fi");
        ViewGroup strip = editStation(2);
        float x = cardX(cover(strip, names[2])), y = strip.getHeight() * .5f;
        long start = SystemClock.uptimeMillis();
        fire(strip, start, MotionEvent.ACTION_DOWN, x, y);
        fire(strip, start, MotionEvent.ACTION_MOVE, strip.getWidth() - 3, y);
        waitFrame(590);
        assertEquals("6 / 12", label(R.id.ribbon_position));
        fire(strip, start, MotionEvent.ACTION_CANCEL, x, y);
        waitFrame(540);
        assertEquals("3 / 12", label(R.id.ribbon_position));
        assertPlaying(2);
        dragCard(strip, names[2], names[3]);
        assertEquals(stations, new StationStore(ctx).load());
        inst.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
        waitFrame(350);
        assertTrue(strip.isShown());
        assertFalse(activity.findViewById(R.id.cancel_ribbon_move).isShown());
        assertEquals(stations, new StationStore(ctx).load());
        assertPlaying(2);
        editStation(1);
        click(R.id.cancel_ribbon_move);
        assertFalse(activity.findViewById(R.id.cancel_ribbon_move).isShown());
        assertEquals(stations, new StationStore(ctx).load());
        assertPlaying(2);
    }

    @Test public void edgeDragMovesToEndWithoutWrappingOrTuning() throws Exception {
        launch(4, "fi");
        ViewGroup strip = editStation(2);
        float x = cardX(cover(strip, names[2])), y = strip.getHeight() * .5f;
        float edge = strip.getWidth() - 4;
        long start = SystemClock.uptimeMillis();
        fire(strip, start, MotionEvent.ACTION_DOWN, x, y);
        fire(strip, start, MotionEvent.ACTION_MOVE, edge, y);
        waitFrame(3400);
        assertEquals("12 / 12", label(R.id.ribbon_position));
        assertEquals(stations, new StationStore(ctx).load());
        assertPlaying(2);
        fire(strip, start, MotionEvent.ACTION_UP, edge, y);
        waitFrame(320);
        ArrayList<FavoriteStation> expected = new ArrayList<>(stations);
        expected.add(expected.remove(2));
        assertEquals(stations, new StationStore(ctx).load());
        click(R.id.save_ribbon_order);
        waitFrame(310);
        assertEquals(expected, new StationStore(ctx).load());
        assertEquals(stations, new FavoriteStore(ctx).load());
        assertEquals(names[2], centreName(strip));
        assertPlaying(2);
    }

    @Test public void favoritesShortListMovesLeftByTouchAndRestoresAfterRestart() throws Exception {
        launch(4, "fi");
        FavoriteStore favorites = new FavoriteStore(ctx);
        favorites.replaceOrder(stations.subList(1, 3));
        click(R.id.saved_button);
        waitFrame(310);
        ViewGroup strip = activity.findViewById(R.id.station_ribbon);
        touchItem(cover(strip, names[2]), 790);
        pressText("Järjestä suosikkeja");
        waitFrame(400);
        assertTrue(strip.isShown());
        assertFalse(activity.findViewById(R.id.favorites_list).isShown());
        int[] loc = new int[2];
        inst.runOnMainSync(() -> strip.getLocationOnScreen(loc));
        float from = loc[0] + cardX(cover(strip, names[2]));
        float to = loc[0] + cardX(cover(strip, names[1]));
        float y = loc[1] + strip.getHeight() * .5f;
        long start = SystemClock.uptimeMillis();
        for (int i = 0; i <= 10; i++) {
            int action = i == 0 ? MotionEvent.ACTION_DOWN :
                    i == 10 ? MotionEvent.ACTION_UP : MotionEvent.ACTION_MOVE;
            MotionEvent event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action,
                    from + (to - from) * i / 10f, y, 0);
            event.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
            try { inst.sendPointerSync(event); } finally { event.recycle(); }
            SystemClock.sleep(32);
        }
        waitFrame(370);
        assertPlaying(2);
        assertEquals(stations.subList(1, 3), favorites.load());
        click(R.id.save_ribbon_order);
        waitFrame(310);
        assertFalse(activity.findViewById(R.id.cancel_ribbon_move).isShown());
        assertEquals(stations, new StationStore(ctx).load());
        java.util.List<FavoriteStation> expected = java.util.Arrays.asList(stations.get(2), stations.get(1));
        assertEquals(expected, favorites.load());
        inst.runOnMainSync(() -> activity.finish());
        waitFrame(320);
        activity = (MainActivity)inst.startActivitySync(new Intent(ctx, MainActivity.class)
                .putExtra("preview",true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
        waitFrame(480);
        assertTrue(activity.findViewById(R.id.station_ribbon).isShown());
        assertTrue(activity.findViewById(R.id.saved_button).isSelected());
        assertEquals(expected, new FavoriteStore(ctx).load());
        assertEquals(stations, new StationStore(ctx).load());
    }

    @Test public void playingBorderHasFixedScreenWidth() throws Exception {
        launch(4,"fi");
        checkFrame("centre",2);
        throughScreen(R.id.station_text,-.59f,330);
        assertPlaying(2);
        checkFrame("side",2);
        throughScreen(R.id.station_ribbon,-.59f,330);
        assertPlaying(2);
        checkFrame("outer",2);
        throughScreen(R.id.station_text,-.59f,330);
        assertPlaying(2);
        checkFrame("offscreen",-1);
        throughScreen(R.id.station_text,.59f,330);
        checkFrame("return",2);
        throughScreen(R.id.station_ribbon,0,45);
        assertCurrent(4);
        checkFrame("white",4);
        throughScreen(R.id.station_ribbon,0,45);
        checkFrame("paused",-1);
        throughScreen(R.id.station_ribbon,0,45);
        checkFrame("resumed",4);
        click(R.id.stations_button);
        waitFrame(310);
        throughScreen(R.id.station_text,.59f,330);
        checkFrame("right",4);
        throughScreen(R.id.station_ribbon,.59f,330);
        checkFrame("edge-right",4);
        state(10,"");
        waitFrame(420);
        checkFrame("without-logo",10);
    }

    @Test public void frameWaitsForTuner() throws Exception {
        launch(4,"fi");
        Field pending=MainActivity.class.getDeclaredField("pendingTuneKey");
        Field time=MainActivity.class.getDeclaredField("pendingTuneAt");
        pending.setAccessible(true);
        time.setAccessible(true);
        inst.runOnMainSync(()->{
            try {
                pending.set(activity,stations.get(3).key());
                time.setLong(activity,SystemClock.elapsedRealtime());
            } catch (Exception e) { throw new AssertionError(e); }
        });
        state(2,"Example artist – First track");
        waitFrame(360);
        assertCurrent(2);
        checkFrame("waiting",2);
        state(3,"");
        waitFrame(360);
        assertCurrent(3);
        checkFrame("confirmed",3);
    }
}
