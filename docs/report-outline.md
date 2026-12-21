# Report outline

Word document, 10–15 pages. File name: `Name_Surname_StudentID_ESOF401_Final.docx`

1. **Cover** – name, student ID, course, link to the public repository
2. **Introduction** – what the project shows, in one paragraph
3. **Application** – the three endpoints, health endpoint, JSON logs, tests
4. **Chosen tools** – Docker, GitHub Actions, Prometheus/Grafana; bonus: Loki
5. **Architecture diagram** – [architecture.png](architecture.png) and a short description of each flow
6. **Configuration explanation** – the key lines of each file, in your own words (notes: [configuration-explained.md](configuration-explained.md))
7. **Tool choices** – 2–3 sentences per phase, in your own words (notes: [tool-choices.md](tool-choices.md))
8. **Evidence** – screenshots:
   - [ ] GitHub Actions run with three green jobs (build, test, package)
   - [ ] the image under *Packages* on GitHub
   - [ ] Prometheus → Status → Target health: `quote-api` is UP
   - [ ] Prometheus → Alerts: `HighServerErrorRatio` is FIRING
   - [ ] Grafana dashboard with traffic, student ID visible in the title
   - [ ] Grafana → Explore → Loki: a text search, `{container="quote-api"} |= "simulated"`
   - [ ] Grafana → Explore → Loki: a level filter, `{container="quote-api", level="ERROR"}`
   - [ ] the startup log line with the student ID: `docker logs quote-api`
9. **Problems and lessons learned** – _TODO: your own experience_
10. **AI assistance statement** – _TODO: state truthfully which parts an AI tool produced or helped with (assignment §7)_
