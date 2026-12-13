# arXiv Paper Triage

Part 2 Distributed Application: Specification

Diagrams (PlantUML source) are in `docs/uml/`: use case, architecture, a class diagram for each
service, and the end-to-end sequence diagram.

# 1. Project context

arXiv Paper Triage helps a researcher keep up with new papers. It is built from two small Spring
Boot services that talk through Apache Kafka:

- **collector-service** fetches the newest papers of an arXiv category from arXiv's public API and
  publishes each one to Kafka.
- **ranker-service** reads those papers from Kafka, scores each one against the researcher's
  interest profile, stores the scored papers, and serves them through its own REST API, best first.

Motivation: arXiv publishes hundreds of machine learning papers a day, and reading every title is
not realistic. The profile says what the researcher cares about, and the ranker puts the papers
most likely to matter at the top.

# 2. Requirements

## Functional

- **FR-1** Fetch the newest papers of a supported arXiv category and publish them to Kafka.
- **FR-2** Skip papers that are not worth ranking (no abstract, or withdrawn) before publishing.
- **FR-3** Never call arXiv more than once every 3 seconds, as arXiv asks. A request that would is refused with 429.
- **FR-4** Score every received paper against the interest profile, from 0 (unrelated) to 1
  (matches everything the profile asks for).
- **FR-5** Store each paper once, even when Kafka delivers it twice or a later fetch returns a newer
  version of it.
- **FR-6** Let the user set and read the interest profile (keywords with weights).
- **FR-7** List ranked papers, best first, with optional category, minimum score and limit.
- **FR-8** Announce (log) a paper whose score reaches the relevance threshold.
- **FR-9** Re-score the stored papers when the profile changes.

## Non-functional

- Two separately deployable Spring Boot services (Java 21, Maven), each with its own port and its
  own in-memory data. They share no code or database: each declares its own copy of the event
  record.
- Communication: REST from the user to each service, one call to a public API (arXiv), and Kafka
  between the services. No service calls the other directly.
- Kafka runs from a `docker-compose.yml` in the repository root, so setup is one command.
- At-least-once delivery: the ranker must be idempotent. A malformed event must not stop the
  consumer; it goes to a dead-letter topic.
- The collector never waits for ranking: it answers 202 as soon as Kafka has acknowledged the
  events (it waits at most 5 seconds for that).
- Tests: unit tests for each class; acceptance tests per acceptance criterion (the ones that need
  Kafka use an embedded broker, so tests do not need Docker).

# 3. Architecture

## Services and ports

| Service           | Owns                                                                                                    | Port |
| ----------------- | ------------------------------------------------------------------------------------------------------- | ---- |
| collector-service | UC-1: category check, arXiv adapter, rate limiting, paper filters, publishing events                    | 8081 |
| ranker-service    | UC-2 to UC-5: scoring, paper store, interest profile, relevance announcements, ranked-paper REST API   | 8082 |
| Kafka             | Topic `papers.fetched` and its dead-letter topic `papers.fetched.DLT`, 3 partitions each                | 9092 |

## Communication flow

1. The user calls `POST /api/categories/{category}/fetch` on collector-service (REST, synchronous).
2. collector-service calls the arXiv API (public API, synchronous, 5-second timeout).
3. collector-service publishes one `PaperFetched` event per accepted paper to `papers.fetched`
   (asynchronous: it waits for Kafka's acknowledgement, at most 5 seconds, but never for the
   ranker) and answers 202.
4. ranker-service's consumer receives each event, scores the paper, stores it, and announces it
   if it is relevant.
5. The user calls `GET /api/papers` on ranker-service (REST, synchronous) to read the ranking.

## Why this architecture

- **Different jobs, different speeds.** Fetching depends on an outside server that can be slow or
  limited. Scoring is local work that can be repeated. Kafka between them means a slow arXiv call
  never blocks ranking, and a slow or stopped ranker never blocks fetching.
- **Events are kept.** If ranker-service is down, the events wait in Kafka and are scored when it
  returns (its store is in memory, so the papers it held before stopping are gone; see §11).
- **Each service owns its data.** The ranker owns papers, scores and the profile. The collector
  owns nothing it needs to remember.

## Kafka terms used

