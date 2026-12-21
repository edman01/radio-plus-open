package fi.radioplus.app;

import android.annotation.SuppressLint;
import android.util.Log;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.function.BiConsumer;
import java.util.regex.Pattern;

/**
 * Narrow bridge to the vendor API that exists in the Junsun boot class path.
 *
 * The public FMPlugService AIDL exposes RDS PS but not RDS RadioText, preset
 * enumeration or direct FM1/FM2/FM3 selection. Most calls are read-only. The
 * direct tune fallback is used only when the public band command cannot reach
 * the requested OEM band.
 */
@SuppressLint("PrivateApi")
final class RadioMetadataReader {
    private static final String TAG = "JunsunRadioMetadata";
    private static final String[] BAND_NAMES = {"FM1", "FM2", "FM3", "AM1"};
    private static final long INITIALIZATION_RETRY_MS = 2500L;
    private static final int MAX_METADATA_CODE_POINTS = 512;
    private static final Pattern CONTROL_PATTERN = Pattern.compile("\\p{Cntrl}");
    private static final Pattern WHITESPACE_PATTERN = Pattern.compile("\\s+");
    private static final Pattern DASH_PLACEHOLDER = Pattern.compile(
            "[\\s\\p{Z}\\x00]*[\\p{Pd}\\x{2212}][\\s\\p{Z}\\x00\\p{Pd}\\x{2212}]*");

    static final class Metadata {
        final int frequency;
        final String stationName;
        final String radioText;
        final String programType;
        final boolean rdsAvailable;

        Metadata(
                int frequency,
                String stationName,
                String radioText,
                String programType,
                boolean rdsAvailable
        ) {
            this.frequency = frequency;
            this.stationName = clean(stationName);
            this.radioText = clean(radioText);
            this.programType = clean(programType);
            this.rdsAvailable = rdsAvailable
                    || !this.stationName.isEmpty()
                    || !this.radioText.isEmpty();
        }
    }

    private boolean initialized;
    private boolean available;
    private boolean failureLogged;
    private long lastInitializationAttempt;
    private Object radioPlayer;
    private Method getRadioInfo;
    private Method getPreset;
    private Method setUibandIndexFreq;
    private Method setOnEventListener;
    private Class<?> bandClass;
    private Field frequencyField;
    private Field stationNameField;
    private Field radioTextField;
    private Field programTypeField;
    private Field rdsStateField;
    private Object radioEventListener;
    private Class<?> eventListenerClass;
    private long lastEventListenerAttempt;
    private boolean eventListenerFailureLogged;
    enum ListenerMode {
        STANDARD, ATOTO, TUNING_ONLY, JUNSUN_V1_PRO_C, JUNSUN_ZE, UIS8581_LEGACY;

        boolean isUis() {
            return this == JUNSUN_ZE || this == UIS8581_LEGACY;
        }

        boolean usesCachedEvents() {
            return this == ATOTO || this == JUNSUN_V1_PRO_C || isUis();
        }
    }
    final ListenerMode listenerMode;
    private RdsEventCache eventCache = new RdsEventCache();
    private int lastZeStatus = -1;
    private int zeReports;

    RadioMetadataReader() { this(ListenerMode.STANDARD); }

    RadioMetadataReader(ListenerMode mode) { listenerMode = mode; }

    Metadata read() { return read(-1); }

    synchronized Metadata discardUisSample() {
        // A sweep or a retune during a read leaves no reliable frequency for PS events.
        if (listenerMode.isUis()) eventCache.clear();
        return null;
    }

    private Metadata zeResult(int state, Metadata result, boolean cachedPs) {
        // Report only a small number of state changes. Never log the PS or RT.
        int flags = (radioEventListener != null ? 1 : 0) | (cachedPs ? 2 : 0)
                | (result != null && !result.stationName.isEmpty() ? 4 : 0)
                | (result != null && !result.radioText.isEmpty() ? 8 : 0)
                | (result != null && result.rdsAvailable ? 16 : 0);
        int status = (state << 5) | flags;
        if (status != lastZeStatus && zeReports < 32) {
            lastZeStatus = status;
            zeReports++;
            SupportTestLog.event(SupportTestLog.Event.ZE_RDS, state, flags);
        }
        return result;
    }

    private Metadata zeEventsOnly(int tunedFrequency) {
        if (listenerMode != ListenerMode.JUNSUN_ZE || !FrequencyRules.isValid(0, tunedFrequency)) return null;
        synchronized (eventCache) {
            if (!eventCache.rdsAvailable(tunedFrequency)) return zeResult(1, null, false);
            String ps = eventCache.stationName(tunedFrequency);
            return zeResult(4, new Metadata(tunedFrequency, ps, eventCache.radioText(tunedFrequency), "", true),
                    !ps.isEmpty());
        }
    }

