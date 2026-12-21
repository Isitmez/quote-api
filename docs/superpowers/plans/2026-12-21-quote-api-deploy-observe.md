# Quote API – Deploy and Observe Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A small Spring Boot "random quote" REST API that is packaged with Docker, built, tested and packaged by GitHub Actions, monitored with Prometheus + Grafana, and has its logs in Grafana Loki (bonus tool). Together these satisfy every requirement and every "plus" item of the ESOF401 final assignment.

**Architecture:**
- One Spring Boot app with three business endpoints plus Actuator.
- Actuator gives `/actuator/health` and `/actuator/prometheus`; Spring Boot structured logging writes one JSON line per event to stdout.
- `docker-compose.yml` starts:
  - the app
  - Prometheus, which scrapes the app and evaluates alert rules
  - Loki
  - Grafana Alloy, which ships container logs to Loki
  - Grafana, with datasources and dashboard provisioned from files so nothing is clicked by hand
- GitHub Actions runs build → test → package and pushes the image to GHCR.

**Tech Stack:** Java 21, current stable Spring Boot 4.x (Spring MVC, Validation, Actuator, `micrometer-registry-prometheus`), Maven wrapper, JUnit 5 + MockMvc; Docker + Compose; GitHub Actions; Prometheus; Grafana; Grafana Loki; Grafana Alloy.

**Spec:** `docs/assignment.pdf` (ESOF401 Final Assignment – "From Code to Production"). Read it before Task 1. Grading:

| Criterion | Points |
|---|---|
| App and repo | 10 |
| Tool configuration (3 × 15) | 45 |
| End-to-end demo | 15 |
| Diagram + config explanation | 15 |
| Tool justification | 5 |
| Reproducibility + report | 10 |
| Bonus 4th tool | +5 (total capped at 100) |

## Global Constraints

- **Student identity:** name `<<STUDENT_NAME>>`, ID `<<STUDENT_ID>>`. These must appear in the startup log line and in the Grafana dashboard title (assignment §4 "Evidence").
- **Business endpoints**, exactly three:
  - `GET /quotes/random`
  - `POST /quotes`
  - `GET /quotes/{id}`
- **Actuator exposure:** only `health` and `prometheus`. The README states that these two are framework endpoints for observability, not business endpoints.
- **Package and artifact:** base package `edu.esof401.quoteapi`, artifactId `quote-api`, `spring.application.name=quote-api`.
- **Error responses:** RFC 9457 Problem Details via `spring.mvc.problemdetails.enabled=true`. Never put a stack trace in a response body.
- **Validation:** `text` must be non-blank and at most 500 characters; `author` must be non-blank and at most 100 characters.
- **Logs:** set `logging.structured.format.console=logstash`, which gives one JSON object per line with a flat `level` key (`INFO` / `WARN` / `ERROR`). Do not use `ecs`: its dotted or nested level key makes the Loki extraction version-dependent.
- **Log levels by status:** 4xx responses log at `WARN`, 5xx at `ERROR`, and successful business operations at `INFO`.
- **Metric tags:** `management.metrics.tags.application=quote-api`, and `management.metrics.distribution.percentiles-histogram.http.server.requests=true` so p95 can be computed in Prometheus.
- **Ports:**

  | Service | Port |
  |---|---|
  | App | 8080 |
  | Prometheus | 9090 |
  | Grafana | 3000 |
  | Loki | 3100 |
  | Alloy UI | 12345 |

- **Image tags:** every Docker image is pinned to an explicit version tag, never `:latest`. Check the current stable tag on Docker Hub when writing it.
- **Secrets:** nothing secret goes into git. `GRAFANA_ADMIN_PASSWORD` lives in `.env`, which is gitignored; commit `.env.example` instead. Compose uses `${GRAFANA_ADMIN_PASSWORD:?Copy .env.example to .env}` so that a missing `.env` fails with a clear message.
- **Reproducibility:** from a fresh clone, `cp .env.example .env && docker compose up -d --build` brings everything up, with the Grafana dashboard and both datasources already present.
- **Seed data:** quotes only from authors who died before 1900, to avoid copyright issues.
- **Language:** code, comments, README and docs are in English.
- **Git:** commit after every task. Do not `git push`; the student pushes.

## Review Focus

