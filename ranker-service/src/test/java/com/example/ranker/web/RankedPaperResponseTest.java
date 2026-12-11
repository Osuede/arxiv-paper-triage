package com.example.ranker.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.example.ranker.domain.Paper;
import com.example.ranker.domain.RankedPaper;

class RankedPaperResponseTest {

    @Test
    void copiesThePaperFieldsAndTheScore() {
        Instant publishedAt = Instant.parse("2026-12-10T18:00:00Z");
        Paper paper = new Paper("2612.01234", "Title", "We study ...", List.of("A. Researcher", "B. Scientist"),
                "cs.LG", publishedAt, "http://arxiv.org/abs/2612.01234v1");

        RankedPaperResponse response = RankedPaperResponse.from(new RankedPaper(paper, 0.75));

        assertThat(response).isEqualTo(new RankedPaperResponse("2612.01234", "Title",
                List.of("A. Researcher", "B. Scientist"), "cs.LG", publishedAt, "http://arxiv.org/abs/2612.01234v1", 0.75));
    }

    @Test
    void hasNoAbstract() {
        assertThat(Arrays.stream(RankedPaperResponse.class.getRecordComponents()).map(c -> c.getName()))
                .containsExactly("paperId", "title", "authors", "category", "publishedAt", "link", "score");
    }
}
