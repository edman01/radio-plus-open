package fi.radioplus.app;

import android.content.Context;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Opt-in test-build log: bounded private files, fixed labels/numbers, manual export only. */
final class SupportTestLog {
    enum Event { START, DETECTED, CONNECTED, CAPABILITIES, BIND_ERROR, SOURCE, TUNE_REQUEST, TUNE_CONFIRMED,
        SCAN_REQUEST, SCAN_RESULTS, COMMAND_REJECTED, ENDPOINT_ERROR, OWNER_STABLE, ROUTE, MIX_FLAGS, ROUTE_ACTION,
        BAND_RECALL, TUNE_READBACK, LAUNCHER_PRESET, SESSION_ARROW, WHEEL_LISTENER, WHEEL_OBSERVED, WHEEL_ARROW,
        HCN_RF_CHANGE, HCN_LIST_STEP, HCN_WHEEL_RESULT, RDS_SCAN_CACHE, HCN_ROUTE_REPAIR, HCN_REPAIR_CHECK, HCN_REPAIR_CANCEL, HCN_REPAIR_TAIL, HCN_BUSY_TILE_CLAIM, HCN_FM_KEY_TRACK,
        UI_CREATE, UI_RESUME, UI_PAUSE, UI_STOP, UI_DESTROY, UI_1S, UI_5S, UI_1S_LATE, UI_5S_LATE,
        HCN_POLL_BEGIN, HCN_INFO_BEGIN, HCN_INFO_END, HCN_STATE_READY, HCN_UI_BEGIN, HCN_UI_DONE,
        JUNSUN_PLAY_BEGIN, JUNSUN_PLAY_END, JUNSUN_KEYS_BEGIN, JUNSUN_KEYS_END, JUNSUN_STOCK_AUDIO,
        ATOTO_KEYS_START, ATOTO_KEYS_END, ATOTO_FM_RETAINED, ATOTO_STOCK_AUDIO, ATOTO_UI_READY, ATOTO_UI_5S, ATOTO_UI_PAUSED,
        HCN_UI_TILE, HCN_LIST_SLOTS, HCN_FEATURES, HCN_SCAN_STOP, LOGO_IMPORT, STATION_RENAME, STATION_SELECT, SYU_TYPE, SYU_READY, SYU_UNCONFIRMED, SYU_HOST, SYU_TEXT, SYU_ROUTE, SYU_FOCUS, SYU_TUNER, SYU_FACTORY_OPEN,
        ZE_SCAN, ZE_KEY, ZE_RDS }
    enum Problem {
        STOCK_APK_UNKNOWN("The installed stock APK is not recognized. Send the stock radio/services APKs from this same firmware; do not replace them."),
        STOCK_COMBINATION("The three Reglink APKs do not match an inspected set. Send all three installed APKs from the same unit."),
        TEST_BUILD_REQUIRED("Reglink control is opt-in. Use the test APK for your exact firmware, not the normal community build."),
        TUNER_NOT_SUPPORTED("The selected tuner is not the supported external MCU implementation. Send the radio-module information without changing factory settings."),
        HARDWARE_NOT_READY("Runtime hardware fields are missing or unstable. Start the stock radio, wait, reopen Radio+ and retry once."),
        STOCK_NOT_OWNER("The stock radio does not own an unmixed radio route. Start stock FM, press Home, leave it running, then open Radio+."),
        GLOBAL_MUTE("The firmware reports global mute. Check the stock radio and other audio/phone activity. Radio+ will not force global unmute."),
        SOURCE_READ_FAILED("The audio owner/source could not be read safely. Send this log and the installed stock-service APK; do not force a source change."),
        TUNE_UNCONFIRMED("The requested frequency was not confirmed. Check stock tuning on the same band and report the result; Radio+ did not resend the command."),
        SCAN_UNCONFIRMED("Scan completion/results were not confirmed. Check stock scanning and report whether it completes and finds stations."),
        SOURCE_CHANGED_DURING_SCAN("The source changed during scanning; results were discarded. Restart Radio+ before scanning again and leave stock radio running."),
        SERVICE_ACCESS_DENIED("The firmware denied service access. Send this log and the installed service APK; do not root or replace firmware just to bypass it."),
        ENDPOINT_FAILED("A service/protocol call failed. Send this log and confirm whether the stock radio still works; a device-side service log may be needed.");
        final String nextCheck;
        Problem(String check) { nextCheck = check; }
    }
    private static final int LIMIT = 64 * 1024;
    private static final ThreadPoolExecutor WRITER = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(128), task -> { Thread t = new Thread(task, "RadioSupportLog"); t.setDaemon(true); return t; },
            new ThreadPoolExecutor.DiscardOldestPolicy());
    private static volatile SupportTestLog instance;
    private final File current;
    private final File previous;
    private final long started = System.nanoTime();
    private volatile Event lastEvent;

    SupportTestLog(File directory) {
        current = new File(directory, "radio-support-test.log");
        previous = new File(directory, "radio-support-test.previous.log");
    }

    static synchronized void init(Context context) {
        if (!BuildConfig.REGLINK_STOCK_ASSISTED || instance != null) return;
        instance = new SupportTestLog(context.getApplicationContext().getFilesDir());
        Thread.UncaughtExceptionHandler original = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, failure) -> {
            try { instance.crash(failure); } catch (Throwable ignored) { }
            finally {
                if (original != null) original.uncaughtException(thread, failure);
                else android.os.Process.killProcess(android.os.Process.myPid());
            }
        });
        event(Event.START, BuildConfig.VERSION_CODE, android.os.Build.VERSION.SDK_INT);
    }

    static void event(Event event) { event(event, 0, 0); }
    static void event(Event event, int a, int b) {
        SupportTestLog log = instance;
        if (log == null) return;
        // A crash can stop the VM before the writer has drained its queue.
        log.lastEvent = event;
        WRITER.execute(() -> log.append(event, a, b));
    }

    static void audio(String change) {
        SupportTestLog log = instance;
        if (log == null) return;
        String line = "+" + (System.nanoTime() - log.started) / 1_000_000L + "ms AUDIO " + change;
        android.util.Log.i("RadioPlusAudio", line);
        WRITER.execute(() -> log.writeTechnical(line));
    }

    static void problem(Problem problem) {
        SupportTestLog log = instance;
        if (log != null) WRITER.execute(() -> log.writeProblem(problem));
    }

    static void failure(Event event, Throwable error) {
        SupportTestLog log = instance;
        // Format now; never retain an arbitrary Throwable on the writer queue.
        if (log != null) { String technical = formatFailure(event, error); WRITER.execute(() -> log.writeTechnical(technical)); }
    }

    static String formatFailure(Event event, Throwable error) {
        String type = error.getClass().getSimpleName().replaceAll("[^A-Za-z0-9_$]", "");
        String location = "";
        for (StackTraceElement frame : error.getStackTrace()) {
            if (frame.getClassName().startsWith("fi.radioplus.app.")) {
                location = (frame.getClassName() + "." + frame.getMethodName()).replaceAll("[^A-Za-z0-9_.$]", "") + ":" + frame.getLineNumber();
                break;
            }
        }
        return "ERROR " + event.name() + " type=" + type + " at=" + location;
    }

    static boolean acceptsFingerprint(String packageName, String sha256) {
        return (RadioBackendContract.PACKAGE_NAME.equals(packageName)
                || "com.syu.ms".equals(packageName) || "com.syu.radio".equals(packageName)
                || (BuildConfig.QF_TEST && RadioBackendProfile.QF_PACKAGE.equals(packageName))
                || RadioBackendProfile.IMOTOR_PACKAGE.equals(packageName)
                || "com.reglink.services".equals(packageName) || "com.reglink.apps.radio".equals(packageName)
                || "com.reglink.apps.mtkradio".equals(packageName) || ReglinkRdsNames.PACKAGE.equals(packageName))
                && sha256 != null && sha256.matches("[a-fA-F0-9]{64}");
    }

    static void apk(String packageName, String sha256) {
        if (!acceptsFingerprint(packageName, sha256)) return;
        SupportTestLog log = instance;
        if (log != null) WRITER.execute(() -> log.writeApk(packageName, sha256));
    }

    static String exportSnapshot() {
        try { WRITER.submit(() -> {}).get(2, TimeUnit.SECONDS); } catch (Exception ignored) { }
        SupportTestLog log = instance;
        String body = log == null ? "Logging not initialized.\n" : log.read();
        return header() + interpretation(body) + body + WheelFieldTrace.INSTANCE.report();
    }

    // The report process is a reader only. Avoid a START entry, a second writer,
    // or initializing the radio just to find out why its process exited.
    static String savedSnapshot(File directory) {
        String body = new SupportTestLog(directory).read();
        return header() + interpretation(body) + body;
    }

    private static File crashMarker(File directory) {
        return new File(directory, "radio-crash.pending");
    }

    static boolean acknowledgeCrash(File directory) {
        try {
            return crashMarker(directory).delete();
        } catch (SecurityException ignored) {
            return false;
        }
    }

    static String interpretation(String body) {
        StringBuilder result = new StringBuilder("Suggested next checks (not an automatic diagnosis):\n");
        boolean found = body.contains("APP_CRASH cause=");
        if (found) result.append("- A Java exception was recorded. See the latest APP_CRASH and its preceding events.\n");
        // Old sessions are retained across process restarts. Only interpret the
        // latest UI launch, including a new process that never reached onCreate.
        int lastLaunch = Math.max(body.lastIndexOf(" START "), body.lastIndexOf(" UI_CREATE "));
        String launch = body.substring(Math.max(0, lastLaunch));
        if (launch.contains(" UI_1S_LATE ") || launch.contains(" UI_5S_LATE ")) {
            found = true;
            result.append("- A main-thread check ran late. Report any freeze, sleep or later recovery. This alone does not establish an ANR.\n");
        }
        if (launch.lastIndexOf(" HCN_INFO_BEGIN ") > launch.lastIndexOf(" HCN_INFO_END ")) {
            found = true;
            result.append("- The first HCN metadata read has no recorded return. Include what stayed visible and whether FM continued.\n");
        }
        for (Problem problem : Problem.values()) {
            if (body.contains("PROBLEM " + problem.name() + "\n")) {
                found = true; result.append("- ").append(problem.name()).append(": ").append(problem.nextCheck).append('\n');
            }
        }
        // Interpret only the most recent listener visit; an old accepted press
        // is not evidence that the latest car/route delivered one.
        int start = Math.max(body.lastIndexOf(" START "), body.lastIndexOf(" WHEEL_LISTENER "));
        if (start >= 0 && body.startsWith(" WHEEL_LISTENER a=1 ", start)) {
            String visit = body.substring(start);
            if (visit.contains(" WHEEL_ARROW a=65 b=1\n") || visit.contains(" WHEEL_ARROW a=66 b=1\n")) {
                result.append("- Radio+ received a wheel arrow and queued a list change. Check tuner readback and what you heard.\n");
            } else if (visit.contains(" WHEEL_ARROW a=65 b=0\n") || visit.contains(" WHEEL_ARROW a=66 b=0\n")) {
                result.append("- An arrow reached Radio+ but was passed back to the firmware. Check that the stock radio was playing and the main Radio+ screen was focused.\n");
            } else if (visit.contains(" WHEEL_OBSERVED a=65 ") || visit.contains(" WHEEL_OBSERVED a=66 ")) {
                result.append("- The firmware announced a previous/next key, but Radio+ did not record handling it. Another handler may have taken it first.\n");
            } else {
                result.append("- No wheel arrow recorded for this visit. That does not prove the button was not pressed.\n");
            }
            found = true;
        }
        if (!found) result.append("- No classified failure was retained. Describe what happened and whether sound was audible.\n");
        result.append("Confirmed source/frequency is not proof of speaker sound. Suggestions may need further device testing.\n\nEvents:\n");
        return result.toString();
    }

    private static String header() {
        StringBuilder profiles = new StringBuilder();
        for (RadioBackendProfile profile : RadioBackendProfile.values()) {
            profiles.append(profile.ordinal()).append('=').append(profile.name()).append(' ');
        }
        return "Radio+ support log\nVersion: " + BuildConfig.VERSION_NAME
                + " code=" + BuildConfig.VERSION_CODE + "\n"
                + "No device identifiers, names, location, user text, logos, URIs or Android logcat.\n"
                + "TUNE_REQUEST/CONFIRMED: a=band, b=kHz. SOURCE: a=accepted stock route, b=global mute.\n"
                + "HCN_FEATURES: a bit mask 1=presets, 2=frequency, 4=station name, 8=RadioText, 16=listener. "
                + "SYU_FACTORY_OPEN a=FM bank, b=kHz requested in the factory app. Not a tuning confirmation.\n"
                + "UI_1S/5S: main thread ran a scheduled check. LATE: still pending 1.5 s later. "
                + "UI_PAUSE/STOP/DESTROY: a=finishing, b=configuration change (destroy only).\n"
                + "HCN_POLL_BEGIN: first tuner poll. HCN_INFO_BEGIN/END: first metadata read, END a=returned data, b=frequency matched. "
                + "HCN_STATE_READY and HCN_UI_BEGIN/DONE track the first state sent to the screen.\n"
                + "JUNSUN_PLAY_BEGIN/END b=initial request (0) or restore after marker (1). END a=radio route accepted. "
                + "JUNSUN_STOCK_AUDIO means Radio+ skipped the media-key track and repeat Play. "
                + "Older JUNSUN_KEYS_END a=marker completed, b=track released. "
                + "Missing events alone cannot confirm a crash.\n"
                + "ATOTO_STOCK_AUDIO means Radio+ skipped the media-key track and repeat Play. "
                + "Older ATOTO_KEYS_END a=marker completed, b=track released. ATOTO_FM_RETAINED means no repeat Play. "
                + "ATOTO_UI_5S confirms a main thread check five seconds after the first tuner state.\n"
                + "SYU_TUNER a=type, b=live frequency (1), power on (27) or off (0). Not speaker output.\n"
                + "SYU_FOCUS b=MCU Android focus result (1 granted, 0 refused, -1 unavailable). "
                + "SYU_HOST a=tuner, b=stock binding ready (1/0). SYU_ROUTE a=previous source, b=confirmed source. "
                + "SYU_TEXT a=26 PS or 13 RT, b=present (1/0), -1 unavailable. No text recorded.\n"
                + "SYU_TYPE a=tuner (-1 unavailable). SYU_READY a=tuner, b=source. SYU_UNCONFIRMED b=update ID.\n"
                + "SCAN_RESULTS: a=band, b=count. STATION_SELECT: a=band, b=kHz.\n"
                + "AUDIO: observed source, mute and service changes while playback was requested. "
                + "Sample gaps measure time between observations, not audible dropout duration.\n"
                + "BAND_RECALL: target band/kHz (0 = recall only). TUNE_READBACK: last observed band/kHz after timeout. "
                + "RDS_SCAN_CACHE: a=0 absent/unverified, 1 verified but unavailable, 2 connected; b=matched station names. "
                + "LAUNCHER_PRESET: Android key code (87 next, 88 previous).\n"
                + "SESSION_ARROW: key and mask (1 AGAMA, 2 virtual keyboard, 4/8 zero down/event time, 16 active).\n"
                + "WHEEL_LISTENER: 0=default, 1=fallback registered, 2=opted in. WHEEL_OBSERVED: 0/1=observer ready; "
                + "65/66=firmware previous/next notice, not proof Radio+ was offered the key. "
                + "WHEEL_ARROW: 65/66, b=queued by Radio+ (1) or passed through (0). "
                + "No notice is inconclusive; some CAN paths bypass the key dispatcher.\n"
                + "HCN_RF_CHANGE: observation only, not a command; a=list slot (0=not listed), b=1 stations, 2 favorites, 0 legacy/unknown. "
                + "HCN_UI_TILE: a=tapped slot; b mask 1=favorites, 2=tuner confirmed. HCN_LIST_SLOTS: a=origin, b=expected neighbour; slots start at 1, 0=not listed.\n"
                + "HCN_LIST_STEP: a=next (1) or previous (-1); b mask: 1=favorites (else stations), 2=timed key. "
                + "HCN_WHEEL_RESULT: a=1 already on neighbour, 2 tuned, 0 unconfirmed, -1 unknown origin.\n"
                + "ZE_SCAN: a=stock flags (1 auto scan, 2 any scan), b=band. ZE_KEY: a=live slot, b=origin known.\n"
                + "ZE_RDS: a=0 unavailable, 1 no snapshot, 2 frequency conflict, 3 matched snapshot, 4 events only. "
                + "b=1 listener, 2 event PS, 4 PS, 8 RT, 16 RDS. No text recorded.\n"
                + "HCN_ROUTE_REPAIR: requested (1), local marker completed (2), skipped/failed (0); b=0 repair button, 1 first station selection after adoption, 2 startup/wake, 3 first selection on return, 4 remembered foreground reopen, 5 foreground playback selection. Not proof of key delivery.\n"
                + "HCN_REPAIR_CHECK: changed condition mask a: 1=known source, 2=other source, 4=reported mute, 8=active Android media, 16=mute known; b=same trigger.\n"
                + "HCN_REPAIR_CANCEL: pending routing attempt cancelled: 1=replaced, 2=endpoint reset, 3=playback stopped, 4=service destroyed.\n"
                + "HCN_REPAIR_TAIL: post-marker decision (not key ownership). Mask a: 1=request analog FM restore, 2=source known before marker, 4=source known after; b=same trigger.\n"
                + "HCN_BUSY_TILE_CLAIM: user-initiated wheel claim on confirmed live FM with Android playback active; b=same trigger. Not proof of delivery.\n"
                + "HCN_FM_KEY_TRACK: foreground analog FM registration; a=0 failed, 1 held, 2 released. Not proof of media-key delivery.\n"
                + "OWNER_STABLE: a=stock owner on both reads, b=matching routes. ROUTE: platform/model. "
                + "MIX_FLAGS: mix/flags. ROUTE_ACTION: a=action. Missing route=-1.\n"
                + "DETECTED/CONNECTED: a=profile enum ordinal. START: a=version code, b=SDK.\n"
                + "CAPABILITIES: a=kind (0 unknown,1 native FM,2 external FM/AM), b=module.\n"
                + "Profiles: " + profiles + "\n\n";
    }

    synchronized void append(Event event, int a, int b) {
        write("+" + (System.nanoTime() - started) / 1_000_000L + "ms " + event.name() + " a=" + a + " b=" + b);
    }
    synchronized void writeProblem(Problem problem) { write("PROBLEM " + problem.name()); }
    private synchronized void writeTechnical(String text) { write(text); }
    private synchronized void writeApk(String packageName, String hash) { write("APK " + packageName + " sha256=" + hash); }

    synchronized void crash(Throwable failure) {
        try {
            crashMarker(current.getParentFile()).createNewFile();
        } catch (IOException | SecurityException ignored) { /* Still try to save the trace. */ }
        // Never record exception messages, intents, thread names or arbitrary
        // arguments: those can contain paths, station names and personal data.
        Event last = lastEvent;
        write("APP_CRASH elapsedMs=" + (System.nanoTime() - started) / 1_000_000L
                + " versionCode=" + BuildConfig.VERSION_CODE
                + (last == null ? "" : " lastEvent=" + last.name()));
        Throwable cause = failure;
        for (int depth = 0; cause != null && depth < 3; depth++, cause = cause.getCause()) {
            write("APP_CRASH cause=" + cause.getClass().getSimpleName().replaceAll("[^A-Za-z0-9_$]", ""));
            int retained = 0;
            for (StackTraceElement frame : cause.getStackTrace()) {
                if (retained >= 10) break;
                if (frame.getClassName().startsWith("fi.radioplus.app.")) {
                    retained++;
                    String method = (frame.getClassName() + "." + frame.getMethodName()).replaceAll("[^A-Za-z0-9_.$]", "");
                    write("  " + method.substring(0, Math.min(method.length(), 140)) + ":" + frame.getLineNumber());
                }
            }
        }
    }

    private void write(String line) {
        try {
            if (!current.getParentFile().isDirectory() && !current.getParentFile().mkdirs()) return;
            if (current.length() >= LIMIT) Files.move(current.toPath(), previous.toPath(), StandardCopyOption.REPLACE_EXISTING);
            byte[] bytes = (line.substring(0, Math.min(180, line.length())) + "\n").getBytes(StandardCharsets.UTF_8);
            try (FileOutputStream out = new FileOutputStream(current, true)) { out.write(bytes); }
        } catch (IOException | RuntimeException ignored) { /* Diagnostics must not break playback. */ }
    }

    synchronized String read() { return readFile(previous) + readFile(current); }
    private static String readFile(File file) {
        try {
            if (!file.isFile() || file.length() > LIMIT + 512) return "";
            return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException ignored) { return ""; }
    }
}
