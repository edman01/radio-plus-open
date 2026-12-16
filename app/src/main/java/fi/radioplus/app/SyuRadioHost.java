package fi.radioplus.app;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

/**
 * Bind the verified FM host only during requested playback. DUDUOS puts FM
 * in CarFM, not in its launcher. No calls on the host binder or automatic UI.
 */
final class SyuRadioHost implements SyuRadioApi.Host {
    private final Intent keepAlive;
    private final ComponentName service;
    private final Context app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final AtomicReference<Focus> focus = new AtomicReference<>();
    private volatile boolean existingPlayback;
    private Lease lease;
    private boolean closed;

    SyuRadioHost(Context app, RadioBackendProfile profile) {
        this.app = app;
        keepAlive = serviceIntent(profile);
        service = keepAlive.getComponent();
    }

    static Intent serviceIntent(RadioBackendProfile profile) {
        if (profile == RadioBackendProfile.DUDU_7862_261118) {
            return new Intent("com.syu.music.keepAlive").setClassName("com.syu.music",
                    "com.wow.fyt7862.duduos_media.service.MainService");
        }
        if (profile == RadioBackendProfile.SYU_250613) {
            return new Intent("com.syu.radio.keepAlive").setClassName("com.syu.radio",
                    "com.syu.radio.broadcast.MyService");
        }
        throw new IllegalArgumentException("Expected SYU firmware");
    }

    private final class Lease implements ServiceConnection {
        final CountDownLatch started = new CountDownLatch(1);
        volatile IBinder token;

        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            if (service.equals(name)) token = binder;
            started.countDown();
        }
        @Override public void onServiceDisconnected(ComponentName name) {
            token = null;
            started.countDown();
        }
        @Override public void onBindingDied(ComponentName name) { onServiceDisconnected(name); }
        @Override public void onNullBinding(ComponentName name) { onServiceDisconnected(name); }

        boolean alive() {
            IBinder binder = token;
            return binder != null && binder.isBinderAlive();
        }
    }

    private synchronized Lease bind(BooleanSupplier current) {
        if (closed || !current.getAsBoolean()) return null;
        if (lease != null && lease.alive()) return lease;
        release();
        try {
            ServiceInfo info = app.getPackageManager().getServiceInfo(service, 0);
            if (!info.enabled || !info.exported || info.permission != null
                    || !service.getPackageName().equals(info.packageName)
                    || !service.getClassName().equals(info.name) || !current.getAsBoolean()) return null;
            lease = new Lease();
            if (app.bindService(keepAlive, lease, Context.BIND_AUTO_CREATE)) return lease;
        } catch (android.content.pm.PackageManager.NameNotFoundException | RuntimeException unavailable) {
            // The firmware may deny a third-party app access to this service.
        }
        release();
        return null;
    }

    @Override public boolean prepare(BooleanSupplier current) {
        // ServiceConnection callbacks are delivered on Android's main thread.
        if (Looper.myLooper() == Looper.getMainLooper()) return false;
        Lease attempt = bind(current);
        if (attempt == null) return false;
        boolean ready = false;
        try {
            long end = SystemClock.elapsedRealtime() + 2500L;
            while (current.getAsBoolean() && SystemClock.elapsedRealtime() < end) {
                if (attempt.started.await(40, TimeUnit.MILLISECONDS)) {
                    synchronized (this) {
                        ready = !closed && lease == attempt && attempt.alive() && current.getAsBoolean();
                    }
                    break;
                }
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } finally {
            synchronized (this) { if (!ready && lease == attempt) release(); }
        }
        return ready;
    }

    private final class Focus implements AudioManager.OnAudioFocusChangeListener {
        final AudioFocusRequest request = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setOnAudioFocusChangeListener(this, main).build();

        @Override public void onAudioFocusChange(int change) {
            if (change == AudioManager.AUDIOFOCUS_LOSS) focus.compareAndSet(this, null);
        }

        void abandon() {
            try { app.getSystemService(AudioManager.class).abandonAudioFocusRequest(request); }
            catch (RuntimeException ignored) { }
        }
    }

    // Radio_Ipc_New.requestAppIdRight requests media focus after selecting FM.
    // The two software FM services manage their own focus.
    @Override public synchronized void focusMcu(BooleanSupplier current, boolean alreadySelected) {
        if (closed || focus.get() != null || !current.getAsBoolean()) return;
        existingPlayback = false;
        try {
            AudioManager audio = app.getSystemService(AudioManager.class);
            existingPlayback = audio != null && alreadySelected && audio.isMusicActive();
            if (audio == null || existingPlayback) return;
            Focus attempt = new Focus();
            if (!current.getAsBoolean()) return;
            int result = audio.requestAudioFocus(attempt.request);
            SupportTestLog.event(SupportTestLog.Event.SYU_FOCUS, 1, result);
            if (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                focus.set(attempt);
                if (!current.getAsBoolean()) sourceLeft();
            }
        } catch (RuntimeException unavailable) {
            SupportTestLog.event(SupportTestLog.Event.SYU_FOCUS, 1, -1);
        }
    }

    @Override public boolean mcuFocusReady() {
        return existingPlayback || focus.get() != null;
    }

    @Override public void sourceLeft() {
        existingPlayback = false;
        // Never block a Binder callback or abandon a newer playback session.
        Focus old = focus.getAndSet(null);
        if (old != null) main.post(old::abandon);
    }

    private void release() {
        Lease old = lease;
        lease = null;
        if (old == null) return;
        old.started.countDown();
        try { app.unbindService(old); }
        catch (RuntimeException ignored) { }
    }

    @Override public synchronized void close() {
        closed = true;
        sourceLeft();
        release();
    }
}
