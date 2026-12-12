package fi.radioplus.app;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Repeated HCN RT frames can contain padding where whole four-character groups are missing. */
final class HcnRadioText {
    private static final Pattern HOLE = Pattern.compile("[\\s\\x00]{4,}");
    private static final int MAX_RT = 64;
    private static final int MIN_OVERLAP = 7;
    private String text = "";
    private boolean fragmented;

    static String contiguous(String raw) {
        if (raw == null) return "";
        String frame = raw.trim();
        Matcher hole = HOLE.matcher(frame);
        return RadioMetadataReader.clean(hole.find() ? frame.substring(0, hole.start()) : frame);
    }

    void accept(String raw) {
        String next = contiguous(raw);
        if (next.isEmpty()) return;
        boolean gap = HOLE.matcher(raw.trim()).find();
        if (text.isEmpty() || next.startsWith(text)) {
            text = next;
            fragmented |= gap;
            return;
        }
        // A new broadcast cycle often starts again with only the first four
        // characters. Never let a shorter repeat displace the assembled text.
        if (((fragmented || gap) && text.contains(next))
                || RdsTextQuality.isLikelyIncompleteVersion(text, next)) {
            fragmented |= gap;
            return;
        }
        if (fragmented || gap) {
            // Some tuners supply a moving window with the beginning trimmed.
            // Join only contiguous, literally overlapping windows of this RT.
            for (int n = Math.min(text.length(), next.length()); n >= MIN_OVERLAP; n--) {
                if (text.length() + next.length() - n > MAX_RT) break;
                if (text.regionMatches(text.length() - n, next, 0, n)) {
                    text += next.substring(n);
                    return;
                }
            }
        }
        if (gap && next.length() < MIN_OVERLAP) return;
        text = next;
        fragmented = gap;
    }

    String value() { return text; }

    void clear() {
        text = "";
        fragmented = false;
    }
}
