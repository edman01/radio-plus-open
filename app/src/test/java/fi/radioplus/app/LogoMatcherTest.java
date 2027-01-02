package fi.radioplus.app;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

public final class LogoMatcherTest {
    private static LogoIndex.Logo logo(String url, String... names) {
        return new LogoIndex.Logo("https://example.org/" + url, Arrays.asList(names), "Test", "test-id");
    }

    private static List<LogoMatcher.Match> match(String station, String... logos) {
        List<LogoIndex.Logo> index = new ArrayList<>();
        for (String name : logos) index.add(logo(name.replace(' ', '-'), name));
        return new LogoMatcher(index).match(station);
    }

    private static String selected(String station, String... logos) {
        LogoIndex.Logo logo = LogoMatcher.confident(match(station, logos));
        return logo == null ? null : logo.name();
    }

    @Test public void levenshteinCountsEdits() {
        assertEquals(3, LogoMatcher.levenshtein("kitten", "sitting"));
        assertEquals(4, LogoMatcher.levenshtein("", "nova"));
        assertEquals(0, LogoMatcher.levenshtein("nova", "nova"));
    }

    @Test public void caseAccentsAndPunctuationDoNotMatter() {
        assertEquals(1, LogoMatcher.score("RTL2", "RTL 2"), 0);
        assertEquals(1, LogoMatcher.score("CHERIE FM", "Chérie FM"), 0);
        assertEquals(1, LogoMatcher.score("RADIO LODZ", "Radio Łódź"), 0);
        assertEquals(1, LogoMatcher.score("Радио Маяк", "радио маяк"), 0);
    }

    @Test public void shortRdsNamesFindTheFullStation() {
        String[] logos = {"France Inter", "France Info", "France Musique", "Radio Nova", "Suomipop Gold", "Radio Suomipop"};
        assertEquals("France Inter", selected("FR INTER", logos));
        assertEquals("France Musique", selected("FR MUSIQ", logos));
        assertEquals("Radio Nova", selected("NOVA", logos));
        assertEquals("Radio Suomipop", selected("SUOMIPOP", logos));
        assertNull("A qualifier needs review", selected("NRJ PARIS", "NRJ", "Nostalgie"));
        assertEquals("NRJ", match("NRJ PARIS", "NRJ", "Nostalgie").get(0).logo.name());
        assertEquals("Nostalgie", selected("NOSTALGI", "NRJ", "Nostalgie"));
    }

    @Test public void completeWordsOutrankPartialOnes() {
        assertEquals("France Inter", selected("FR INTER", "France International", "France Inter"));
        assertEquals("France Inter", selected("F INTER", "France International", "France Inter"));
        assertNull("Both words are cut", selected("FR INT", "France International", "France Inter"));
        assertEquals("Radio is not evidence", "M Radio", selected("M RADIO", "Max Radio", "M Radio"));
    }

    @Test public void everyLocalStationIsOffered() {
        String[] logos = new String[40];
        for (int i = 0; i < logos.length; i++) logos[i] = "ici " + (char) ('a' + i / 26) + (char) ('a' + i % 26) + "ville";
        assertEquals(40, match("ICI", logos).size());
        assertNull(selected("ICI", logos));
    }

    @Test public void differentNumbersAreNeverTheSameStation() {
        assertTrue(match("Yle Radio 1", "Yle Radio 2").isEmpty());
        assertTrue(match("Radio 1", "Radio 10").isEmpty());
        assertTrue(match("P1", "P2", "P3").isEmpty());
        assertEquals("BBC Radio 1", selected("BBC Radio 1", "BBC Radio 1", "BBC Radio 1 Xtra", "BBC Radio 2"));
        assertNull("A missing number needs a decision", selected("BBC Radio", "BBC Radio 1"));
    }

    @Test public void equallyGoodLogosAreLeftToTheUser() {
        List<LogoMatcher.Match> cut = match("FRANCE I", "France Inter", "France Info", "Skyrock");
        assertEquals(2, cut.size());
        assertNull(LogoMatcher.confident(cut));

        List<LogoMatcher.Match> repositories = new LogoMatcher(Arrays.asList(
                logo("a/nrj.png", "NRJ"), logo("b/nrj.png", "NRJ"))).match("NRJ");
        assertEquals(2, repositories.size());
        assertEquals("https://example.org/a/nrj.png", repositories.get(0).logo.url);
        assertNull(LogoMatcher.confident(repositories));
    }

    @Test public void looseMatchesAreOfferedButNotSelected() {
        List<LogoMatcher.Match> matches = match("Nova", "Nova Classic Hits");
        assertEquals(1, matches.size());
        assertNull(LogoMatcher.confident(matches));
    }

    @Test public void unrelatedAndUnnamedStationsHaveNoMatch() {
        assertTrue(match("Skyrock", "France Inter", "NRJ", "Radio Nova").isEmpty());
        assertTrue(match("", "NRJ").isEmpty());
        assertTrue(match(null, "NRJ").isEmpty());
        assertTrue(match("---", "NRJ").isEmpty());
    }

