package fi.radioplus.app;

import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.os.RemoteException;
import fi.radioplus.app.SyuRadioInteropTest.Toolkit;
import java.util.function.BooleanSupplier;
import org.junit.Test;
import static org.junit.Assert.*;

public class SyuFactoryTuneTest {
    private static class Host implements SyuRadioApi.Host {
        public boolean prepare(BooleanSupplier current) { return current.getAsBoolean(); }
        public void focusMcu(BooleanSupplier current,boolean selected) {}
        public void sourceLeft() {}
        public void close() {}
    }
    private static ActivityInfo target() {
        ActivityInfo info = new ActivityInfo();
        info.name = SyuFactoryTune.ACTIVITY.getClassName();
        info.packageName = SyuFactoryTune.ACTIVITY.getPackageName();
        info.applicationInfo = new ApplicationInfo();
        info.exported = info.enabled = info.applicationInfo.enabled = true;
        return info;
    }

    @Test public void onlyExactVisibleFactoryActivityAndStandardFmDials() {
        ActivityInfo info = target();
        for (int band=0; band<3; band++) {
            for (int khz=87500;khz<=108000;khz+=100) {
                Intent i = new SyuFactoryTune(band,khz).intent(info);
                assertEquals(Intent.ACTION_VIEW,i.getAction());
                assertEquals(SyuFactoryTune.ACTIVITY,i.getComponent());
                assertEquals("radio://tune?freq="+(khz/10),i.getDataString());
            }
        }
        assertNull(new SyuFactoryTune(3,999).intent(info));
        assertNull(new SyuFactoryTune(0,98150).intent(info));
        assertNull(new SyuFactoryTune(0,108100).intent(info));
        SyuFactoryTune fm = new SyuFactoryTune(1,98100);
        assertNull(fm.intent(null));
        info.exported = false;
        assertNull(fm.intent(info));
        info.exported = true;
        info.permission = "protected";
        assertNull(fm.intent(info));
        info.permission = null;
        info.name = "com.syu.radio.Launch";
        assertNull(fm.intent(info));
        info = target();
        info.packageName = "another.app";
        assertNull(fm.intent(info));
    }

    @Test public void duduCannotHandOffAnUnconfirmedTuneToTheLauncher() throws Exception {
        for (int type : new int[]{3, 4}) {
            Toolkit t = new Toolkit();
            t.radio.drop = true;
            SyuRadioApi api = new SyuRadioApi(t, () -> type, type, 75, new Host(),
                    RadioBackendProfile.DUDU_7862_261118);
            try {
                assertThrows(RemoteException.class, () -> api.selectStation(0, 95700, () -> true));
                assertNull(api.takeOffer());
                assertEquals(98100, api.getCurrentFreq());
                assertEquals(1, t.radio.commands.size());
                assertEquals("13[1, 9570]", t.radio.commands.get(0));
            } finally { api.close(); }
        }
    }

    @Test public void unansweredTuneOfferedOnlyOnceAndNeverReportsSuccess() throws Exception {
        for (int type : new int[]{3,4}) {
            Toolkit t = new Toolkit();
            t.radio.drop = true;
            SyuRadioApi api = new SyuRadioApi(t, () -> type, type, 65, new Host());
            try {
                assertThrows(RemoteException.class, () -> api.selectStation(0,95700,() -> true));
                SyuFactoryTune offer = api.takeOffer();
                assertNotNull(offer);
                assertNull(api.takeOffer());
                assertTrue(api.consumeOffer(offer));
                assertFalse(api.consumeOffer(offer));
                assertEquals("radio://tune?freq=9570",offer.intent(target()).getDataString());
                assertEquals(98100,api.getCurrentFreq());
                assertEquals(1,t.radio.commands.size());
                t.radio.publish(1,9570);
                assertEquals(95700,api.getCurrentFreq());
                t.radio.drop = false;
                assertTrue(api.selectStation(0,101700,() -> true));
                assertEquals(101700,api.getCurrentFreq());
                assertNull(api.takeOffer());
            } finally { api.close(); }
        }
    }

