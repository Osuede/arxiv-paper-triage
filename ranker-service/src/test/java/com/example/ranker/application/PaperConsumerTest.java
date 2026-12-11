package com.example.ranker.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.springframework.kafka.annotation.KafkaListener;

class PaperConsumerTest {

    @Test
    void handsEveryEventToTheRankingService() {
        RankingService rankingService = mock(RankingService.class);
        PaperFetched event = TestEvents.event("2612.00001", "Title", "Abstract");

        new PaperConsumer(rankingService).on(event);

        verify(rankingService).score(event);
    }

    @Test
    void listensToTheConfiguredTopic() throws NoSuchMethodException {
        KafkaListener listener = PaperConsumer.class.getMethod("on", PaperFetched.class)
                .getAnnotation(KafkaListener.class);

        assertThat(listener).isNotNull();
        assertThat(listener.topics()).containsExactly("${ranker.kafka.topic}");
    }

    @Test
    void rejectsAMissingRankingService() {
        assertThatThrownBy(() -> new PaperConsumer(null)).isInstanceOf(NullPointerException.class);
    }
}
