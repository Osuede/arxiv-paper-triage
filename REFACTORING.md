# Refactoring

After the first working version of both services (commit e864390), five refactors were proposed.
Four were done, numbered 1 to 4 below, each as its own commit with every test passing. The other
one was skipped (see [Not done](#not-done)).

| #   | Commit  | Service   | Change                                                                       |
| --- | ------- | --------- | ---------------------------------------------------------------------------- |
| 1   | 7dbc51e | collector | The Atom parsing moves from `ArxivPaperSource` to a new `ArxivFeedParser`     |
| 2   | a6c1279 | ranker    | TF-IDF counts document frequencies once per re-score (`RelevanceScorer.scoreAll`) |
| 3   | e0ec0ee | ranker    | The listing rules move from `RankingService` to a domain record, `PaperQuery` |
| 4   | 2d14efd | both      | Each `ApiExceptionHandler` answers every error through one helper            |

After the last refactor the collector has 178 tests and the ranker 232, all passing. They include
an acceptance test for every acceptance criterion (AC-1 to AC-18).

## How behaviour was checked

- **Tests after each commit.** After each refactor, the full test suite of every service it
  touched ran: the collector after refactor 1, the ranker after refactors 2 and 3, both after
  refactor 4. The commit was made only when all tests passed.
- **Exact scores for refactor 2.** A new test compares `scoreAll` with `score()` for every paper
  under five profiles. A second, one-off check compared 1,680 scores from the old and new code
  bit for bit (see [refactor 2](#2-count-tf-idf-document-frequencies-once-per-re-score)).
- **The running system, before and after.** `scripts/record_responses.py` sent the 20 requests in
  [requests.http](requests.http) to Kafka and both services and saved every response. It ran once
  before the refactors ([docs/responses-before-refactor.md](docs/responses-before-refactor.md),
  commit 52ec414, 2026-12-11) and once after them
  ([docs/responses-after-refactor.md](docs/responses-after-refactor.md), commit 2d14efd,
  2026-12-13).

All 20 responses are identical in the two files. That covers status codes, headers (including
`Retry-After: 3`), bodies, error messages, scores and order. arXiv returned the same
three cs.LG papers both times, so even the paper data matches. The only differences are these,
and none of them comes from the code:

| Difference                                   | Why                                                                                   |
| -------------------------------------------- | ------------------------------------------------------------------------------------- |
| The header (title, date, commit, notes)      | Each file describes its own recording. The before file's notes were written by hand, the after file's by the script |
| "Request 4 was sent 0.6 s / 0.8 s after it"  | Timing of the recording run                                                            |
| `fetchId` in response 3                      | A new random UUID for every fetch                                                      |
| Times and thread numbers in the log lines    | A different run; every log message is the same word for word                           |

## 1. Move the Atom parsing into ArxivFeedParser

**Before.** `ArxivPaperSource` (193 lines) did two jobs. It built the arXiv query, sent it and
checked the status code and timeout. It also parsed the Atom XML: it set up a secure XML parser,
read each entry, removed the version suffix from ids and collapsed whitespace. More than half of
the class (lines 104 to 187) was parsing, and every parsing test had to go through a stub HTTP
server.

**After.** A new `ArxivFeedParser` (124 lines, infrastructure) holds the parsing code, unchanged,
behind one method, `parse(byte[] atom, String category): List<Paper>`. `ArxivPaperSource`
(87 lines) builds and sends the request, checks the answer and passes its body to the parser.
`ArxivFeedParserTest` (11 tests) parses the saved arXiv response and hand-written feeds directly.
`ArxivPaperSourceTest` keeps the 7 tests about the HTTP side: the papers it returns, the request
it sends, an error status, an answer that cannot be parsed, a timeout, an unreachable host and
invalid settings.

**Benefit.** Each class now has one reason to change: arXiv's HTTP behaviour or its Atom format.
The Adapter stays thin, and the parsing tests no longer need an HTTP server. Docs updated:
diagram 03, and spec sections 8, 9 (the Adapter row) and 10.

## 2. Count TF-IDF document frequencies once per re-score

**Before.** `RankingService.rescoreAll` called `scorer.score(paper, profile, corpus)` once for
each stored paper. To score one paper, `TfIdfScorer` split every stored paper into words. Then,
for each word of the paper, it scanned all those word sets to count how many papers contain the
word (the document frequency). Re-scoring N papers repeated all of that N times, so the work grew
with N². It runs while holding `RankingService`'s lock, so `PUT /api/profile` and the Kafka
consumer both waited for it.

**After.**

- `RelevanceScorer` gets `scoreAll(papers, profile): Map<String, Double>`. Its default calls
  `score()` for each paper, so `KeywordScorer` needs no change.
- `TfIdfScorer` overrides `scoreAll`. It builds the profile vector once, and a private
  `DocumentFrequencies` record once: the corpus size, the paper ids it holds, and for each word
  the number of papers that contain it. Then it scores each paper against them.
- `score()` builds the same two things for its own corpus and calls the same private method, so
  the formula is written only once.
- `rescoreAll` makes one `scoreAll` call.

The scores are exactly the same, not merely close. The new code uses the same whole numbers for N
and the document frequencies, and it adds up the vectors in the same order. Two checks confirm
this:

- `TfIdfScorerTest` compares `scoreAll` with `score()`, using exact `Double` equality (which
  compares the bits), for each of 45 papers under 5 profiles. The papers include one with no
  words (title `"!!!"`, no abstract) and one with no title. The profiles are:
  - the empty profile;
  - `{"é": 1}`, whose vector has no words at all;
  - one keyword;
  - keywords that share a word;
  - words that occur in the random papers.
- Before the change, a JShell script saved 1,680 scores from the old `score()` as raw bit
  patterns. Some of those calls used corpora that do not hold the scored paper. The new code
  produced the identical file.

Measured time to re-score all papers with `tfidf`:

| Papers | Before: `score()` per paper (old code) | After: one `scoreAll()` call (3 runs) | About   |
| -----: | -------------------------------------: | ------------------------------------: | ------: |
|    100 |                                 483 ms |                          57 – 65 ms   |  8× faster |
|    300 |                               2,383 ms |                          56 – 58 ms   | 40× faster |
|  1,000 |                              29,546 ms |                        111 – 119 ms   | 250× faster |

How it was measured:

- A JShell script built 1,000 synthetic papers of 180 words each, drawn from a 3,000-word
  vocabulary (`new Random(1)`), with the profile `{"word1": 3, "word2 word3": 1}`.
- It timed the re-score of the first 100, 300 and 1,000 papers, using those papers as the corpus.
- "Before" ran the old loop, exactly what the old `rescoreAll` did. "After" calls `scoreAll`, in
  three separate JVM runs.
- Both ran on the same machine, with no warm-up. The 100-paper "after" figure is mostly JVM
  warm-up, since it is the first call in the process. That is why it is no lower than the
  300-paper figure.

**Benefit.** Re-scoring now grows with the total number of words instead of with N², so a profile
change with 1,000 stored papers holds the lock for about 0.1 s instead of 30 s. Scoring one
arriving paper also does less work: one pass over the corpus instead of a scan for each word. The
TF-IDF details stay inside the Strategy class, and `RankingService` knows nothing about document
frequencies. Docs updated: diagram 04 (`scoreAll`, the `TfIdfScorer` note) and spec section 5.

## 3. Move the listing rules into PaperQuery

**Before.** Besides coordinating the use cases, `RankingService` did all of the listing work:

- It held `DEFAULT_LIMIT`, `MAX_LIMIT` and the best-first comparator.
- `list()` checked the ranges, filtered by category and score, sorted and applied the limit.

`PaperController` had a bare `"0"` as the `minScore` default and took the `limit` default from the
application facade. `ApiExceptionHandler` also took `MAX_LIMIT` from the facade. The rules could
only be tested through `RankingService` with a repository.

**After.**

- A domain record, `PaperQuery(category, minScore, limit)`, checks the ranges in its constructor,
  with the same `InvalidQueryException` messages.
- Its `select(Collection<RankedPaper>)` filters, orders best first and applies the limit.
- It holds `DEFAULT_MIN_SCORE`, `DEFAULT_LIMIT` and `MAX_LIMIT`.
- `RankingService.list` keeps its signature and becomes one line:
  `new PaperQuery(category, minScore, limit).select(papers.findAll())`.
- `PaperController` and `ApiExceptionHandler` read the defaults and the limit from `PaperQuery`.
- `PaperQueryTest` (20 tests) checks the rules on plain lists. Two of its tests cover behaviour
  that no test checked before: a paper without a date comes after dated papers with the same
  score, and `minScore` is checked before `limit`.

**Benefit.** The UC-3 rules are domain rules, free of Spring, and checked when the value is made,
the same way `InterestProfile` checks its rules. `RankingService` goes back to coordinating
(141 to 120 lines), and the magic `"0"` is gone. Docs updated: diagram 04 and spec section 10.

## 4. Tidy each ApiExceptionHandler

**Before.** In each service most handlers answered through `error(status, code, message)`. The
handlers that need headers built their `ResponseEntity` by hand: `METHOD_NOT_ALLOWED` (`Allow`),
`UNSUPPORTED_MEDIA_TYPE` (`Accept`), the 4xx fallback, and in the collector `RATE_LIMITED`
(`Retry-After`). So the `{code, message}` body was built in 4 places in the ranker and 5 in the
collector. The ranker's handler for a filter that is not a number switched on the strings
`"minScore"` and `"limit"`. Those had to match the Java parameter names in `PaperController`, but
nothing linked them. The collector's message wrote `max` by hand.

**After.** An `error(status, headers, code, message)` overload, which the three-argument version
calls with no headers, so every handler is one call. `PaperController` declares `MIN_SCORE` and
`LIMIT` once. It uses them in `@RequestParam(name = ...)`, and the error handler switches on
them. The collector takes the parameter name from the exception.

**Benefit.** In each service one method builds every error body, so the rule "every error has the
body `{code, message}`" is kept in one place. Renaming a query parameter can no longer silently
break its error message.

The two handlers are still copies of each other, on purpose: the services share no code (spec
section 1), and each copy lists its own error codes. They keep the same shape so they are easy to
compare. Docs: no change, since neither the spec nor the diagrams show these details.

## Not done

- **Moving the mapping between `Paper` and `PaperFetched` onto the event records**
  (`PaperFetched.from(Paper)` in the collector, `PaperFetched.toPaper()` in the ranker) was
  proposed and skipped.
- **Rejected in the proposal:**
  - Splitting `CollectService.collect`. It has 17 lines, one per UC-1 step, and each step is
    already delegated, which is a facade's job.
  - Splitting `RankingService` further. Scoring and re-scoring must share one lock.
- **Small leftovers, left alone:**
  - `describe(Duration)` and the timeout check are copied in `ArxivPaperSource` and
    `KafkaPaperPublisher`.
  - Whitespace collapsing is written in three classes, in different layers or services.
  - Both topic configs pass `replicas(1)` as a bare number.

## Message flow: from POST /api/categories/{category}/fetch to GET /api/papers

The flow has three parts. The collector answers the POST as soon as Kafka has the events. The
ranker reads them in the background. A later GET shows the stored papers. Class names are given
with their package (web, application, domain, infrastructure).

### In the collector (port 8081)

1. **`web.CollectController.fetch`** receives `POST /api/categories/cs.LG/fetch?max=3`. `max`
   defaults to `CollectService.DEFAULT_MAX` (20). It calls the facade.
2. **`application.CollectService.collect`** (Facade) runs the UC-1 steps:
   1. **`domain.CategoryCatalog.require`** checks the category, or fails with 404
      `CATEGORY_NOT_FOUND`.
   2. `CollectService` checks that `max` is from 1 to 50, or fails with 400 `INVALID_MAX`.
   3. **`domain.PaperSource.latest`** is wired to
      **`infrastructure.RateLimitedPaperSource`** (Decorator). It allows one arXiv call every
      3 seconds, or fails with 429 `RATE_LIMITED` and a `Retry-After` header.
   4. The decorator calls **`infrastructure.ArxivPaperSource`** (Adapter). It asks the arXiv API
      for the newest papers of the category, or fails with 502 `UPSTREAM_UNAVAILABLE`.
   5. **`infrastructure.ArxivFeedParser.parse`** turns the Atom answer into `domain.Paper`
      objects, with each id stripped of its version.
   6. **`domain.PaperFilter`** (Chain of Responsibility) runs `EmptyAbstractFilter` and then
      `WithdrawnFilter`, which drop papers without an abstract and withdrawn papers.
   7. For each remaining paper, `CollectService` makes an **`application.PaperFetched`** event
      (the collector's own copy of the record, with a new `eventId`).
3. **`infrastructure.KafkaPaperPublisher.publish`** (Adapter for the `PaperPublisher` port) does
   three things:
   - It writes the event as JSON in the format of spec section 6.
   - It sends the event to the topic `papers.fetched` with the `paperId` as key, using
     `acks=all`.
   - It waits for Kafka's acknowledgement, or fails with 503 `PUBLISH_FAILED`.
4. `CollectService` logs `Fetch <fetchId>: published 3 papers of cs.LG` and returns an
   **`application.CollectAccepted`**. `CollectController` answers **202** with
   `{fetchId, category, published}`.

### In Kafka

5. The topic **`papers.fetched`** has 3 partitions. Both services declare it:
   `KafkaTopicConfig` in the collector, `KafkaConsumerConfig` in the ranker. The key is the
   `paperId`, so every event about one paper lands on the same partition, in order. The collector
   does not know who reads the topic (publish-subscribe).

### In the ranker (port 8082), storing the paper

6. Spring Kafka's listener container reads the topic in consumer group `ranker-service`. A new
   group starts at the oldest event. The **`JsonMessageConverter`** bean from
   **`infrastructure.KafkaConsumerConfig`** turns each JSON value into the ranker's own
   **`application.PaperFetched`** record. Its constructor rejects an event that lacks
   `paperId`, `title`, `category` or `publishedAt`.
   - **A record that cannot be used** goes to the `DefaultErrorHandler`. It hands the record,
     without retries, to a `DeadLetterPublishingRecoverer`.
     `KafkaConsumerConfig.deadLetterDestination` sends it to **`papers.fetched.DLT`** on the same
     partition and logs a WARN. The consumer then goes on with the next record.
7. **`application.PaperConsumer.on`** (the `@KafkaListener`) passes the event to the facade.
8. **`application.RankingService.score`** (Facade, synchronized):
   1. It turns the event into a **`domain.Paper`**.
   2. It scores the paper with the **`domain.RelevanceScorer`** (Strategy). That is either
      `KeywordScorer` or `TfIdfScorer`; `ScorerFactory` (Factory) picks it from the
      `ranker.scorer` setting. The scorer gets the profile from **`domain.ProfileStore`**
      (`infrastructure.InMemoryProfileStore`) and the stored papers as the corpus.
   3. It stores the result through **`domain.PaperRepository.saveIfAbsent`**
      (`infrastructure.InMemoryPaperRepository`). If the id is already stored, a redelivered
      event changes nothing (idempotent consumer).
   4. If a newly stored paper scores at least `ranker.relevance-threshold` (0.5),
      `RankingService` publishes a **`domain.PaperRelevantEvent`** (Observer).
      **`infrastructure.RelevantPaperNotifier.onRelevant`** logs `Relevant paper <id> (score 0.50):
      <title>`.
9. When the records of a poll are handled, the listener container commits their offsets. A
   restarted ranker goes on from there.

### In the ranker, serving the list

10. **`web.PaperController.list`** receives `GET /api/papers`. It takes `minScore` and `limit`
    defaults from `PaperQuery`, then calls **`application.RankingService.list`**.
11. `RankingService.list` creates a **`domain.PaperQuery`**, which checks the filters or fails
    with `InvalidQueryException`. It then calls **`PaperQuery.select`** on
    **`PaperRepository.findAll()`**: filter by category and `minScore`, best score first, then
    newest, then by id, at most `limit` papers.
12. `PaperController` maps each result with **`web.RankedPaperResponse.from`** and answers **200**
    with the JSON list. Any failure along the way reaches **`web.ApiExceptionHandler`**, which
    answers with the body `{code, message}`. Here that would be 400 `INVALID_QUERY`.

Because the ranker reads Kafka in the background, a GET sent right after the 202 can come too
early to show the new papers. The recording script waits for them before request 5. Changing the
profile (`PUT /api/profile`) has its own path: `ProfileController` calls
`RankingService.setProfile`, which publishes a `ProfileUpdatedEvent`. `RescoreListener` then calls
`RankingService.rescoreAll`, which makes the single `scoreAll` call from refactor 2.

Log lines from the after-refactor recording show the hops from step 4 to step 8 (times are
UTC-8):

```
19:45:44.587 [nio-8081-exec-4] CollectService: Fetch 5b631afd-49a7-4b50-a9e5-94ea974eac49: published 3 papers of cs.LG
19:45:44.601 [ntainer#0-0-C-1] RankingService: Stored paper 2612.17344 with score 0.0
19:45:44.643 [ntainer#0-0-C-1] RankingService: Stored paper 2612.17321 with score 0.5
19:45:44.644 [ntainer#0-0-C-1] RelevantPaperNotifier: Relevant paper 2612.17321 (score 0.50): A reliable AI-powered Kaplan-Meier estimator
19:45:44.646 [ntainer#0-0-C-1] RankingService: Stored paper 2612.17340 with score 0.5
19:45:44.646 [ntainer#0-0-C-1] RelevantPaperNotifier: Relevant paper 2612.17340 (score 0.50): Learning Electron Densities for Quantum-Informed Modeling of Biological Systems
```

The ranker stored the first paper 14 ms after the collector logged the fetch. The `nio-8081`
thread is the collector's HTTP request. The `ntainer#0-0-C-1` thread is the ranker's Kafka
listener.
