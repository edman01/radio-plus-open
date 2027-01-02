package fi.radioplus.app;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Ranks repository logos by how closely their names resemble a station name.
 *
 * <p>Edit distance alone is not enough here. RDS names are often cut to eight
 * characters ("FR INTER"), carry a town ("NRJ PARIS") or differ from another
 * station by one digit ("Radio 1" and "Radio 2").</p>
 */
final class LogoMatcher {
    /** Close enough to offer. */
    static final double SUGGEST = 0.6;
    /** Close enough to select without asking, if no other logo is about as close. */
    static final double CONFIDENT = 0.85;
    private static final double LEAD = 0.10;
    private static final Set<String> GENERIC = new HashSet<>(Arrays.asList("radio", "fm", "am"));
    private static final Pattern DIACRITICS = Pattern.compile("[\\u0300-\\u036f]");
    private static final Pattern NON_WORD = Pattern.compile("[^\\p{L}\\p{M}\\p{N}]+");
    private static final Pattern NON_DIGIT = Pattern.compile("[^\\p{Nd}]+");

    static final class Match {
        final LogoIndex.Logo logo;
        final double score;

        Match(LogoIndex.Logo logo, double score) {
            this.logo = logo;
            this.score = score;
        }
    }

    /** Review state for one station against its ranked logo matches. */
    static final class Row {
        final FavoriteStation station;
        final List<Match> matches;
        final boolean hasLogo;
        /** The repository logo the station already uses, if known. */
        final LogoIndex.Logo current;
        /** The logo to download when the user saves. */
        LogoIndex.Logo chosen;
        /** There are matches, but none is certain enough to select. */
        boolean undecided;

        Row(FavoriteStation station, List<Match> matches, boolean hasLogo,
                String rememberedId, boolean skipped) {
            this.station = station;
            this.matches = matches;
            this.hasLogo = hasLogo;
            LogoIndex.Logo remembered = null;
            if (rememberedId != null) {
                for (Match match : matches) {
                    if (LogoIndex.urlId(match.logo.url).equals(rememberedId)) {
                        remembered = match.logo;
                        break;
                    }
                }
            }
            current = hasLogo ? remembered : null;
            // Never replace artwork the user already has without being asked.
            if (hasLogo || matches.isEmpty() || skipped) return;
            chosen = remembered != null ? remembered : confident(matches);
            undecided = chosen == null;
        }

        LogoIndex.Logo shown() { return chosen != null ? chosen : current; }

        void select(LogoIndex.Logo picked) {
            // An explicit choice also refreshes artwork replaced at the same address.
            chosen = picked;
            undecided = false;
        }

        /** Decisions first, stations without a match last. */
        int rank() { return undecided ? 0 : matches.isEmpty() ? 2 : 1; }
    }

    private static final class Entry {
        final LogoIndex.Logo logo;
        final List<Name> names = new ArrayList<>();

        Entry(LogoIndex.Logo logo) {
            this.logo = logo;
            for (String name : logo.names) names.add(new Name(name));
        }
    }

    private final List<Entry> entries = new ArrayList<>();

    LogoMatcher(Collection<LogoIndex.Logo> logos) {
        for (LogoIndex.Logo logo : logos) entries.add(new Entry(logo));
    }

    /** Best match first; logos with equal scores keep their repository order. */
    List<Match> match(String stationName) {
        Name station = new Name(stationName);
        if (station.compact.isEmpty()) return Collections.emptyList();
        // Rank every alias before deduplicating. Show the repository that supplied
        // the best matching name and offer each image only once.
        Map<String, Match> unique = new LinkedHashMap<>();
        for (Entry entry : entries) {
            double best = 0;
            for (Name name : entry.names) best = Math.max(best, score(station, name));
            if (best < SUGGEST) continue;
            Match prior = unique.get(entry.logo.url);
            if (prior == null || best > prior.score) unique.put(entry.logo.url, new Match(entry.logo, best));
        }
        List<Match> matches = new ArrayList<>(unique.values());
        Collections.sort(matches, (a, b) -> Double.compare(b.score, a.score));
        return matches;
    }

    /** The logo to select in advance, or null when the user has to decide. */
    static LogoIndex.Logo confident(List<Match> matches) {
        if (matches.isEmpty() || matches.get(0).score < CONFIDENT) return null;
        if (matches.size() > 1) {
            double best = matches.get(0).score;
            double second = matches.get(1).score;
            // A unique exact name or alias beats a guess. Two exact matches still need review.
            if (best == 1) return second == 1 ? null : matches.get(0).logo;
            if (best - second < LEAD) return null;
        }
        return matches.get(0).logo;
    }

    static double score(String station, String logo) {
        return score(new Name(station), new Name(logo));
    }

