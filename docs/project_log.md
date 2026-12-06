# Project log: decisions, assumptions and AI usage

A running record for the design overview, AI usage summary and interview walkthrough. Organised by phase of work; kept to about four pages by condensing as it grows, so it holds key decisions and highlights, not every step.

**AI tool used throughout:** Claude Code (Anthropic's CLI coding agent), plus its design canvas for UI mock-ups.

**Working pattern:** understand before building; write findings down and use that document as the requirements for the next step; have the AI ask clarifying questions before it builds; have it verify its own output and say what it could not verify.

| Phase | Status | Main output |
| --- | --- | --- |
| 1. Understand the data | Done | `docs/data_quality_examples.md` |
| 2. Synthetic data generator | Done | `data_generator/`, 6-month dataset in `data/` |
| 3. Application foundation | Done | `web-ui`, `api-service`, MySQL in Docker |
| 4. UI design investigation | Done; direction chosen | `docs/ui_design_options.md`, `docs/ui_implementation_plan.md` |
| 5. Data model | Done; reviewed | `docs/data_model.md`, JPA entities |
| 6. Telemetry loading, rollups, anomaly detection | Next | |
| 7. Feature screens (overview, turbine drill-down) | Planned | |

## Phase 1: Understand the data

**Prompts:** analyze the repository and create `CLAUDE.md`; then document concrete examples of the missing, late and anomalous data the README mentions.

**Outcome:** the AI profiled the seed CSVs instead of trusting the README's one-line description. Findings: 2.6% of readings missing, always one at a time; 40% of rows arriving 7–25 minutes late, hidden because the file is sorted by measurement time; three anomaly types (zero output in strong wind, a blade pitch spike, gearbox overheating). The examples document became the specification for phase 2.

**Why it mattered:** knowing that a late reading is indistinguishable from a missing one for up to 25 minutes shaped the later UI ("data through" indicators) and the import design (safe re-uploads).

## Phase 2: Synthetic data generator

**Prompt:** build a generator with `--end`, `--range` (`3y`, `2m`, `9w`, `123d`) and `--data-quality-factor` (1 = clean, 0 = as bad as the example), reproducing every issue type and anomaly sub-type. The AI asked three questions first: fleet size, file layout, re-run behavior.

**My decisions**

- **The example data is the worst case**, scaled linearly by the quality factor, so one tool produces clean, realistic and bad data.
- **Full fleet by default** (10 farms, 10–50 turbines each), because fleet and cross-farm views are meaningless with the 2 seed turbines.
- **One CSV per day**, partitioned by measurement time, like a real landing zone.
- **Refuse to overwrite `data/`** without `--overwrite`; it is the project's source-of-truth input.
- **Working dataset: 6 months at worst-case quality** (316 turbines, 16.2 million rows, 1.2 GB). If the solution copes with the worst case, better data is not a risk. Git-ignored and reproducible from its recorded parameters.

**AI-proposed (I should be ready to defend these)**

- Standard library only; nothing to install.
- Each turbine-day is generated statelessly from its own seed, so output is reproducible and parallel (3 months, 8 million rows, in about 3 seconds).
- Clean values and issues use separate random streams, so runs at different quality factors are directly comparable.
- Ground-truth anomaly labels are written alongside the data, so detection can be scored. The solution must not read them as input.

**Verification:** the AI checked issue rates at factors 0, 0.5 and 1 against the example, gap lengths, the delay distribution, determinism and labels.

## Phase 3: Application foundation

**Prompt:** a Spring Boot website (Thymeleaf, Bootstrap 5.3, login with roles) talking to a separate REST API service backed by MySQL; two IntelliJ modules; Maven and `application.yml`; landing page only. The AI asked four questions first, and my answers changed the design.

**My decisions**

- **A separate API service behind the website**, so other clients (mobile, CLI) can be added without duplicating logic. Tradeoff: two services and an extra network hop for a project with one UI today.
- **Authentication deliberately simple, because it is not the focus and time is limited.** Website: a login form with users and roles (ADMIN, OPERATOR, VIEWER) hard-coded in configuration. API: an API key held in the website's configuration. The AI recommended storing users in MySQL behind the API; I overrode that. In production this would be a federated identity provider, with the user's identity passed through to the API.
- **Only the API holds database credentials.**
- **Ports 9300, 9301, 9302 and MySQL in Docker**, so the project runs without conflicts on my work laptop, which already has services and a database running.

**AI-proposed**

- One API key per client application, so each client can be identified and revoked separately.
- A status endpoint and landing page that prove the chain website → API → MySQL and still render when the API or database is down.
- Data access approach deferred until the data model existed (later decided: JPA, see phase 5).
- Spring Boot 4.1.3 compiled for Java 21, with the Maven wrapper; Bootstrap served from the application, not a CDN.

**Verification:** 10 automated tests (at the time), plus a live run of MySQL, API and website exercised over HTTP. Not verified: the AI could not open IntelliJ, so the Maven import and run configurations are untested by it.

## Phase 4: UI design investigation

**Prompt:** produce multiple UI options on Claude's design canvas, given the brief's five goals plus my own requirements: bulk CSV/ZIP import for operators; controls that keep the UI fast as data grows (time ranges, paging, streaming); built for technical operations users and modelled on established monitoring tools, not a generic "AI-generated" look.

**Outcome:** three directions and an import screen, within a few minutes and before any feature code existed. Screenshots and comparison are in `docs/ui_design_options.md`.

| Option | Modelled on | Home page is for |
| --- | --- | --- |
| A. Control room | Grafana, SCADA displays (dark, dense) | Watching fleet health |
| B. Workbench | Datadog, cloud consoles (light, filter bar) | Triage: comparing farms, working through anomalies |
| C. Explorer | An IDE (fleet tree, stacked charts) | Investigating one turbine |

**My decision: combine B and C.** B is the application shell and fleet overview; C is the drill-down page for a turbine. The brief asks for watching, triage and investigation, and no single option does all three well. B is also closest to stock Bootstrap, so it is the cheapest to build in a time-boxed exercise. The AI recommended the same combination.

**Why design before building:** comparing concrete screens settled the navigation model and what data each screen needs. That produced a list of API endpoints and data model requirements (`docs/ui_implementation_plan.md`), which are much more expensive to change after the fact.

**Scalability choices embedded in the design (AI-proposed, in the plan)**

- Every query is bounded by a global time range carried in the URL.
- Overview and long ranges read pre-aggregated rollups, never raw rows; charts are capped at about 600 points with the API choosing the resolution.
- Tables use keyset paging ("load older"), which does not slow down as tables grow.
- Exports and uploads stream; imports run in the background, and re-uploading a file is harmless.
- The browser never calls the API directly; the website proxies, so the API key stays server-side.

**Verification:** the AI published the mock-ups without viewing them. When it later rendered them locally for the screenshots, two layout faults showed up (a clipped table column and overlapping map labels), which it fixed.

## Phase 5: Data model

**Prompt:** I asked whether we had enough information to build, and how the AI would split the work. It answered that the UI was specified but the backend was not, listed the open decisions with a default for each, and proposed vertical slices in sequence, with a data model note as the main review point. I approved the first slice.

**My decisions**

- **MySQL is not the ideal store for telemetry, and I am choosing it anyway.** The AI flagged the scalability risk of keeping all readings in a general-purpose database and suggested a time-series database such as TimescaleDB. I agree: for a production system I would use one. I am not doing so here because learning and debugging an unfamiliar product inside the time budget risked not finishing. This is a "with more time" item, and an example of AI surfacing a risk in my initial plan.
- **Spring Data JPA, not JDBC with Flyway.** The AI first built the schema as a Flyway migration with plain JDBC; I asked for JPA because it is what I would reach for in a demo. Accepted tradeoff: no versioned migrations (Hibernate creates the tables from the entities), which a production system would need.
- **Website data import is cut for time.** It stays in the design record as considered and designed. For the demo, the API loads a data folder at startup. Load speed is explicitly not a goal; if it is slow, that is documented as a limitation with bulk loading or a streaming pipeline as the next step.

**AI-proposed, reviewed and accepted by me (in `docs/data_model.md`)**

- **Readings keyed by turbine and timestamp.** A reading cannot be duplicated, and one turbine's readings for a time range sit together on disk, which is the drill-down query.
- **Screens read rollups, not raw readings.** Hourly and daily rollups per turbine and per farm, storing sums and counts so buckets combine correctly. The overview's cost depends on farms and time buckets, not on readings.
- **Late data is handled by recalculating a bucket from raw readings**, not by adjusting totals, so the result is the same whether data arrives on time, late, out of order or twice.
- **Anomalies stored as events**, detected at load time, so the anomalies page never scans readings.
- **Numeric ids internally, codes (`TURB014`) externally**, to keep the largest table and its index small.
- **Rated power added to the generated `turbines.csv`**, the one change to the seed schema, because capacity factor cannot be calculated without it.
- **The rollup tables are the seam for replacing the raw store later:** screens read rollups, so moving readings to a time-series database changes the API's queries, not the UI.

**Verification:** the entities and loader are tested against a real MySQL started in Docker by the tests (6 tests, including one that guards the turbine-then-time key order, since Hibernate chooses it). Run against the dev database: 10 farms and 316 turbines loaded. Regenerating the dataset to add rated power left all telemetry byte-identical (checked by hash).

## Assumptions

- Timestamps are UTC. A reading is "late" at 7+ minutes (after the next reading was measured); 1–4 minutes is normal transit.
- Worst-case anomaly rate is 0.25 events per turbine-day per type; at full fleet that is about 240 events a day, deliberately extreme.
- Normal turbine behaviour is linear in wind speed, fitted to the example, with power capped at rated output. A 3 m/s cut-in speed and the seasonal and weather variation are invented. Fleet size is constant over time.
- The two power caps in the example are read as different rated power per farm.
- Figures in the UI mock-ups are illustrative. Thresholds shown (for example, a 100 °C gearbox limit) are placeholders.
- All credentials in the repository are development defaults, overridable by environment variable.

## AI usage: what worked, what did not

**Where it helped most**

- Profiling data and turning findings into a specification.
- Surfacing decisions I had not specified: fleet size, overwrite safety, where users live, a port conflict found by inspecting the machine.
- Producing comparable design options quickly, grounded in the project's real data.
- Scaffolding with tests, and running the result end to end.

**Where my judgment was needed**

- Overriding the recommended user storage to keep authentication simple.
- Choosing ports for a machine the AI could not see.
- Setting the worst-case framing for data quality, and choosing the dataset.
- Choosing the UI direction.

**Mistakes and limitations observed**

- The first `CLAUDE.md` said the zero-output anomaly occurred in wind of "5.9 m/s or higher"; it was 15.8 m/s. A summary statistic was misapplied to one event; caught when the actual rows were examined.
- The first home page showed an internal `FACTOR_PASSWORD` badge beside the user's role, a Spring Security 7 behaviour the AI did not anticipate. The live run caught it; the tests did not.
- The first design mock-ups had a clipped column and overlapping labels, unseen until they were rendered.
- The example's linear power curve is not physically realistic; the generator copies the example, not physics.
- I have not yet reviewed the generator or application code line by line.

## Open items

- **Next:** telemetry loading with rollups and anomaly detection, scored against the generator's labels. Nothing else can show real data until that works.
- Confirm the proposed chart library (ECharts) and system fonts.
- Define anomaly detection rules and how "expected" output is calculated.
- Review the generated code; confirm the IntelliJ modules and run configurations work.