    @Test public void noInitialFrequencyDoesNotSendBlindCommand() throws Exception {
        for (int band = 0; band < 3; band++) {
            for (boolean ready : new boolean[]{true, false}) {
                Toolkit t = new Toolkit();
                t.radio.data[0] = 65536 + band;
                t.radio.data[1] = 0;
                Host host = new Host() {
                    @Override public boolean prepare(BooleanSupplier current) { return ready; }
                };
                SyuRadioApi api = new SyuRadioApi(t, () -> 3, 3, 70, host);
                try {
                    int bank = api.assistedFmBank();
                    assertEquals(band, bank);
                    assertThrows(RemoteException.class, () -> api.selectStation(bank,94300,() -> true));
                    assertTrue(t.radio.commands.isEmpty());
                    SyuFactoryTune offer = api.takeOffer();
                    assertNotNull(offer);
                    assertEquals(bank, offer.band);
                    assertTrue(api.confirmHandoff(offer));
                    assertFalse(api.playbackReady());
                } finally { api.close(); }
            }
        }
    }

    @Test public void staleOwnerAndChangedTunerFailTheSecondCheck() throws Exception {
        for (boolean sourceChange : new boolean[]{true, false}) {
            Toolkit t = new Toolkit();
            t.type = 3;
            t.radio.drop = true;
            SyuRadioApi api = new SyuRadioApi(t, () -> t.type, 3, 60, new Host());
            try {
                assertThrows(RemoteException.class, () -> api.selectStation(0,94300,() -> true));
                SyuFactoryTune offer = api.takeOffer();
                assertNotNull(offer);
                assertTrue(api.confirmHandoff(offer));
                if (sourceChange) t.main.data[0] = 2;
                else t.type = 4;
                assertFalse(api.confirmHandoff(offer));
            } finally { api.close(); }
        }
    }

    @Test public void otherFrequencyWhileWaitingSupersedesSelection() throws Exception {
        Toolkit t = new Toolkit();
        t.radio.wrong = true;
        SyuRadioApi api = new SyuRadioApi(t, () -> 3, 3, 60, new Host());
        try {
            assertThrows(RemoteException.class, () -> api.selectStation(0,94300,() -> true));
            assertEquals(94400, api.getCurrentFreq());
            assertNull(api.takeOffer());
        } finally { api.close(); }
    }

    @Test public void queuedDuplicatePreservesTheFirstOffer() throws Exception {
        Toolkit t = new Toolkit();
        t.radio.drop = true;
        SyuRadioApi api = new SyuRadioApi(t, () -> 3, 3, 60, new Host());
        try {
            assertThrows(RemoteException.class, () -> api.selectStation(0,94300,() -> true));
            SyuFactoryTune offer = api.takeOffer();
            assertNotNull(offer);
            assertFalse(api.selectStation(0,94300,() -> true));
            assertTrue(api.confirmHandoff(offer));
            assertTrue(api.consumeOffer(offer));
            assertEquals(1,t.radio.commands.size());
        } finally { api.close(); }
    }

    @Test public void lateReplySourceChangeScanOrChangedBankCancelsOffer() throws Exception {
        for (int event : new int[]{1,2,30,22,0}) {
            Toolkit t = new Toolkit(); t.radio.drop = true;
            SyuRadioApi api = new SyuRadioApi(t, () -> 4, 4, 60,new Host());
            try {
                assertThrows(RemoteException.class, () -> api.selectStation(0,94300,() -> true));
                SyuFactoryTune offer = api.takeOffer();
                assertNotNull(offer);
                if (event == 30) t.main.publish(0,2);
                else if (event == 2) t.radio.publish(1,10170);
                else t.radio.publish(event,event == 1 ? 9430 : event == 0 ? 65537 : 1);
                assertFalse(api.consumeOffer(offer));
                assertEquals(1,t.radio.commands.size());
            } finally { api.close(); }
        }
    }

    @Test public void mcuInvalidBankOrCancelledActionDoesNotOffer() throws Exception {
        for (int type : new int[]{1,3,4}) {
            Toolkit t = new Toolkit(); t.radio.drop = true;
            SyuRadioApi api = new SyuRadioApi(t, () -> type,type,65,new Host());
            try {
                assertFalse(api.selectStation(0,94100,() -> false));
                assertThrows(RemoteException.class, () -> api.selectStation(type==1 ? 0 : 1,94300,() -> true));
                assertNull(api.takeOffer());
            } finally { api.close(); }
        }
    }
}
