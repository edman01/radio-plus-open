package fi.radioplus.app;

/** Prevents one incomplete RDS decode from replacing a complete track title. */
final class RdsTextStabilizer {
    private static final int INITIAL_CONFIRMATIONS = 2;
    private static final int CHANGE_CONFIRMATIONS = 3;

    private long stationKey = Long.MIN_VALUE;
    private String stableText = "";
    private String candidateText = "";
    private int candidateCount;
    private long candidateSince;

    synchronized String observe(long observedStationKey, String rawText) {
        return observe(observedStationKey, rawText, 0L, 0L);
    }

    synchronized String observeHcn(long observedStationKey, String text, long elapsedMillis) {
        return observe(observedStationKey, text, elapsedMillis, HcnRadioText.settleMillis(text));
    }

    private String observe(long observedStationKey, String rawText, long now, long settleMillis) {
        if (stationKey != observedStationKey) {
            reset();
            stationKey = observedStationKey;
        }
        String cleanText = RadioMetadataReader.clean(rawText);
        if (cleanText.isEmpty() || cleanText.equals(stableText)) {
            clearCandidate();
            return stableText;
        }
        if (!stableText.isEmpty()
                && RdsTextQuality.isLikelyIncompleteVersion(stableText, cleanText)) {
            clearCandidate();
            return stableText;
        }
        if (cleanText.equals(candidateText)) {
            candidateCount++;
        } else {
            candidateText = cleanText;
            candidateCount = 1;
            candidateSince = now;
        }
        // Early RT blocks arrive in fours. Two adjacent polls can sample
        // the very same unfinished block, even with no new tuner event.
        boolean shortBlock = cleanText.length() <= 8;
        boolean extended = !stableText.isEmpty() && cleanText.startsWith(stableText);
        int confirmations = !shortBlock && (stableText.isEmpty() || extended)
                ? INITIAL_CONFIRMATIONS
                : CHANGE_CONFIRMATIONS;
        if (candidateCount >= confirmations && now - candidateSince >= settleMillis) {
            stableText = RdsTextQuality.preferMoreComplete(stableText, candidateText);
            clearCandidate();
        }
        return stableText;
    }

    synchronized void reset() {
        stationKey = Long.MIN_VALUE;
        stableText = "";
        clearCandidate();
    }

    private void clearCandidate() {
        candidateText = "";
        candidateCount = 0;
        candidateSince = 0L;
    }
}
