# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Keep the project log current (do this on every prompt)

`docs/project_log.md` records key prompts, decisions, assumptions, tradeoffs and AI usage. It feeds three exercise deliverables (design overview, AI usage summary, interview walkthrough), so it matters as much as the code.

On every prompt, consider whether the log needs adjusting, and update it in the same turn as the work:

- Record only what serves the interview discussion: key steps, decisions and their tradeoffs, assumptions, how AI output was verified, and AI mistakes. Do not log every step.
- Keep it to about four pages (roughly 2,000 words). It is organised by phase of work. When adding, refactor: merge, raise the level of abstraction, and drop what has become less important, so it stays a record of key decisions and phases, not a changelog.
- Separate decisions the user made from ones the AI proposed, and say honestly what the user has and has not reviewed.
- Move items out of "Open items" as they are resolved.

## Status

A take-home exercise in progress. Two things exist: the synthetic data generator, and the application foundation (website, API service, MySQL) with a landing page and no features. The database schema exists and farms and turbines load; telemetry loading and all fleet features are still to build. Importing data through the website was designed but deliberately dropped by the user to save time: do not build it.

The UI direction is decided: **Option B (light "workbench") is the shell and fleet overview; Option C ("explorer") is the turbine drill-down.** Before building any page, read `docs/ui_implementation_plan.md` (pages, shared fragments, the API endpoints each screen needs, data model assumptions, build order). Items it marks "(proposed)" still need the user's confirmation. Screenshots are in `docs/design/`; the mock-ups' markup and colors are in `docs/design/source/` (design-canvas format, reference only, not application code).

## The exercise

The full brief is `docs/Take Home Exercise Files/take_home_exercise_updated.md`. Read it before proposing a design.

- **Problem:** a Renewable Operations team monitors a US wind fleet (10 farms, 10–50 turbines each, expected to grow significantly). Each turbine reports power output, wind speed, rotor speed, blade pitch, and gearbox temperature every 5 minutes. Telemetry may be delayed or missing.
- **What Ops wants:** fleet health monitoring, cross-farm comparison, per-turbine investigation, anomaly identification, and trends over time.
- **Deliverables:** (1) a runnable solution, (2) a design overview, (3) an AI usage summary, (4) a 15–20 minute walkthrough.
- **Constraints:** timeboxed to about 2–3 hours. Visual polish and completeness are not evaluated; prioritization, tradeoff reasoning and communication are. If time runs out, document next steps instead of building more.

## Architecture

```
Browser --form login--> web-ui (:9300) --X-API-Key--> api-service (:9301) --JPA--> MySQL (:9302, Docker)
```

A Maven multi-module project (root `pom.xml`, Spring Boot 4.1, compiled for Java 21). Base package `com.neademo`.

