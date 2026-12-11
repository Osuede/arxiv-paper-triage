package com.example.collector.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import org.apache.kafka.clients.admin.NewTopic;
import org.junit.jupiter.api.Test;

class KafkaTopicConfigTest {

    @Test
    void declaresPapersFetchedWithThreePartitions() {
        NewTopic topic = new KafkaTopicConfig().papersFetchedTopic();

        assertThat(topic.name()).isEqualTo("papers.fetched");
        assertThat(topic.numPartitions()).isEqualTo(3);
        assertThat(topic.replicationFactor()).isEqualTo((short) 1);
    }
}