| Term           | Meaning here                                                                                              |
| -------------- | --------------------------------------------------------------------------------------------------------- |
| Topic          | `papers.fetched`, a named log of `PaperFetched` events                                                     |
| Partition      | The topic has 3. Events with the same key go to the same partition, so one paper's events stay in order    |
| Key            | The arXiv paper id without its version (§5), so every version of a paper has the same key                  |
| Consumer group | `ranker-service`, with one ranker instance that reads all 3 partitions. Its store is in memory, so a second instance would hold only part of the papers; scaling out would need a shared store |
| Offset reset   | `earliest`: a consumer group with no committed offset starts at the beginning of the topic, so events published before the ranker first started are still scored. After a restart the ranker continues from its committed offset |
| Delivery       | At least once: an event can arrive twice, so the consumer is idempotent (AC-9)                             |
| Publish wait   | The collector waits at most 5 seconds for Kafka to acknowledge its events; otherwise it answers PUBLISH_FAILED (AC-7) |
| Dead-letter    | An event that cannot be read is moved to `papers.fetched.DLT` so the consumer can continue (AC-16). It keeps its partition number, so the dead-letter topic has 3 partitions too |
| Topic creation | The collector declares `papers.fetched`; the ranker declares `papers.fetched` and `papers.fetched.DLT`. Each has 3 partitions. Declaring a topic that already exists changes nothing |

# 4. Use cases

| ID   | Use case                    | Primary actor | Relationship / supporting actor            |
| ---- | --------------------------- | ------------- | ------------------------------------------ |
| UC-1 | Fetch papers for a category | User          | Supporting actor: arXiv API                |
| UC-2 | Score a paper               | System        | Triggered by a Kafka event from UC-1       |
| UC-3 | List ranked papers          | User          |                                            |
| UC-4 | Set the interest profile    | User          | Causes a re-score of stored papers (FR-9)  |
| UC-5 | Announce a relevant paper   | System        | Extends UC-2                               |

## UC-1 Fetch papers for a category

Actor: User. Supporting actor: arXiv API. Precondition: none. The system checks the requested
category in step 2 against the supported list (cs.LG, cs.AI, cs.CL, cs.CV, stat.ML). Main flow:

1. User asks to fetch the newest papers of a category (optionally how many, `max`, default 20).
2. System checks the category is supported, then that `max` is from 1 to 50.
3. System checks that arXiv was not called in the last 3 seconds.
4. System asks arXiv for the newest papers of the category.
5. System drops papers with no abstract or that are withdrawn.
6. System publishes one event per remaining paper to Kafka and waits for Kafka to acknowledge them.
7. System answers 202 with how many papers were published.

Alternate flows:

- 2a. Category not supported: reject with CATEGORY_NOT_FOUND (404). arXiv is not called.
- 2b. `max` is not a whole number from 1 to 50: reject with INVALID_MAX (400). arXiv is not called.
- 3a. Called too soon: reject with RATE_LIMITED (429) and a `Retry-After` header (the seconds until
  arXiv may be called again, rounded up). arXiv is not called.
- 4a. arXiv fails (an error status, or an answer that cannot be read) or takes longer than 5
  seconds: reject with UPSTREAM_UNAVAILABLE (502); publish nothing.
- 6a. Kafka does not acknowledge a publish within 5 seconds: reject with PUBLISH_FAILED (503).
  Events acknowledged before the failure stay published. Repeating the request is safe, because
  the ranker stores each paper once.

Postcondition (on 202): every accepted paper has been published once and acknowledged by Kafka.

## UC-2 Score a paper

Trigger: a `PaperFetched` event arrives. Main flow:

1. System receives the event.
2. System scores the paper against the current interest profile using the configured scorer.
3. System stores the scored paper unless a paper with this id is already stored.
4. If the paper is new and its score reaches the threshold, System announces it (UC-5).

Alternate flows:

- 3a. Paper already stored (a redelivery or an earlier fetch): do nothing more. No second announcement.
- 1a. The event cannot be read: it is moved to the dead-letter topic and the consumer continues.

## UC-3 List ranked papers

