# Why these tools

| Phase | Chosen tool | Compared with |
|---|---|---|
| Packaging | Docker (Engine + Compose) | Podman |
| Deployment (CI/CD) | GitHub Actions | Jenkins |
| Monitoring | Prometheus + Grafana | ELK Stack |
| Logging (bonus) | Grafana Loki | ELK Stack, Graylog |

## Docker instead of Podman

Podman runs containers without a background service and without root, which is safer by default. Docker was chosen because one Compose file starts all five services the same way on Windows, macOS and Linux, and the GitHub runners already have it installed. Podman would need extra setup for Compose and for Alloy, which reads logs through the Docker socket.

## GitHub Actions instead of Jenkins

Jenkins is a server that has to be installed, updated and kept running, and it needs its own access to the repository. GitHub Actions runs next to the code, is free for public repositories, and gives each run a short-lived token that can push to GHCR, so no password has to be stored. Jenkins would be the better choice when builds must stay inside a company network.

## Prometheus and Grafana instead of ELK for metrics

Request counts and response times are numbers over time, and Prometheus is built to store and calculate exactly that (`rate`, `histogram_quantile`). Spring Boot already offers its metrics in the Prometheus format, so no extra agent is needed. ELK can store metrics too, but it is built around searching text and needs far more memory; the assignment recommends 16 GB RAM for it.

## Loki instead of ELK or Graylog

Loki indexes only a few labels (here `container` and `level`) and not every word of every log line, so it runs easily on a laptop. It also appears in the same Grafana as the metrics, so an error peak and its log lines can be seen on one page. ELK and Graylog are stronger for full-text search over very large volumes of logs, which this project does not have.

**Alloy instead of Promtail:** many Loki tutorials still use Promtail to collect logs. Promtail has reached end-of-life, and Grafana Alloy is its official replacement.