    private static double score(Name station, Name logo) {
        if (station.compact.isEmpty() || logo.compact.isEmpty()) return 0;
        // A "+" can distinguish a separate service even when punctuation otherwise varies.
        if (station.plus != logo.plus) return 0;
        if (station.compact.equals(logo.compact)) return 1;
        // "Radio 1" and "Radio 2" are one edit apart but never the same station.
        if (!station.numbers.isEmpty() && !logo.numbers.isEmpty()
                && !station.numbers.equals(logo.numbers)) return 0;
        // Sharing only the word "Radio" says nothing about the station.
        if (station.coreWords.isEmpty() || logo.coreWords.isEmpty()) return 0;
        double score = (station.genericWords.equals(logo.genericWords) ? 1 : 0.95)
                * similarity(station.core, logo.core);
        double abbreviated = abbreviation(station, logo);
        score = Math.max(score, abbreviated);
        // A qualifier may identify a different service. Keep partial names available
        // for review, but do not preselect a parent station for a missing variant.
        boolean containsLogo = logo.core.length() >= 2 && station.coreWords.containsAll(logo.coreWords);
        boolean containsStation = station.core.length() >= 2 && logo.coreWords.containsAll(station.coreWords);
        if (containsLogo && containsStation && station.coreWords.size() == logo.coreWords.size()) {
            score = Math.max(score, 0.88); // Reordered words, e.g. "P1 SR" and "SR P1".
        } else if (containsLogo || containsStation
                || station.compact.length() >= 2 && logo.words.containsAll(station.words)) {
            // Aligned abbreviations such as "R Italia" for "Radio Italia" retain their score.
            score = Math.max(containsLogo ? 0.84 : 0.8, abbreviated);
        }
        if (score < SUGGEST && shortForm(station, logo)) return 0.8;
        if (station.numbers.isEmpty() != logo.numbers.isEmpty()) return Math.min(score, 0.8);
        return score;
    }

    /** Offer initials and compressed RDS words for review only. */
    private static boolean shortForm(Name station, Name logo) {
        if (station.compact.length() < 3 || station.compact.length() > 8) return false;
        if (station.compact.equals(logo.initials)) return true;
        // A network name can precede a local service, as in "Radio W" and "ORF Radio Wien".
        if (station.words.size() >= 2 && station.words.size() < logo.words.size()) {
            int offset = logo.words.size() - station.words.size();
            boolean aligned = true;
            for (int i = 0; i < station.words.size(); i++) {
                if (!logo.words.get(offset + i).startsWith(station.words.get(i))) aligned = false;
            }
            if (aligned) return true;
        }
        // "Grt Hits" for "Greatest Hits Radio". Require a complete second word.
        if (station.coreWords.size() != 2 || logo.coreWords.size() != 2
                || !station.coreWords.get(1).equals(logo.coreWords.get(1))) return false;
        String cut = station.coreWords.get(0), full = logo.coreWords.get(0);
        if (cut.length() < 3 || cut.length() >= full.length() || cut.charAt(0) != full.charAt(0)) return false;
        int pos = 1;
        for (int i = 1; i < cut.length(); i++) {
            pos = full.indexOf(cut.charAt(i), pos);
            if (pos < 0) return false;
            pos++;
        }
        return true;
    }

    /**
     * "FR INTER" for "France Inter": every word starts the word in the same place.
     * Complete words count for more, so "France International" ranks lower.
     */
    private static double abbreviation(Name station, Name logo) {
        if (station.compact.length() < 4 || station.words.size() != logo.words.size()) return 0;
        boolean complete = false;
        for (int i = 0; i < station.words.size(); i++) {
            String word = station.words.get(i);
            if (!logo.words.get(i).startsWith(word)) return 0;
            if (logo.words.get(i).equals(word) && !GENERIC.contains(word)) {
                if (i == station.words.size() - 1) return 0.98;
                complete = true;
            }
        }
        if (complete) return 0.92;
        return station.core.length() < 4 ? 0.8 : 0.86;
    }

    private static double similarity(String a, String b) {
        int longest = Math.max(a.length(), b.length());
        // The length difference alone already rules most of the index out.
        if (Math.min(a.length(), b.length()) < SUGGEST * longest) return 0;
        return 1 - levenshtein(a, b) / (double) longest;
    }

    static int levenshtein(String a, String b) {
        int[] previous = new int[b.length() + 1];
        int[] current = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) previous[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            current[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int replaced = previous[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1);
                current[j] = Math.min(replaced, Math.min(previous[j], current[j - 1]) + 1);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[b.length()];
    }

    /** A name reduced to lowercase words without accents or punctuation. */
    private static final class Name {
        final List<String> words = new ArrayList<>();
        /** Without "Radio", "FM" or "AM". */
        final List<String> coreWords = new ArrayList<>();
        final List<String> genericWords = new ArrayList<>();
        final List<String> numbers = new ArrayList<>();
        final String compact, core, initials;
        final boolean plus;

        Name(String text) {
            String plain = DIACRITICS.matcher(Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFKD))
                    .replaceAll("").toLowerCase(Locale.ROOT)
                    .replace("ß", "ss").replace("æ", "ae").replace("œ", "oe").replace('ø', 'o')
                    .replace('ł', 'l').replace('đ', 'd').replace('ı', 'i');
            plus = plain.indexOf('+') >= 0;
            StringBuilder firstLetters = new StringBuilder();
            for (String word : NON_WORD.split(plain)) {
                if (word.isEmpty()) continue;
                firstLetters.appendCodePoint(word.codePointAt(0));
                words.add(word);
                if (GENERIC.contains(word)) genericWords.add(word);
                else coreWords.add(word);
            }
            for (String number : NON_DIGIT.split(plain)) {
                if (!number.isEmpty()) numbers.add(number);
            }
            initials = firstLetters.toString();
            compact = String.join("", words);
            core = String.join("", coreWords);
        }
    }
}