User asks for the ranked papers, optionally filtered by `category`, `minScore` and `limit`. System
returns the papers whose score is at least `minScore` (and whose category is exactly `category`,
if given), best score first and newest (`publishedAt`) first among equal scores, at most `limit`
of them. A category with no stored papers gives an empty list, not an error. Alternate: a filter
that is out of range or not a number gives INVALID_QUERY (400). `GET /api/papers/{paperId}`
returns one paper, or PAPER_NOT_FOUND (404).

## UC-4 Set the interest profile

User sends keywords with weights. System validates them, replaces the profile, and re-scores the
stored papers with it (FR-9) before it answers, so the next listing already shows the new scores.
Re-scoring never announces (UC-5). Alternate: an invalid profile, or a body that is not a valid
profile JSON, gives INVALID_PROFILE (400) and the old profile stays.

## UC-5 Announce a relevant paper

After a new paper is scored (UC-2), if its score is at least the relevance threshold (default 0.5),
the system logs a notification with the title and score. A paper below the threshold is not
announced. Re-scoring after a profile change never announces, not even a paper that reaches the
threshold only after the re-score.

# 5. Domain rules

## Supported categories

`cs.LG`, `cs.AI`, `cs.CL`, `cs.CV`, `stat.ML`. Matching is exact (case-sensitive).

## Fetch size

`max` is a whole number from 1 to 50 (default 20). Anything else is INVALID_MAX (400). This is an
application-level check, not a domain rule: `CollectService` makes it (diagram 03), and the domain
only declares `InvalidMaxException`.

## Rate limit

arXiv is called at most once every 3 seconds. Every call attempt starts a new 3-second window,
including one that fails. Checking the window and recording the call happen as one step, so two
requests at the same moment cannot both call arXiv. A refused request is told how long to wait:
`Retry-After` is the remaining time in whole seconds, rounded up.

## Paper identity and category

- `paperId` is the arXiv id without its version: `http://arxiv.org/abs/2612.01234v2` gives
  `2612.01234`. A newer version of a stored paper is therefore the same paper and is not stored
  again. `link` keeps the full URL of the version that was fetched.
- `category` is the category the user fetched, not the paper's primary category. A paper
  cross-listed in two fetched categories keeps the category of its first fetch, because the
  ranker stores it once.

## Paper filters (applied in order, before publishing)

1. The paper has a non-blank abstract.
2. The paper is not withdrawn: its abstract does not contain "has been withdrawn", ignoring case
   and treating any run of spaces or line breaks as one space.

Known limitation: arXiv may put a withdrawal notice in a paper's comment field instead of its
abstract. Such a paper passes the filter.

## Interest profile

A map from keyword to weight. Rules:

- At least 1 and at most 20 keywords.
- A keyword is trimmed and stored in lower case. It is 1 to 40 characters: letters, digits, spaces
  and hyphens, with at least one letter or digit. Two keywords that are equal after this (`AI` and
  `ai`) make the profile invalid.
- A weight is a number greater than 0 and at most 10.

The profile starts empty. With an empty profile every score is 0.

## Scoring

Both scorers return a number from 0 to 1. The scorer is chosen by the setting
`ranker.scorer` (`keyword`, the default, or `tfidf`).

- **keyword**: before matching, the title, the abstract and each keyword are lower-cased, and every
  run of whitespace in them, including line breaks, is collapsed to a single space. A keyword then
  matches when its whole word or phrase appears (at word boundaries) in the title or abstract.
  Score = (sum of the weights of matched keywords) / (sum of all weights).
- **tfidf**: the cosine similarity between a vector for the paper and a vector for the profile.
  - Words: the lower-cased text is split into runs of `a-z` and `0-9`; every other character
    separates words.
  - Corpus: the stored papers plus the paper being scored. N is their number, and df(w) is the
    number of them whose title or abstract contains the word w.
  - idf(w) = ln((1 + N) / (1 + df(w))) + 1, which is never 0.
  - Paper vector: for each word w of the title and abstract, (number of times w appears) × idf(w).
  - Profile vector: every word of a keyword gets that keyword's weight. A word that appears in
    several keywords gets the sum of their weights.
  - Score = cosine similarity of the two vectors, or 0 when either vector is all zeros.

  Document frequencies change as papers arrive, so a stored tfidf score reflects the corpus at the
  time it was computed. All stored scores are recomputed together on a profile change (FR-9), with
  the document frequencies counted once for the whole corpus; between profile changes, scores
  computed at different times are not exactly comparable. This is an accepted limitation.