1. **Bad `{id}` input.** `GET /quotes/abc` or `GET /quotes/99999999999999999999` must return `400`/`404` as a Problem Detail, never `500`. Test in Task 2.
2. **Malformed POST.** Broken JSON, a missing field, a wrong Content-Type or an over-long text must return `400`/`415` with Problem Details, never `500`. Test in Task 2.
3. **Unknown paths.** 404s and bot scanners must not create new `uri` label values in Prometheus; Spring collapses them to a fixed value. Test in Task 3.
4. **Windows checkout.** The `mvnw` file loses its executable bit and gets CRLF line endings, and then CI fails with "Permission denied" or `\r` errors. Fix with `.gitattributes` and `git update-index --chmod=+x mvnw`, then check in Task 5.
5. **Fresh machine.** The instructor clones and runs the project. The dashboard must appear without any clicking, and a missing `.env` must fail loudly. Verified in Task 8.

---

## File Structure

```
pom.xml  mvnw  mvnw.cmd  .mvn/wrapper/*
.gitattributes  .gitignore  .dockerignore
src/main/java/edu/esof401/quoteapi/
  QuoteApiApplication.java      main + startup log (ApplicationReadyEvent)
  Quote.java                    record Quote(long id, String text, String author)
  NewQuoteRequest.java          record with validation annotations
  QuoteStore.java               in-memory store + seed data + custom metrics
  QuoteController.java          the 3 endpoints + fault-injection header
  ApiExceptionHandler.java      ProblemDetail handlers + WARN/ERROR logging
src/main/resources/application.properties
src/test/java/edu/esof401/quoteapi/
  QuoteStoreTest.java
  QuoteControllerTest.java
  ObservabilityTest.java
scripts/generate_traffic.py     stdlib-only Python traffic generator
Dockerfile  docker-compose.yml  .env.example
.github/workflows/ci.yml
prometheus/prometheus.yml  prometheus/alert.rules.yml
grafana/provisioning/datasources/datasources.yml
grafana/provisioning/dashboards/dashboards.yml
grafana/dashboards/quote-api.json
loki/loki-config.yaml
alloy/config.alloy
README.md
docs/architecture.md (+ architecture.png)
docs/configuration-explained.md  docs/tool-choices.md  docs/report-outline.md
```

---

### Task 1: Scaffold and in-memory quote store

**Files:**
- Create the project from Spring Initializr (Maven, Java 21, current stable Boot 4.x). Dependencies: Spring Web (MVC), Validation, Actuator, Prometheus.
- Create: `Quote.java`, `QuoteStore.java`, `.gitattributes`, `.gitignore`
- Test: `QuoteStoreTest.java`

**Interfaces:**
- Produces: `record Quote(long id, String text, String author)`
- Produces: `@Component QuoteStore` with these methods:
  - `Quote add(String text, String author)`
  - `Optional<Quote> findById(long id)`
  - `Quote random()`
  - `int size()`
- Constructor: `QuoteStore(MeterRegistry registry)`. It seeds 10 quotes (ids 1–10) and registers:
  - gauge `quotes.stored`, exposed as `quotes_stored`
  - counters `quotes.served` and `quotes.created`, exposed as `quotes_served_total` and `quotes_created_total`
- `random()` and `findById` hits increment `quotes.served`; `add` increments `quotes.created`.
- Storage: `ConcurrentHashMap<Long, Quote>` with an `AtomicLong` id sequence. Add the comment `// shortcut: in-memory, lost on restart; use a database (e.g. PostgreSQL + JPA) for real persistence`.

- [ ] **Step 1:** `git init`. Commit the Initializr output.
- [ ] **Step 2:** Add `.gitattributes` with `mvnw text eol=lf`, `*.sh text eol=lf` and `*.cmd text eol=crlf`. Run `git update-index --chmod=+x mvnw`. Add `.env` to `.gitignore`.
- [ ] **Step 3: Write the failing tests.** Construct the store with `new SimpleMeterRegistry()`; no Spring context is needed.
  - `seededWithTenQuotes`: `size() == 10`, and `findById(1)` is present.
  - `addAssignsNextIdAndIsFindable`: `add("t","a").id() == 11`, and `findById(11)` returns the same quote.
  - `missingIdIsEmpty`: `findById(9999).isEmpty()`.
  - `randomReturnsAStoredQuote`: the quote returned by `random()` is also returned by `findById` with its id.
  - `parallelAddsGetUniqueIds`: 1000 `add` calls on `IntStream.range(0,1000).parallel()` produce 1000 distinct ids, and `size() == 1010`.
  - `countersCount`: after one `random()` and one `add`, the registry's `quotes.served` count is `1.0`, `quotes.created` is `1.0`, and the `quotes.stored` gauge is `11.0`.
