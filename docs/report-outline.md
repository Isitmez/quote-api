# Report outline

Word document, 10–15 pages. File name: `Name_Surname_StudentID_ESOF401_Final.docx`

1. **Cover** – name, student ID, course, link to the public repository
2. **Introduction** – what the project shows, in one paragraph
3. **Application** – the three endpoints, health endpoint, JSON logs, tests
4. **Chosen tools** – Docker, GitHub Actions, Prometheus/Grafana; bonus: Loki
5. **Architecture diagram** – [architecture.png](architecture.png) and a short description of each flow
6. **Configuration explanation** – the key lines of each file, in your own words (notes: [configuration-explained.md](configuration-explained.md))
7. **Tool choices** – 2–3 sentences per phase, in your own words (notes: [tool-choices.md](tool-choices.md))
8. **Evidence** – screenshots. Ready in [screenshots/](screenshots/):
   - [x] Prometheus → Status → Target health, `quote-api` is UP: [prometheus-targets.png](screenshots/prometheus-targets.png)
   - [x] Prometheus → Alerts, `HighServerErrorRatio` is FIRING: [prometheus-alert-firing.png](screenshots/prometheus-alert-firing.png)
   - [x] Grafana dashboard with traffic, student ID in the title: [grafana-dashboard.png](screenshots/grafana-dashboard.png)
   - [x] Loki text search that finds the startup line with the student ID, `{container="quote-api"} |= "service started"`: [loki-search-startup.png](screenshots/loki-search-startup.png)
   - [x] Loki filter by level, `{container="quote-api", level="ERROR"}`: [loki-filter-error.png](screenshots/loki-filter-error.png)

   To take after the first push to `main`:
   - [ ] GitHub Actions run with three green jobs (build, test, package)
   - [ ] the image under *Packages* on GitHub
9. **Problems and lessons learned** – _TODO: your own experience_
10. **AI assistance statement** – _TODO: state truthfully which parts an AI tool produced or helped with (assignment §7)_
