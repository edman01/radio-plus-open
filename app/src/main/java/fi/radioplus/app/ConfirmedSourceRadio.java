package fi.radioplus.app;

import android.os.RemoteException;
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
    abstract boolean hasPendingAudioStart();
    abstract void cancelPendingAudioStart();
    abstract void validateTuningTarget(int band, int khz) throws RemoteException;
    abstract boolean tuneToBand(int band, int khz, BooleanSupplier current) throws RemoteException;
    abstract boolean requestPlayAudio(BooleanSupplier current, boolean explicit) throws RemoteException;
    abstract boolean requestPlayAudioForTuning(BooleanSupplier current) throws RemoteException;
    abstract boolean pauseRadioSource(BooleanSupplier current) throws RemoteException;

    /** One step of an FM sweep that leaves the factory presets alone. */
    boolean supportsSeekScan() { return false; }
    int seekNext(FmSeekScan scan, BooleanSupplier current) throws RemoteException {
        throw new CommandRejectedException("Automatic scan is not available");
    }
}
