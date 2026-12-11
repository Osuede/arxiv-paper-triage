package com.example.ranker.web;

import java.util.Objects;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.example.ranker.application.RankingService;
import com.example.ranker.domain.InterestProfile;

/**
 * REST entry point for UC-4 (spec section 7). The body {@code {"keywords": {...}}} is read straight
 * into an InterestProfile, whose rules reject a bad profile while it is being read.
 */
@RestController
public class ProfileController {

    private final RankingService rankingService;

    public ProfileController(RankingService rankingService) {
        this.rankingService = Objects.requireNonNull(rankingService, "rankingService");
    }

    /** Answers once every stored paper has been re-scored with the new profile. */
    @PutMapping("/api/profile")
    public InterestProfile set(@RequestBody InterestProfile profile) {
        return rankingService.setProfile(profile.keywords());
    }

    @GetMapping("/api/profile")
    public InterestProfile get() {
        return rankingService.getProfile();
    }
}
