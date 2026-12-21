package fi.radioplus.app;

import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;

/** Shared MainServer wire format verified on SYU 25.0613 and DUDUOS 26.1113D. */
final class SyuToolkit implements AutoCloseable {
    static final String TOOLKIT = "com.syu.ipc.IRemoteToolkit";
    static final String MODULE = "com.syu.ipc.IRemoteModule";
    static final String CALLBACK = "com.syu.ipc.IModuleCallback";
    static final int BAND = 0, FREQUENCY = 1, AF = 6, RDS = 15, SCAN = 20, STEREO = 21,
            SEARCH = 22, LOCAL = 23, AM_SUPPORTED = 29;
    static final int PS = 26, RADIO_TEXT = 13, POWER = 27;
    static final int TEXT_CHANNELS = (1 << PS) | (1 << RADIO_TEXT);
    private static final int[] CHANNELS = {BAND, FREQUENCY, SCAN, SEARCH, STEREO, LOCAL, AM_SUPPORTED};
    private static final int[] MCU_CHANNELS = {AF, RDS};
    final IBinder toolkit;
    private final IBinder main, radio;
    private final Listener sourceListener, tunerListener;
    private Listener textListener;
    private final int type;
    private volatile boolean closed;

    interface Updates {
        void receive(boolean main, int id, int value);
        void text(long generation, int id, String value);
        void invalid();
    }

    private final class Listener extends Binder {
        final boolean source;
        final Updates updates;
        final long textGeneration;

        Listener(boolean source, Updates updates) {
            this(source, updates, -1);
        }

        Listener(boolean source, Updates updates, long textGeneration) {
            this.source = source;
            this.updates = updates;
            this.textGeneration = textGeneration;
            attachInterface(null, CALLBACK);
        }

