package fi.radioplus.app;

import android.content.BroadcastReceiver;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.Looper;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.LinkedBlockingQueue;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

/** Local fake factory activity. No broadcasts are sent to any installed app. */
public class QfSeekScanTest {
    private static <T> T main(Callable<T> action) throws Exception {
        FutureTask<T> task = new FutureTask<>(action);
        new Handler(Looper.getMainLooper()).post(task);
        return task.get(3, TimeUnit.SECONDS);
    }

    private static final class Bench extends ContextWrapper implements QfRadio.Listener {
        final List<Intent> sent = new ArrayList<>();
        final LinkedBlockingQueue<Integer> hits = new LinkedBlockingQueue<>();
        final FmSeekScan sweep = new FmSeekScan(0, 98_100, () -> true);
        final QfRadio radio;
        boolean verified = true;
        int checked;
        final CountDownLatch timedOut = new CountDownLatch(1);
        boolean unavailable;

        Bench() {
            super(null);
            radio = new QfRadio(this, this, callback -> {
                checked++;
                callback.onDetected(new RadioApiFactory.Detection(RadioBackendProfile.QF_EXT, "",
                        verified ? RadioBackendProfile.QF_SHA256 : "different", ""));
            });
            radio.start();
            report(1, 9810, false);
        }

        @Override public Intent registerReceiver(BroadcastReceiver r, IntentFilter f, String permission,
                                                  Handler h, int flags) {
            assertEquals("android.permission.MODIFY_AUDIO_ROUTING", permission);
            assertTrue(f.hasAction(QfRadio.STATUS));
            return null;
        }
        @Override public void unregisterReceiver(BroadcastReceiver receiver) {}
        @Override public void sendBroadcast(Intent request) {
            if (QfRadio.STATION.equals(request.getAction())) {
                assertEquals("96.5", request.getStringExtra(QfRadio.STATUS + "_key"));
            } else {
                assertEquals("/customize/radio/seek_up", request.getAction());
                assertNull(request.getExtras());
            }
            assertEquals("com.android.fmradio.ext", request.getPackage());
            assertEquals(Intent.FLAG_RECEIVER_REGISTERED_ONLY, request.getFlags());
            sent.add(request);
        }
        @Override public void onFrequency(int khz) { unavailable = false; }
        @Override public void onUnavailable(boolean timeout) {
            unavailable = true;
            if (timeout) timedOut.countDown();
        }

        void report(int bank, int value, boolean busy) {
            radio.onReceive(this, new Intent(QfRadio.STATUS)
                    .putExtra(QfRadio.STATUS + "_band_key", bank)
                    .putExtra(QfRadio.STATUS + "_freq_key", value)
                    .putExtra(QfRadio.STATUS + "_searching_key", busy));
        }

        void seek() {
            assertTrue(radio.seekNext(sweep, hits::add));
        }
    }

    @Test public void stableFmOnlyAndEachSeekChecksThePackage() throws Exception {
        assumeTrue(BuildConfig.QF_TEST);
        Bench b = main(Bench::new);
        try {
            for (int freq : new int[]{10150, 9130, 9810}) {
                main(() -> {
                    b.seek();
                    assertFalse(b.radio.seekNext(b.sweep, b.hits::add));
                    b.report(1, 9950, false);
                    b.report(1, 9960, true);
                    b.report(1, freq, false);
                    b.report(1, freq, false);
                    return null;
                });
                Integer hit = b.hits.poll(2, TimeUnit.SECONDS);
                assertEquals(Integer.valueOf(freq * 10), hit);
                b.sweep.accept(hit);
            }
            assertArrayEquals(new int[]{91_300, 98_100, 101_500}, b.sweep.additions(Collections.emptyList(), true));
            assertEquals(3, b.checked);
            assertEquals(3, b.sent.size());
            assertTrue(b.hits.isEmpty());
        } finally { main(() -> { b.radio.close(); return null; }); }
    }

    @Test public void stoppingOrLeavingDiscardsUnsettledResults() throws Exception {
        assumeTrue(BuildConfig.QF_TEST);
        for (int mode : new int[]{0,1,2,3}) {
            Bench b = main(Bench::new);
            try {
                main(() -> {
                    b.seek();
                    b.report(1, 10010, false);
                    if (mode == 0) { b.sweep.cancel(); b.radio.cancelSeek(); }
                    if (mode == 1) b.radio.stop();
                    if (mode == 2) b.report(2, 10010, false);
                    if (mode == 3) b.report(1, 10010, true);
                    return null;
                });
                assertNull(b.hits.poll(550, TimeUnit.MILLISECONDS));
                assertEquals(1, b.sent.size());
            } finally { main(() -> { b.radio.close(); return null; }); }
        }
    }

    @Test public void missingReplyDoesNotCommitOrRetry() throws Exception {
        assumeTrue(BuildConfig.QF_TEST);
        Bench b = main(Bench::new);
        try {
            main(() -> {
                b.seek();
                b.report(1, 9810, false);
                b.report(1, 9900, true);
                return null;
            });
            assertTrue(b.timedOut.await(FmSeekScan.SEEK_TIMEOUT_MS + 2000, TimeUnit.MILLISECONDS));
            main(() -> {
                b.report(1, 9900, false);
                assertFalse(b.radio.isTuning());
                assertTrue(b.hits.isEmpty());
                assertEquals(1, b.sent.size());
                return null;
            });
        } finally { main(() -> { b.radio.close(); return null; }); }
    }

    @Test public void manualTuneAfterStopRequiresItsOwnConfirmation() throws Exception {
        assumeTrue(BuildConfig.QF_TEST);
        main(() -> {
            Bench b = new Bench();
            try {
                b.seek();
                b.report(1, 9910, false);
                b.sweep.cancel();
                b.radio.cancelSeek();
                assertTrue(b.radio.tune(0, 96_500));
                b.report(1, 9910, false);
                assertTrue(b.radio.isTuning());
                b.report(1, 9650, false);
                assertFalse(b.radio.isTuning());
                assertEquals(96_500, b.radio.navigationFrequency());
                assertTrue(b.hits.isEmpty());
                assertEquals(2, b.sent.size());
                assertEquals(QfRadio.STATION, b.sent.get(1).getAction());
            } finally { b.radio.close(); }
            return null;
        });
    }

    @Test public void mismatchedPackageCannotSeek() throws Exception {
        assumeTrue(BuildConfig.QF_TEST);
        main(() -> {
            Bench b = new Bench();
            try {
                b.verified = false;
                b.seek();
                assertTrue(b.unavailable);
                assertTrue(b.sent.isEmpty());
                assertTrue(b.hits.isEmpty());
            } finally { b.radio.close(); }
            return null;
        });
    }
}