    synchronized Metadata read(int tunedFrequency) {
        boolean ze = listenerMode == ListenerMode.JUNSUN_ZE;
        boolean legacy = listenerMode == ListenerMode.UIS8581_LEGACY;
        if (listenerMode.isUis() && tunedFrequency <= 0) {
            eventCache.clear();
            return null;
        }
        if (listenerMode.usesCachedEvents() && tunedFrequency > 0) {
            // Establish the station before the ROM can deliver its first string.
            eventCache.onFrequencyObserved(tunedFrequency);
        }
        if (!ensureInitialized()) return ze ? zeResult(0, null, false) : null;
        if (getRadioInfo == null || frequencyField == null) return zeEventsOnly(tunedFrequency);
        try {
            Object info = getRadioInfo.invoke(radioPlayer);
            if (info == null) {
                if (legacy) eventCache.clear();
                return zeEventsOnly(tunedFrequency);
            }
            int frequency = frequencyField.getInt(info);
            if (ze && frequency <= 0) return zeEventsOnly(tunedFrequency);
            if (listenerMode.isUis() && frequency != tunedFrequency) {
                // Discard ambiguous callbacks until the tuner is sampled again.
                eventCache.clear();
                return ze ? zeResult(2, null, false) : null;
            }
            eventCache.onFrequencyObserved(frequency);
            String rdsState = fieldText(rdsStateField, info);
            String snapshotStationName = fieldText(stationNameField, info);
            String snapshotRadioText = fieldText(radioTextField, info);
            String eventStationName = eventCache.stationName(frequency);
            String eventRadioText = eventCache.radioText(frequency);
            Metadata result = new Metadata(
                    frequency,
                    eventStationName.isEmpty()
                            ? snapshotStationName
                            : eventStationName,
                    HcnRadioText.displayCandidate(eventRadioText, snapshotRadioText),
                    fieldText(programTypeField, info),
                    rdsEnabled(rdsState) || eventCache.rdsAvailable(frequency)
            );
            return ze ? zeResult(3, result, !eventStationName.isEmpty()) : result;
        } catch (ReflectiveOperationException | RuntimeException error) {
            logFailure("RDS-metatietojen lukeminen epäonnistui", error);
            invalidate();
            return ze ? zeResult(0, null, false) : null;
        }
    }

