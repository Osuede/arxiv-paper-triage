package com.example.ranker.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.springframework.context.event.EventListener;

import com.example.ranker.domain.ProfileUpdatedEvent;

class RescoreListenerTest {

    @Test
    void rescoresEveryPaperWhenTheProfileChanges() {
        RankingService rankingService = mock(RankingService.class);

        new RescoreListener(rankingService).onProfileUpdated(new ProfileUpdatedEvent());

        verify(rankingService).rescoreAll();
    }

    @Test
    void listensForSpringEvents() throws NoSuchMethodException {
        assertThat(RescoreListener.class.getMethod("onProfileUpdated", ProfileUpdatedEvent.class)
                .isAnnotationPresent(EventListener.class)).isTrue();
    }

    @Test
    void rejectsAMissingRankingService() {
        assertThatThrownBy(() -> new RescoreListener(null)).isInstanceOf(NullPointerException.class);
    }
}
