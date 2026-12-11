package com.example.ranker.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class InterestProfileTest {

    @Test
    void theStartingProfileIsEmpty() {
        assertThat(InterestProfile.empty().keywords()).isEmpty();
    }

    @Test
    void keepsValidKeywordsAndWeightsInTheGivenOrder() {
        Map<String, Double> keywords = new LinkedHashMap<>();
        keywords.put("genomics", 3.0);
        keywords.put("transformer", 1.0);

        InterestProfile profile = InterestProfile.of(keywords);

        assertThat(profile.keywords()).containsExactly(entry("genomics", 3.0), entry("transformer", 1.0));
    }

    @Test
    void trimsAndLowerCasesKeywords() {
        InterestProfile profile = InterestProfile.of(Map.of("  Deep Learning ", 2.0));

        assertThat(profile.keywords()).containsExactly(entry("deep learning", 2.0));
    }

    @Test
    void acceptsLettersDigitsSpacesAndHyphens() {
        InterestProfile profile = InterestProfile.of(Map.of("gpt-4 fine-tuning", 1.0, "réseau", 1.0));

        assertThat(profile.keywords()).containsOnlyKeys("gpt-4 fine-tuning", "réseau");
    }

    @Test
    void acceptsTheWeightLimits() {
        InterestProfile profile = InterestProfile.of(Map.of("low", 0.001, "high", 10.0));

        assertThat(profile.keywords()).containsOnly(entry("low", 0.001), entry("high", 10.0));
    }

    @Test
    void acceptsTwentyKeywordsAndAFortyCharacterKeyword() {
        Map<String, Double> keywords = new HashMap<>();
        for (int i = 1; i <= 19; i++) {
            keywords.put("keyword" + i, 1.0);
        }
        keywords.put("a".repeat(40), 1.0);

        assertThat(InterestProfile.of(keywords).keywords()).hasSize(20);
    }

    @Test
    void ofRejectsAProfileWithNoKeywords() {
        assertThatThrownBy(() -> InterestProfile.of(Map.of()))
                .isInstanceOf(InvalidProfileException.class)
                .hasMessage("A profile needs at least 1 keyword");
    }

    @Test
    void rejectsAMissingKeywordsObject() {
        assertThatThrownBy(() -> InterestProfile.of(null))
                .isInstanceOf(InvalidProfileException.class)
                .hasMessage("A profile needs a keywords object");
    }

    @Test
    void rejectsMoreThanTwentyKeywords() {
        Map<String, Double> keywords = new HashMap<>();
        for (int i = 1; i <= 21; i++) {
            keywords.put("keyword" + i, 1.0);
        }

        assertThatThrownBy(() -> InterestProfile.of(keywords))
                .isInstanceOf(InvalidProfileException.class)
                .hasMessage("A profile has at most 20 keywords, but this one has 21");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "-", "- -", "c++", "deep_learning", "tab\there", "line\nbreak"})
    void rejectsAKeywordThatBreaksTheRules(String keyword) {
        assertThatThrownBy(() -> InterestProfile.of(Map.of(keyword, 1.0)))
                .isInstanceOf(InvalidProfileException.class)
                .hasMessageEndingWith("must be 1 to 40 letters, digits, spaces or hyphens, with at least one letter or digit");
    }

    @Test
    void rejectsAKeywordLongerThanFortyCharacters() {
        assertThatThrownBy(() -> InterestProfile.of(Map.of("a".repeat(41), 1.0)))
                .isInstanceOf(InvalidProfileException.class);
    }

    @Test
    void rejectsAMissingKeyword() {
        Map<String, Double> keywords = new HashMap<>();
        keywords.put(null, 1.0);

        assertThatThrownBy(() -> InterestProfile.of(keywords))
                .isInstanceOf(InvalidProfileException.class)
                .hasMessageStartingWith("Keyword ''");
    }

    @Test
    void rejectsKeywordsThatAreEqualAfterNormalising() {
        Map<String, Double> keywords = new LinkedHashMap<>();
        keywords.put("AI", 1.0);
        keywords.put(" ai ", 2.0);

        assertThatThrownBy(() -> InterestProfile.of(keywords))
                .isInstanceOf(InvalidProfileException.class)
                .hasMessage("Keyword 'ai' appears more than once");
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.0, -1.0, 10.001, Double.NaN, Double.POSITIVE_INFINITY})
    void rejectsAWeightOutsideTheRange(double weight) {
        assertThatThrownBy(() -> InterestProfile.of(Map.of("genomics", weight)))
                .isInstanceOf(InvalidProfileException.class)
                .hasMessage("The weight of 'genomics' must be greater than 0 and at most 10, but was " + weight);
    }

    @Test
    void rejectsAMissingWeight() {
        Map<String, Double> keywords = new HashMap<>();
        keywords.put("genomics", null);

        assertThatThrownBy(() -> InterestProfile.of(keywords))
                .isInstanceOf(InvalidProfileException.class)
                .hasMessage("The weight of 'genomics' must be greater than 0 and at most 10, but was null");
    }

    @Test
    void theConstructorAppliesTheSameRulesExceptTheMinimumCount() {
        assertThat(new InterestProfile(Map.of()).keywords()).isEmpty();
        assertThat(new InterestProfile(Map.of(" AI ", 1.0)).keywords()).containsOnlyKeys("ai");
        assertThatThrownBy(() -> new InterestProfile(Map.of("ai", 0.0)))
                .isInstanceOf(InvalidProfileException.class);
    }

    @Test
    void copiesTheKeywordsSoLaterChangesDoNotLeakIn() {
        Map<String, Double> keywords = new HashMap<>(Map.of("genomics", 1.0));
        InterestProfile profile = InterestProfile.of(keywords);

        keywords.put("transformer", 1.0);

        assertThat(profile.keywords()).containsOnlyKeys("genomics");
    }

    @Test
    void theKeywordsCannotBeChanged() {
        InterestProfile profile = InterestProfile.of(Map.of("genomics", 1.0));

        assertThatThrownBy(() -> profile.keywords().put("transformer", 1.0))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void profilesWithTheSameKeywordsAreEqual() {
        assertThat(InterestProfile.of(Map.of("GENOMICS", 1.0)))
                .isEqualTo(InterestProfile.of(Map.of("genomics", 1.0)));
    }
}