## Relevance threshold

A paper is relevant when its score is at least `ranker.relevance-threshold` (default 0.5).

# 6. Kafka event

Topic `papers.fetched`, key = `paperId`, value = JSON:

```json
{
  "eventId": "7c9e6679-7425-40de-944b-e07fc1f90ae7",
  "paperId": "2612.01234",
  "title": "Predicting trait stability from genomic markers",
  "summary": "We study ...",
  "authors": ["A. Researcher", "B. Scientist"],
  "category": "cs.LG",
  "publishedAt": "2026-12-10T18:00:00Z",
  "link": "http://arxiv.org/abs/2612.01234v1"
}
```

`eventId` is a new random UUID for every event. `paperId` is the arXiv id without its version,
taken from the Atom `<id>` URL, and `link` is that URL (§5). `category` is the category that was
fetched. Each service declares its own `PaperFetched` record, so the two never share code. Both
projects keep a copy of this sample as a test fixture, and their contract tests (AC-15a, AC-15b)
check it on each side.

# 7. REST APIs

## collector-service (port 8081)

| Method | Path                                        | Success                            | Errors                                                                                                   |
| ------ | ------------------------------------------- | ---------------------------------- | -------------------------------------------------------------------------------------------------------- |
| POST   | `/api/categories/{category}/fetch?max={n}`  | 202 `{fetchId, category, published}` | 404 CATEGORY_NOT_FOUND, 400 INVALID_MAX, 429 RATE_LIMITED, 502 UPSTREAM_UNAVAILABLE, 503 PUBLISH_FAILED |

`max` is optional: a whole number from 1 to 50, default 20. Any other value, including one that is
not a number, gives INVALID_MAX. A 429 carries a `Retry-After` header in seconds. In the 202 body,
`fetchId` is a random UUID that identifies the request in the collector's log, `category` is the
fetched category and `published` is the number of events published.

## ranker-service (port 8082)

| Method | Path                                                     | Success                    | Errors                            |
| ------ | -------------------------------------------------------- | -------------------------- | --------------------------------- |
| PUT    | `/api/profile`                                           | 200 the profile            | 400 INVALID_PROFILE               |
| GET    | `/api/profile`                                           | 200 the profile            |                                   |
| GET    | `/api/papers?category={c}&minScore={x}&limit={n}`        | 200 list of ranked papers  | 400 INVALID_QUERY                 |
| GET    | `/api/papers/{paperId}`                                  | 200 one ranked paper       | 404 PAPER_NOT_FOUND               |

`minScore` is 0 to 1 (default 0) and includes papers scoring exactly `minScore`. `limit` is 1 to
100 (default 20). A value out of range or not a number gives INVALID_QUERY. `category` must match
exactly; a category with no stored papers gives an empty list.

Profile body: `{ "keywords": { "genomics": 3, "transformer": 1 } }`. A body that is not valid JSON
or has no `keywords` object gives INVALID_PROFILE.

Ranked paper: `{ "paperId", "title", "authors", "category", "publishedAt", "link", "score" }`. It has
no abstract. The ranker's `web` package builds it from a `RankedPaper` (record `RankedPaperResponse`).

Every error from either service has the body `{ "code": "...", "message": "..." }` (record
`ApiError` in each service's `web` package), including errors Spring detects itself (unknown URL
404 ENDPOINT_NOT_FOUND, wrong method 405 METHOD_NOT_ALLOWED, wrong content type 415
UNSUPPORTED_MEDIA_TYPE, anything unexpected 500 INTERNAL_ERROR without internal details).

# 8. Acceptance criteria

In tests the arXiv call is replaced by a fake source, so tests never depend on the internet. The
arXiv adapter itself is tested in two parts, never against the real arXiv: its feed parser on a
saved Atom fixture, and its HTTP side against a local stub HTTP server (for the timeout in AC-4). Timeouts are configurable so such tests stay
short, and the rate limiter uses an injected clock so AC-5 needs no waiting. The collector and the
ranker are separate projects, so the path between them is covered by two contract tests (AC-15a
and AC-15b) that use the same sample event from §6. The full path is checked by hand with
docker-compose.

