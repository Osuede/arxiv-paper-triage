# Demo responses before the refactor

Recorded on 2026-12-11 at 21:13 UTC by sending the requests in [requests.http](../requests.http), in
order, to the running system: Kafka from `docker-compose.yml`, collector-service on port 8081 and
ranker-service on port 8082, both built from commit 52ec414.

How to read this record:

- **arXiv data changes over time.** The papers, ids, titles, authors and scores below are what
  arXiv returned on 2026-12-11, when its newest cs.LG papers were from 2026-12-10. The same
  requests sent later give other papers, so other ids and scores.
- Request 3 is the only call to arXiv. Request 4 was sent 0.6 s after it and the rate limiter
  refused it; requests 10 to 12 are refused before arXiv would be called.
- `fetchId` is a new random UUID on every fetch. `Retry-After` depends on how soon after the fetch
  request 4 is sent.
- The ranker reads the papers from Kafka in the background. Before request 5 the recording waited,
  without recording, until the ranker had stored the 3 published papers.
- Request 9 uses the first paper id in response 5.
- Responses show the status line and the `Content-Type`, `Retry-After` and `Allow` headers. The
  transport headers (`Date`, `Connection`, `Keep-Alive`, `Transfer-Encoding`, `Vary`) are left
  out. Spring sends no reason phrase, so each status line ends with the code. JSON bodies are
  pretty-printed here; the services send them on one line.
- Announcements appear in the ranker's log, not in a response. The log lines are at the end.

## 1. Set the interest profile (before fetching, so new papers get announced)

**Request**

```http
PUT http://localhost:8082/api/profile
Content-Type: application/json

{
  "keywords": {
    "learning": 3,
    "neural network": 2,
    "transformer": 1
  }
}
```

**Response**

```http
HTTP/1.1 200
Content-Type: application/json

{
  "keywords": {
    "learning": 3.0,
    "neural network": 2.0,
    "transformer": 1.0
  }
}
```

## 2. Get the profile

**Request**

```http
GET http://localhost:8082/api/profile
```

**Response**

```http
HTTP/1.1 200
Content-Type: application/json

{
  "keywords": {
    "learning": 3.0,
    "neural network": 2.0,
    "transformer": 1.0
  }
}
```

## 3. Fetch the 3 newest cs.LG papers (real arXiv call)

**Request**

```http
POST http://localhost:8081/api/categories/cs.LG/fetch?max=3
```

**Response**

```http
HTTP/1.1 202
Content-Type: application/json

{
  "fetchId": "862f178b-2cee-41aa-8685-63df11e8dbe3",
  "category": "cs.LG",
  "published": 3
}
```

## 4. Fetch again straight away (expect 429 RATE_LIMITED, arXiv is not called)

**Request**

```http
POST http://localhost:8081/api/categories/cs.LG/fetch?max=3
```

**Response**

```http
HTTP/1.1 429
Retry-After: 3
Content-Type: application/json

{
  "code": "RATE_LIMITED",
  "message": "arXiv may be called again in 3 s"
}
```

## 5. List papers, best first

**Request**

```http
GET http://localhost:8082/api/papers
```

**Response**

```http
HTTP/1.1 200
Content-Type: application/json

[
  {
    "paperId": "2612.17340",
    "title": "Learning Electron Densities for Quantum-Informed Modeling of Biological Systems",
    "authors": [
      "Alejandro J. Garza",
      "Duccio Malinverni",
      "Nidhin Thomas",
      "Franco Pellegrini",
      "Debojyoti Das",
      "Ishan Nadkarni",
      "Mario Geiger",
      "Mohammad Ghazi-Vakili",
      "Roman Zubatyuk",
      "Darcie Miller",
      "M. Madan Babu",
      "Emine Kucukbenli",
      "Christoph Gorgulla"
    ],
    "category": "cs.LG",
    "publishedAt": "2026-12-10T18:59:51Z",
    "link": "http://arxiv.org/abs/2612.17340v1",
    "score": 0.5
  },
  {
    "paperId": "2612.17321",
    "title": "A reliable AI-powered Kaplan-Meier estimator",
    "authors": [
      "Rebecca Farina",
      "Allen Goodman",
      "Nikita Makarov",
      "Clara Fannjiang"
    ],
    "category": "cs.LG",
    "publishedAt": "2026-12-10T18:58:07Z",
    "link": "http://arxiv.org/abs/2612.17321v1",
    "score": 0.5
  },
  {
    "paperId": "2612.17344",
    "title": "SoPhy: Physically Plausible Video Generation via Self-Distillation",
    "authors": [
      "Md Haider Zama",
      "David Romero",
      "Salman Khan",
      "Ivan Laptev",
      "Fabio Pizzati"
    ],
    "category": "cs.LG",
    "publishedAt": "2026-12-10T18:59:55Z",
    "link": "http://arxiv.org/abs/2612.17344v1",
    "score": 0.0
  }
]
```

