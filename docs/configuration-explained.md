# Configuration explained

The most important lines of each file, and why they are there.

## Dockerfile

```dockerfile
FROM eclipse-temurin:21.0.13.1_2-jdk AS build
...
FROM eclipse-temurin:21.0.13.1_2-jre
COPY --from=build /src/target/quote-api-*.jar app.jar
```

**Two stages.** The first image has the full JDK and Maven and is only used to build the jar. The final image contains just a Java runtime and that jar, so it is smaller and has fewer programs an attacker could use. The versions are exact, so the same Dockerfile gives the same Java next month.

```dockerfile
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN ./mvnw -B dependency:go-offline
COPY src src
```

**Order matters for speed.** Docker reuses a step if its input did not change. Dependencies are downloaded before the source code is copied, so changing a Java file does not download them again.

```dockerfile
RUN useradd --system --no-create-home app
USER app
```

**Not root.** If somebody breaks into the application, they get a user with almost no rights inside the container.

```dockerfile
HEALTHCHECK --interval=10s --timeout=3s --start-period=40s \
  CMD curl -fs http://localhost:8080/actuator/health || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
```

- `HEALTHCHECK` asks the application every 10 seconds if it is well. Failures in the first 40 seconds do not count, because Java needs time to start.
- `MaxRAMPercentage=75` lets the Java heap use 75% of the container's memory. The default is only 25%. The rest is left for threads and other memory outside the heap.

## docker-compose.yml

| Line | Meaning |
|---|---|
| `name: quote-api` | Fixed project name. Alloy uses it to find only our containers. |
| `container_name: quote-api` | Fixed container name. It becomes the `container` label in Loki. |
| `mem_limit: 512m` | The application can never use more than 512 MB. |
| `ports: ["127.0.0.1:8080:8080"]` | `address:computer port:container port`. `127.0.0.1` means only this computer can connect, because Prometheus, Loki and Alloy have no login. Inside the Compose network, services use names instead, for example `app:8080` or `loki:3100`. |
| `./prometheus:/etc/prometheus:ro` | The configuration comes from the repository and is read-only in the container. |
| `${GRAFANA_ADMIN_PASSWORD:?Copy .env.example to .env}` | The password comes from `.env`, which is not in git. If it is missing, Compose stops with this message instead of starting with an empty password. |
| `grafana-data:/var/lib/grafana` | A named volume, so Grafana's own data survives a restart. |
| `/var/run/docker.sock:...:ro` | Lets Alloy ask Docker for the logs. Access to this socket is powerful even when mounted read-only, so only Alloy gets it. |

## .github/workflows/ci.yml

```yaml
on:
  push:
    branches: [main]
  pull_request:
  workflow_dispatch:
```

The pipeline runs on a push to `main`, on every pull request, and when started by hand.

```yaml
  test:
    needs: build
  package:
    needs: test
```

`needs` creates the order build → test → package. If a test fails, no image is built. Each job runs on a new, empty machine, so each one checks out the code again.

```yaml
permissions:
  contents: read
...
    permissions:
      packages: write
```

By default the pipeline may only read the code. Only the `package` job may write to the registry. It logs in with `GITHUB_TOKEN`, which GitHub creates for each run, so there is no password to store.

- `if: always()` uploads the test reports even when tests fail, which is when they are needed.
- `push: ${{ github.event_name != 'pull_request' }}` – a pull request builds the image to check it, but does not publish it.
- `type=sha` tags each image with its commit, so it is always clear which code is inside. `latest` is set only on the default branch.
- `cache: maven` and `cache-from/to: type=gha` keep downloads and Docker layers between runs.

## application.properties