| ID     | Given                                                      | When                                          | Then                                                                                    |
| ------ | ---------------------------------------------------------- | --------------------------------------------- | --------------------------------------------------------------------------------------- |
| AC-1   | arXiv returns 3 valid papers for cs.LG                     | User fetches cs.LG                            | 202 with published 3; 3 events on `papers.fetched`, each keyed by its paperId           |
| AC-2   | arXiv returns 3 papers: one with no abstract, one withdrawn | User fetches cs.LG                            | 202 with published 1; only the valid paper is published                                 |
| AC-3   | Category is "xx.YY"                                        | User fetches it                               | 404 CATEGORY_NOT_FOUND; nothing published; arXiv not called                             |
| AC-4   | arXiv does not answer within 5 seconds                     | User fetches cs.LG                            | 502 UPSTREAM_UNAVAILABLE; nothing published                                             |
| AC-5   | arXiv was called 1 second ago                              | User fetches cs.LG again                      | 429 RATE_LIMITED with Retry-After; arXiv not called a second time                       |
| AC-6   | Any state                                                  | User fetches with max=0, with max=51 and with max=abc | 400 INVALID_MAX each time                                                       |
| AC-7   | Kafka does not acknowledge the publish within 5 seconds    | User fetches cs.LG                            | 503 PUBLISH_FAILED                                                                      |
| AC-8   | Keyword scorer; profile {genomics: 3, transformer: 1}      | Papers arrive: genomics only; both; neither   | Scores 0.75, 1.0 and 0.0                                                                |
| AC-9   | A paper is already stored                                  | Kafka delivers the same event again           | Still one stored paper; no second announcement                                          |
| AC-10  | Threshold 0.5                                              | A paper scoring 0.75 and one scoring 0.25 arrive | The first is announced in the log; the second is not                                |
| AC-11  | 3 papers stored with scores 0.2, 0.9, 0.6                  | User lists papers; with minScore=0.5; limit=1 | Order 0.9, 0.6, 0.2; then 0.9, 0.6; then 0.9                                            |
| AC-12  | Any state                                                  | User sets a profile with no keywords, and with weight 0 | 400 INVALID_PROFILE each time; the old profile is unchanged                  |
| AC-13  | 2 papers stored, scored with an old profile                | User sets a new profile                       | The listing shows the new scores and order; nothing is announced                        |
| AC-14  | No paper has id "nope"                                     | User asks for `/api/papers/nope`              | 404 PAPER_NOT_FOUND                                                                     |
| AC-15a | Collector: fake arXiv returns 2 papers; embedded broker    | User fetches cs.LG                            | 2 messages on `papers.fetched` whose JSON has the same fields and types as the §6 sample |
| AC-15b | Ranker: embedded broker; the §6 sample event is put on `papers.fetched` | User lists papers within 5 s      | The sample paper appears in `/api/papers`                                               |
| AC-16  | A message that is not a valid event is on the topic        | The ranker consumes it, then a valid event    | The bad message is on `papers.fetched.DLT`; the valid event is still scored             |
| AC-17  | Any state                                                  | User lists papers with limit=0, and with minScore=2 | 400 INVALID_QUERY each time                                                       |
| AC-18  | Any state                                                  | User calls an unknown URL on each service     | 404 ENDPOINT_NOT_FOUND with the body `{code, message}`                                  |

# 9. Design pattern plan

Nine design patterns and one messaging pattern (the assignment requires at least seven). They are
suggestions: be ready to explain, in your own words, why each fits and what would change without it.