- **`api-service`** owns all data and is the only module that connects to MySQL. It exists so other clients (mobile, CLI) can be added later, so business logic and data access belong here, not in the website.
  - Stateless. Every request needs an `X-API-Key` header matching an entry in `app.security.api-clients` (one key per client application; the principal is the client's name). Only `/actuator/health` is open.
  - Endpoints live under `/api/v1/`. So far there is only `GET /api/v1/status`.
  - Uses Spring Data JPA. This is the user's choice over JDBC with Flyway: do not reintroduce Flyway or switch to plain JDBC. The entity classes in `com.neademo.api.model` define the schema and Hibernate creates the tables at startup (`ddl-auto: update`), so the API will not start if MySQL is down. `update` only adds; after renaming or removing a column, reset the dev database with `docker compose down -v`. Use native SQL through JPA for set-based work such as rollup recalculation.
  - Read `docs/data_model.md` before touching the model: screens read the rollup tables, not `reading`; rollups are recalculated per bucket from raw readings; composite keys are turbine (or farm) first, then time, and a test guards that order; tables join on numeric ids while the API and files use codes (`FARM01`, `TURB014`); all times are UTC (`Instant`).
  - MySQL for telemetry is a recognised limitation the user wants stated clearly wherever storage is discussed: a time-series database (TimescaleDB) is what they would use in production, and MySQL was kept to stay inside the time budget. Do not propose migrating during this exercise.
  - Data is loaded at startup by `com.neademo.api.dataload` when `app.data-load.dir` is set.
- **`web-ui`** is the Thymeleaf website, styled with Bootstrap 5.3 served from a WebJar (no CDN). It has no database.
  - All API access goes through `com.neademo.web.api.ApiClient`, which attaches the API key. Add one method per API operation; controllers must not call the API any other way. Its methods should degrade gracefully when the API is down, as `status()` does.
  - Logins are hard-coded in `application.yml` (`app.security.users`) with roles ADMIN, OPERATOR, VIEWER. This is a deliberate simplification chosen by the user; do not replace it with a user table or identity provider unless asked.
  - Pages share `templates/fragments/layout.html` (`head`, `navbar`, `footer` fragments). Restrict by role with `sec:authorize` in templates, URL rules in `SecurityConfig`, or `@PreAuthorize` (method security is enabled).
- **Ports 9300 to 9302 are deliberate**, chosen to avoid collisions on the user's machines (one has a database on 3306 and other services on 8080/8081). Keep new services in the 93xx range and overridable by environment variable.
- **Configuration** is in each module's `application.yml`, with `${ENV_VAR:dev-default}` for anything environment-specific. The website's API key must match the API's entry for `web-ui`.

Spring Boot 4 differs from 3 in ways that matter here: starters are split by technology (`spring-boot-starter-webmvc`, `-restclient`, `-webmvc-test`, `-security-test`), test auto-configuration moved packages (for example `org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc`), and Spring Security 7 adds a `FACTOR_PASSWORD` authority next to a user's roles (filter on the `ROLE_` prefix when displaying roles).

## Commands

```bash
docker compose up -d                       # MySQL on localhost:9302 (must be up for a "Connected" database status)
./mvnw -pl api-service spring-boot:run     # API on :9301
./mvnw -pl web-ui spring-boot:run          # website on :9300 (logins are listed in README.md)

./mvnw -pl api-service spring-boot:run -Dspring-boot.run.arguments=--app.data-load.dir=../data   # same, and load data/ first

./mvnw test                                # all tests; needs Docker (database tests use Testcontainers MySQL)
./mvnw -pl web-ui test -Dtest=WebSecurityTest                       # one test class
./mvnw -pl api-service test -Dtest=ApiKeySecurityTest#rejectsRequestWithoutKey   # one test method

curl -H "X-API-Key: dev-web-ui-api-key" localhost:9301/api/v1/status
```

In IntelliJ, `.run/` holds shared run configurations: `api-service`, `web-ui`, `Full stack` (both) and `api-service (load data)`. `.idea/` is git-ignored; modules come from the Maven import.

### Data generator

The generator needs only Python 3 (standard library). Paths default relative to the script, so it runs from any directory.

```bash
# 7 days ending now, worst-case data quality, full fleet -> data/
python3 data_generator/generate_data.py

# Fixed window, half the example's issue rate, replacing existing data
python3 data_generator/generate_data.py --range 3m --end 2026-06-30T00:00:00Z \
    --data-quality-factor 0.5 --overwrite

# Small, quick set written elsewhere (for experiments; never test against data/)
python3 data_generator/generate_data.py --range 2d --max-turbines 10 --output /some/scratch/dir
```

- `--range` takes `y`, `m` (months, not minutes), `w`, `d`. `--end` is rounded down to a 5-minute mark.
- `--data-quality-factor`: 1 = no issues, 0 = issues at the example data's rate. Scaling is linear.
- The script refuses to write into a folder that already holds generated data unless `--overwrite` is passed.
- Scale: about 86,000 rows (7 MB) per day at full fleet; 3 months takes a few seconds.

## Layout and data flow

- `api-service/`, `web-ui/`: the two Spring Boot modules described above. `docker-compose.yml` runs MySQL.
- `docs/Take Home Exercise Files/`: the original brief and seed data. Read-only.
- `data_generator/`: `generate_data.py` plus `example_data/`, a copy of the seed CSVs that the generator reads for the farm list and the two original turbines.
- `data/`: generated output and the **source-of-truth input for the solution**. Do not hand-edit it or overwrite it without being asked.
  - `farms.csv`, `turbines.csv`, `telemetry/YYYY-MM-DD.csv`: same schemas as the seed files, except that `turbines.csv` has an added `rated_power_kw` column. Telemetry is partitioned by `timestamp` (measurement time, UTC) and sorted by turbine then timestamp.
  - `generation_manifest.json`: the parameters and the count of every injected issue.
  - `ground_truth/anomaly_events.csv`: labels for injected anomalies. Use these only to evaluate detection; the solution must never read them as input.
- `docs/data_quality_examples.md`: the measured data issues in the seed telemetry, with example rows. It is the specification for what the generator injects.
- `docs/data_model.md`: the database schema and the reasoning behind it.
- `docs/ui_design_options.md`: the three UI options considered, with screenshots, and the decision. `docs/ui_implementation_plan.md`: the build plan that follows from it.
- `docs/project_log.md`: see the first section.

## How the generator works

Things that are not obvious from a single function:

- **Stateless per day.** Each turbine-day uses random streams seeded from `(seed, turbine_id, day)`, and wind is a pure function of `(seed, farm, time)`. A day is byte-identical whatever `--range` or `--end` is used, which is what allows days to be generated in parallel worker processes. Preserve this when changing the script: do not carry state from one day to the next.
- **Two random streams per turbine-day**, one for clean values and one for issues, and the issue stream always draws the same count of numbers. The same seed at a different quality factor therefore yields the same underlying readings.
- **Calibration constants at the top of the script** come from the seed data: issue rates from `docs/data_quality_examples.md`, and linear fits of power, rotor speed, pitch and temperature against wind speed. Rated power is per farm and is written to `turbines.csv` as `rated_power_kw`.

## Data characteristics a solution must handle

Worst-case rates, as measured in the seed data and reproduced by the generator at quality factor 0:

- **Missing readings:** about 2.6% of readings are absent (no row at all; never a blank cell). Gaps are one reading long. Some slots are missing for the whole fleet at once.
- **Late arrival:** about 40% of rows have `received_at` 7–25 minutes after `timestamp`; the rest take 1–4 minutes. Files are ordered by `timestamp`, so they hide arrival order; sort by `received_at` to simulate ingestion. Until 25 minutes have passed, a late reading is indistinguishable from a missing one.
- **Anomalies**, three types:
  - Zero output in strong wind: three identical rows with 0 kW, rotor near 4 RPM, pitch 11–14°, gearbox about 20 °C cooler.
  - Blade pitch spike: one row with pitch of 38–50° (normally under 10°) and reduced power.
  - Gearbox overheating: three identical rows at 115–135 °C (normally under 100 °C) with other values normal.
- **Not anomalies:** power pinned at the rated cap in strong wind, and zero power below the 3 m/s cut-in speed.
- **Rated power differs per farm** (3,000–4,200 kW), so normalize before comparing turbines or farms.