- [ ] **Step 4:** Run `./mvnw -q test -Dtest=QuoteStoreTest`. Expected: FAIL.
- [ ] **Step 5:** Implement. **Step 6:** Run the tests again. Expected: PASS.
- [ ] **Step 7:** Commit `"feat: in-memory quote store with custom metrics"`.

---

### Task 2: REST API, Problem Details and logging

**Files:**
- Create: `NewQuoteRequest.java`, `QuoteController.java`, `ApiExceptionHandler.java`
- Modify: `application.properties`, `QuoteApiApplication.java`
- Test: `QuoteControllerTest.java` (`@SpringBootTest` + `@AutoConfigureMockMvc`; Boot 4 moved some test-annotation packages, so let the compiler and IDE resolve the imports)

**Interfaces:**
- Consumes: `QuoteStore` (Task 1).
- Produces: `record NewQuoteRequest(@NotBlank @Size(max=500) String text, @NotBlank @Size(max=100) String author)`.
- Endpoints:
  - `GET /quotes/random` → 200 with the `Quote` JSON.
  - `GET /quotes/{id}` → 200, or 404 when the id is missing.
  - `POST /quotes` → 201, with a `Location: /quotes/{id}` header and the created `Quote` in the body.
- Fault injection: the header `X-Simulate-Failure: 1` on `GET /quotes/random` throws `IllegalStateException("simulated failure")`. This exists for the demo and the alert; document it in the README.
- `ApiExceptionHandler`: a `@RestControllerAdvice` that extends `ResponseEntityExceptionHandler`.
  - Override `handleExceptionInternal` to log `WARN` with method, path, status and exception class.
  - Add `@ExceptionHandler(MethodArgumentTypeMismatchException.class)` → 400.
  - Add `@ExceptionHandler(Exception.class)` → log `ERROR` with the exception, then return a 500 `ProblemDetail` whose detail is `"internal error"`.
  - Throw a missing quote as `new ResponseStatusException(NOT_FOUND, "quote " + id + " not found")`.
- `QuoteApiApplication`: on `ApplicationReadyEvent`, log `INFO "service started by <<STUDENT_NAME>> (<<STUDENT_ID>>)"`.
- `application.properties` contains, per Global Constraints:
  - the application name
  - `logging.structured.format.console=logstash`
  - `spring.mvc.problemdetails.enabled=true`
  - `server.error.include-stacktrace=never`

- [ ] **Step 1: Write the failing tests** (MockMvc):
  - `randomReturnsQuote`: 200; `$.id`, `$.text` and `$.author` exist.
  - `getByIdReturnsQuote`: `GET /quotes/1` gives 200 with `$.id == 1`.
  - `missingIdIs404ProblemDetail`: `GET /quotes/9999` gives 404 with content type `application/problem+json` and `$.status == 404`.
  - `nonNumericIdIs400`: `GET /quotes/abc` gives 400, problem+json.
  - `overflowIdIs400`: `GET /quotes/99999999999999999999` gives 400.
  - `createReturns201AndLocation`: POST `{"text":"Know thyself","author":"Socrates"}` gives 201. The `Location` header matches `/quotes/\d+`, and a GET on that location returns the same text.
  - `invalidBodiesAre400`, parameterized over: `{}`, `{"text":"","author":"x"}`, `{"text":"x"}`, a 501-character text, `{"text":"x","author":"<101 chars>"}`, and the raw string `not json`. Each gives 400, problem+json.
  - `wrongContentTypeIs415`: `text/plain` body gives 415.
  - `simulatedFailureIs500WithoutStackTrace`: the header gives 500. `$.detail == "internal error"`, and the body does not contain `"at edu.esof401"` or `"Exception"`.
  - `healthIsUp`: `GET /actuator/health` gives 200 with `$.status == "UP"`.
- [ ] **Step 2:** Run the tests. Expected: FAIL. **Step 3:** Implement. **Step 4:** Run `./mvnw -q verify`. Expected: PASS.
- [ ] **Step 5:** Run `./mvnw spring-boot:run` and call `curl localhost:8080/quotes/abc`. Check that the console shows JSON lines with `"level":"WARN"`, and that the startup line contains the student ID.
- [ ] **Step 6:** Commit `"feat: quote REST API with problem details and structured logs"`.