    @Test public void sharingTheWordRadioIsNotAMatch() {
        assertTrue(match("Radio Rock", "Radio Suomi", "Radio Nova").isEmpty());
        assertTrue(match("Radio", "Radio Suomi", "FM Radio").isEmpty());
        assertTrue(match("Radio 1", "Radio X").isEmpty());
        assertEquals("Only the generic word differs", "Radio Nova", selected("Nova FM", "Radio Nova"));
        assertEquals("Exact generic word outranks a different one",
                "Radio Nova", selected("Radio Nova", "Nova FM", "Radio Nova"));
    }

    @Test public void veryShortNamesStillMatch() {
        assertEquals("P4", selected("P4 Radio", "P3", "P4"));
        assertEquals(1, match("P4", "P4 Norge", "P5 Hits").size());
        assertEquals(1, match("RADIO 1", "BBC Radio 1", "BBC Radio 2").size());
    }

    @Test public void smallTyposAreForgiven() {
        assertEquals("Skyrock", selected("Skyrok", "Skyrock", "NRJ"));
    }

    @Test public void aliasesCountAndTheSameImageIsListedOnce() {
        List<LogoMatcher.Match> matches = new LogoMatcher(Arrays.asList(
                logo("bleu.png", "ici", "France Bleu"), logo("bleu.png", "France Bleu"))).match("FRANCE BLEU");
        assertEquals(1, matches.size());
        assertEquals("ici", matches.get(0).logo.name());
        assertEquals(1, matches.get(0).score, 0);
    }

    @Test public void duplicateImageKeepsAliasesInEitherRepositoryOrder() {
        LogoIndex.Logo first = logo("shared.png", "Morning");
        LogoIndex.Logo second = logo("shared.png", "Daylight", "Sunrise");
        for (List<LogoIndex.Logo> sources : Arrays.asList(Arrays.asList(first, second), Arrays.asList(second, first))) {
            LogoMatcher matcher = new LogoMatcher(sources);
            for (String name : Arrays.asList("Morning", "Daylight", "Sunrise")) {
                List<LogoMatcher.Match> matches = matcher.match(name);
                assertEquals(1, matches.size());
                assertSame(name.equals("Morning") ? first : second, LogoMatcher.confident(matches));
            }
        }
    }

    @Test public void ambiguousStationNamesStayAvailableForReview() {
        assertNull(selected("ROCK", "Rock FM", "Rockklassiker"));
        assertNull(selected("RADIO-W", "Radio West"));
        assertEquals(2, match("RADIO-W", "Radio West", "ORF Radio Wien").size());
        assertNull(selected("Grt Hits", "Hits Radio", "Greatest Hits Radio"));
        assertEquals(2, match("Grt Hits", "Hits Radio", "Greatest Hits Radio").size());
        assertEquals(1, match("RMC", "Radio Monte Carlo").size());
        assertNull(selected("RMC", "Radio Monte Carlo"));
    }

    @Test public void variantsDoNotInheritTheParentLogo() {
        assertNull(selected("LOS40 CL", "LOS40"));
        assertNull(selected("LOS40 DC", "LOS40"));
        assertNull(selected("LOS40 UR", "LOS40"));
        assertNull(selected("COPE+", "COPE"));
        assertNull(selected("COPE", "COPE+"));
        assertEquals("COPE+", selected("COPE+", "COPE", "COPE+"));
        LogoMatcher withAlias = new LogoMatcher(Arrays.asList(
                logo("rock.png", "Rock FM"), logo("other.png", "Rockklassiker", "ROCK")));
        assertEquals("Rockklassiker", LogoMatcher.confident(withAlias.match("ROCK")).name());
    }

    @Test public void rowSelectionKeepsCurrentLogoAndRanksDecisionsFirst() {
        FavoriteStation nrj = new FavoriteStation(0, 99_500, "NRJ");
        List<LogoMatcher.Match> ties = new LogoMatcher(Arrays.asList(
                logo("a/nrj.png", "NRJ"), logo("b/nrj.png", "NRJ"))).match("NRJ");

        LogoMatcher.Row undecided = new LogoMatcher.Row(nrj, ties, false, null, false);
        assertTrue(undecided.undecided);
        assertEquals(0, undecided.rank());

        LogoMatcher.Row existing = new LogoMatcher.Row(nrj, ties, true, LogoIndex.urlId(ties.get(1).logo.url), false);
        assertFalse(existing.undecided);
        assertNull(existing.chosen);
        assertEquals(ties.get(1).logo, existing.shown());
        assertEquals(1, existing.rank());

        existing.select(ties.get(1).logo);
        assertSame("Explicitly selecting the same logo requests a refresh", existing.current, existing.chosen);
        existing.select(ties.get(0).logo);
        assertEquals(ties.get(0).logo, existing.chosen);
        existing.select(null);
        assertNull(existing.chosen);
        assertEquals(ties.get(1).logo, existing.shown());

        LogoMatcher.Row unmatched = new LogoMatcher.Row(nrj, Arrays.asList(), false, null, false);
        assertEquals(2, unmatched.rank());
    }
}
