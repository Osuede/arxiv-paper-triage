package com.example.ranker.web;

import java.time.Instant;
import java.util.List;

import com.example.ranker.domain.Paper;
import com.example.ranker.domain.RankedPaper;

/** One ranked paper as the REST API shows it (spec section 7). It has no abstract. */
public record RankedPaperResponse(
        String paperId,
        String title,
        List<String> authors,
        String category,
        Instant publishedAt,
        String link,
        double score) {

    public static RankedPaperResponse from(RankedPaper ranked) {
        Paper paper = ranked.paper();
        return new RankedPaperResponse(paper.paperId(), paper.title(), paper.authors(), paper.category(),
                paper.publishedAt(), paper.link(), ranked.score());
    }
}
