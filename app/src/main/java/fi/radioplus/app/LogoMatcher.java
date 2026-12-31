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
    private static final double LEAD = 0.05;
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
                String rememberedUrl, boolean skipped) {
            this.station = station;
            this.matches = matches;
            this.hasLogo = hasLogo;
            LogoIndex.Logo remembered = null;
            for (Match match : matches) {
                if (match.logo.url.equals(rememberedUrl)) remembered = match.logo;
            }
            current = hasLogo ? remembered : null;
            // Never replace artwork the user already has without being asked.
            if (hasLogo || matches.isEmpty() || skipped) return;
            chosen = remembered != null ? remembered : confident(matches);
            undecided = chosen == null;
        }

        LogoIndex.Logo shown() { return chosen != null ? chosen : current; }

        void select(LogoIndex.Logo picked) {
            chosen = picked == current ? null : picked;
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

    private final List<Entry> entries;

    LogoMatcher(Collection<LogoIndex.Logo> logos) {
        // Two repositories can list the same image.
        Map<String, Entry> unique = new LinkedHashMap<>();
        for (LogoIndex.Logo logo : logos) {
            if (!unique.containsKey(logo.url)) unique.put(logo.url, new Entry(logo));
        }
        entries = new ArrayList<>(unique.values());
    }

    /** Best match first; logos with equal scores keep their repository order. */
    List<Match> match(String stationName) {
        Name station = new Name(stationName);
        ArrayList<Match> matches = new ArrayList<>();
        if (station.compact.isEmpty()) return matches;
        for (Entry entry : entries) {
            double best = 0;
            for (Name name : entry.names) best = Math.max(best, score(station, name));
            if (best >= SUGGEST) matches.add(new Match(entry.logo, best));
        }
        Collections.sort(matches, (a, b) -> Double.compare(b.score, a.score));
        return matches;
    }

    /** The logo to select in advance, or null when the user has to decide. */
    static LogoIndex.Logo confident(List<Match> matches) {
        if (matches.isEmpty() || matches.get(0).score < CONFIDENT) return null;
        if (matches.size() > 1 && matches.get(0).score - matches.get(1).score < LEAD) return null;
        return matches.get(0).logo;
    }

    static double score(String station, String logo) {
        return score(new Name(station), new Name(logo));
    }

    private static double score(Name station, Name logo) {
        if (station.compact.isEmpty() || logo.compact.isEmpty()) return 0;
        if (station.compact.equals(logo.compact)) return 1;
        // "Radio 1" and "Radio 2" are one edit apart but never the same station.
        if (!station.numbers.isEmpty() && !logo.numbers.isEmpty()
                && !station.numbers.equals(logo.numbers)) return 0;
        // Sharing only the word "Radio" says nothing about the station.
        if (station.coreWords.isEmpty() || logo.coreWords.isEmpty()) return 0;
        double score = (station.genericWords.equals(logo.genericWords) ? 1 : 0.95)
                * similarity(station.core, logo.core);
        score = Math.max(score, abbreviation(station, logo));
        // "NRJ PARIS" is probably NRJ, while "Nova" may not be Nova Classics.
        if (logo.core.length() >= 2 && station.words.containsAll(logo.coreWords)) {
            score = Math.max(score, 0.88);
        } else if (station.compact.length() >= 2 && logo.words.containsAll(station.words)
                || station.core.length() >= 2 && logo.words.containsAll(station.coreWords)) {
            score = Math.max(score, 0.8);
        }
        return station.numbers.isEmpty() == logo.numbers.isEmpty() ? score : 0.93 * score;
    }

    /**
     * "FR INTER" for "France Inter": every word starts the word in the same place.
     * Complete words count for more, so "France International" ranks lower.
     */
    private static double abbreviation(Name station, Name logo) {
        if (station.compact.length() < 4 || station.words.size() != logo.words.size()) return 0;
        int complete = 0;
        for (int i = 0; i < station.words.size(); i++) {
            String word = station.words.get(i);
            if (!logo.words.get(i).startsWith(word)) return 0;
            if (logo.words.get(i).equals(word) && !GENERIC.contains(word)) complete++;
        }
        return 0.86 + 0.12 * complete / station.coreWords.size();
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
        final String compact, core;

        Name(String text) {
            String plain = DIACRITICS.matcher(Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFKD))
                    .replaceAll("").toLowerCase(Locale.ROOT)
                    .replace("ß", "ss").replace("æ", "ae").replace("œ", "oe").replace('ø', 'o')
                    .replace('ł', 'l').replace('đ', 'd').replace('ı', 'i');
            for (String word : NON_WORD.split(plain)) {
                if (word.isEmpty()) continue;
                words.add(word);
                if (GENERIC.contains(word)) genericWords.add(word);
                else coreWords.add(word);
            }
            for (String number : NON_DIGIT.split(plain)) {
                if (!number.isEmpty()) numbers.add(number);
            }
            compact = String.join("", words);
            core = String.join("", coreWords);
        }
    }
}
