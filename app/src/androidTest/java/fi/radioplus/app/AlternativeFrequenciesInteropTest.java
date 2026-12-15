package fi.radioplus.app;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Binder;
import android.os.Parcel;
import android.os.RemoteException;
import android.widget.Switch;
import androidx.test.platform.app.InstrumentationRegistry;
import com.hcn.autoradio.IRadioServiceAPI;
import org.junit.Test;
import static org.junit.Assert.*;

public class AlternativeFrequenciesInteropTest {
    @Test public void hcnExportedParcelLayoutAndFailedRead() throws Exception {
        int[] writes = {0}, state = {0};
        boolean[] malformed = {false};
        Binder endpoint = new Binder() {
            { attachInterface(null, RadioApiFactory.DESCRIPTOR); }
            @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) {
                data.enforceInterface(RadioApiFactory.DESCRIPTOR);
                assertEquals(0, flags); reply.writeNoException();
                if (code == 53) reply.writeInt(1);
                else if (code == 66) { if (!malformed[0]) reply.writeInt(state[0]); }
                else if (code == 65) { state[0] = data.readInt(); writes[0]++; }
                else return false;
                assertEquals(0, data.dataAvail()); return true;
            }
        };
        AlternativeFrequencies.Kind k = AlternativeFrequencies.Kind.HCN;
        AlternativeFrequencies.Wire w = AlternativeFrequencies.wire(IRadioServiceAPI.Stub.asInterface(endpoint), k);
        assertEquals(Boolean.FALSE, AlternativeFrequencies.access(k,w,null));
        assertEquals(Boolean.TRUE, AlternativeFrequencies.access(k,w,true));
        assertEquals(Boolean.TRUE, AlternativeFrequencies.access(k,w,true));
        assertEquals(1,writes[0]);
        malformed[0] = true;
        try { AlternativeFrequencies.access(k,w,false); fail("truncated read"); }
        catch (RemoteException expected) { assertEquals(1,writes[0]); }
    }

    @Test public void settingsShowOnlyConfirmedStateAndDistinctFactoryShortcut() {
        Instrumentation inst = InstrumentationRegistry.getInstrumentation();
        Context context = inst.getTargetContext();
        Activity activity = inst.startActivitySync(new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("preview",true));
        try {
            inst.runOnMainSync(() -> {
                    int[] changes = {0}, launches = {0}, sessions = {0};
                RadioSettingsDialog d = new RadioSettingsDialog(activity,null,new RadioSettingsDialog.Listener() {
                    public void onAutoStartChanged(boolean b) {} public void onAbout() {}
                    public void onLanguage() {} public void onSensitivity() {}
                    public void onAfChanged(boolean b) { assertTrue(b); changes[0]++; }
                    public void onFactoryRadio() { launches[0]++; }
                    public void onSessionAf() { sessions[0]++; }
                });
                d.show();
                try {
                    assertNull(d.findViewById(R.id.settings_af));
                    d.updateAf(false,false,false);
                    Switch toggle = d.findViewById(R.id.settings_af);
                    toggle.performClick();
                    assertEquals(1,changes[0]);
                    Switch waiting = d.findViewById(R.id.settings_af);
                    assertFalse(waiting.isEnabled()); assertFalse(waiting.isChecked());
                    d.updateAf(true,false,false);
                    assertTrue(((Switch) d.findViewById(R.id.settings_af)).isChecked());
                    d.updateAf(null,true,false);
                    assertFalse(d.findViewById(R.id.settings_af) instanceof Switch);
                    d.findViewById(R.id.settings_af).performClick();
                    assertEquals(1,launches[0]); assertEquals(1,changes[0]);
                    d.showSessionAf();
                    assertFalse(d.findViewById(R.id.settings_af) instanceof Switch);
                    d.findViewById(R.id.settings_af).performClick();
                    assertEquals(1,sessions[0]);
                    assertEquals(1,launches[0]); assertEquals(1,changes[0]);
                    d.updateAf(null,false,false); assertNull(d.findViewById(R.id.settings_af));
                } finally { d.dismiss(); }
            });
        } finally { inst.runOnMainSync(activity::finish); }
    }
}
