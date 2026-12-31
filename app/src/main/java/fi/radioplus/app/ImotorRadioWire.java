package fi.radioplus.app;

import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;

/** The inspected ILocalRadio transactions that Radio+ uses. Every other code stays unsent. */
final class ImotorRadioWire {
    static final String CALLBACK = "com.imotor.framework.radio.ILocalRadioCallback";
    static final int REGISTER = 1, UNREGISTER = 2, COMMAND = 3, FREQUENCY = 4, PLAY = 5,
            IMPLEMENTATION = 13, STOP_SEEK = 14, RADIO_MODE = 15, BAND_VALID = 21, SET_STATE = 23, BAND_INFO = 24;
    static final int SEEK_UP = 186, SEEK_DOWN = 187;
    static final int STATE_PAUSED = 4;
    static final int EVENT_STATION = 1, EVENT_STATUS = 11, EVENT_WORK_MODE = 14;

    interface Events { void onStatus(int event, Bundle values); }

    private final IBinder remote;
    private final String tag;
    private final Binder callback;
    private boolean registered;

    ImotorRadioWire(IBinder remote, String tag, Events events) {
        this.remote = remote;
        this.tag = tag;
        callback = new Binder() {
            { attachInterface(null, CALLBACK); }

            @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags)
                    throws RemoteException {
                if (code != 1) return super.onTransact(code, data, reply, flags);
                data.enforceInterface(CALLBACK);
                int event = data.readInt();
                Bundle values = data.readInt() == 0 ? null : Bundle.CREATOR.createFromParcel(data);
                if (values != null) events.onStatus(event, values);
                return true;
            }
        };
    }

    IBinder binder() { return remote; }
    void register() throws RemoteException {
        registered = true;
        callback(REGISTER);
    }

    void unregister() throws RemoteException {
        if (!registered) return;
        registered = false;
        callback(UNREGISTER);
    }

    private void callback(int code) throws RemoteException {
        Parcel data = Parcel.obtain(), reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(ImotorRadioApi.DESCRIPTOR);
            data.writeString(tag);
            data.writeStrongBinder(callback);
            transact(code, data, reply);
        } finally { reply.recycle(); data.recycle(); }
    }

    int call(int code, int... args) throws RemoteException {
        Parcel data = Parcel.obtain(), reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(ImotorRadioApi.DESCRIPTOR);
            for (int arg : args) data.writeInt(arg);
            transact(code, data, reply);
            if (reply.dataAvail() != 4) throw new RemoteException("Unexpected iMotor reply");
            return reply.readInt();
        } finally { reply.recycle(); data.recycle(); }
    }

    /** Lowest, highest and tuning step in the service's 10 kHz units. */
    int[] fmRange() throws RemoteException {
        Parcel data = Parcel.obtain(), reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(ImotorRadioApi.DESCRIPTOR);
            data.writeInt(0);
            transact(BAND_INFO, data, reply);
            if (reply.dataAvail() != 24 || reply.readInt() != 1 || reply.readInt() != 0)
                throw new RemoteException("FM range unavailable");
            return new int[]{reply.readInt(), reply.readInt(), reply.readInt()};
        } finally { reply.recycle(); data.recycle(); }
    }

    private void transact(int code, Parcel data, Parcel reply) throws RemoteException {
        if (!remote.transact(code, data, reply, 0)) throw new RemoteException("iMotor call unavailable");
        try { reply.readException(); }
        catch (RuntimeException denied) { throw new RemoteException("iMotor call rejected"); }
    }
}