## 6. List papers scoring at least 0.5

**Request**

```http
GET http://localhost:8082/api/papers?minScore=0.5
```

**Response**

```http
HTTP/1.1 200
Content-Type: application/json

[
  {
    "paperId": "2612.17340",
    "title": "Learning Electron Densities for Quantum-Informed Modeling of Biological Systems",
    "authors": [
      "Alejandro J. Garza",
      "Duccio Malinverni",
      "Nidhin Thomas",
      "Franco Pellegrini",
      "Debojyoti Das",
      "Ishan Nadkarni",
      "Mario Geiger",
      "Mohammad Ghazi-Vakili",
      "Roman Zubatyuk",
      "Darcie Miller",
      "M. Madan Babu",
      "Emine Kucukbenli",
      "Christoph Gorgulla"
    ],
    "category": "cs.LG",
    "publishedAt": "2026-12-10T18:59:51Z",
    "link": "http://arxiv.org/abs/2612.17340v1",
    "score": 0.5
  },
  {
    "paperId": "2612.17321",
    "title": "A reliable AI-powered Kaplan-Meier estimator",
    "authors": [
      "Rebecca Farina",
      "Allen Goodman",
      "Nikita Makarov",
      "Clara Fannjiang"
    ],
    "category": "cs.LG",
    "publishedAt": "2026-12-10T18:58:07Z",
    "link": "http://arxiv.org/abs/2612.17321v1",
    "score": 0.5
  }
]
```

## 7. List papers of one category

**Request**

```http
GET http://localhost:8082/api/papers?category=cs.LG
```

**Response**

```http
HTTP/1.1 200
Content-Type: application/json

[
  {
    "paperId": "2612.17340",
    "title": "Learning Electron Densities for Quantum-Informed Modeling of Biological Systems",
    "authors": [
      "Alejandro J. Garza",
      "Duccio Malinverni",
      "Nidhin Thomas",
      "Franco Pellegrini",
      "Debojyoti Das",
      "Ishan Nadkarni",
      "Mario Geiger",
      "Mohammad Ghazi-Vakili",
      "Roman Zubatyuk",
      "Darcie Miller",
      "M. Madan Babu",
      "Emine Kucukbenli",
      "Christoph Gorgulla"
    ],
    "category": "cs.LG",
    "publishedAt": "2026-12-10T18:59:51Z",
    "link": "http://arxiv.org/abs/2612.17340v1",
    "score": 0.5
  },
  {
    "paperId": "2612.17321",
    "title": "A reliable AI-powered Kaplan-Meier estimator",
    "authors": [
      "Rebecca Farina",
      "Allen Goodman",
      "Nikita Makarov",
      "Clara Fannjiang"
    ],
    "category": "cs.LG",
    "publishedAt": "2026-12-10T18:58:07Z",
    "link": "http://arxiv.org/abs/2612.17321v1",
    "score": 0.5
  },
  {
    "paperId": "2612.17344",
    "title": "SoPhy: Physically Plausible Video Generation via Self-Distillation",
    "authors": [
      "Md Haider Zama",
      "David Romero",
      "Salman Khan",
      "Ivan Laptev",
      "Fabio Pizzati"
    ],
    "category": "cs.LG",
    "publishedAt": "2026-12-10T18:59:55Z",
    "link": "http://arxiv.org/abs/2612.17344v1",
    "score": 0.0
  }
]
```

## 8. List only the best paper

**Request**

```http
GET http://localhost:8082/api/papers?limit=1
```

**Response**

