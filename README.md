# Quote API – Deploy and Observe

[![CI](../../actions/workflows/ci.yml/badge.svg)](../../actions/workflows/ci.yml)

A small Spring Boot REST API that returns random quotes. The point of the project is everything around it: Docker packaging, a GitHub Actions pipeline, Prometheus + Grafana monitoring, and log search in Grafana Loki.

ESOF401 final assignment – Eren İşitmez (20222022407)

## Quick start

You need Docker Desktop (or Docker Engine with Compose) and at least 8 GB RAM. On Windows, run the commands in this README in Git Bash.

```bash
cp .env.example .env            # then set your own Grafana password in .env
docker compose up -d --build    # the first build takes a few minutes
docker compose ps               # "app" should become "healthy"
```

| Tool | URL | Login |
|---|---|---|
| Quote API | http://localhost:8080/quotes/random | – |
| Grafana dashboard | http://localhost:3000/d/quote-api | `admin` / the password in `.env` |
| Prometheus | http://localhost:9090 | – |
| Prometheus alerts | http://localhost:9090/alerts | – |
| Alloy | http://localhost:12345 | – |
| Loki | no web page; use Grafana → Explore → Loki | – |

The dashboard and both data sources are already there; nothing has to be set up by hand.

Stop everything and delete the data: `docker compose down -v`

**If something does not start**

- `Copy .env.example to .env`: the first command above was skipped.
- `port is already allocated`: another program uses that port. Stop it, or change the first port number after `127.0.0.1:` in `ports:` in `docker-compose.yml`.
- Grafana rejects a changed password: it is only read on the first start. Run `docker compose down -v` and start again.

## Endpoints

| Method and path | What it does | Answers |
|---|---|---|
| `GET /quotes/random` | A random quote | 200 |
| `GET /quotes/{id}` | One quote | 200, 400 (id is not a number), 404 |
| `POST /quotes` | Adds a quote (`text` up to 500 characters, `author` up to 100) | 201, 400, 415 |

```bash
curl localhost:8080/quotes/random
curl localhost:8080/quotes/1
curl -i -H 'Content-Type: application/json' -d '{"text":"Know thyself","author":"Socrates"}' localhost:8080/quotes
```

Errors are returned as [RFC 9457 Problem Details](https://www.rfc-editor.org/rfc/rfc9457) JSON. Quotes are kept in memory, so added quotes are lost on restart.

Two more endpoints come from Spring Boot Actuator. They exist for observability and are not part of the business API:

- `GET /actuator/health` – health status, used by the Docker health check
- `GET /actuator/prometheus` – metrics, scraped by Prometheus

## Generate traffic and see it in the tools

Needs Python 3 (on Windows the command may be `py` instead of `python`).

```bash
python scripts/generate_traffic.py                                      # normal traffic, 3% errors
python scripts/generate_traffic.py --requests 300 --error-ratio 0.2     # enough errors to fire the alert
```

- **Metrics:** open the Grafana dashboard. New data appears within about 30 seconds.
- **Logs:** Grafana → Explore → Loki, with the query `{container="quote-api", level="ERROR"}`. `WARN` shows the 4xx answers.
- **Alert:** `HighServerErrorRatio` on the Prometheus alerts page. It fires when more than 5% of requests fail with 5xx for one minute.

To cause a single server error, send the header `X-Simulate-Failure: 1`:

```bash
curl -H 'X-Simulate-Failure: 1' localhost:8080/quotes/random
```

## Development

```bash
./mvnw verify    # build and run all tests; needs JDK 21 or newer
```

Every push to `main` runs [the pipeline](.github/workflows/ci.yml): build → test → package. The last job pushes the image to GitHub Container Registry.

## Documentation

- [Architecture diagram](docs/architecture.md)
- [Configuration explained](docs/configuration-explained.md)
- [Why these tools](docs/tool-choices.md)
- [Report outline](docs/report-outline.md)