    synchronized int[] readPresets(int band) {
        if (!ensureInitialized() || getPreset == null || band < 0 || band >= BAND_NAMES.length) {
            return new int[0];
        }
        try {
            @SuppressWarnings({"rawtypes", "unchecked"})
            Object bandValue = Enum.valueOf((Class<? extends Enum>) bandClass, BAND_NAMES[band]);
            Object result = getPreset.invoke(radioPlayer, bandValue);
            if (result instanceof int[]) {
                return ((int[]) result).clone();
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            logFailure("Automaattihaun asemalistan lukeminen epäonnistui", error);
            invalidate();
        }
        return new int[0];
    }

    synchronized boolean tuneToBand(int band, int frequency) {
        if (!ensureInitialized()
                || setUibandIndexFreq == null
                || band < 0
                || band >= BAND_NAMES.length) {
            return false;
        }
        try {
            @SuppressWarnings({"rawtypes", "unchecked"})
            Object bandValue = Enum.valueOf((Class<? extends Enum>) bandClass, BAND_NAMES[band]);
            setUibandIndexFreq.invoke(radioPlayer, bandValue, -1, frequency);
            return true;
        } catch (ReflectiveOperationException | RuntimeException error) {
            logFailure("Suora kaistan viritys epäonnistui", error);
            invalidate();
            return false;
        }
    }

    synchronized boolean canReadPresets() {
        return ensureInitialized() && getPreset != null;
    }

    // Look up this optional setter only for a session AF request authorized by
    // the client. Ordinary RDS reads and band changes never probe AF support.
    synchronized boolean sessionAf(Boolean desired, java.util.function.BooleanSupplier current) {
        if (!current.getAsBoolean() || !ensureInitialized()) return false;
        Method setAf = method(radioPlayer.getClass(), "setAF", boolean.class);
        if (setAf == null || setAf.getReturnType() != void.class
                || java.lang.reflect.Modifier.isStatic(setAf.getModifiers()) || !current.getAsBoolean()) return false;
        if (desired == null) return true;
        try {
            setAf.invoke(radioPlayer, desired);
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            return false;
        }
    }

    private synchronized boolean ensureInitialized() {
        if (available) {
            if (radioEventListener == null
                    && eventListenerClass != null
                    && android.os.SystemClock.elapsedRealtime() - lastEventListenerAttempt >= INITIALIZATION_RETRY_MS) {
                registerEventListener(eventListenerClass);
            }
            return true;
        }
        long now = android.os.SystemClock.elapsedRealtime();
        if (initialized && now - lastInitializationAttempt < INITIALIZATION_RETRY_MS) {
            return false;
        }
        initialized = true;
        lastInitializationAttempt = now;
        try {
            Class<?> playerClass = Class.forName("android.radio.RadioPlayer");
            Method factory = playerClass.getMethod("getRadioPlayer");
            Object player = factory.invoke(null);
            if (player != null) {
                configurePlayer(player, playerClass, optionalClass("android.radio.RadioInfo"),
                        optionalClass("android.radio.RadioPlayer$BAND"),
                        optionalClass("android.radio.RadioPlayer$OnEventListener"));
                if (eventListenerClass != null) registerEventListener(eventListenerClass);
                SupportTestLog.event(SupportTestLog.Event.HCN_FEATURES, featureMask(), 0);
                failureLogged = false;
                Log.i(TAG, "Junsun RadioPlayer -metatietosilta käytettävissä");
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException error) {
            available = false;
            logFailure("Junsun RadioPlayer -rajapintaa ei ole tässä laitteessa", error);
        }
        return available;
    }

    // Keep presets available on older HCN frameworks even if the ROM omits
    // part of RadioInfo or has no asynchronous RDS listener.
    void configurePlayer(Object player, Class<?> type, Class<?> info, Class<?> band, Class<?> events) {
        radioPlayer = player;
        bandClass = band;
        getPreset = band == null || !band.isEnum() ? null : method(type, "getPreset", band);
        if (getPreset != null && getPreset.getReturnType() != int[].class) getPreset = null;
        setUibandIndexFreq = band == null || !band.isEnum() ? null
                : method(type, "setUibandIndexFreq", band, int.class, int.class);
        getRadioInfo = method(type, "getRadioInfo");
        frequencyField = field(info, "mFreq");
        if (frequencyField != null && frequencyField.getType() != int.class) frequencyField = null;
        stationNameField = field(info, "mPSname");
        radioTextField = field(info, "mRTtype");
        programTypeField = field(info, "mPTYtype");
        rdsStateField = field(info, "mRDSstate");
        setOnEventListener = listenerMode == ListenerMode.TUNING_ONLY
                || events == null || !events.isInterface()
                || (frequencyField == null && listenerMode != ListenerMode.JUNSUN_ZE)
                ? null : method(type, "setOnEventListener", events);
        eventListenerClass = setOnEventListener == null ? null : events;
        available = true;
    }

    int featureMask() {
        return (getPreset != null ? 1 : 0)
                | (getRadioInfo != null && frequencyField != null ? 2 : 0)
                | (stationNameField != null ? 4 : 0) | (radioTextField != null ? 8 : 0)
                | (radioEventListener != null ? 16 : 0);
    }

    private static Class<?> optionalClass(String name) {
        try { return Class.forName(name); }
        catch (ClassNotFoundException | LinkageError | SecurityException unavailable) { return null; }
    }

    private static Method method(Class<?> type, String name, Class<?>... arguments) {
        try { return type.getMethod(name, arguments); }
        catch (NoSuchMethodException | LinkageError | SecurityException unavailable) { return null; }
    }

    private static Field field(Class<?> type, String name) {
        if (type == null) return null;
        try { return type.getField(name); }
        catch (NoSuchFieldException | LinkageError | SecurityException unavailable) { return null; }
    }

    private static String fieldText(Field field, Object info) throws IllegalAccessException {
        return field == null ? "" : stringValue(field.get(info));
    }

    private synchronized void invalidate() {
        available = false;
        radioPlayer = null;
        radioEventListener = null;
        eventListenerClass = null;
        // Retired listeners may still have queued events from the previous player.
        eventCache = new RdsEventCache();
    }

    private void registerEventListener(Class<?> listenerClass) {
        lastEventListenerAttempt = android.os.SystemClock.elapsedRealtime();
        try {
            radioEventListener = eventListener(listenerClass);
            if (radioEventListener == null) {
                eventListenerClass = null; // Unknown return contract. Keep polling instead.
                return;
            }
            setOnEventListener.invoke(radioPlayer, radioEventListener);
            eventListenerFailureLogged = false;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException error) {
            radioEventListener = null;
            if (!eventListenerFailureLogged) {
                eventListenerFailureLogged = true;
                Log.w(
                        TAG,
                        "Asynkronista RDS-tapahtumavirtaa ei voitu avata",
                        error
                );
            }
        }
    }

    Object eventListener(Class<?> type) {
        // A proxy that returns null for hashCode/equals crashes when the ROM
        // stores or removes listeners in a collection. Do not guess OEM results.
        for (Method method : type.getMethods()) {
            if (method.getDeclaringClass() != Object.class
                    && !java.lang.reflect.Modifier.isStatic(method.getModifiers())
                    && method.getReturnType().isPrimitive() && method.getReturnType() != void.class)
                return null;
        }
        BiConsumer<Integer, Object> cached = listenerMode.usesCachedEvents()
                ? cachedListener() : null;
        return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) {
                switch (method.getName()) {
                    case "hashCode": return System.identityHashCode(proxy);
                    case "equals": return proxy == args[0];
                    case "toString": return "Radio+ HCN listener";
                }
            }
            if ("onEvent".equals(method.getName()) && args != null && args.length == 2
                    && args[0] instanceof Integer) {
                if (cached != null) cached.accept((Integer) args[0], args[1]);
                else if (args[1] instanceof String) recordStringEvent((Integer) args[0], (String) args[1]);
                else if (args[1] != null) recordRadioInfoEvent(args[1]);
            }
            return null;
        });
    }

    // A tuner read can hold the reader monitor while the ROM waits for its listener.
    // Capture only the current binding's fields and cache, never call back
    // into RadioPlayer or acquire the reader monitor on the delivery thread.
    private BiConsumer<Integer, Object> cachedListener() {
        RdsEventCache cache = eventCache;
        boolean requireObserved = listenerMode.isUis();
        Field frequency = frequencyField, ps = stationNameField, rt = radioTextField, state = rdsStateField;
        return (event, value) -> {
            if (value instanceof String) {
                cache.recordCurrent(event, (String) value);
            } else if (value != null && frequency != null) {
                try {
                    cache.recordSnapshot(frequency.getInt(value), fieldText(ps, value),
                            fieldText(rt, value), fieldText(state, value), requireObserved);
                } catch (IllegalAccessException | RuntimeException ignored) {
                    // Unknown payload. The next poll can still read RadioInfo.
                }
            }
        };
    }

    private synchronized void recordStringEvent(int event, String value) {
        if (radioPlayer == null || getRadioInfo == null || frequencyField == null) {
            return;
        }
        try {
            Object info = getRadioInfo.invoke(radioPlayer);
            if (info == null) {
                return;
            }
            eventCache.record(
                    event,
                    value,
                    frequencyField.getInt(info)
            );
        } catch (ReflectiveOperationException | RuntimeException error) {
            if (!eventListenerFailureLogged) {
                eventListenerFailureLogged = true;
                Log.w(TAG, "RDS-tapahtuman taajuutta ei voitu lukea", error);
            }
        }
    }

    private synchronized void recordRadioInfoEvent(Object info) {
        if (frequencyField == null) {
            return;
        }
        try {
            eventCache.recordSnapshot(
                    frequencyField.getInt(info),
                    fieldText(stationNameField, info),
                    fieldText(radioTextField, info),
                    fieldText(rdsStateField, info)
            );
        } catch (ReflectiveOperationException | RuntimeException error) {
            if (!eventListenerFailureLogged) {
                eventListenerFailureLogged = true;
                Log.w(TAG, "RadioInfo-RDS-tapahtumaa ei voitu lukea", error);
            }
        }
    }

    private boolean rdsEnabled(String state) {
        try {
            return (Integer.parseInt(state) & 4) != 0;
        } catch (NumberFormatException ignored) {
            return false;
        }
    }

    private void logFailure(String message, Throwable error) {
        if (!failureLogged) {
            failureLogged = true;
            Log.w(TAG, message, error);
        }
    }

    static boolean isDashPlaceholder(String value) {
        return value != null && DASH_PLACEHOLDER.matcher(value).matches();
    }

    static String clean(String value) {
        if (value == null) {
            return "";
        }
        String normalized = CONTROL_PATTERN.matcher(value.replace('\u0000', ' '))
                .replaceAll(" ");
        normalized = WHITESPACE_PATTERN.matcher(normalized)
                .replaceAll(" ")
                .trim();
        if ("none".equalsIgnoreCase(normalized)
                || "null".equalsIgnoreCase(normalized)
                || isDashPlaceholder(normalized)) {
            return "";
        }
        int count = normalized.codePointCount(0, normalized.length());
        if (count <= MAX_METADATA_CODE_POINTS) {
            return normalized;
        }
        return normalized.substring(
                0,
                normalized.offsetByCodePoints(0, MAX_METADATA_CODE_POINTS)
        );
    }

    private static String stringValue(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}