        @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags)
                throws RemoteException {
            if (code != FIRST_CALL_TRANSACTION) return super.onTransact(code, data, reply, flags);
            data.enforceInterface(CALLBACK);
            if (closed) return true;
            if (textGeneration >= 0) {
                // A stale or malformed optional callback must never invalidate the tuner.
                if (data.dataAvail() < 4) return true;
                int id = data.readInt();
                if (id != PS && id != RADIO_TEXT) return true;
                String value;
                try { value = readText(data); }
                catch (RemoteException | RuntimeException malformed) { value = ""; }
                updates.text(textGeneration, id, value);
                return true;
            }
            try {
                require(data.dataAvail() >= 4);
                int id = data.readInt();
                if (!source && id == POWER) {
                    int power;
                    try { power = scalar(data); }
                    catch (RemoteException | RuntimeException malformed) { return true; }
                    if (power == 0 || power == 1) updates.receive(false, POWER, power);
                    return true;
                }
                int value = scalar(data);
                if (source ? id == 0 : subscribed(id)) updates.receive(source, id, value);
            } catch (RemoteException | RuntimeException invalid) {
                updates.invalid();
            }
            return true;
        }
    }

    SyuToolkit(IBinder binder, int type, Updates updates) throws RemoteException {
        this.type = type;
        toolkit = checked(binder, TOOLKIT);
        main = module(0);
        radio = module(1);
        require(main != radio);
        sourceListener = new Listener(true, updates);
        tunerListener = new Listener(false, updates);
    }

    void subscribe() throws RemoteException {
        subscription(main, sourceListener, 0, true);
        for (int id : CHANNELS) subscription(radio, tunerListener, id, true);
        if (type == 1) for (int id : MCU_CHANNELS) subscription(radio, tunerListener, id, true);
        try { subscription(radio, tunerListener, POWER, true); }
        catch (RemoteException | RuntimeException unavailable) {
            // Optional on delegated tuners. Frequency confirmations remain authoritative.
        }
    }

    // Text has its own Binder identity. A callback queued by the previous source
    // still carries that source's generation even after unregistration.
    synchronized int subscribeText(long generation, int channels) {
        if (closed || (textListener != null && textListener.textGeneration > generation)) return 0;
        if (textListener == null || textListener.textGeneration != generation) {
            unsubscribeText();
            textListener = new Listener(false, tunerListener.updates, generation);
        }
        int rejected = 0;
        for (int id : new int[]{PS, RADIO_TEXT}) {
            if ((channels & (1 << id)) == 0) continue;
            try { subscription(radio, textListener, id, true); }
            catch (RemoteException | RuntimeException unavailable) {
                if (unavailable instanceof RemoteException) rejected |= 1 << id;
                SupportTestLog.event(SupportTestLog.Event.SYU_TEXT, id, -1);
            }
        }
        return rejected;
    }

    private synchronized void unsubscribeText() {
        if (textListener == null) return;
        unsubscribe(radio, textListener, PS);
        unsubscribe(radio, textListener, RADIO_TEXT);
        textListener = null;
    }

    private static String readText(Parcel data) throws RemoteException {
        // Null int/float arrays and one UTF-16 string. Bound the payload before reading it.
        require(data.dataAvail() >= 16 && data.dataAvail() <= 1024);
        for (int i = 0; i < 2; i++) {
            int length = data.readInt();
            require(length == -1 || length == 0);
        }
        require(data.readInt() == 1);
        String value = data.readString();
        require(data.dataAvail() == 0);
        return value;
    }

    private boolean subscribed(int id) {
        for (int value : CHANNELS) if (value == id) return true;
        return type == 1 && (id == AF || id == RDS);
    }

    boolean alive() {
        return !closed && toolkit.isBinderAlive() && main.isBinderAlive() && radio.isBinderAlive();
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        unsubscribe(main, sourceListener, 0);
        unsubscribeText();
        unsubscribe(radio, tunerListener, POWER);
        for (int id : CHANNELS) unsubscribe(radio, tunerListener, id);
        if (type == 1) for (int id : MCU_CHANNELS) unsubscribe(radio, tunerListener, id);
    }

    private static void unsubscribe(IBinder target, IBinder listener, int id) {
        try { subscription(target, listener, id, false); }
        catch (RemoteException | RuntimeException ignored) { }
    }

    private static void require(boolean valid) throws RemoteException {
        if (!valid) throw new RemoteException("Unconfirmed SYU endpoint or reply");
    }

    private static IBinder checked(IBinder binder, String descriptor) throws RemoteException {
        require(binder != null && binder.isBinderAlive() && descriptor.equals(binder.getInterfaceDescriptor()));
        return binder;
    }

    private IBinder module(int id) throws RemoteException {
        Parcel in = Parcel.obtain(), out = Parcel.obtain();
        try {
            in.writeInterfaceToken(TOOLKIT);
            in.writeInt(id);
            require(toolkit.transact(1, in, out, 0) && out.dataAvail() >= 4);
            out.readException();
            IBinder result = checked(out.readStrongBinder(), MODULE);
            require(out.dataAvail() == 0);
            return result;
        } finally { out.recycle(); in.recycle(); }
    }

    // Only the signed scalar payloads we subscribe to. Never allocate arrays of a peer-provided size.
    private static int scalar(Parcel data) throws RemoteException {
        require(data.dataAvail() == 16 && data.readInt() == 1);
        int value = data.readInt();
        for (int i = 0; i < 2; i++) {
            int length = data.readInt();
            require(length == -1 || length == 0);
        }
        return value;
    }

    int source() throws RemoteException {
        Parcel in = Parcel.obtain(), out = Parcel.obtain();
        try {
            in.writeInterfaceToken(MODULE);
            payload(in, 0, null);
            require(alive() && main.transact(2, in, out, 0) && out.dataAvail() >= 4);
            out.readException();
            require(out.dataAvail() == 20 && out.readInt() == 1);
            return scalar(out);
        } finally { out.recycle(); in.recycle(); }
    }

    private static void payload(Parcel in, int code, int[] args) {
        in.writeInt(code);
        in.writeIntArray(args);
        in.writeFloatArray(null);
        in.writeStringArray(null);
    }

    private static void subscription(IBinder target, IBinder listener, int id, boolean register)
            throws RemoteException {
        Parcel in = Parcel.obtain();
        try {
            in.writeInterfaceToken(MODULE);
            in.writeStrongBinder(listener);
            in.writeInt(id);
            if (register) in.writeInt(1); // request initial value
            require(target.transact(register ? 3 : 4, in, null, IBinder.FLAG_ONEWAY));
        } finally { in.recycle(); }
    }

    void switchSource(boolean play) throws RemoteException { command(main, 0, play ? 1 : 0); }
    void selectBand(int band) throws RemoteException { command(radio, 11, band); }
    void tune(int value) throws RemoteException { command(radio, 13, type == 1 ? 3 : 1, value); }
    // Radio_Ipc_New.SeekUp sends command 5 with three null arrays. Command 9
    // is a different operation and does not provide our list of confirmed hits.
    void seekUp() throws RemoteException { command(radio, 5, (int[]) null); }
    void toggleAf() throws RemoteException { command(radio, 20, 2); }

    private void command(IBinder target, int code, int... args) throws RemoteException {
        Parcel in = Parcel.obtain();
        try {
            in.writeInterfaceToken(MODULE);
            payload(in, code, args);
            require(alive() && target.transact(1, in, null, IBinder.FLAG_ONEWAY));
        } finally { in.recycle(); }
    }
}
