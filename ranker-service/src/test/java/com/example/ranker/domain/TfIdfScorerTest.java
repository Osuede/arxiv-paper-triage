package com.example.ranker.domain;

import static com.example.ranker.domain.KeywordScorerTest.profile;
import static com.example.ranker.domain.TestPapers.paper;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;

import org.junit.jupiter.api.Test;

class TfIdfScorerTest {

    private static final double EPSILON = 1e-12;

    private final TfIdfScorer scorer = new TfIdfScorer();

    private final Paper genomicsData = paper("2612.00001", "Genomics data", "");
    private final Paper proteinFolding = paper("2612.00002", "Protein folding", "");

    @Test
    void scoresTheCosineOfThePaperAndProfileVectors() {
        // N = 2; "genomics" and "data" each appear in one paper, so they get the same idf.
        // Paper vector (idf, idf), profile vector (1, 0): cosine = 1 / sqrt(2).
        double score = scorer.score(genomicsData, profile("genomics", 1.0), List.of(proteinFolding));

        assertThat(score).isCloseTo(1 / Math.sqrt(2), within(EPSILON));
    }

    @Test
    void weighsAWordThatIsInEveryPaperLess() {
        // N = 2; "data" is in both papers (idf 1), "genomics" only in one (idf ln(1.5) + 1).
        Paper dataAnalysis = paper("2612.00003", "Data analysis", "");
        double idfGenomics = Math.log(1.5) + 1;
        double expected = (idfGenomics + 1) / (Math.sqrt(idfGenomics * idfGenomics + 1) * Math.sqrt(2));

        double score = scorer.score(genomicsData, profile("genomics", 1.0, "data", 1.0), List.of(dataAnalysis));

        assertThat(score).isCloseTo(expected, within(EPSILON));
    }

    @Test
    void countsHowOftenAWordAppears() {
        // Paper vector (2 idf, idf) for "genomics" and "data": cosine = 2 / sqrt(5).
        Paper paper = paper("2612.00001", "Genomics", "Genomics data");

        double score = scorer.score(paper, profile("genomics", 1.0), List.of(proteinFolding));

        assertThat(score).isCloseTo(2 / Math.sqrt(5), within(EPSILON));
    }

    @Test
    void sumsTheWeightsOfAWordSharedByKeywords() {
        // Profile vector: deep = 2, learning = 2 + 1 = 3. Paper vector (1, 1) since N = 1.
        // Cosine = (2 + 3) / (sqrt(2) * sqrt(13)) = 5 / sqrt(26).
        Paper paper = paper("2612.00001", "Deep learning", "");

        double score = scorer.score(paper, profile("deep learning", 2.0, "learning", 1.0), List.of());

        assertThat(score).isCloseTo(5 / Math.sqrt(26), within(EPSILON));
    }

    @Test
    void countsThePaperOnceWhenTheCorpusAlreadyHoldsIt() {
        InterestProfile profile = profile("genomics", 1.0);

        double notStored = scorer.score(genomicsData, profile, List.of(proteinFolding));
        double stored = scorer.score(genomicsData, profile, List.of(genomicsData, proteinFolding));

        assertThat(stored).isEqualTo(notStored);
    }

    @Test
    void scoresOneWhenThePaperIsExactlyTheProfile() {
        Paper paper = paper("2612.00001", "Genomics", "");

        assertThat(scorer.score(paper, profile("genomics", 5.0), List.of())).isCloseTo(1.0, within(EPSILON));
    }

    @Test
    void splitsWordsAtEveryCharacterOtherThanLettersAToZAndDigits() {
        Paper paper = paper("2612.00001", "Gene-expression", "");

        assertThat(scorer.score(paper, profile("gene expression", 1.0), List.of())).isCloseTo(1.0, within(EPSILON));
    }

    @Test
    void keepsTheLastTitleWordApartFromTheFirstAbstractWord() {
        Paper paper = paper("2612.00001", "Genomics", "data");

        assertThat(scorer.score(paper, profile("genomicsdata", 1.0), List.of())).isEqualTo(0.0);
    }

    @Test
    void scoresZeroWhenNoWordIsShared() {
        assertThat(scorer.score(proteinFolding, profile("genomics", 1.0), List.of(genomicsData))).isEqualTo(0.0);
    }

    @Test
    void scoresZeroAgainstTheEmptyProfile() {
        assertThat(scorer.score(genomicsData, InterestProfile.empty(), List.of())).isEqualTo(0.0);
    }

    @Test
    void scoresZeroForAPaperWithoutWords() {
        Paper noWords = paper("2612.00001", "!!!", null);

        assertThat(scorer.score(noWords, profile("genomics", 1.0), List.of(genomicsData))).isEqualTo(0.0);
    }
}
