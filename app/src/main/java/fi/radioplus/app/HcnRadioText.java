package fi.radioplus.app;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Repeated HCN RT frames can contain padding where whole four-character groups are missing. */
final class HcnRadioText {
    private static final Pattern HOLE = Pattern.compile("[\\s\\x00]{4,}");
    private static final Pattern PARTIAL_WEB_ADDRESS = Pattern.compile(
            "(?i)^(?:https?://)?www\\.[^.\\s/]*(?:\\.[\\p{L}]?)?$");
    private static final Pattern BARE_DOMAIN = Pattern.compile(
            "(?i)^[\\p{L}0-9-]+\\.[a-z]{2,}$");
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

    static String displayCandidate(String eventText, String snapshot) {
        String text = eventText.isEmpty() ? contiguous(snapshot) : eventText;
        if (text.codePointCount(0, text.length()) < 2 || PARTIAL_WEB_ADDRESS.matcher(text).matches()) {
            return "";
        }
        // A prefix before missing RT groups is useful for assembly but not for display.
        if (snapshot != null && HOLE.matcher(snapshot.trim()).find()
                && text.equals(contiguous(snapshot))) return "";
        return text;
    }

    static long settleMillis(String text) {
        // A trailing RT block can arrive before the artist or the start of
        // a parenthetical title. Allow unusual punctuation if it persists.
        if (text.startsWith("& ") || text.endsWith(" &") || hasUnpairedParenthesis(text)) {
            return 6500L;
        }
        // A V7 can return the same suffix for several seconds before the first
        // groups arrive. Keep genuine short messages and bare domains possible.
        if (text.length() <= 8 || BARE_DOMAIN.matcher(text).matches()) return 4200L;
        return text.length() % 4 == 0 ? 2400L : 0L;
    }

    private static boolean hasUnpairedParenthesis(String text) {
        int depth = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '(') depth++;
            if (text.charAt(i) == ')' && --depth < 0) return true;
        }
        return depth != 0;
    }

    void accept(String raw) {
        String next = contiguous(raw);
        if (next.isEmpty()) {
            // A dash placeholder ends the previous message. An empty poll can
            // simply mean this firmware only supplies text through events.
            if (RadioMetadataReader.isDashPlaceholder(raw)) clear();
            return;
        }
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
