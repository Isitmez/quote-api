# Configuration explained

The most important lines of each file, and why they are there.

## Dockerfile

```dockerfile
FROM eclipse-temurin:21.0.13.1_2-jdk AS build
...
FROM eclipse-temurin:21.0.13.1_2-jre
COPY --from=build /src/target/quote-api-*.jar app.jar
```

**Two stages.** The first stage compiles the project and creates the jar file. The second stage only runs that jar. It does not need the build tools, so the final image is smaller and contains no unnecessary files. The base images have exact versions instead of `latest`, so they do not change unexpectedly.

```dockerfile
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN ./mvnw -B dependency:go-offline
COPY src src
```

**Order matters for speed.** `pom.xml` is copied before the source code so that Docker can cache the Maven dependencies. When only the code changes, they are not downloaded again and the build is faster.

```dockerfile
RUN useradd --system --no-create-home app
USER app
```

**Not root.** Without `USER app`, the application would run as root. A security hole could then do more damage, because the process would have too many permissions inside the container.

```dockerfile
HEALTHCHECK --interval=10s --timeout=3s --start-period=40s \
  CMD curl -fs http://localhost:8080/actuator/health || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
```

- `HEALTHCHECK` asks the application every 10 seconds whether it is really working. Spring Boot needs some time to start, so failures in the first 40 seconds are not counted.
- `MaxRAMPercentage=75` lets the Java heap use 75% of the container's memory. The default is only 25%. The rest is left for threads and other memory outside the heap.

## docker-compose.yml

| Line | Meaning |
|---|---|
| `name: quote-api` | Fixed project name. Alloy uses it to find only our containers. |
| `container_name: quote-api` | Fixed container name. It becomes the `container` label in Loki. |
| `mem_limit: 512m` | The application can never use more than 512 MB. |
| `ports: ["127.0.0.1:8080:8080"]` | `address:computer port:container port`. With `127.0.0.1`, the services can only be reached from this computer. Prometheus, Loki and Alloy have no login screen, so other people on the same network must not be able to access them. Inside the Compose network, the services find each other by name, for example `app:8080` or `loki:3100`. |
| `./prometheus:/etc/prometheus:ro` | The configuration comes from the repository and is read-only in the container. |
| `${GRAFANA_ADMIN_PASSWORD:?Copy .env.example to .env}` | If the password were written in this file, everyone could see it on GitHub. It is kept in `.env` instead, which is not in the repository. If it is missing, Compose stops and shows this message. |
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

`needs` sets the order of the jobs: build, then test, then package. If a test fails, the package job does not start, so the image of a broken application is never published. Each job runs on a new, empty machine, so each one checks out the code again.

```yaml
permissions:
  contents: read
...
    permissions:
      packages: write
```

Only the `package` job may write to the registry; the other jobs can only read the code. It logs in with `GITHUB_TOKEN`, a temporary token that GitHub creates for every run, so no password has to be stored.

- `if: always()` uploads the test reports even when tests fail, which is when they are needed.
- `push: ${{ github.event_name != 'pull_request' }}` – for a pull request, the image is built as a check but not published.
- `type=sha` tags each image with its commit, so it is always clear which code it contains. `latest` is set only on the default branch.
- `cache: maven` and `cache-from/to: type=gha` keep downloads and Docker layers between runs.

## application.properties

| Property | Meaning |
|---|---|
| `logging.structured.format.console=logstash` | The logs are written as JSON, so every piece of information has its own field. Alloy can read the `level` field directly, which makes it easy to filter errors and warnings later. |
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

- Prometheus collects the metrics from the application. The application does not send them itself.
- `metrics_path` is needed because Prometheus looks at `/metrics` by default, but Spring Boot uses `/actuator/prometheus`.
- The target is `app:8080` and not `localhost`, because inside a container `localhost` means that container itself.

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
- `uri!~"/actuator.*"` leaves out health checks and scrapes. They almost always succeed, so counting them would make the error rate look lower than it is.
- `for: 1m` – the alert is first *pending* and only *fires* if the problem continues for one minute. This prevents a false alarm caused by a momentary error.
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

Grafana loads its data sources and dashboard from files, so everything is ready when it starts. On another computer, the charts and settings do not have to be created again by hand. The `uid` is fixed because the panels in `quote-api.json` use it to find their data source.

The most interesting panel query is the p95 latency:

```promql
histogram_quantile(0.95, sum by (le, uri) (rate(http_server_requests_seconds_bucket{...}[5m])))
```

It means "95% of the requests were faster than this". `le` ("less or equal") is the upper limit of each bucket and must be kept in `sum by`, or the calculation is not possible.

## loki/loki-config.yaml

Loki stores the logs and makes them searchable. This file is based on the default configuration of the Loki image and is meant for a single computer.

| Line | Meaning |
|---|---|
| `auth_enabled: false` | One user, no login. Fine on a laptop, not on the internet. |
| `path_prefix: /loki`, `filesystem` | Logs are stored as files in the container, not in cloud storage. They are deleted with the container. |
| `replication_factor: 1`, `store: inmemory` | Only one Loki runs, so there are no copies and nothing to coordinate. |
| `store: tsdb`, `schema: v13` | The format of the index. |

## alloy/config.alloy

Alloy collects the logs from the containers and sends them to Loki. The file has five blocks:

1. **`discovery.docker`** asks Docker which containers exist. The `filter` limits this to the containers of this project. Without it, Alloy would collect the logs of every container on the computer.
2. **`discovery.relabel`** creates the label `container`. Docker names start with `/`, and the regex `/(.*)` removes it: `/quote-api` becomes `quote-api`.
3. **`loki.source.docker`** reads the logs of those containers.
4. **`loki.process`** reads `level` from the JSON line and makes it a label. With this label, a query such as `{level="ERROR"}` shows only the errors instead of all the logs.
5. **`loki.write`** pushes everything to Loki.

Only `container` and `level` are labels because they have few different values. A label such as the quote id would create a separate log stream for each value and make Loki slow.
