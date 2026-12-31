package fi.radioplus.app;

import android.os.IBinder;
import android.os.RemoteException;
import com.hcn.autoradio.IRadioCallBack;
import com.hcn.autoradio.IRadioServiceAPI;
import java.util.function.BooleanSupplier;

/** Backends that must confirm source ownership and tuning before reporting success. */
abstract class ConfirmedSourceRadio implements IRadioServiceAPI {
    static class CommandRejectedException extends RemoteException {
        CommandRejectedException(String message) { super(message); }
    }

    static final class Station {
        final int band;
        final int frequency;
        final String ps;

        final String radioText;

        Station(int band, int frequency, String ps) {
            this(band, frequency, ps, "");
        }

        Station(int band, int frequency, String ps, String radioText) {
            this.radioText = radioText;
            this.band = band;
            this.frequency = frequency;
            this.ps = ps;
        }
    }

    abstract Station station() throws RemoteException;
    abstract RadioPlaybackHealthReader.Snapshot readHealth();
    abstract void cancelPendingAudioStart();
    abstract void validateTuningTarget(int band, int khz) throws RemoteException;
    abstract boolean tuneToBand(int band, int khz, BooleanSupplier current) throws RemoteException;
    abstract boolean requestPlayAudio(BooleanSupplier current, boolean explicit) throws RemoteException;
    abstract boolean pauseRadioSource(BooleanSupplier current) throws RemoteException;

    boolean hasPendingAudioStart() { return false; }
    boolean requestPlayAudioForTuning(BooleanSupplier current) throws RemoteException {
        return requestPlayAudio(current, true);
    }
    boolean readsHalfSteps() { return false; }
    boolean canSwitchBand() { return true; }
    boolean canNameSeekScan() { return false; }
    boolean ignoresRawMediaKeys() { return true; }
    void stopPlayback() { }

    /** One step of an FM sweep that leaves the factory presets alone. */
    boolean supportsSeekScan() { return false; }
    int seekNext(FmSeekScan scan, BooleanSupplier current) throws RemoteException {
        throw new CommandRejectedException("Automatic scan is not available");
    }

    protected CommandRejectedException unsupportedOperation() {
        return new CommandRejectedException("Operation is not available on this radio");
    }

    @Override public int getCurrentBand() throws RemoteException { return station().band; }
    @Override public int getCurrentFreq() throws RemoteException { return station().frequency; }
    @Override public String getCurrentFreqRdsPs() throws RemoteException { return station().ps; }
    @Override public boolean getFreqIsFavorite(int band, int frequency) { return false; }
    @Override public boolean currentFreqIsFavorite() { return false; }
    @Override public boolean IsAS() throws RemoteException { return false; }
    @Override public boolean IsPS() throws RemoteException { return false; }
    @Override public boolean IsScan() throws RemoteException { return false; }
    @Override public boolean IsSeek() throws RemoteException { return false; }
    @Override public boolean IsStereo() throws RemoteException { return false; }
    @Override public boolean IsDxLocal() throws RemoteException { return false; }
    @Override public void onBandEvent() throws RemoteException { throw unsupportedOperation(); }
    @Override public void onASEvent() throws RemoteException { throw unsupportedOperation(); }
    @Override public void onPSEvent() throws RemoteException { throw unsupportedOperation(); }
    @Override public void onLocDxEvent() throws RemoteException { throw unsupportedOperation(); }
    @Override public void onSeekDownEvent() throws RemoteException { throw unsupportedOperation(); }
    @Override public void onSeekUpEvent() throws RemoteException { throw unsupportedOperation(); }
    @Override public void onScanEvent() throws RemoteException { throw unsupportedOperation(); }
    @Override public void gotoFreq2(String frequency) throws RemoteException { throw unsupportedOperation(); }
    @Override public void gotoFreqIndex(int index) throws RemoteException { throw unsupportedOperation(); }
    @Override public void favoriteCurrentFreq() throws RemoteException { throw unsupportedOperation(); }
    @Override public void requestAudioFocus() throws RemoteException { throw unsupportedOperation(); }
    @Override public void releaseAudioFocus() throws RemoteException { throw unsupportedOperation(); }
    @Override public void registerRadioClientBinder(IBinder binder) throws RemoteException { throw unsupportedOperation(); }
    @Override public void unRegisterRadioClientBinder() throws RemoteException { throw unsupportedOperation(); }
    @Override public void registerRadioCallback(IRadioCallBack callback) throws RemoteException { throw unsupportedOperation(); }
    @Override public void unRegisterRadioCallback(IRadioCallBack callback) throws RemoteException { throw unsupportedOperation(); }
}
