package com.example.ranker.application;

import java.util.Objects;

import org.springframework.context.event.EventListener;

import com.example.ranker.domain.ProfileUpdatedEvent;

/**
 * Pattern: Observer. Re-scores the stored papers when the profile changes (FR-9). Spring calls
 * it on the thread that set the profile, so the re-score is done before the PUT answers.
 */
public class RescoreListener {

    private final RankingService rankingService;

    public RescoreListener(RankingService rankingService) {
        this.rankingService = Objects.requireNonNull(rankingService, "rankingService");
    }

    @EventListener
    public void onProfileUpdated(ProfileUpdatedEvent e) {
        rankingService.rescoreAll();
    }
}
