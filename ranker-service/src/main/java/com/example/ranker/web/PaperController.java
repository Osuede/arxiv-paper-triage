package com.example.ranker.web;

import java.util.List;
import java.util.Objects;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.ranker.application.RankingService;
import com.example.ranker.domain.PaperQuery;

/**
 * REST entry point for UC-3 (spec section 7). It stays thin: PaperQuery checks the filters, the
 * RankingService facade does the work, and ApiExceptionHandler turns every failure into an ApiError.
 */
@RestController
public class PaperController {

    private final RankingService rankingService;

    public PaperController(RankingService rankingService) {
        this.rankingService = Objects.requireNonNull(rankingService, "rankingService");
    }

    @GetMapping("/api/papers")
    public List<RankedPaperResponse> list(@RequestParam(required = false) String category,
                                          @RequestParam(defaultValue = "" + PaperQuery.DEFAULT_MIN_SCORE) double minScore,
                                          @RequestParam(defaultValue = "" + PaperQuery.DEFAULT_LIMIT) int limit) {
        return rankingService.list(category, minScore, limit).stream().map(RankedPaperResponse::from).toList();
    }

    @GetMapping("/api/papers/{paperId}")
    public RankedPaperResponse get(@PathVariable String paperId) {
        return RankedPaperResponse.from(rankingService.get(paperId));
    }
}