---

### Task 3: Actuator metrics configuration

**Files:**
- Modify: `application.properties`
- Test: `ObservabilityTest.java`

**Interfaces:**
- Produces, at `/actuator/prometheus`:
  - `http_server_requests_seconds_count` and `http_server_requests_seconds_bucket`, with labels `method`, `uri`, `status`, `outcome`, `exception`, `application`
  - `quotes_served_total`, `quotes_created_total` and `quotes_stored`
  - the `jvm_*` metrics
- The `application="quote-api"` label is on every metric.

- [ ] **Step 1:** Add the properties:
  - `management.endpoints.web.exposure.include=health,prometheus`
  - `management.metrics.tags.application=quote-api`
  - `management.metrics.distribution.percentiles-histogram.http.server.requests=true`
- [ ] **Step 2: Write the failing tests** (MockMvc; read `/actuator/prometheus` as a string):
  - `prometheusExposesHttpHistogram`: after a `GET /quotes/1`, the body contains `http_server_requests_seconds_bucket` and a line with `uri="/quotes/{id}"` and `application="quote-api"`.
  - `customMetricsExposed`: the body contains `quotes_served_total`, `quotes_created_total` and `quotes_stored`.
  - `unknownPathDoesNotBecomeALabel`: after `GET /wp-admin/setup.php` (404), the body does not contain `wp-admin`.
  - `onlyHealthAndPrometheusExposed`: `GET /actuator/env` gives 404.
- [ ] **Step 3:** Run the tests. Expected: PASS once Step 1's properties are in place. If `unknownPathDoesNotBecomeALabel` fails, set `spring.web.resources.add-mappings=false` so that unmatched paths get the `NOT_FOUND` uri.
- [ ] **Step 4:** Commit `"feat: expose Prometheus metrics with latency histogram"`.

---

### Task 4: Docker packaging (app only)

**Files:**
- Create: `Dockerfile`, `.dockerignore`, `docker-compose.yml` (service `app` only for now), `.env.example`

**Interfaces:**
- Produces: compose service `app` with `container_name: quote-api` on port 8080. Prometheus and Loki depend on these names.

- [ ] **Step 1: Dockerfile**, multi-stage:
  - **Build stage** (`eclipse-temurin:21-jdk`): copy `mvnw`, `.mvn` and `pom.xml` first and run `./mvnw -B dependency:go-offline` for layer caching. Then copy `src` and run `./mvnw -B -DskipTests package`. Tests run in the CI test stage.
  - **Runtime stage** (`eclipse-temurin:21-jre`): copy the jar, run as a non-root user, `EXPOSE 8080`, and start with `ENTRYPOINT ["java","-XX:MaxRAMPercentage=75","-jar","/app/app.jar"]`.
- [ ] **Step 2: Healthcheck.** Run `docker run --rm eclipse-temurin:<tag>-jre sh -c 'command -v curl wget'`. If neither tool exists, install `curl` in the runtime stage with `apt-get install -y --no-install-recommends curl` and remove the apt lists afterwards. Then add `HEALTHCHECK CMD curl -fs http://localhost:8080/actuator/health || exit 1` with a `--start-period` of 40s, because the JVM starts slowly.
- [ ] **Step 3:** In `.dockerignore`, list `.git`, `target`, `.env`, `docs`, `grafana`, `prometheus`, `loki`, `alloy` and `scripts`. Create `.env.example` with `GRAFANA_ADMIN_PASSWORD=change-me`. In compose, give the app `mem_limit: 512m`.
- [ ] **Step 4: Verify.** Run `cp .env.example .env && docker compose up -d --build`. Within about 60 s, `docker inspect --format '{{.State.Health.Status}}' quote-api` prints `healthy`. `curl -s localhost:8080/quotes/random` returns a quote. `docker logs quote-api` shows JSON lines and the startup line with the student ID.
- [ ] **Step 5:** Commit `"build: multi-stage Dockerfile and compose for the app"`.

---

### Task 5: GitHub Actions pipeline (build → test → package → push)

**Files:**
- Create: `.github/workflows/ci.yml`

**Interfaces:**
- Produces: the image `ghcr.io/<owner>/<repo>`, lowercased by `docker/metadata-action`, with tags `latest` (on main only) and `sha-<short>`.

