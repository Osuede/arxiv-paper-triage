package com.example.ranker.domain;

import static com.example.ranker.domain.TestPapers.paper;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class KeywordScorerTest {

    private final KeywordScorer scorer = new KeywordScorer();

    @Test
    void scoresTheShareOfMatchedWeightAsInAc8() {
        InterestProfile profile = profile("genomics", 3.0, "transformer", 1.0);

        assertThat(score("Genomics of maize", "We study yields.", profile)).isEqualTo(0.75);
        assertThat(score("A transformer for genomics", "We study yields.", profile)).isEqualTo(1.0);
        assertThat(score("Protein folding", "We study shapes.", profile)).isEqualTo(0.0);
    }

    @Test
    void findsAKeywordInTheAbstractAlone() {
        assertThat(score("A title", "We use genomics here.", profile("genomics", 1.0))).isEqualTo(1.0);
    }

    @ParameterizedTest
    @ValueSource(strings = {"metagenomics study", "genomicsx study", "genomics2 study", "studying génomics"})
    void doesNotMatchPartOfALongerWord(String title) {
        assertThat(score(title, "", profile("genomics", 1.0))).isEqualTo(0.0);
    }

    @ParameterizedTest
    @ValueSource(strings = {"GENOMICS", "(genomics),", "genomics-based models", "the genomics."})
    void matchesAWholeWordIgnoringCaseAndPunctuation(String title) {
        assertThat(score(title, "", profile("genomics", 1.0))).isEqualTo(1.0);
    }

    @Test
    void matchesAPhraseAcrossLineBreaksAndRunsOfSpaces() {
        InterestProfile profile = profile("deep learning", 1.0);

        assertThat(score("Title", "Advances in deep\n    learning for vision", profile)).isEqualTo(1.0);
        assertThat(score("Deep\tLearning at scale", "", profile)).isEqualTo(1.0);
    }

    @Test
    void collapsesSpacesInsideTheKeywordToo() {
        assertThat(score("Deep learning at scale", "", profile("deep   learning", 1.0))).isEqualTo(1.0);
    }

    @Test
    void doesNotJoinTheTitleAndTheAbstractIntoOnePhrase() {
        assertThat(score("Advances in deep", "learning for vision", profile("deep learning", 1.0))).isEqualTo(0.0);
    }

    @Test
    void matchesDigitsAndHyphensExactly() {
        InterestProfile profile = profile("gpt-4", 1.0);

        assertThat(score("Evaluating GPT-4 on maths", "", profile)).isEqualTo(1.0);
        assertThat(score("Evaluating GPT-40 on maths", "", profile)).isEqualTo(0.0);
    }

    @Test
    void scoresZeroAgainstTheEmptyProfile() {
        assertThat(score("Genomics", "Genomics", InterestProfile.empty())).isEqualTo(0.0);
    }

    @Test
    void treatsAMissingTitleOrAbstractAsEmpty() {
        InterestProfile profile = profile("genomics", 1.0);

        assertThat(score(null, "genomics", profile)).isEqualTo(1.0);
        assertThat(score("genomics", null, profile)).isEqualTo(1.0);
        assertThat(score(null, null, profile)).isEqualTo(0.0);
    }

    @Test
    void doesNotUseTheCorpus() {
        Paper paper = paper("2612.00001", "Genomics", "");
        InterestProfile profile = profile("genomics", 3.0, "transformer", 1.0);

        double alone = scorer.score(paper, profile, List.of());
        double withCorpus = scorer.score(paper, profile, List.of(paper("2612.00002", "Transformer", "")));

        assertThat(withCorpus).isEqualTo(alone).isEqualTo(0.75);
    }

    private double score(String title, String summary, InterestProfile profile) {
        return scorer.score(paper("2612.00001", title, summary), profile, List.of());
    }

    static InterestProfile profile(Object... keywordsAndWeights) {
        Map<String, Double> keywords = new LinkedHashMap<>();
        for (int i = 0; i < keywordsAndWeights.length; i += 2) {
            keywords.put((String) keywordsAndWeights[i], (Double) keywordsAndWeights[i + 1]);
        }
        return InterestProfile.of(keywords);
    }
}
