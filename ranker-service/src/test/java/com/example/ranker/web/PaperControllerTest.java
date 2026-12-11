package com.example.ranker.web;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.example.ranker.application.RankingService;
import com.example.ranker.domain.InvalidQueryException;
import com.example.ranker.domain.Paper;
import com.example.ranker.domain.PaperNotFoundException;
import com.example.ranker.domain.RankedPaper;

/** The controller in Spring MVC only, with RankingService replaced by a mock. */
@WebMvcTest(PaperController.class)
class PaperControllerTest {

    private static final RankedPaper PAPER = new RankedPaper(new Paper("2612.01234", "Title", "We study ...",
            List.of("A. Researcher"), "cs.LG", Instant.parse("2026-12-10T18:00:00Z"),
            "http://arxiv.org/abs/2612.01234v1"), 0.75);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private RankingService rankingService;

    @Test
    void listsWithTheDefaultFilters() throws Exception {
        when(rankingService.list(null, 0.0, 20)).thenReturn(List.of(PAPER));

        mvc.perform(get("/api/papers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].paperId").value("2612.01234"))
                .andExpect(jsonPath("$[0].title").value("Title"))
                .andExpect(jsonPath("$[0].authors[0]").value("A. Researcher"))
                .andExpect(jsonPath("$[0].category").value("cs.LG"))
                .andExpect(jsonPath("$[0].publishedAt").value("2026-12-10T18:00:00Z"))
                .andExpect(jsonPath("$[0].link").value("http://arxiv.org/abs/2612.01234v1"))
                .andExpect(jsonPath("$[0].score").value(0.75))
                .andExpect(jsonPath("$[0].summary").doesNotExist());
    }

    @Test
    void passesTheFiltersOn() throws Exception {
        when(rankingService.list("stat.ML", 0.5, 3)).thenReturn(List.of());

        mvc.perform(get("/api/papers").param("category", "stat.ML").param("minScore", "0.5").param("limit", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        verify(rankingService).list("stat.ML", 0.5, 3);
    }

    @Test
    void aFilterOutOfRangeIs400InvalidQuery() throws Exception {
        when(rankingService.list(null, 0.0, 0))
                .thenThrow(new InvalidQueryException("limit must be from 1 to 100, but was 0"));

        mvc.perform(get("/api/papers").param("limit", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_QUERY"))
                .andExpect(jsonPath("$.message").value("limit must be from 1 to 100, but was 0"));
    }

    @Test
    void aFilterThatIsNotANumberNeverReachesTheService() throws Exception {
        mvc.perform(get("/api/papers").param("minScore", "high"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_QUERY"))
                .andExpect(jsonPath("$.message").value("minScore must be a number from 0 to 1, but was 'high'"));
        mvc.perform(get("/api/papers").param("limit", "2.5"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_QUERY"))
                .andExpect(jsonPath("$.message").value("limit must be a whole number from 1 to 100, but was '2.5'"));

        verifyNoInteractions(rankingService);
    }

    @Test
    void getsOnePaperByIdKeepingTheDot() throws Exception {
        when(rankingService.get("2612.01234")).thenReturn(PAPER);

        mvc.perform(get("/api/papers/2612.01234"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paperId").value("2612.01234"))
                .andExpect(jsonPath("$.score").value(0.75));
    }

    @Test
    void anUnknownIdIs404PaperNotFound() throws Exception {
        when(rankingService.get("nope")).thenThrow(new PaperNotFoundException("nope"));

        mvc.perform(get("/api/papers/nope"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PAPER_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("No paper with id 'nope' is stored"));
    }
}
