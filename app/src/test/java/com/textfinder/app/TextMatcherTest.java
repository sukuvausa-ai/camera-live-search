package com.textfinder.app;

import org.junit.Test;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

public class TextMatcherTest {
    @Test public void findsAllProductNamesIgnoringCase() {
        List<TextMatcher.Span> hits = TextMatcher.find(Arrays.asList("Tide", "Gain", "TIDE"), "tide");
        assertEquals(2, hits.size());
        assertEquals(0, hits.get(0).first);
        assertEquals(2, hits.get(1).first);
    }
    @Test public void nearProductSpellingMatchesWithoutUnrelatedWords() {
        List<TextMatcher.Span> hits = TextMatcher.find(Arrays.asList("Outside", "Tides", "Tidewater"), "tide");
        assertEquals(1, hits.size());
        assertEquals(1, hits.get(0).first);
        assertTrue(hits.get(0).similar);
    }
    @Test public void flightNumberIgnoresOcrSpacingAndHyphens() {
        for (List<String> words : Arrays.asList(Arrays.asList("AA", "123"), Arrays.asList("AA123"), Arrays.asList("AA-123"))) {
            List<TextMatcher.Span> hits = TextMatcher.find(words, "AA 123");
            assertEquals(1, hits.size());
            assertEquals(words.size() - 1, hits.get(0).last);
        }
    }
    @Test public void nearFlightNumbersDoNotMatch() {
        List<TextMatcher.Span> hits = TextMatcher.find(Arrays.asList("AA1234", "BA123", "AA", "1234"), "AA123");
        assertTrue(hits.isEmpty());
    }
    @Test public void combinesOnlyTheMatchingPhraseElements() {
        List<TextMatcher.Span> hits = TextMatcher.find(Arrays.asList("Buy", "Tide", "Free", "&", "Gentle", "today"), "Tide Free & Gentle");
        assertEquals(1, hits.size());
        assertEquals(1, hits.get(0).first);
        assertEquals(4, hits.get(0).last);
    }
    @Test public void blankAndPunctuationOnlyQueriesDoNotMatchEverything() {
        for (String query : Arrays.asList("", "  ", "---", "&&")) {
            assertTrue(TextMatcher.find(Arrays.asList("Tide", "123"), query).isEmpty());
        }
    }
    @Test public void accentsAndUnicodeAreNormalizedConsistently() {
        assertEquals("cafe123", TextMatcher.normalize("Café-123"));
        assertEquals(1, TextMatcher.find(Arrays.asList("CAFÉ"), "cafe").size());
    }
    @Test public void separatorsDoNotCreateDuplicateMatches() {
        List<TextMatcher.Span> hits = TextMatcher.find(Arrays.asList("(", "AA", "-", "123", ")"), "AA123");
        assertEquals(1, hits.size());
        assertEquals(1, hits.get(0).first);
        assertEquals(3, hits.get(0).last);
    }
    @Test public void sanDiegoMatchesWithAnySpacingOrPunctuation() {
        for (String query : Arrays.asList("San Diego", "sandiego", "SAN-DIEGO", " San  Diego ")) {
            for (List<String> words : Arrays.asList(Arrays.asList("San", "Diego"), Arrays.asList("sandiego"), Arrays.asList("SAN-DIEGO"))) {
                List<TextMatcher.Span> hits = TextMatcher.find(words, query);
                assertEquals(1, hits.size());
                assertFalse("Spacing changes are equivalent text", hits.get(0).similar);
            }
        }
    }
    @Test public void minorOcrErrorsMissingLettersAndSwappedLettersMatch() {
        List<TextMatcher.Span> hits = TextMatcher.find(Arrays.asList("Tlde", "Tdie", "Tde", "Tides"), "Tide");
        assertEquals(4, hits.size());
        for (TextMatcher.Span hit : hits) assertTrue(hit.similar);
    }
    @Test public void exactPhraseDoesNotAlsoCreateOverlappingApproximateBoxes() {
        List<TextMatcher.Span> hits = TextMatcher.find(Arrays.asList("A", "San", "Diego", "San", "Dlego"), "sandiego");
        assertEquals(2, hits.size());
        assertEquals(1, hits.get(0).first);
        assertEquals(2, hits.get(0).last);
        assertFalse(hits.get(0).similar);
        assertEquals(3, hits.get(1).first);
        assertTrue(hits.get(1).similar);
    }
    @Test public void veryShortQueriesRequireEquivalentText() {
        assertTrue(TextMatcher.find(Arrays.asList("LA", "AB", "BA"), "AA").isEmpty());
        assertFalse(TextMatcher.find(Arrays.asList("A-A"), "AA").get(0).similar);
    }
    @Test public void dissimilarCitiesDoNotMatch() {
        assertTrue(TextMatcher.find(Arrays.asList("San", "Jose", "Tokyo", "Dallas"), "San Diego").isEmpty());
    }
    @Test public void numericSearchAcceptsEveryRequestedSeparatorForm() {
        List<String> queries = Arrays.asList("1037", "10-37", "10 37", "1-037", "1 037");
        List<List<String>> forms = Arrays.asList(Arrays.asList("1037"), Arrays.asList("10-37"),
                Arrays.asList("10", "37"), Arrays.asList("1-037"), Arrays.asList("1", "037"),
                Arrays.asList("1", "-", "037"));
        for (String query : queries) for (List<String> form : forms) {
            List<TextMatcher.Span> hits = TextMatcher.find(form, query);
            assertEquals(query + " against " + form, 1, hits.size());
            assertEquals(0, hits.get(0).first);
            assertEquals(form.size() - 1, hits.get(0).last);
            assertFalse(hits.get(0).similar);
        }
    }
    @Test public void numericSearchRejectsReorderedChangedMissingAndExtraDigits() {
        for (String query : Arrays.asList("1037", "10-37", "10 37", "1-037", "1 037")) {
            for (String wrong : Arrays.asList("1307", "1038", "0137", "103", "11037", "10370", "1O37")) {
                assertTrue(query + " must not match " + wrong, TextMatcher.find(Arrays.asList(wrong), query).isEmpty());
            }
        }
    }
    @Test public void numericSearchRejectsWrongDigitsSplitAcrossOcrElements() {
        assertTrue(TextMatcher.find(Arrays.asList("13", "07"), "1037").isEmpty());
        assertTrue(TextMatcher.find(Arrays.asList("1", "307"), "1037").isEmpty());
        assertTrue(TextMatcher.find(Arrays.asList("10", "38"), "10 37").isEmpty());
    }
    @Test public void alphanumericIdentifiersKeepTheExactDigitSequence() {
        assertEquals(1, TextMatcher.find(Arrays.asList("AA", "10-37"), "AA1037").size());
        assertTrue(TextMatcher.find(Arrays.asList("AA1307", "AA1038", "AA10370", "BA1037"), "AA1037").isEmpty());
    }
}
