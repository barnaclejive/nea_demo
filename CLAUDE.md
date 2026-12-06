# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Status

This repository contains no code yet: no build system, tests, or git history. It holds only the brief and seed data for a software engineering take-home exercise. Once a stack is chosen, add the build, run, lint, and single-test commands and the architecture overview here.

## The exercise

The full brief is `docs/Take Home Exercise Files/take_home_exercise_updated.md`. Read it before proposing a design.

- **Problem:** a Renewable Operations team monitors a US wind fleet (10 farms, 10–50 turbines each, expected to grow significantly). Each turbine reports power output, wind speed, rotor speed, blade pitch, and gearbox temperature every 5 minutes. Telemetry may be delayed or missing.
- **What Ops wants:** fleet health monitoring, cross-farm comparison, per-turbine investigation, anomaly identification, and trends over time.
- **Deliverables:** (1) a runnable solution, (2) a design overview covering architecture, decisions, assumptions, tradeoffs, and how it scales to a larger fleet, (3) an AI usage summary, (4) a 15–20 minute walkthrough.
- **Constraints:** timeboxed to about 2–3 hours. Visual polish and completeness are explicitly not evaluated; prioritization, tradeoff reasoning, and communication are. If time runs out, document next steps instead of building more.

### AI usage summary is a deliverable

The brief requires describing which AI tools were used, example prompts and workflows, what AI output was accepted or modified, and AI mistakes observed. Keep a running log of these while working (prompts, decisions, corrections, verification steps) so the summary can be written from real records.

## Seed data

Located in `docs/Take Home Exercise Files/` (`docs/take_home_exercise_files.zip` is the same five files, zipped). Treat these as read-only inputs; write generated or synthetic data elsewhere. All timestamps are UTC, ISO 8601 with a `Z` suffix.

| File | Contents |
| --- | --- |
| `farms.csv` | 10 farms, `FARM01`–`FARM10`: `farm_id, farm_name, latitude, longitude` |
| `turbines.csv` | 2 turbines only: `TURB001` → `FARM01`, `TURB002` → `FARM02`. Columns: `turbine_id, farm_id, farm_name, latitude, longitude` (`farm_name` is denormalized) |
| `telemetry.csv` | 1,122 rows covering 2026-01-01 00:00 to 2026-01-02 23:55. Columns: `turbine_id, farm_id, timestamp, received_at, power_output_kw, wind_speed_ms, rotor_rpm, blade_pitch_deg, gearbox_temp_c` |

Eight of the ten farms have no turbines and no telemetry, so anything fleet-wide or cross-farm needs synthetic data (the brief permits generating it and changing the data model).

### Data characteristics a solution must handle

These are deliberate and were measured from `telemetry.csv`:

- **Missing intervals:** a complete series is 576 rows per turbine; `TURB001` has 562 and `TURB002` has 560. Every gap is a single missing 5-minute reading. There are no null cells and no duplicate `(turbine_id, timestamp)` pairs.
- **Late arrival:** `received_at - timestamp` is usually 1–2 minutes but ranges up to 25 minutes, and roughly a third of rows arrive 7 or more minutes late. The file is ordered by `timestamp`, so it does not reflect arrival order; simulate ingestion by sorting on `received_at` if late-data behavior matters.
- **Anomalies:** `TURB001` has periods of 0 kW output with rotor speed near 4.2 RPM and pitch up to 12.5° while wind stays at 5.9 m/s or higher. `TURB002` has gearbox temperature spikes to 126.5 °C (median about 85 °C) and a blade pitch outlier of 44° (otherwise 5.5° or less).
- **Rated power differs per turbine:** `TURB001` peaks at 3,500 kW and `TURB002` at 3,360 kW, so normalize before comparing turbines or farms.
