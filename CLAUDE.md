# arXiv Paper Triage (Part 2, distributed)

Two separately deployable Spring Boot 3 services (Java 21, Maven) that talk
through Apache Kafka, plus a docker-compose.yml for Kafka:

- collector-service (port 8081): fetches papers from the arXiv API, publishes to Kafka
- ranker-service (port 8082): consumes from Kafka, scores, stores, serves a REST API
  Each service is its own Maven project with its own pom.xml. No shared code:
  each declares its own copy of the PaperFetched event record. In-memory storage only.

Design docs are the source of truth. Read them before writing any code:

- docs/spec.md: requirements, use cases, API, Kafka event, acceptance criteria, patterns, package layout
- docs/uml/: use case, architecture, class diagrams for both services, end-to-end sequence (PlantUML)

Rules:

- Follow the class diagrams and package layouts exactly (web, application, domain, infrastructure).
- Domain code must not depend on Spring, Kafka, or storage.
- Every class gets unit tests. Every acceptance criterion (AC-1 to AC-18; AC-15 is split
  into AC-15a and AC-15b) gets an acceptance test.
- Tests must never call the real arXiv API: use a fake PaperSource. Tests that need
  Kafka use spring-kafka-test's embedded broker, not Docker.
- Save one real arXiv Atom response as a test fixture and parse it in tests.
  Call the real arXiv API only for that, and never more than once every 3 seconds.
- Every error from either service has the body {code, message}.
- Work one package at a time and stop after each so I can review.
- Keep code simple and name the pattern in a comment where one is used.
- Git: push to origin main after each completed package, once tests pass.
  Commit as the configured git user only. No Co-Authored-By or attribution lines.
