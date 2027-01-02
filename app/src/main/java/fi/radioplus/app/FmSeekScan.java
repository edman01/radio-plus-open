package fi.radioplus.app;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.function.BooleanSupplier;

/** One FM sweep using the factory tuner's "seek up", without writing its presets. */
final class FmSeekScan implements BooleanSupplier {
    enum Step { MORE, COMPLETE, ABORT }
    static final long SEEK_TIMEOUT_MS = 9_000;
    static final long SETTLE_MS = 350;
    static final long MAX_MS = 180_000;
    private final BooleanSupplier owner;
    private final int origin;
    final int band;
    private final TreeSet<Integer> hits = new TreeSet<>();
    private boolean wrapped;
    private int last;
    private volatile boolean active = true;
    private boolean complete;

    FmSeekScan(int band, int from, BooleanSupplier owner) {
        this.band = band;
        this.origin = this.last = from;
        this.owner = owner;
    }

    @Override public boolean getAsBoolean() {
        return active && owner.getAsBoolean();
    }

    int from() { return last; }
    void cancel() { active = false; }

    // Only a new settled seek result may enter this method. A repeated frequency
    // by itself is not evidence that the hardware searched the band.
    Step accept(int khz) {
        if (!getAsBoolean() || !valid(band, khz) || last == khz) return abort();
        if (khz < last) {
            if (wrapped && !hits.contains(khz)) return abort();
            wrapped = true;
        }
        boolean seen = !hits.add(khz);
        last = khz;
        if (wrapped && (khz >= origin || seen)) {
            complete = true;
            active = false;
            return Step.COMPLETE;
        }
        if (seen) return abort();
        return Step.MORE;
    }

    static boolean valid(int band, int khz) {
        return FrequencyRules.isFm(band) && FrequencyRules.isValidReadback(band, khz, true);
    }

    private Step abort() {
        cancel();
        return Step.ABORT;
    }

    int count() { return found().length; }

    int[] found() {
        return hits.stream().mapToInt(Integer::intValue)
                .filter(khz -> FrequencyRules.isValid(band, khz)).toArray();
    }

    // Never round a 50 kHz readback into a station we cannot tune. QF's three
    // preset banks refer to one dial, so preserve existing FM2 and FM3 keys.
    int[] additions(List<FavoriteStation> saved, boolean qf) {
        if (!complete || !owner.getAsBoolean()) return new int[0];
        List<Integer> fresh = new ArrayList<>();
        for (int khz : hits) {
            if (!FrequencyRules.isValid(band, khz)) continue;
            if (qf && QfTuning.atFrequency(saved, khz) != null) continue;
            fresh.add(khz);
        }
        int[] result = new int[fresh.size()];
        for (int i = 0; i < fresh.size(); i++) result[i] = fresh.get(i);
        return result;
    }
}