| Property | Meaning |
|---|---|
| `logging.structured.format.console=logstash` | Each log line is one JSON object with a simple `level` field. Alloy reads that field. |
| `spring.mvc.problemdetails.enabled=true` | Errors are returned in the standard Problem Details format. |
| `spring.web.error.include-stacktrace=never` | A stack trace never reaches the client. It is only in the logs. |
| `management.endpoints.web.exposure.include=health,prometheus` | Opens only these two Actuator endpoints. Others, such as `env`, could show internal settings. |
| `management.metrics.tags.application=quote-api` | Adds `application="quote-api"` to every metric, so queries can pick this application. |
| `management.metrics.distribution.percentiles-histogram.http.server.requests=true` | Counts requests in response-time buckets. Prometheus needs these buckets to calculate p95. |

## prometheus/prometheus.yml

```yaml
global:
  scrape_interval: 15s
  evaluation_interval: 15s
```

Prometheus collects the metrics and checks the alert rules every 15 seconds.

```yaml
  - job_name: quote-api
    metrics_path: /actuator/prometheus
    static_configs:
      - targets: ["app:8080"]
```

- Prometheus *pulls*: it calls the application, not the other way round.
- `metrics_path` is needed because Prometheus looks at `/metrics` by default, but Spring Boot uses `/actuator/prometheus`.
- `app` is the service name in Compose. `localhost` would mean the Prometheus container itself.

## prometheus/alert.rules.yml

```yaml
expr: |
  sum(rate(http_server_requests_seconds_count{application="quote-api",status=~"5.."}[5m]))
    /
  sum(rate(http_server_requests_seconds_count{application="quote-api",uri!~"/actuator.*"}[5m]))
    > 0.05
for: 1m
```

- The upper part is server errors per second, the lower part is all requests per second. The result is the share of failed requests; the limit is 5%.
- `rate(...[5m])` turns an ever-growing counter into "per second over the last 5 minutes".
- `uri!~"/actuator.*"` leaves out health checks and scrapes. They always succeed and would hide real errors.
- `for: 1m` – the alert is first *pending* and only *fires* if the problem lasts one minute. One short peak is not enough.
- There is no Alertmanager, so the alert is shown on the Prometheus page but nobody gets a message.

## Grafana provisioning

```yaml
# grafana/provisioning/datasources/datasources.yml
  - name: Prometheus
    uid: prometheus
    url: http://prometheus:9090
```

```yaml
# grafana/provisioning/dashboards/dashboards.yml
    options:
      path: /var/lib/grafana/dashboards
```

Grafana reads these files when it starts, so data sources and the dashboard exist without clicking. The fixed `uid` matters: every panel in `quote-api.json` refers to its data source by this id, so the dashboard works on any computer.

The most interesting panel query is the p95 latency:

```promql
histogram_quantile(0.95, sum by (le, uri) (rate(http_server_requests_seconds_bucket{...}[5m])))
```

It means "95% of the requests were faster than this". `le` ("less or equal") is the upper limit of each bucket and must be kept in `sum by`, or the calculation is not possible.

## loki/loki-config.yaml

Based on the default configuration of the Loki image, for a single machine.

| Line | Meaning |
|---|---|
| `auth_enabled: false` | One user, no login. Fine on a laptop, not on the internet. |
| `path_prefix: /loki`, `filesystem` | Logs are stored as files in the container, not in cloud storage. They are deleted with the container. |
| `replication_factor: 1`, `store: inmemory` | Only one Loki runs, so there are no copies and nothing to coordinate. |
| `store: tsdb`, `schema: v13` | The format of the index. |

## alloy/config.alloy

Five blocks, each passing its result to the next:

1. **`discovery.docker`** asks Docker which containers exist. The `filter` keeps only this Compose project; otherwise the logs of every container on the computer would be collected.
2. **`discovery.relabel`** creates the label `container`. Docker names start with `/`, and the regex `/(.*)` removes it: `/quote-api` becomes `quote-api`.
3. **`loki.source.docker`** reads the logs of those containers.
4. **`loki.process`** reads `level` from the JSON line and makes it a label. This makes the filter `{level="ERROR"}` possible.
5. **`loki.write`** pushes everything to Loki.

Only `container` and `level` are labels because they have few different values. A label such as the quote id would create a separate log stream for each value and make Loki slow.
