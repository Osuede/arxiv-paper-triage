package com.example.ranker.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.example.ranker.application.RankingService;
import com.example.ranker.domain.InterestProfile;

/**
 * The controller in Spring MVC only. RankingService is a mock whose setProfile applies the real
 * profile rules, so both ways a profile can be rejected are covered.
 */
@WebMvcTest(ProfileController.class)
class ProfileControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private RankingService rankingService;

    @BeforeEach
    void setProfileAppliesTheRealRules() {
        when(rankingService.setProfile(any())).thenAnswer(call -> InterestProfile.of(call.getArgument(0)));
    }

    @Test
    void setsTheProfileAndAnswersWithTheNormalisedOne() throws Exception {
        mvc.perform(put("/api/profile").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keywords\": {\" Genomics \": 3, \"transformer\": 1}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keywords.genomics").value(3.0))
                .andExpect(jsonPath("$.keywords.transformer").value(1.0));

        verify(rankingService).setProfile(Map.of("genomics", 3.0, "transformer", 1.0));
    }

    @Test
    void aRuleBrokenWhileReadingIs400InvalidProfileWithTheRule() throws Exception {
        mvc.perform(put("/api/profile").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keywords\": {\"genomics\": 0}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PROFILE"))
                .andExpect(jsonPath("$.message")
                        .value("The weight of 'genomics' must be greater than 0 and at most 10, but was 0.0"));

        verifyNoInteractions(rankingService);
    }

    @Test
    void noKeywordsIs400InvalidProfile() throws Exception {
        mvc.perform(put("/api/profile").contentType(MediaType.APPLICATION_JSON).content("{\"keywords\": {}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PROFILE"))
                .andExpect(jsonPath("$.message").value("A profile needs at least 1 keyword"));
    }

    @Test
    void aBodyWithoutAKeywordsObjectIs400InvalidProfile() throws Exception {
        mvc.perform(put("/api/profile").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PROFILE"))
                .andExpect(jsonPath("$.message").value("A profile needs a keywords object"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"not json", "", "[1, 2]", "{\"keywords\": \"genomics\"}", "{\"keywords\": {\"genomics\": \"high\"}}"})
    void aBodyThatIsNotAProfileIs400InvalidProfile(String body) throws Exception {
        mvc.perform(put("/api/profile").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PROFILE"))
                .andExpect(jsonPath("$.message").value(ApiExceptionHandler.UNREADABLE_PROFILE));

        verifyNoInteractions(rankingService);
    }

    @Test
    void aBodyThatIsNotJsonContentIs415() throws Exception {
        mvc.perform(put("/api/profile").contentType(MediaType.TEXT_PLAIN).content("genomics=3"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"))
                // MockMvc sends a String body with its charset.
                .andExpect(jsonPath("$.message").value("Content type 'text/plain;charset=UTF-8' is not supported"));
    }

    @Test
    void getsTheCurrentProfile() throws Exception {
        when(rankingService.getProfile()).thenReturn(InterestProfile.of(Map.of("genomics", 3.0)));

        mvc.perform(get("/api/profile"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keywords.genomics").value(3.0));
    }

    @Test
    void theStartingProfileHasNoKeywords() throws Exception {
        when(rankingService.getProfile()).thenReturn(InterestProfile.empty());

        mvc.perform(get("/api/profile"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keywords").isEmpty());
    }
}
