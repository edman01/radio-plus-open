package fi.radioplus.app;

import android.os.IBinder;
import android.os.RemoteException;

import com.hcn.autoradio.IRadioCallBack;
import com.hcn.autoradio.IRadioServiceAPI;

/**
 * Junsun V1 Plus, AutoRadio V.1.0.2512171412. The service uses the current
 * HCN transaction numbers, but implements only a subset of the operations.
 * Keep using the generated proxy for the shared calls. The extra source
 * release at 32 is outside that contract and can affect another audio owner.
 */
final class ZeHcnRadioApi implements IRadioServiceAPI {
    private final IRadioServiceAPI stock;

    ZeHcnRadioApi(IRadioServiceAPI stock) { this.stock = stock; }

    @Override public IBinder asBinder() { return stock.asBinder(); }
    @Override public void registerRadioClientBinder(IBinder binder) throws RemoteException {
        stock.registerRadioClientBinder(binder);
    }
    @Override public void unRegisterRadioClientBinder() throws RemoteException {
        stock.unRegisterRadioClientBinder();
    }
    @Override public void registerRadioCallback(IRadioCallBack callback) throws RemoteException {
        stock.registerRadioCallback(callback);
    }
    @Override public void unRegisterRadioCallback(IRadioCallBack callback) throws RemoteException {
        stock.unRegisterRadioCallback(callback);
    }
    @Override public void onBandEvent() throws RemoteException { stock.onBandEvent(); }
    @Override public void onASEvent() throws RemoteException { stock.onASEvent(); }
    @Override public void onPSEvent() throws RemoteException { stock.onPSEvent(); }
    @Override public void onLocDxEvent() throws RemoteException { stock.onLocDxEvent(); }
    @Override public void onSeekDownEvent() throws RemoteException { stock.onSeekDownEvent(); }
    @Override public void onSeekUpEvent() throws RemoteException { stock.onSeekUpEvent(); }
    @Override public void onManualUpEvent() throws RemoteException { stock.onManualUpEvent(); }
    @Override public void onManualDownEvent() throws RemoteException { stock.onManualDownEvent(); }
    @Override public void onScanEvent() throws RemoteException { stock.onScanEvent(); }
    @Override public void gotoFreq(int frequency) throws RemoteException { stock.gotoFreq(frequency); }
    @Override public void gotoFreq2(String frequency) throws RemoteException { stock.gotoFreq2(frequency); }
    @Override public int getCurrentBand() throws RemoteException { return stock.getCurrentBand(); }
    @Override public int getCurrentFreq() throws RemoteException { return stock.getCurrentFreq(); }
    @Override public boolean IsAS() throws RemoteException { return stock.IsAS(); }
    @Override public boolean IsPS() throws RemoteException { return stock.IsPS(); }
    @Override public boolean IsScan() throws RemoteException { return stock.IsScan(); }
    @Override public boolean IsSeek() throws RemoteException { return stock.IsSeek(); }
    @Override public boolean IsStereo() throws RemoteException { return stock.IsStereo(); }
    @Override public boolean IsDxLocal() throws RemoteException { return stock.IsDxLocal(); }
    @Override public boolean requestPlayAudio() throws RemoteException { return stock.requestPlayAudio(); }

    // The following getters return constants in this build. Read RDS from
    // RadioPlayer and use Radio+'s own favorites, as on the older HCN service.
    @Override public String getCurrentFreqRdsPs() { return ""; }
    @Override public boolean getFreqIsFavorite(int band, int frequency) { return false; }
    @Override public boolean currentFreqIsFavorite() { return false; }
    @Override public void gotoFreqIndex(int index) throws RemoteException {
        throw new RemoteException("ZE preset-index tuning is unavailable");
    }
    @Override public void favoriteCurrentFreq() throws RemoteException {
        throw new RemoteException("ZE factory favorites are unavailable");
    }
    @Override public void requestAudioFocus() throws RemoteException {
        throw new RemoteException("ZE has no separate audio focus request");
    }
    @Override public void releaseAudioFocus() throws RemoteException {
        throw new RemoteException("ZE has no separate audio focus release");
    }
}