- [ ] **Step 1: Write the workflow.**
  - Triggers: `push` to `main`, `pull_request` and `workflow_dispatch`. Top-level `permissions: contents: read`.
  - Three jobs, so the UI shows three stages:
    - **`build`:** checkout, then `actions/setup-java` (temurin 21, `cache: maven`), then `./mvnw -B -DskipTests package`.
    - **`test`** (`needs: build`): `./mvnw -B verify`. Upload `target/surefire-reports` with `actions/upload-artifact` using `if: always()`, so failures can be inspected.
    - **`package`** (`needs: test`, `permissions: packages: write`): `docker/setup-buildx-action`, then `docker/metadata-action` with `images: ghcr.io/${{ github.repository }}`, then `docker/login-action` to `ghcr.io` with `GITHUB_TOKEN` (skipped on `pull_request`), then `docker/build-push-action` with `push: ${{ github.event_name != 'pull_request' }}` and the GHA build cache (`cache-from: type=gha`, `cache-to: type=gha,mode=max`).
  - Pin every action to its current major version tag; check each action's README.
- [ ] **Step 2: Validate.** Run `actionlint` if it can be installed; otherwise run `python -c "import yaml; yaml.safe_load(open('.github/workflows/ci.yml'))"`. Then run `git ls-files -s mvnw`. Expected: mode `100755` (Review Focus #4).
- [ ] **Step 3:** Commit `"ci: build, test and package pipeline with GHCR push"`.
- [ ] **Step 4 (student, after pushing):** In the Actions tab, check that all three jobs are green and that the package appears under the profile's *Packages*. Take a screenshot of each.

---

### Task 6: Prometheus, alert rule and Grafana (provisioned)

**Files:**
- Create: `prometheus/prometheus.yml`, `prometheus/alert.rules.yml`, `grafana/provisioning/datasources/datasources.yml`, `grafana/provisioning/dashboards/dashboards.yml`, `grafana/dashboards/quote-api.json`
- Modify: `docker-compose.yml` (add `prometheus` and `grafana`)

**Interfaces:**
- Consumes: the metric names from Task 3 and `app:8080`.
- Produces: datasource UIDs `prometheus` and `loki`. Provision both now; Loki itself arrives in Task 7. Dashboard UID: `quote-api`.

- [ ] **Step 1: `prometheus.yml`.** Use `scrape_interval: 15s` and `evaluation_interval: 15s`, and add `rule_files: [/etc/prometheus/alert.rules.yml]`. Define two jobs:
  - `quote-api`, with `metrics_path: /actuator/prometheus` and target `app:8080`
  - `prometheus`, with target `localhost:9090`
- [ ] **Step 2: `alert.rules.yml`.** Group `quote-api`, alert `HighServerErrorRatio`:
  - `expr`: `sum(rate(http_server_requests_seconds_count{application="quote-api",status=~"5.."}[5m])) / sum(rate(http_server_requests_seconds_count{application="quote-api",uri!~"/actuator.*"}[5m])) > 0.05`
  - `for: 1m`, `severity: critical`, plus `summary` and `description` annotations.
- [ ] **Step 3: Validate.** Run `docker run --rm -v "$PWD/prometheus:/etc/prometheus" --entrypoint promtool prom/prometheus:<tag> check config /etc/prometheus/prometheus.yml`. Expected: `SUCCESS` for both the config and the rules.
- [ ] **Step 4: Provisioning.**
  - Datasources: Prometheus (`uid: prometheus`, `http://prometheus:9090`, default) and Loki (`uid: loki`, `http://loki:3100`).
  - Dashboard provider: loads from `/var/lib/grafana/dashboards`.
- [ ] **Step 5: Dashboard JSON.** Title `Quote API – <<STUDENT_NAME>> (<<STUDENT_ID>>)`, refresh 10s, default range the last 30m. Let `F` stand for `application="quote-api",uri!~"/actuator.*"`. Every panel references its datasource by uid. Panels:
  1. **Request rate by endpoint:** `sum by (uri) (rate(http_server_requests_seconds_count{F}[1m]))`
  2. **p95 latency by endpoint** (unit: seconds): `histogram_quantile(0.95, sum by (le, uri) (rate(http_server_requests_seconds_bucket{F}[5m])))`
  3. **4xx/5xx by status:** `sum by (status) (rate(http_server_requests_seconds_count{F,status=~"4..|5.."}[1m]))`
  4. **Quotes served / created per minute:** `rate(quotes_served_total[1m])*60` and `rate(quotes_created_total[1m])*60`. Add a stat panel for `quotes_stored`.
  5. **JVM heap used** (unit: bytes): `sum(jvm_memory_used_bytes{application="quote-api",area="heap"})`
- [ ] **Step 6: Compose.**
  - `prometheus`: port 9090, `./prometheus` mounted read-only.
  - `grafana`: port 3000; provisioning and dashboards mounted read-only; a named volume for `/var/lib/grafana`; `GF_SECURITY_ADMIN_PASSWORD=${GRAFANA_ADMIN_PASSWORD:?Copy .env.example to .env}`; `depends_on: [prometheus]`.
  - Pin both image tags.
- [ ] **Step 7: Verify.** Run `docker compose up -d`, then check:
  - `curl -s localhost:9090/api/v1/targets` shows `quote-api` with `"health":"up"`.
  - `curl -s localhost:9090/api/v1/rules` lists the alert.
  - `curl -s -u admin:$GRAFANA_ADMIN_PASSWORD 'localhost:3000/api/search?query=Quote'` returns the dashboard, with the student ID in its title.
- [ ] **Step 8:** Commit `"feat: Prometheus scraping, alert rule and provisioned Grafana dashboard"`.

---

### Task 7: Loki + Alloy log pipeline (bonus tool)

**Files:**
- Create: `loki/loki-config.yaml`, `alloy/config.alloy`
- Modify: `docker-compose.yml` (add `loki` and `alloy`), `grafana/dashboards/quote-api.json` (add a logs panel)

**Interfaces:**
- Consumes: the container name `quote-api` and the JSON `level` key (logstash format).
- Produces: the Loki labels `container` (without the leading `/`) and `level` (`INFO` / `WARN` / `ERROR`).

- [ ] **Step 1: Loki config.** Start from the image's own default so it matches the version: run `docker run --rm grafana/loki:<tag> cat /etc/loki/local-config.yaml` and save the output as `loki/loki-config.yaml`. Trim it to single-node filesystem storage and run Loki with `-config.file=/etc/loki/loki-config.yaml`. Validate with `-verify-config` if the tag supports it.
- [ ] **Step 2: Alloy pipeline** (`config.alloy`), in this order:
  1. `discovery.docker`, reading the Docker socket.
  2. `discovery.relabel`, with a rule that maps `__meta_docker_container_name` (regex `/(.*)`) to `container`.
  3. `loki.source.docker`, with `relabel_rules = discovery.relabel.<name>.rules`.
  4. `loki.process`, with `stage.json { expressions = { level = "level" } }` and `stage.labels { values = { level = "" } }`.
  5. `loki.write`, pushing to `http://loki:3100/loki/api/v1/push`.

  Alloy replaces Promtail, which is end-of-life; say so in `tool-choices.md`.
- [ ] **Step 3: Compose.**
  - `loki`: port 3100.
  - `alloy`: port 12345; mount `/var/run/docker.sock` read-only and `./alloy/config.alloy`; command `run --server.http.listen-addr=0.0.0.0:12345 /etc/alloy/config.alloy`.
  - Pin both image tags, and add `loki` to Grafana's `depends_on`.
- [ ] **Step 4: Dashboard.** Add a full-width Logs panel (datasource uid `loki`) with the query `{container="quote-api"}`.
- [ ] **Step 5: Verify.** Call `curl -H 'X-Simulate-Failure: 1' localhost:8080/quotes/random` and `curl localhost:8080/quotes/abc`, then wait 15 s. Then run `curl -sG localhost:3100/loki/api/v1/query_range --data-urlencode 'query={container="quote-api", level="ERROR"}'`. Expected: at least one result. Repeat with `level="WARN"`; expected: at least one result.
- [ ] **Step 6:** Commit `"feat: ship structured logs to Loki via Grafana Alloy"`.

---

### Task 8: Traffic generator and end-to-end check

**Files:**
- Create: `scripts/generate_traffic.py` (Python 3, stdlib only: `urllib`, `argparse`, `random`, `json`, `time`)

**Interfaces:**
- CLI: `python scripts/generate_traffic.py [--base-url http://localhost:8080] [--requests 200] [--error-ratio 0.03] [--delay 0.1]`
- Request mix:
  - about 60% `GET /quotes/random`
  - about 20% `GET /quotes/{1..15}`, so some return 404
  - about 10% valid `POST /quotes`
  - about 5% invalid POSTs (400)
  - about 2% `GET /quotes/abc` (400)
  - a share of `X-Simulate-Failure` requests (500) equal to `--error-ratio`
- At the end, print a summary of status codes. Never crash on an HTTP error (catch `HTTPError`).

- [ ] **Step 1:** Implement the script.
- [ ] **Step 2: Clean-machine check** (Review Focus #5):
  1. `docker compose down -v`
  2. `mv .env .env.bak && docker compose up -d` → Expected: it fails with "Copy .env.example to .env".
  3. `mv .env.bak .env && docker compose up -d --build` → Expected: all 5 services are up, and `docker compose ps` shows the app as `healthy`.
- [ ] **Step 3:** Run `python scripts/generate_traffic.py --requests 300`. Expected: the summary shows 200/201/400/404/500 counts.
- [ ] **Step 4: Verify each tool through its API.**
  - Prometheus: `curl -sG localhost:9090/api/v1/query --data-urlencode 'query=sum(quotes_served_total)'` returns a value > 0.
  - Loki: the `ERROR` query from Task 7 returns results.
  - Alert: run `python scripts/generate_traffic.py --requests 300 --error-ratio 0.2`, wait about 2 min, then check `curl -s localhost:9090/api/v1/alerts`. Expected: `HighServerErrorRatio` is `firing`.
- [ ] **Step 5:** Commit `"feat: traffic generator for end-to-end demo"`.

---

### Task 9: Documentation for the repo and the report

**Files:**
- Create: `README.md`, `docs/architecture.md` (+ `docs/architecture.png`, rendered with `mmdc` if available), `docs/configuration-explained.md`, `docs/tool-choices.md`, `docs/report-outline.md`

- [ ] **Step 1: README.** Cover:
  - what the app does
  - a table of the 3 business endpoints, with a `curl` example for each, plus a note that the 2 Actuator endpoints are for observability
  - prerequisites: Docker Desktop and at least 8 GB RAM (JDK 21 only for local dev)
  - quick start: `cp .env.example .env`, then `docker compose up -d --build`
  - the URL and login for each tool
  - how to run tests (`./mvnw verify`) and how to generate traffic (needs Python 3)
  - the `X-Simulate-Failure` header
  - where the alert is shown (Prometheus → Alerts)
  - how to stop everything (`docker compose down -v`)
  - a CI badge
- [ ] **Step 2: Architecture.** One Mermaid diagram showing these flows:
  - code → GitHub → Actions (build → test → package) → GHCR
  - app `/actuator/prometheus` → Prometheus (with the alert rule) → Grafana
  - app stdout (JSON) → Docker → Alloy → Loki → Grafana
  - user → app
- [ ] **Step 3: Configuration explained.** For each file, quote the most important lines and explain each one in plain words:
  - `Dockerfile` (why multi-stage, why a non-root user, why `MaxRAMPercentage`)
  - `docker-compose.yml`
  - `ci.yml`
  - `application.properties` (each management and logging property)
  - `prometheus.yml` (why `metrics_path` is needed)
  - `alert.rules.yml`
  - Grafana provisioning
  - `config.alloy`
  - `loki-config.yaml`

  This section feeds the 15-point criterion, and the student must be able to explain these lines out loud.
- [ ] **Step 4: Tool choices.** Write 2–3 sentences for each comparison:
  - Docker vs Podman
  - GitHub Actions vs Jenkins
  - Prometheus/Grafana vs ELK for metrics
  - Loki vs ELK/Graylog, and Alloy vs Promtail
- [ ] **Step 5: Report outline.** A section skeleton for the Word report, in the assignment's order:
  1. Cover
  2. Introduction
  3. Application
  4. Chosen tools
  5. Architecture diagram
  6. Configuration explanation
  7. Tool choices
  8. Evidence, listing the exact screenshots to take:
     - the Actions run with 3 green jobs
     - the GHCR package
     - Prometheus targets showing UP
     - the Prometheus alert firing
     - the Grafana dashboard with the student ID in its title
     - Loki Explore with a search and a `level="ERROR"` filter
     - the startup log line with the student ID
  9. Problems and lessons learned (placeholder for the student's own experience)
  10. AI assistance statement (placeholder)
- [ ] **Step 6:** Commit `"docs: README, architecture, config explanations, tool choices, report outline"`.
