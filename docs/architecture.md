# Architecture

```mermaid
flowchart LR
    dev([Developer]) -->|git push| repo[GitHub repository]
    user([User / traffic script]) -->|HTTP :8080| app

    subgraph ci [GitHub Actions]
        direction LR
        build --> test --> package
    end
    repo --> build
    package -->|push image| ghcr[(GHCR registry)]

    subgraph compose [Docker Compose on one machine]
        app[Quote API<br/>Spring Boot]
        prom[Prometheus<br/>+ alert rule]
        alloy[Grafana Alloy]
        loki[(Loki)]
        grafana[Grafana dashboard]

        prom -->|scrapes /actuator/prometheus<br/>every 15 s| app
        app -->|JSON logs on stdout,<br/>read through Docker| alloy
        alloy -->|push| loki
        grafana -->|PromQL| prom
        grafana -->|LogQL| loki
    end
```

- **Code:** a push to `main` starts the pipeline. It compiles the code, runs the tests, builds the Docker image and pushes it to GHCR.
- **Metrics:** the application counts requests in memory. Prometheus *pulls* the numbers every 15 seconds, stores them and checks the alert rule.
- **Logs:** the application only prints JSON lines to stdout. Docker keeps them, Alloy reads them and *pushes* them to Loki.
- **Dashboard:** Grafana stores no metrics or logs itself. It queries Prometheus and Loki each time the dashboard refreshes.
- `docker compose up --build` builds the image from the local source; it does not download the one in GHCR.

Rendered copy for the report: [architecture.png](architecture.png)