| Pattern                       | Where it appears                                                                      | Design reason                                                                                          |
| ----------------------------- | ------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------ |
| Adapter and Port              | `PaperSource` port with `ArxivPaperSource` and its `ArxivFeedParser` (collector)      | arXiv's HTTP API and Atom XML stay inside the adapter; tests use a fake source                         |
| Decorator                     | `RateLimitedPaperSource` wraps a `PaperSource` (collector)                            | The 3-second rule is added around the arXiv adapter without editing it                                 |
| Chain of Responsibility       | `PaperFilter` with `EmptyAbstractFilter`, `WithdrawnFilter` (collector)               | Each filter rule is its own class, and the order is set in one place                                   |
| Template Method               | `PaperFilter.accepts()` is final: it calls the abstract `passes()` that each filter implements, then the next filter (collector) | A filter writes only its own rule; the chaining logic is written once      |
| Facade                        | `CollectService` (collector), `RankingService` (ranker)                               | One method per use case, so controllers and the Kafka consumer stay thin                               |
| Strategy                      | `RelevanceScorer` with `KeywordScorer`, `TfIdfScorer` (ranker)                        | A new way to score is a new class; `RankingService` does not change                                    |
| Factory                       | `ScorerFactory` (ranker)                                                              | Chooses the scorer from the `ranker.scorer` setting in one place                                       |
| Observer                      | `PaperRelevantEvent` with `RelevantPaperNotifier`; `ProfileUpdatedEvent` with `RescoreListener` (ranker) | Announcing and re-scoring are added without editing the scoring or profile code            |
| Repository (Port and Adapter) | `PaperRepository` with `InMemoryPaperRepository` (ranker)                             | Storage is a map today; a database could replace it without touching the domain                        |
| Publish-subscribe (messaging) | Kafka topic `papers.fetched`                                                          | The collector publishes without knowing who reads; the ranker can be added or stopped without changing the collector |

The ranker is also an idempotent consumer: `saveIfAbsent` makes a redelivered event harmless (AC-9).

# 10. Package layout

Use this as context when asking an LLM to generate code.

```
docker-compose.yml                         Kafka (single broker)

collector-service/src/main/java/com/example/collector/
                  CollectorApplication
  web/            CollectController, ApiExceptionHandler, ApiError
  application/    CollectService, CollectAccepted, PaperFetched, PaperPublisher
  domain/         Paper, PaperSource, PaperFilter, EmptyAbstractFilter, WithdrawnFilter,
                  CategoryCatalog, CategoryNotFoundException, InvalidMaxException,
                  RateLimitedException, UpstreamUnavailableException, PublishFailedException
  infrastructure/ ArxivPaperSource, ArxivFeedParser, RateLimitedPaperSource,
                  KafkaPaperPublisher, KafkaTopicConfig, CollectorConfig

ranker-service/src/main/java/com/example/ranker/
                  RankerApplication
  web/            PaperController, ProfileController, ApiExceptionHandler, ApiError,
                  RankedPaperResponse
  application/    RankingService, PaperConsumer, RescoreListener, PaperFetched
  domain/         Paper, RankedPaper, InterestProfile, PaperQuery, RelevanceScorer,
                  KeywordScorer, TfIdfScorer, ScorerFactory, PaperRepository, ProfileStore,
                  PaperRelevantEvent, ProfileUpdatedEvent, InvalidProfileException,
                  InvalidQueryException, PaperNotFoundException
  infrastructure/ InMemoryPaperRepository, InMemoryProfileStore, RelevantPaperNotifier,
                  KafkaConsumerConfig, RankerConfig

Test fixture in both projects: src/test/resources/paper-fetched-sample.json (the §6 sample event)
```

# 11. Assumptions

- Java 21, Spring Boot 3, Maven. One instance of each service: the ranker's store is in memory, so
  a second ranker instance would hold only part of the papers.
- arXiv's query endpoint is `https://export.arxiv.org/api/query` (set in configuration; its manual
  also shows `http://`). The collector asks for `search_query=cat:{category}`,
  `sortBy=submittedDate`, `sortOrder=descending`, and `max_results={max}`.
- arXiv's manual asks for a 3-second delay between repeated calls, which FR-3 follows. It also
  suggests not repeating the same query more than once a day; this app leaves that to the user.
- Papers are identified by the new-style arXiv ids returned for recent papers (for example
  `2612.01234v1`), without their version (§5).
- Data is in memory in the ranker and is lost on restart. Kafka keeps the events, but a restarted
  ranker continues from its committed offset: events published while it was down are scored,
  papers it had stored before are not read again, and the profile starts empty again.
- Timeouts: 5 seconds for the arXiv call and 5 seconds for Kafka's acknowledgement of a publish.
- No authentication and no web page.
