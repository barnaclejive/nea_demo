# Project log: decisions, assumptions and AI usage

How this project was built: the key decisions, the assumptions behind them, and how AI was used. It's organised by phase and covers the decisions that mattered, not everything that happened.

**AI tool:** Claude Code (Anthropic's CLI coding agent) the whole way through, plus its design canvas for the UI mock-ups.

**How I worked with it:** understand first, then build. Get findings written down and use that doc as the requirements for the next step. Make the AI ask me questions before it builds. Make it check its own work and tell me what it couldn't check.

| Phase | Status | Main output |
| --- | --- | --- |
| 1. Understand the data | Done | `docs/data_quality_examples.md` |
| 2. Synthetic data generator | Done | `data_generator/`, 6-month dataset in `data/` |
| 3. Application foundation | Done | `web-ui`, `api-service`, MySQL in Docker |
| 4. UI design investigation | Done | `docs/ui_design_options.md`, `docs/ui_implementation_plan.md` |
| 5. Data model | Done | `docs/data_model.md`, JPA entities |
| 6. Loading, rollups, anomaly detection | Done | 16.2 million readings loaded; detection scored |
| 7. API, pages and packaging, built by parallel agents | Done | `docs/api_contract.md`, 5 pages (`docs/screenshots/`), Docker setup, README |
| 8. Help text in the UI | Done | "i" markers on every page |
| 9. Design overview and AI usage summary | Next | |

## Phase 1: Understand the data

**What I asked for:** analyse the repo and create `CLAUDE.md`, then document real examples of the missing, late and anomalous data the README mentions.

**What came out of it:** the AI profiled the seed CSVs rather than trusting the README's one-liner. It found 2.6% of readings missing (always one at a time), 40% of rows arriving 7 to 25 minutes late (hidden, because the file is sorted by measurement time), and three anomaly types: zero output in strong wind, a blade pitch spike, and gearbox overheating. That examples doc became the spec for phase 2.

**Why it mattered:** a late reading looks exactly like a missing one for up to 25 minutes. Knowing that early is why the UI has a "data through" indicator and why loading is safe to repeat.

## Phase 2: Synthetic data generator

**What I asked for:** a generator with `--end`, `--range` (`3y`, `2m`, `9w`, `123d`) and `--data-quality-factor` (1 = clean, 0 = as bad as the example), reproducing every issue and anomaly type. The AI asked three questions first: fleet size, file layout, and what happens on a re-run.

**My decisions**

- **The example data is the worst case**, scaled by the quality factor. One tool gives me clean, realistic or bad data.
- **Full fleet by default** (10 farms, 10 to 50 turbines each). Fleet and cross-farm views mean nothing with the 2 seed turbines.
- **One CSV per day**, like a real landing zone.
- **Refuse to overwrite `data/`** without `--overwrite`, because it's the project's source of truth.
- **Anomaly rate cut to half the example's.** At the example's rate a full fleet gets about 240 anomalies a day (1,675 in a week on the overview), which looked like too many to be useful. I don't know what a realistic rate is, and neither figure comes from real turbine fault data, so that's a question for someone who knows the fleet. Missing and late data are still at the example's rate.
- **Working dataset: 6 months at worst-case quality** (316 turbines, 16.2 million rows, 1.2 GB). If the solution copes with the worst case, better data isn't a risk.

**AI-proposed**

- Standard library only, and each turbine-day generated from its own seed with no carried state. That makes it reproducible and parallel (3 months in about 3 seconds).
- Ground-truth anomaly labels written next to the data, so detection can be scored. The application must never read them.

**How it was checked:** the AI compared issue rates at factors 0, 0.5 and 1 against the example, plus gap lengths, the delay distribution, determinism and the labels.

## Phase 3: Application foundation

**What I asked for:** a Spring Boot website (Thymeleaf, Bootstrap 5.3, login with roles) talking to a separate REST API backed by MySQL, as two IntelliJ modules. The AI asked four questions first, and my answers changed the design.

**My decisions**

- **A separate API service behind the website**, so other clients (mobile, CLI) can be added later without duplicating logic. The cost is two services and an extra hop for a project with one UI today.
- **Keep authentication simple, because it isn't the point and time is short.** Website: login form, users and roles (ADMIN, OPERATOR, VIEWER) hard-coded in config. API: an API key the website holds. The AI recommended putting users in MySQL behind the API and I said no. For real, this would be a federated identity provider.
- **Only the API holds database credentials.**
- **Ports 9300 to 9302 and MySQL in Docker**, so it runs on my work laptop without fighting the services already on it.

**AI-proposed:** one API key per client app, so clients can be told apart and revoked separately; a status page that proves the website → API → MySQL chain; Bootstrap served from the app, no CDN.

## Phase 4: UI design investigation

**What I asked for:** several UI options on Claude's design canvas, given the brief's five goals plus my own: built for technical ops users, modelled on established monitoring tools, not a generic "AI-generated" look, and with controls that keep it fast as data grows (time ranges, paging, streaming).

**What came out of it:** three directions in a few minutes, before any feature code existed. Screenshots are in `docs/ui_design_options.md`.

| Option | Modelled on | Home page is for |
| --- | --- | --- |
| A. Control room | Grafana, SCADA displays (dark, dense) | Watching fleet health |
| B. Workbench | Datadog, cloud consoles (light, filter bar) | Triage: comparing farms, working through anomalies |
| C. Explorer | An IDE (fleet tree, stacked charts) | Investigating one turbine |

**My decision: combine B and C.** B is the shell and the fleet overview; C is the turbine drill-down. The brief asks for watching, triage and investigation, and no single option does all three well. B is also closest to stock Bootstrap, so it's the cheapest to build.

**Why design before building:** comparing real screens settled the navigation and what data each screen needs. That gave me a list of API endpoints and data model requirements, which are much more expensive to change later.

**Scalability built into the design (AI-proposed):** every query is bounded by a global time range in the URL; the overview and long ranges read pre-aggregated rollups; tables page by cursor; exports stream; the browser never calls the API directly, so the API key stays on the server.

## Phase 5: Data model

**What I asked for:** I asked whether we had enough to start building and how the AI would split the work. It said the UI was specified but the backend wasn't, listed the open decisions with a default for each, and proposed building in vertical slices.

**My decisions**

- **MySQL isn't the right store for telemetry, and I'm using it anyway.** The AI flagged the scalability risk and suggested a time-series database like TimescaleDB. I agree, and for production that's the direction I'd go. I didn't here because learning and debugging a product I don't know yet, inside the time budget, risked not finishing. Good example of AI surfacing a risk in my plan.
- **Spring Data JPA, not JDBC with Flyway.** The AI first built it with Flyway and plain JDBC; I asked for JPA because it's what I'd reach for in a demo. The cost: no versioned migrations, which production would need.
- **Website data import is cut for time.** The API loads a data folder at startup instead.

**AI-proposed, reviewed and accepted by me (see `docs/data_model.md`)**

- **Readings keyed by turbine and timestamp:** no duplicates possible, and one turbine's readings for a time range sit together on disk.
- **Screens read rollups, not raw readings:** hourly and daily, per turbine and per farm, storing sums and counts so buckets combine correctly. The overview's cost depends on farms and time buckets, not on how many readings exist. The rollups are also the seam for swapping out the raw store later without touching the UI.
- **Late data is handled by recalculating a bucket from raw readings**, so the answer is the same whether data arrives on time, late, out of order or twice.
- **Rated power added to `turbines.csv`**, the one change to the seed schema.

## Phase 6: Telemetry loading, rollups and anomaly detection

**What came out of it**

- All 184 files loaded: 16,233,711 readings, matching the generator exactly. About 34,000 rows a second, so roughly 8 minutes for six months. Loading is repeatable and resumes if interrupted.
- **Anomaly detection scored against 21,629 labelled events: 99.2% found, no false alarms.** The 167 misses are single-reading pitch spikes where that one reading never arrived, so there was nothing to detect.

**How to read that score honestly:** it's three fixed thresholds against deliberately obvious synthetic faults. It shows the pipeline works end to end. It doesn't show thresholds would do this well on real turbines, where faults build up gradually.

**A performance bug the AI caught by measuring:** in the first full load, each file took longer than the last (2.7 s climbing to 3.7 s after 26 files). The query plan showed MySQL reading every past reading per turbine, not just the file's time span, because of how a join was written. Load time would have grown with the square of the data. After rewriting the queries it went flat at 2.5 s per file. All the tests had passed; only running at real volume showed it.

## Phase 7: API, pages and packaging, built by parallel agents

**What I asked for:** finish the remaining build steps (shell, fleet overview, turbine drill-down, anomalies and farm pages) by having Claude Code split the work across sub-agents running at the same time. Plus a README that works from a fresh clone or a zip, and a standard way to run the website and API in Docker so NEA can run it themselves.

**How the work was split (the AI's plan)**

| Agent | Built | Ran alongside |
| --- | --- | --- |
| API | All 15 read endpoints, tested and timed on the real database | Shell, Packaging, then both page agents |
| Shell | Option B layout, global time range, shared fragments, chart setup | API, Packaging |
| Packaging | Dockerfile, compose profiles, the README | API, Shell |
| Pages 1 | Fleet overview, farm comparison, farm page | Pages 2 |
| Pages 2 | Turbine drill-down, anomalies page | Pages 1 |

**What made it work**

- **A written contract first.** Before any agent started, the AI wrote `docs/api_contract.md`: the exact JSON for every endpoint. The API agent built to it and the page agents built against it, at the same time, without talking to each other. The pages needed no changes when they first met the real API.
- **Each agent owned its own files**, and was told which files belonged to someone else.
- **The shell went first, not in parallel.** The pages depend on it, so it had to exist, with a short guide (`web-ui/SHELL.md`) written for the page agents.
- **The loaded database was protected.** The packaging agent tested under a separate Docker project and ports so it couldn't touch the 16 million loaded rows.
- **The main session integrated at the end:** ran all the tests, ran the full stack, looked at every page, and fixed what fell between agents.

**Key decisions in the contract (AI-proposed)**

- **"Now" is the end of the data, not the wall clock.** The dataset is historical, so "last 24 hours" ends at the newest reading. Otherwise the demo is empty on any later day.
- **Status describes the last hour of data**, not the selected range. At the worst-case anomaly rate, anything longer marks every farm critical all the time.
- **The API picks the resolution** (5-minute, hourly or daily) and says which it used. Zoomed out, charts also draw the maximum in each bucket, so a spike doesn't get averaged away.
- **Completeness only counts readings that are due**, so the hour still filling up doesn't look broken.

**Results**

- 111 automated tests pass (49 API, 62 website). Nearly every endpoint answers in under 40 ms on the full dataset, including six-month ranges.
- `docker compose --profile app up --build` starts MySQL, the API and the website, and loads `data/` if a dataset is there. Plain `docker compose up -d` still starts only MySQL for development.
- The agents looked at their own pages in a headless browser and fixed layout faults they found (overlapping map labels, charts turning solid red at six months because every anomaly was shaded).

**What fell between agents (found at integration)**

- Two agents named the same anomaly types differently ("Gearbox overheat" vs "Gearbox overheating"). Each was right on its own; nobody owned the shared wording.
- The first day of data looked 16% incomplete, because the API rounded the start of the data down to the hour. One agent noticed the dip on its chart, a different agent owned the cause.
- The shell's guide still pointed at a placeholder page another agent had since replaced.

**Limits:** I haven't reviewed this code line by line. The agents' reports say what they didn't verify, including the API-down states in a real browser, mouse-driven chart zooming, and a full six-month load inside Docker.

## Phase 8: Making the UI explain itself

**What I asked for:** I'm new to this industry, so I wanted the UI to explain its own terms. Every summary figure, and anything else that needs it, gets a small "i" marker with a plain-language explanation: what the figure is and how it's calculated.

**What came out of it:** about 35 explanations (capacity factor, completeness, late readings, blade pitch, what each anomaly type means and the rule that detects it, and so on), all kept in one class (`HelpText`) so the wording is the same on every page and easy to review. The limits in the text come from the API, not hard-coded numbers.

**Worth checking:** a few explanations rest on the AI's general knowledge of turbines, not on anything in this project (for example what the gearbox does). Someone who knows turbines should read them.

## Assumptions

- Timestamps are UTC. A reading is "late" at 7+ minutes after measurement; 1 to 4 minutes is normal transit.
- The example data is the worst case for missing and late readings. Its anomaly rate is treated as unrealistically high and halved (about 120 events a day at full fleet); the real rate is unknown.
- Normal turbine behaviour is linear in wind speed with power capped at rated output, fitted to the example. The cut-in speed, seasonal variation and constant fleet size are invented. The example's power curve isn't physically realistic, and the generator copies the example, not physics.
- The two power caps in the example are read as different rated power per farm.
- Every credential in the repo is a development default, overridable by environment variable.

## With more time or more information

Stuff I chose not to do, or would want to ask someone about first. These are deliberate cuts, not things I missed.

- **Actually read all the AI-generated code, properly.** I've steered the design and checked the results, but I haven't gone through the code line by line, and on a real project I wouldn't ship it until I had. What I'd be looking for:
  - Anything that isn't how I'd have written it, or that I'd push back on in a normal code review.
  - Anything that doesn't match how the rest of the team (or NEA in general) writes code: naming, structure, testing style, the usual conventions.
  - Anything I can't explain. If I don't understand how a piece works, I either learn it or replace it with something I do understand. I'm not comfortable owning code I can't debug.
  - Places where we already have an internal framework, library, tool or existing project that should be reused, has to be reused, or would just make this easier. On a real project I'd look into this up front, and ideally the AI would be set up with knowledge of what exists inside NEA so it reaches for those things itself. That's not something I could do for this demo no matter how much time I had, since I'm working outside NEA's codebase. So everything here (auth, the API client, the data loading) was built from scratch, and some of it probably already exists somewhere.
- **A time-series database for the telemetry** (TimescaleDB) instead of MySQL. See phase 5 and `docs/data_model.md`.
- **A turbine model (type) entity.** The brief says we can change the data model, and I did once, adding rated power to each turbine. Really, rated power belongs to the turbine's model, along with its power curve and operating limits. A model table would let us set anomaly thresholds and expected output per model, compare like with like across farms, and spot a fault that hits one model across the whole fleet. I didn't build it because the seed data has nothing about models, so I'd just be making it up. That's a question for whoever owns the data. See `docs/data_model.md`.
- **Real-time data, end to end.** Right now data comes in as files loaded at startup, and the screens show whatever was loaded last. Making it live is two separate problems:
  - *Getting it into the backend.* This is a platform engineering question before it's a coding one. I'd first need to find out how the turbines actually produce data (SCADA, a historian, a vendor cloud, a gateway at each farm), what the options even are for getting data out of that pipeline, and where along it a copy could be pointed at this system's data store. That answer drives the design: a message stream (Kafka or MQTT, say) with a consumer, change capture off an existing historian, or just frequent small files.
  - *Getting it out to the screens.* Once data is flowing in, the API would push changes to the website (server-sent events or WebSockets) so charts, status and the anomaly list update without a reload.
  - What's already there to build on: rollups are recalculated per bucket and loading is repeatable, so late, out-of-order and duplicate data are already handled. The "data through" indicator already tells the user how fresh the screen is.
- **Reliability between the website and the API.** Right now if the API is slow or down, the website just shows an "unavailable" message. For a real app I'd put a circuit breaker in front of the website's calls to the API, with some retry behaviour, so a struggling API doesn't drag the website down with it and short blips don't reach the user.
- **Load tests.** Built around the usage we actually expect (how many users, which screens, what time ranges) and run against the hardware configuration the real infrastructure would use. The timings I have are one user on a laptop, which tells me the queries are sensible and not much else.
- **Automated UI tests for QA.** Tests that drive the site from a real browser, the way a user would. The tests today check the API and what the server renders. Nothing automated clicks through the pages or exercises the charts.
- **Documentation for other developers, and for AI tools.** A proper developer guide for anyone picking this up, plus docs written for AI tools to read. There's a start on the second one (`CLAUDE.md`, `web-ui/SHELL.md`, `docs/api_contract.md`), but it was written for this exercise, not as something a team would maintain.
- **A real map for farms and turbines.** The overview plots farms as points on a plain longitude and latitude grid, and individual turbines aren't on a map at all, even though we have a location for each one. In a real app I'd overlay both on an actual map you can pan and zoom: farms when zoomed out, then the turbines inside a farm as you zoom in, so you can see where things sit relative to each other and to the terrain around them.
- **Importing data through the website.** Designed (phase 4), cut for time.
- **Smarter anomaly detection** than fixed thresholds: per-turbine baselines or a learned model (phase 6).
- **Real authentication:** a federated identity provider, with the user's identity passed through to the API (phase 3).

## AI usage: what worked, what didn't

**Where it helped most**

- Profiling the data and turning the findings into a spec.
- Raising decisions I hadn't thought to specify: fleet size, overwrite safety, where users live, a port conflict it found by looking at the machine.
- Producing comparable design options fast, using the project's real data.
- Flagging the MySQL scalability risk.
- Splitting work across parallel agents once there was a contract to build against.

**Where my judgment was needed**

- Overriding the recommended user storage to keep authentication simple.
- Choosing JPA over the JDBC and Flyway it built first.
- Staying on MySQL, knowingly, to protect the time budget.
- Setting the worst-case framing for data quality.
- Choosing the UI direction, and cutting the import feature.

**Mistakes and limits I saw**

- The first `CLAUDE.md` said the zero-output anomaly happened in wind of "5.9 m/s or higher"; it was 15.8 m/s. A summary statistic got applied to one event.
- The first home page showed an internal `FACTOR_PASSWORD` badge next to the user's role. The live run caught it; the tests didn't.
- The first design mock-ups had a clipped column and overlapping labels, which nobody saw until they were rendered.
- The first rollup queries were correct but got slower as data grew (phase 6). Found by timing the real load, not by tests.
- Parallel agents each did their own part well and still left gaps between them (phase 7). Someone has to own integration.
- I haven't reviewed the generator or application code line by line yet.

## Open items

- **Next:** write the design overview and the AI usage summary from this log.
- Review the generated code; check the IntelliJ modules and run configurations work.
- Nothing since the data model step is committed yet.
