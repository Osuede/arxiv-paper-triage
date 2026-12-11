Read CLAUDE.md, docs/spec.md, and everything in docs/uml/.

STEP 1: Review the design before building anything. Do not write any
application code yet.

- Read docs/spec.md as a skeptical reviewer. Does the project make sense as
  described: two services, Kafka between them, one public API call, one REST
  API of our own? Look for contradictions, gaps, rules that cannot work as
  written, and acceptance criteria that do not match the use cases or the API.
- Check every diagram in docs/uml/ against the spec and against each other:
  class names, method names, packages, the Kafka event fields, and the
  error codes. Check that the PlantUML syntax is valid.
- Render the .puml files to PNGs in docs/uml/ if PlantUML and Graphviz are
  installed. If not, tell me and skip the rendering.
- Report what you found as a short list: what is wrong, why it matters, and
  the fix you propose. Do NOT edit docs/spec.md or the .puml files yourself.
  STOP and wait for me to say which fixes to apply.

After I approve, apply the agreed fixes to the docs, commit them, and then
continue with STEPS 2 to 4 without stopping in between:

STEP 2: Create docker-compose.yml in the repo root with a single-broker
Kafka (KRaft mode, no Zookeeper) on port 9092.

STEP 3: Set up the collector-service Maven project (Spring Boot 3, Java 21,
web, spring-kafka, and spring-kafka-test for tests) in the collector-service
folder.

STEP 4: Build ONLY the collector-service domain package, following
docs/uml/03-class-collector.puml exactly: Paper, PaperSource, PaperFilter with
EmptyAbstractFilter and WithdrawnFilter, CategoryCatalog, and the exceptions.
Write unit tests for each class. Run the tests.

Then stop and summarize what you built, which pattern each class implements,
and anything in the docs you found unclear or inconsistent.

Git: the remote is https://github.com/Osuede/arxiv-paper-triage (branch main).
After each completed step, once the tests pass, commit with a clear message
and push to origin. Commits must use my configured git identity as the only
author. Do not add a Co-Authored-By trailer or any other attribution line.
