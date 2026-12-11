package com.example.collector.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/** Enforces the CLAUDE.md rule: domain code must not depend on Spring, Kafka, or storage. */
class DomainIndependenceTest {

    private static final Path DOMAIN_SOURCES = Path.of("src/main/java/com/example/collector/domain");
    private static final List<String> FORBIDDEN = List.of(
            "org.springframework", "org.apache.kafka", "jakarta.persistence", "java.sql");

    @Test
    void domainSourcesMentionNoFrameworkOrStoragePackage() throws IOException {
        List<Path> sources;
        try (Stream<Path> files = Files.list(DOMAIN_SOURCES)) {
            sources = files.filter(file -> file.toString().endsWith(".java")).toList();
        }
        assertThat(sources).as("domain source files").isNotEmpty();

        List<String> offenders = new ArrayList<>();
        for (Path source : sources) {
            String code = Files.readString(source);
            FORBIDDEN.stream()
                    .filter(code::contains)
                    .forEach(name -> offenders.add(source.getFileName() + " uses " + name));
        }
        assertThat(offenders).isEmpty();
    }
}
