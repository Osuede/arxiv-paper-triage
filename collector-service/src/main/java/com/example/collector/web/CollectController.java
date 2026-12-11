package com.example.collector.web;

import java.util.Objects;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.collector.application.CollectAccepted;
import com.example.collector.application.CollectService;

/**
 * REST entry point for UC-1 (spec section 7). It stays thin: the CollectService facade does the
 * work, and ApiExceptionHandler turns every failure into an ApiError.
 */
@RestController
public class CollectController {

    private final CollectService collectService;

    public CollectController(CollectService collectService) {
        this.collectService = Objects.requireNonNull(collectService, "collectService");
    }

    /** Answers 202 once Kafka has the events; it never waits for the ranker. */
    @PostMapping("/api/categories/{category}/fetch")
    public ResponseEntity<CollectAccepted> fetch(@PathVariable String category,
                                                 @RequestParam(defaultValue = "" + CollectService.DEFAULT_MAX) int max) {
        return ResponseEntity.accepted().body(collectService.collect(category, max));
    }
}