```http
HTTP/1.1 200
Content-Type: application/json

[
  {
    "paperId": "2612.17340",
    "title": "Learning Electron Densities for Quantum-Informed Modeling of Biological Systems",
    "authors": [
      "Alejandro J. Garza",
      "Duccio Malinverni",
      "Nidhin Thomas",
      "Franco Pellegrini",
      "Debojyoti Das",
      "Ishan Nadkarni",
      "Mario Geiger",
      "Mohammad Ghazi-Vakili",
      "Roman Zubatyuk",
      "Darcie Miller",
      "M. Madan Babu",
      "Emine Kucukbenli",
      "Christoph Gorgulla"
    ],
    "category": "cs.LG",
    "publishedAt": "2026-12-10T18:59:51Z",
    "link": "http://arxiv.org/abs/2612.17340v1",
    "score": 0.5
  }
]
```

## 9. Get one paper by id

**Request**

```http
GET http://localhost:8082/api/papers/2612.17340
```

**Response**

```http
HTTP/1.1 200
Content-Type: application/json

{
  "paperId": "2612.17340",
  "title": "Learning Electron Densities for Quantum-Informed Modeling of Biological Systems",
  "authors": [
    "Alejandro J. Garza",
    "Duccio Malinverni",
    "Nidhin Thomas",
    "Franco Pellegrini",
    "Debojyoti Das",
    "Ishan Nadkarni",
    "Mario Geiger",
    "Mohammad Ghazi-Vakili",
    "Roman Zubatyuk",
    "Darcie Miller",
    "M. Madan Babu",
    "Emine Kucukbenli",
    "Christoph Gorgulla"
  ],
  "category": "cs.LG",
  "publishedAt": "2026-12-10T18:59:51Z",
  "link": "http://arxiv.org/abs/2612.17340v1",
  "score": 0.5
}
```

## 10. Error: unsupported category (404 CATEGORY_NOT_FOUND)

**Request**

```http
POST http://localhost:8081/api/categories/xx.YY/fetch
```

**Response**

```http
HTTP/1.1 404
Content-Type: application/json

{
  "code": "CATEGORY_NOT_FOUND",
  "message": "Category 'xx.YY' is not supported"
}
```

## 11. Error: max that is not a number (400 INVALID_MAX)

**Request**

```http
POST http://localhost:8081/api/categories/cs.LG/fetch?max=abc
```

**Response**

```http
HTTP/1.1 400
Content-Type: application/json

{
  "code": "INVALID_MAX",
  "message": "max must be a whole number from 1 to 50, but was 'abc'"
}
```

## 12. Error: max out of range (400 INVALID_MAX)

**Request**

```http
POST http://localhost:8081/api/categories/cs.LG/fetch?max=51
```

**Response**

```http
HTTP/1.1 400
Content-Type: application/json

{
  "code": "INVALID_MAX",
  "message": "max must be from 1 to 50, but was 51"
}
```

## 13. Error: minScore that is not a number (400 INVALID_QUERY)

**Request**

```http
GET http://localhost:8082/api/papers?minScore=abc
```

**Response**

```http
HTTP/1.1 400
Content-Type: application/json

{
  "code": "INVALID_QUERY",
  "message": "minScore must be a number from 0 to 1, but was 'abc'"
}
```

## 14. Error: limit out of range (400 INVALID_QUERY)

**Request**

```http
GET http://localhost:8082/api/papers?limit=0
```

**Response**

```http
HTTP/1.1 400
Content-Type: application/json

{
  "code": "INVALID_QUERY",
  "message": "limit must be from 1 to 100, but was 0"
}
```

## 15. Error: bad profile body, a weight of 0 (400 INVALID_PROFILE)

**Request**

```http
PUT http://localhost:8082/api/profile
Content-Type: application/json

{
  "keywords": {
    "learning": 0
  }
}
```

**Response**

```http
HTTP/1.1 400
Content-Type: application/json

{
  "code": "INVALID_PROFILE",
  "message": "The weight of 'learning' must be greater than 0 and at most 10, but was 0.0"
}
```

## 16. Error: unknown paper id (404 PAPER_NOT_FOUND)

**Request**

```http
GET http://localhost:8082/api/papers/nope
```

**Response**

```http
HTTP/1.1 404
Content-Type: application/json

{
  "code": "PAPER_NOT_FOUND",
  "message": "No paper with id 'nope' is stored"
}
```

## 17. Error: unknown URL on the collector (404 ENDPOINT_NOT_FOUND)

**Request**

```http
GET http://localhost:8081/api/nope
```

**Response**

