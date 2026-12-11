package com.example.ranker;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.context.TestPropertySource;

/** The whole application context starts. Kafka is spring-kafka-test's embedded broker. */
@SpringBootTest
@EmbeddedKafka
@TestPropertySource(properties = "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}")
class RankerApplicationTests {

    @Test
    void contextLoads() {
    }
}
