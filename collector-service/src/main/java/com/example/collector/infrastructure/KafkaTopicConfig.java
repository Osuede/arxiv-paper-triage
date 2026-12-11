package com.example.collector.infrastructure;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * Declares the topic the collector publishes to (spec section 3). Spring's KafkaAdmin creates it
 * at startup if it does not exist; declaring a topic that already exists changes nothing.
 */
@Configuration
public class KafkaTopicConfig {

    public static final String PAPERS_FETCHED = "papers.fetched";
    public static final int PARTITIONS = 3;

    @Bean
    public NewTopic papersFetchedTopic() {
        return TopicBuilder.name(PAPERS_FETCHED).partitions(PARTITIONS).replicas(1).build();
    }
}
