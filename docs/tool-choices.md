# Why these tools

| Phase | Chosen tool | Compared with |
|---|---|---|
| Packaging | Docker (Engine + Compose) | Podman |
| Deployment (CI/CD) | GitHub Actions | Jenkins |
| Monitoring | Prometheus + Grafana | ELK Stack |
| Logging (bonus) | Grafana Loki | ELK Stack, Graylog |

## Docker instead of Podman

I chose Docker because I wanted to run everything with a single command. One Compose file starts all five services. Podman can also run containers, and it does not need root, but it would need extra setup for Compose and for Alloy, which reads the logs through the Docker socket.

## GitHub Actions instead of Jenkins

I chose GitHub Actions because I already knew GitHub and did not want to set up an extra server. Jenkins has to be installed on its own server and kept running, while GitHub Actions works directly in the repository.

## Prometheus and Grafana instead of ELK for metrics

I chose Prometheus and Grafana because they are easy to integrate with Spring Boot and their charts let me follow what is happening in the application. ELK can also show metrics, but it is mainly built for logs and needs more memory.

## Loki instead of ELK or Graylog

I chose Loki because it is light enough for my computer and I can follow the logs in Grafana, next to the metrics. ELK and Graylog are stronger in full-text search, but they need more memory, and this project only needs simple searches and filters.

**Alloy instead of Promtail:** many Loki tutorials still use Promtail to collect logs. Promtail has reached end-of-life, and Grafana Alloy is its official replacement.