```http
HTTP/1.1 404
Content-Type: application/json

{
  "code": "ENDPOINT_NOT_FOUND",
  "message": "No endpoint GET /api/nope"
}
```

## 18. Error: unknown URL on the ranker (404 ENDPOINT_NOT_FOUND)

**Request**

```http
GET http://localhost:8082/api/nope
```

**Response**

```http
HTTP/1.1 404
Content-Type: application/json

{
  "code": "ENDPOINT_NOT_FOUND",
  "message": "No endpoint GET /api/nope"
}
```

## 19. Update the profile: every stored paper is re-scored, nothing is announced

**Request**

```http
PUT http://localhost:8082/api/profile
Content-Type: application/json

{
  "keywords": {
    "diffusion": 2,
    "uncertainty": 2,
    "learning": 1
  }
}
```

**Response**

```http
HTTP/1.1 200
Content-Type: application/json

{
  "keywords": {
    "diffusion": 2.0,
    "uncertainty": 2.0,
    "learning": 1.0
  }
}
```

## 20. List papers again: the new scores and order

**Request**

```http
GET http://localhost:8082/api/papers
```

**Response**

```http
HTTP/1.1 200
Content-Type: application/json

[
  {
    "paperId": "2612.17344",
    "title": "SoPhy: Physically Plausible Video Generation via Self-Distillation",
    "authors": [
      "Md Haider Zama",
      "David Romero",
      "Salman Khan",
      "Ivan Laptev",
      "Fabio Pizzati"
    ],
    "category": "cs.LG",
    "publishedAt": "2026-12-10T18:59:55Z",
    "link": "http://arxiv.org/abs/2612.17344v1",
    "score": 0.4
  },
  {
    "paperId": "2612.17340",
    "title": "Learning Electron Densities for Quantum-Informed Modeling of Biological Systems",
    "authors": [
      "Alejandro J. Garza",
      "Duccio Malinverni",
      "Nidhin Thomas",
      "Franco Pellegrini",
      "Debojyoti Das",
      "Ishan Nadkarni",
      "Mario Geiger",
      "Mohammad Ghazi-Vakili",
      "Roman Zubatyuk",
      "Darcie Miller",
      "M. Madan Babu",
      "Emine Kucukbenli",
      "Christoph Gorgulla"
    ],
    "category": "cs.LG",
    "publishedAt": "2026-12-10T18:59:51Z",
    "link": "http://arxiv.org/abs/2612.17340v1",
    "score": 0.2
  },
  {
    "paperId": "2612.17321",
    "title": "A reliable AI-powered Kaplan-Meier estimator",
    "authors": [
      "Rebecca Farina",
      "Allen Goodman",
      "Nikita Makarov",
      "Clara Fannjiang"
    ],
    "category": "cs.LG",
    "publishedAt": "2026-12-10T18:58:07Z",
    "link": "http://arxiv.org/abs/2612.17321v1",
    "score": 0.2
  }
]
```

## Log lines from the run

Not a request: the lines of both services' logs that show the fetch, the scoring and the
announcements, shortened to time (UTC-8), thread, class and message. Two papers reached the
relevance threshold (0.5) when they arrived and were announced. The re-score after request 19
announced nothing.

Collector:

```text
13:13:32.364 [nio-8081-exec-3] CollectService: Fetch 862f178b-2cee-41aa-8685-63df11e8dbe3: published 3 papers of cs.LG
```

Ranker:

```text
13:13:31.759 [nio-8082-exec-3] RankingService: Re-scored 0 papers
13:13:32.376 [ntainer#0-0-C-1] RankingService: Stored paper 2612.17344 with score 0.0
13:13:32.398 [ntainer#0-0-C-1] RankingService: Stored paper 2612.17321 with score 0.5
13:13:32.399 [ntainer#0-0-C-1] RelevantPaperNotifier: Relevant paper 2612.17321 (score 0.50): A reliable AI-powered Kaplan-Meier estimator
13:13:32.400 [ntainer#0-0-C-1] RankingService: Stored paper 2612.17340 with score 0.5
13:13:32.400 [ntainer#0-0-C-1] RelevantPaperNotifier: Relevant paper 2612.17340 (score 0.50): Learning Electron Densities for Quantum-Informed Modeling of Biological Systems
13:13:32.819 [nio-8082-exec-1] RankingService: Re-scored 3 papers
```
