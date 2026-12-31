package fi.radioplus.app;

import android.annotation.SuppressLint;
import android.app.Service;
import android.content.Intent;
import android.os.IBinder;
import android.util.Log;
import java.lang.reflect.Method;

/**
 * iMotor firmware publishes its tuner from system_server, not from a bindable app service.
 * Hand that Binder to the ordinary connection code. This sends no radio commands.
 */
public final class ImotorBridgeService extends Service {
    private static volatile Method checkService;

    @Override public IBinder onBind(Intent intent) {
        IBinder radio = systemService(ImotorRadioApi.SERVICE, ImotorRadioApi.DESCRIPTOR);
        // A null binding is handled as an unavailable radio and retried.
        if (radio == null) Log.w("ImotorBridge", "Framework radio service is unavailable");
        return radio;
    }

    /** checkService never starts a service. The descriptor must match before any other call. */
    @SuppressLint({"PrivateApi", "DiscouragedPrivateApi"})
    static IBinder systemService(String name, String descriptor) {
        try {
            Method lookup = checkService;
            if (lookup == null) {
                lookup = Class.forName("android.os.ServiceManager").getMethod("checkService", String.class);
                checkService = lookup;
            }
            Object found = lookup.invoke(null, name);
            if (!(found instanceof IBinder)) return null;
            IBinder binder = (IBinder) found;
            return binder.isBinderAlive() && descriptor.equals(binder.getInterfaceDescriptor()) ? binder : null;
        } catch (Exception | LinkageError unavailable) {
            return null;
        }
    }
}
