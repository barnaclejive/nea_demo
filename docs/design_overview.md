# Design overview

A short answer to each thing the brief asks for. The detail behind every point is in the [project log](project_log.md), which follows the work phase by phase.

## What it is

A website for the Operations team, backed by a REST API and a database, covering the five things the brief asks for:

| Ops wants to… | Where |
| --- | --- |
| Monitor overall fleet health | Fleet overview: summary figures, output vs expected, farm map with status |
| Compare farms | Farm comparison table, ranked on capacity factor so farms of different sizes compare fairly |
| Investigate a turbine | Turbine drill-down: three time-aligned charts, anomalies, raw readings, CSV export |
| Identify anomalous behaviour | Anomalies detected at load time, listed and filterable, shaded on the charts |
| See trends over time | One time range across every page, from 6 hours to 6 months |

Screenshots are in [`screenshots/`](screenshots/). The README covers running it.

## Architecture

```
Browser ──login──> web-ui ──API key──> api-service ──JPA──> MySQL
                  (Thymeleaf,         (Spring Boot,        (Docker)
                   Bootstrap)          REST)
```

- **`web-ui`** renders the pages. It has no database; everything comes from the API.
- **`api-service`** owns the data and the logic: loading, rollups, anomaly detection and the 15 read endpoints in [`api_contract.md`](api_contract.md).
- **MySQL** holds raw readings, pre-aggregated rollups, and anomaly events. See [`data_model.md`](data_model.md).
- **A data generator** (Python) produces a realistic fleet, because 2 turbines and 2 days can't exercise fleet views or scale. The working dataset is 316 turbines over 6 months: 16.2 million readings.

## Key design decisions

- **A separate API behind the website.** Other clients (mobile, CLI, other teams) can be added without duplicating logic. The cost is two services where one would do today.
- **Screens read rollups, not raw readings.** Hourly and daily summaries per turbine and per farm are built at load time. The overview's cost depends on how many farms and time buckets there are, not on how many readings exist. That's why six-month views answer in tens of milliseconds over 16 million rows.
- **Late and missing data are first-class.** A rollup bucket is recalculated from the raw readings whenever data for it arrives, so the answer is the same whether data shows up on time, late, out of order or twice. The UI always shows how complete the data is and how fresh.
- **Anomalies are detected when data is loaded and stored as events**, not worked out on every page view. Three threshold rules: gearbox temperature, blade pitch, and zero output in wind.
- **Every query is bounded.** One global time range lives in the URL, tables page by cursor, charts are capped on points, exports stream.
- **Design before build.** I had AI produce three UI directions before any feature code, and picked a combination. That settled what data each screen needs, which drove the API and the data model.

## Assumptions

- Timestamps are UTC. A reading is "late" at 7 or more minutes after it was measured.
- The seed data is the worst case for missing and late readings (2.6% missing, 40% late), and the generator reproduces it at that rate.
- The seed data's anomaly rate is unrealistically high for a whole fleet, so I halved it. I don't know the real rate; that's a question for someone who knows the fleet.
- Expected output uses one power curve for every turbine, fitted to the seed data. It isn't physically accurate.
- Rated power differs per farm. I added it to the turbine data, the one change to the seed schema.
- "Now" is the end of the loaded data, not the wall clock, because the dataset is historical.

## Tradeoffs

| Choice | What I gave up | Why |
| --- | --- | --- |
| MySQL for telemetry | A time-series database (TimescaleDB) is the right tool, and AI flagged this | I didn't want to risk the time learning and debugging a product I don't know yet |
| Spring Data JPA, Hibernate creates the tables | Versioned schema migrations | Familiar and quick for a demo |
| Hard-coded users, API key | Integrating with whatever security and authentication mechanism is already required or available | Authentication isn't what this exercise is about |
| Load files at startup | Uploading data through the website (designed, then cut) and any real-time feed | Time |
| Fixed-threshold anomaly rules | Detection that would hold up on real, gradual faults | Simple, explainable, and enough to prove the pipeline end to end |
| Server-rendered pages | A richer single-page app | Fewer moving parts; charts still load their data on demand |

The detection score (99.2% of planted anomalies found, no false alarms) should be read with care: the faults are synthetic and deliberately obvious.

## Evolving it for a larger fleet

Roughly in the order I'd do them:

1. **Move raw telemetry to a time-series database.** The rollups are the seam: the API's queries change, the screens don't.
2. **Replace file loading with a stream.** This starts as a platform question: how the turbines produce data, what ways out of that pipeline exist, and where a copy can be directed at this system. The per-bucket recalculation already tolerates late and duplicate data, so that logic carries over.
3. **Push updates to the UI** so screens refresh as data arrives.
4. **Make the API resilient and prove it:** circuit breakers and retries between the website and the API, and load tests shaped on expected usage and the real target hardware.
5. **Add a turbine model entity** so rated power, power curves and anomaly limits are per model, not global.
6. **Better anomaly detection:** per-turbine baselines or a learned model.
7. **Real authentication, schema migrations, browser-level QA tests, and a full review of the AI-generated code** against team conventions and existing internal tooling.

The full list, with reasoning, is under "With more time or more information" in the [project log](project_log.md).
