# arXiv Paper Triage

arXiv Paper Triage finds new research papers that match your interests. You give it keywords with
weights. One service fetches the newest papers of an arXiv category and publishes each one to
Kafka. A second service reads them, scores each paper against your keywords and lists the best
first. It is two Spring Boot 3 services (Java 21, Maven) that share no code and talk only through
Kafka. All storage is in memory.

It meets three requirements:

| Requirement              | How                                                                                                                 |
| ------------------------ | ------------------------------------------------------------------------------------------------------------------- |
| One public API call      | collector-service calls the [arXiv API](https://info.arxiv.org/help/api/index.html) at most once every 3 seconds    |
| One REST API of our own  | Fetch papers on collector-service (port 8081); set the profile and list ranked papers on ranker-service (port 8082) |
| One Kafka message broker | The collector publishes `PaperFetched` events to the topic `papers.fetched`, and the ranker consumes them           |

## Prerequisites

- **JDK 21.** Check with `java -version`.
- **Docker Desktop**, running. Check with `docker info`. Kafka runs in a container.
- **Git.**
- An internet connection: the first build downloads Maven and the dependencies, and fetching
  papers calls arXiv.

You do not need to install Maven: each service has its own Maven wrapper (`mvnw`, `mvnw.cmd`).

## Setup and run

Use three terminals: one in the repository root for Git, the tests and Docker, one for
ranker-service and one for collector-service. Each step gives the commands for Windows
PowerShell and for bash (on Windows, Git Bash).

### 1. Clone

```
git clone https://github.com/Osuede/arxiv-paper-triage.git
cd arxiv-paper-triage
```

### 2. Run the tests (optional)

The tests need neither Docker nor arXiv: they use an embedded Kafka broker and a fake paper
source. From the repository root, run them in each service.

Windows PowerShell:

```
cd collector-service
.\mvnw.cmd test
cd ..\ranker-service
.\mvnw.cmd test
cd ..
```

bash:

```
cd collector-service
./mvnw test
cd ../ranker-service
./mvnw test
cd ..
```

collector-service has 178 tests and ranker-service 232. Each run ends with
`Tests run: 178, Failures: 0, Errors: 0, Skipped: 0` (or 232) and `BUILD SUCCESS`. Some ERROR
lines in the output are expected, because some tests check failures.

### 3. Start Kafka

In the repository root (same command in PowerShell and bash):

```
docker compose up -d
docker compose ps
```

Under STATUS, `docker compose ps` first shows the container `arxiv-triage-kafka` as
`(health: starting)`. Run `docker compose ps` again until it shows `(healthy)`, usually after
about 10 seconds.

### 4. Start ranker-service (terminal 2)

In a second terminal, from the repository root.

Windows PowerShell:

```
cd ranker-service
.\mvnw.cmd spring-boot:run
```

bash:

```
cd ranker-service
./mvnw spring-boot:run
```

It is ready when it logs `Started RankerApplication` and then
`partitions assigned: [papers.fetched-0, papers.fetched-1, papers.fetched-2]`. Starting the ranker
first means it is already listening when the first papers arrive. If it is started after the
collector, it still reads every event already in the topic, because a new consumer group starts at
the oldest event.

### 5. Start collector-service (terminal 3)

In a third terminal, from the repository root.

Windows PowerShell:

```
cd collector-service
.\mvnw.cmd spring-boot:run
```

bash:

```
cd collector-service
./mvnw spring-boot:run
```

It is ready when it logs `Started CollectorApplication`.

### 6. Send the demo requests

[requests.http](requests.http) holds the demo requests, numbered in demo order.

1. In VS Code, install the extension **REST Client** (by Huachao Mao, id `humao.rest-client`).
2. Open `requests.http`. A **Send Request** link appears above each request.
3. Click **Send Request** on each request in order. The response opens in a panel on the right.

The file sets `@collector = http://localhost:8081` and `@ranker = http://localhost:8082` at the
top. Change them if you run a service on another port.

### 7. Stop everything

1. Press `Ctrl+C` in the collector and ranker terminals. If Windows asks
   `Terminate batch job (Y/N)?`, answer `Y`.
2. In the repository root, stop Kafka and delete its data:

   ```
   docker compose down -v
   ```

Both services keep everything in memory, so a restarted ranker has no papers and an empty
profile. While Kafka keeps running, a restarted ranker goes on reading where it stopped, so fetch
again to get papers. `down -v` deletes Kafka's data as well.

### Common problems

| Problem                                   | What you see                                                                                 | Fix                                                                                                                                       |
| ----------------------------------------- | -------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------- |
| Docker Desktop is not running             | `docker compose up -d` fails because it cannot connect to the Docker engine                  | Start Docker Desktop, wait until `docker info` works, and run the command again                                                           |
| Port 9092 is in use (often another Kafka) | `docker compose up -d` cannot start the container, and its error names port 9092             | Stop the other program or container (`docker ps` lists containers), then run the command again                                            |
| Port 8081 or 8082 is in use               | The service stops with `Web server failed to start. Port 8081 was already in use.` (or 8082) | Stop the program that uses the port (see below), or run the service on another port and change `@collector` or `@ranker` in requests.http |
| `429 RATE_LIMITED` on a fetch             | The collector answers 429 with a `Retry-After` header                                        | Expected: arXiv may be called only once every 3 seconds. Wait the given seconds                                                           |
| A list right after a fetch is empty       | `GET /api/papers` returns `[]`                                                               | The ranker reads Kafka in the background. Send the request again a moment later                                                           |

To find the program that uses a port, for example 8081:

- Windows PowerShell: `Get-Process -Id (Get-NetTCPConnection -LocalPort 8081 -State Listen).OwningProcess`
- Git Bash on Windows: `netstat -ano | grep LISTENING | grep :8081` (the last column is the process id)
- macOS or Linux: `lsof -i :8081`

To run a service on another port, for example 8083:
`.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--server.port=8083"` in PowerShell, or
`./mvnw spring-boot:run -Dspring-boot.run.arguments=--server.port=8083` in bash.

## Demo order

These are the requests in [requests.http](requests.http), in order:

| #   | Request                                                                  | Expected result                                                              |
| --- | ------------------------------------------------------------------------ | ---------------------------------------------------------------------------- |
| 1   | `PUT /api/profile` with `learning: 3, neural network: 2, transformer: 1` | 200, the stored profile. Set before fetching, so new papers can be announced |
| 2   | `GET /api/profile`                                                       | 200, the same profile                                                        |
| 3   | `POST /api/categories/cs.LG/fetch?max=3`                                 | 202 `{fetchId, category, published}`. The only real arXiv call               |
| 4   | The same fetch again, straight away                                      | 429 `RATE_LIMITED` with `Retry-After`; arXiv is not called                   |
| 5   | `GET /api/papers`                                                        | 200, the fetched papers, best score first                                    |
| 6   | `GET /api/papers?minScore=0.5`                                           | Only papers scoring at least 0.5                                             |
| 7   | `GET /api/papers?category=cs.LG`                                         | Only cs.LG papers                                                            |
| 8   | `GET /api/papers?limit=1`                                                | Only the best paper                                                          |
| 9   | `GET /api/papers/{paperId}`                                              | 200, one paper. Replace the id with one from response 5 first                |
| 10  | Fetch the unsupported category `xx.YY`                                   | 404 `CATEGORY_NOT_FOUND`                                                     |
| 11  | Fetch with `max=abc`                                                     | 400 `INVALID_MAX`                                                            |
| 12  | Fetch with `max=51`                                                      | 400 `INVALID_MAX`                                                            |
| 13  | List with `minScore=abc`                                                 | 400 `INVALID_QUERY`                                                          |
| 14  | List with `limit=0`                                                      | 400 `INVALID_QUERY`                                                          |
| 15  | `PUT /api/profile` with a weight of 0                                    | 400 `INVALID_PROFILE`                                                        |
| 16  | `GET /api/papers/nope`                                                   | 404 `PAPER_NOT_FOUND`                                                        |
| 17  | `GET /api/nope` on the collector                                         | 404 `ENDPOINT_NOT_FOUND`                                                     |
| 18  | `GET /api/nope` on the ranker                                            | 404 `ENDPOINT_NOT_FOUND`                                                     |
| 19  | `PUT /api/profile` with `diffusion: 2, uncertainty: 2, learning: 1`      | 200. Every stored paper is re-scored; nothing is announced                   |
| 20  | `GET /api/papers`                                                        | 200, the new scores and order                                                |

When a newly stored paper scores at least 0.5, the ranker announces it in its log:
`Relevant paper 2612.17321 (score 0.50): <title>`. arXiv's newest papers change over time, so
your papers, ids and scores will differ from the recorded runs in
[docs/responses-after-refactor.md](docs/responses-after-refactor.md).

## REST APIs

Every error from either service has the body `{"code": "...", "message": "..."}`. Errors that
Spring detects get the same body: 404 `ENDPOINT_NOT_FOUND` for an unknown URL, 405
`METHOD_NOT_ALLOWED` for a wrong method, 415 `UNSUPPORTED_MEDIA_TYPE` when the profile is not sent
as JSON, and 500 `INTERNAL_ERROR` for anything unexpected.

### collector-service, port 8081

| Method | Path                               | Parameters                                                                                                                   | Success                              | Errors                                                                                                                                            |
| ------ | ---------------------------------- | ---------------------------------------------------------------------------------------------------------------------------- | ------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------- |
| POST   | `/api/categories/{category}/fetch` | `category` (path): `cs.LG`, `cs.AI`, `cs.CL`, `cs.CV` or `stat.ML`, exact case. `max` (query, optional): 1 to 50, default 20 | 202 `{fetchId, category, published}` | 404 `CATEGORY_NOT_FOUND`, 400 `INVALID_MAX`, 429 `RATE_LIMITED` (with `Retry-After` in seconds), 502 `UPSTREAM_UNAVAILABLE`, 503 `PUBLISH_FAILED` |

### ranker-service, port 8082

| Method | Path                    | Parameters                                                                                                                    | Success                                                  | Errors                |
| ------ | ----------------------- | ----------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------- | --------------------- |
| PUT    | `/api/profile`          | JSON body `{"keywords": {"genomics": 3}}`: 1 to 20 keywords of up to 40 characters, each weight greater than 0 and at most 10 | 200 the profile as stored (keywords trimmed, lower case) | 400 `INVALID_PROFILE` |
| GET    | `/api/profile`          | none                                                                                                                          | 200 the profile                                          | none                  |
| GET    | `/api/papers`           | `category` (optional, exact match), `minScore` (0 to 1, default 0), `limit` (1 to 100, default 20)                            | 200 list of ranked papers, best score first, then newest | 400 `INVALID_QUERY`   |
| GET    | `/api/papers/{paperId}` | `paperId` (path): the arXiv id without version, for example `2612.17340`                                                      | 200 one ranked paper                                     | 404 `PAPER_NOT_FOUND` |

A ranked paper is `{paperId, title, authors, category, publishedAt, link, score}`. The full rules
are in [docs/spec.md](docs/spec.md), sections 5 and 7.

## Architecture

![Architecture](docs/uml/02-architecture.png)

- **collector-service** handles one use case. It checks the category and `max`, calls arXiv through
  a rate limiter, drops papers without an abstract or withdrawn papers, and publishes one
  `PaperFetched` event per paper to `papers.fetched`. The key is the `paperId`, and the topic has
  3 partitions.
- **ranker-service** consumes the topic. It scores each new paper with the configured scorer
  (`ranker.scorer`: `keyword`, the default, or `tfidf`) and stores it once per `paperId`. It
  announces papers that score at least `ranker.relevance-threshold` (0.5). An event it cannot
  read goes to the dead-letter topic `papers.fetched.DLT`.
- Each service has the packages `web`, `application`, `domain` and `infrastructure`, and the
  domain code does not depend on Spring, Kafka or storage. Each service declares its own copy of
  the `PaperFetched` record.

[REFACTORING.md](REFACTORING.md) follows one request through every class, from
`POST /api/categories/{category}/fetch` through Kafka to `GET /api/papers`.

### Use cases

![Use case diagram](docs/uml/01-use-case.png)

### Classes: collector-service

![Class diagram of collector-service](docs/uml/03-class-collector.png)

### Classes: ranker-service

![Class diagram of ranker-service](docs/uml/04-class-ranker.png)

### Sequence: from fetch to ranked list

![End-to-end sequence diagram](docs/uml/05-sequence-end-to-end.png)

The PlantUML sources are next to the images in [docs/uml/](docs/uml/).

## Design patterns

| Pattern                 | Classes                                                                                                                                        | Where                                                    | Why we used it                                                                                           |
| ----------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------- | -------------------------------------------------------------------------------------------------------- |
| Facade                  | `CollectService`, `RankingService`                                                                                                             | application, both services                               | One method per use case, so the controllers and the Kafka consumer stay thin                             |
| Adapter and Port        | `PaperSource` → `ArxivPaperSource` (with `ArxivFeedParser`); `PaperPublisher` → `KafkaPaperPublisher`; `ProfileStore` → `InMemoryProfileStore` | port in domain or application, adapter in infrastructure | arXiv's HTTP and Atom XML, Kafka and storage stay out of the core; tests plug in fakes                   |
| Decorator               | `RateLimitedPaperSource` wraps `ArxivPaperSource`                                                                                              | collector infrastructure                                 | Adds the 3-second arXiv limit without changing the arXiv adapter                                         |
| Chain of Responsibility | `PaperFilter` with `EmptyAbstractFilter`, then `WithdrawnFilter`                                                                               | collector domain, order set in `CollectorConfig`         | Each filter rule is its own class, and the order is set in one place                                     |
| Template Method         | `PaperFilter.accepts()` calls each filter's `passes()`, then the next filter                                                                   | collector domain                                         | A filter writes only its own rule; the chaining is written once                                          |
| Strategy                | `RelevanceScorer` with `KeywordScorer`, `TfIdfScorer`                                                                                          | ranker domain                                            | A new way to score is a new class; `RankingService` does not change                                      |
| Factory                 | `ScorerFactory`                                                                                                                                | ranker domain, used by `RankerConfig`                    | Picks the scorer from the `ranker.scorer` setting in one place                                           |
| Observer                | `PaperRelevantEvent` → `RelevantPaperNotifier`; `ProfileUpdatedEvent` → `RescoreListener`                                                      | ranker domain, infrastructure, application               | Announcing and re-scoring are added without changing the scoring or profile code                         |
| Repository              | `PaperRepository` → `InMemoryPaperRepository`                                                                                                  | ranker domain and infrastructure                         | Storage is a map today; a database could replace it without touching the domain                          |
| Publish-subscribe       | Topic `papers.fetched`: `KafkaPaperPublisher` publishes, `PaperConsumer` subscribes                                                            | both services                                            | The collector does not know who reads; the ranker can be stopped or added without changing the collector |
| Idempotent consumer     | `RankingService.score` with `PaperRepository.saveIfAbsent`                                                                                     | ranker                                                   | A redelivered event, or a newer version of a stored paper, changes nothing                               |
| Dead-letter topic       | `KafkaConsumerConfig` sends unreadable events to `papers.fetched.DLT`                                                                          | ranker infrastructure                                    | One bad message cannot block its partition, and it is kept for inspection                                |

## Project layout

```
arxiv-paper-triage/
├── docker-compose.yml       Kafka: one broker in KRaft mode on localhost:9092
├── requests.http            demo requests for the VS Code REST Client
├── collector-service/       Spring Boot app on port 8081, with its own pom.xml and Maven wrapper
│   └── src/main/java/com/example/collector/   web, application, domain, infrastructure
├── ranker-service/          Spring Boot app on port 8082, with its own pom.xml and Maven wrapper
│   └── src/main/java/com/example/ranker/      web, application, domain, infrastructure
├── docs/
│   ├── spec.md              requirements, use cases, API, Kafka event, acceptance criteria
│   ├── uml/                 PlantUML diagrams and their PNGs
│   ├── responses-before-refactor.md
│   └── responses-after-refactor.md
├── scripts/record_responses.py   records the demo requests and responses
├── REFACTORING.md
├── Prompts.md
└── CLAUDE.md
```
