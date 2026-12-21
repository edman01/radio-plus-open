package fi.radioplus.app;

import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import com.hcn.autoradio.IRadioServiceAPI;

/** Optional FM setting, independent of station selection and audio ownership. */
final class AlternativeFrequencies {
    enum Kind { NONE, FACTORY_HCN, FACTORY_REGLINK, HCN, TS, NWD, SPD, HCN_SESSION, SYU }

    static Kind kind(RadioApiFactory.Detection d) {
        if (d == null || d.profile == RadioBackendProfile.UNKNOWN
                || RadioBackendProfile.forApkSha256(d.sha256) != d.profile) return Kind.NONE;
        if (RadioBackendProfile.V7_20260918_APK_SHA256.equalsIgnoreCase(d.sha256)
                || RadioBackendProfile.MT8163_20260617_APK_SHA256.equalsIgnoreCase(d.sha256)
                || RadioBackendProfile.MT8163_20260915_APK_SHA256.equalsIgnoreCase(d.sha256)) return Kind.HCN;
        // This 25-method service has no AF transactions. The framework exposes
        // setAF(boolean) for this FM session, without a readable AF state.
        if (RadioBackendProfile.MT8163_20240912_APK_SHA256.equalsIgnoreCase(d.sha256))
            return d.isJunsunV1ProC2024() ? Kind.HCN_SESSION : Kind.NONE;
        if (d.profile.isHcn()) return Kind.FACTORY_HCN;
        if (d.profile.isSyu()) return Kind.SYU;
        if (d.profile.isTs()) return Kind.TS;
        if (d.profile.isNwd()) return Kind.NWD;
        if (d.profile.isSpd()) return Kind.SPD;
        if (d.profile.isAssistedReglink()) return Kind.FACTORY_REGLINK;
        return Kind.NONE;
    }

    interface Wire { int[] call(int code, int... args) throws RemoteException; }

    static Wire wire(IRadioServiceAPI api, Kind kind) throws RemoteException {
        String descriptor;
        IBinder binder;
        switch (kind) {
            case HCN: descriptor = RadioApiFactory.DESCRIPTOR; binder = api.asBinder(); break;
            case TS:
                if (!(api instanceof TsRadioApi)) return null;
                descriptor = TsRadioApi.RADIO_DESCRIPTOR; binder = ((TsRadioApi) api).radioBinder(); break;
            case NWD:
                if (!(api instanceof NwdRadioApi)) return null;
                descriptor = NwdRadioApi.DESCRIPTOR; binder = api.asBinder(); break;
            case SPD:
                if (!(api instanceof SpdRadioApi)) return null;
                descriptor = SpdRadioProbe.DESCRIPTOR; binder = api.asBinder(); break;
            default: return null;
        }
        if (binder == null || !descriptor.equals(binder.getInterfaceDescriptor())) return null;
        return (code, args) -> {
            Parcel data = Parcel.obtain(), reply = Parcel.obtain();
            try {
                data.writeInterfaceToken(descriptor);
                for (int i = 0; i < args.length; i++) {
                    if (kind == Kind.NWD && code == 15 && i == 0) data.writeByte((byte) args[i]);
                    else data.writeInt(args[i]);
                }
                if (!binder.transact(code, data, reply, 0) || reply.dataAvail() < 4)
                    throw new RemoteException("No AF response");
                reply.readException();
                int size = reply.dataAvail();
                if (size > 32 || (size % 4) != 0) throw new RemoteException("Invalid AF response");
                int[] out = new int[size / 4];
                for (int i = 0; i < out.length; i++) out[i] = reply.readInt();
                return out;
            } finally { reply.recycle(); data.recycle(); }
        };
    }

    private static int scalar(int[] a) throws RemoteException {
        if (a.length != 1) throw new RemoteException("Missing AF value");
        return a[0];
    }
    private static boolean flag(int[] a) throws RemoteException {
        int i = scalar(a);
        if (i != 0 && i != 1) throw new RemoteException("Invalid AF flag");
        return i == 1;
    }
    private static void ack(int[] reply) throws RemoteException {
        if (reply.length != 0) throw new RemoteException("Unexpected AF acknowledgment");
    }

    // Call on the serialized command worker, after verifying FM. Null is never "off".
    // Always read before writing: TS supplies a toggle, and SPD needs the full current settings.
    static Boolean access(Kind kind, Wire w, Boolean desired) throws RemoteException {
        if (w == null) return null;
        boolean on;
        int[] settings = null;
        switch (kind) {
            case HCN:
                if (!flag(w.call(53))) return null; // isSupportRds
                on = flag(w.call(66)); break;
            case NWD:
                if (!flag(w.call(16, 128))) return null; // master RDS; never change it here
                on = flag(w.call(16, 1)); break;
            case TS:
                int band = scalar(w.call(3));
                if (band < 0 || band > 2 || !flag(w.call(37))) return null;
                int flags = scalar(w.call(27));
                if (flags < 0) return null;
                on = (flags & 0x20) != 0; break; // AF_FLAG, not the AF search indicator
            case SPD:
                settings = w.call(8); // presence, type, AF, TA, CT, REG, EON, AF level
                if (settings.length != 8 || settings[0] != 1 || settings[1] <= 0) return null;
                for (int i = 2; i <= 6; i++) if (settings[i] != 0 && settings[i] != 1) return null;
                on = settings[2] == 1; break;
            default: return null;
        }
        if (desired == null || desired == on) return on;
        int v = desired ? 1 : 0;
        switch (kind) {
            case HCN: ack(w.call(65, v)); break;
            case NWD: ack(w.call(15, 1, v)); break;
            case TS: ack(w.call(22)); break;
            case SPD: settings[2] = v; ack(w.call(7, settings)); break;
            default: return null;
        }
        return access(kind, w, null); // No optimistic state and never repeat a toggle.
    }
}
