# Data model

The MySQL schema owned by `api-service`. It is defined by the Spring Data JPA entity classes in `api-service/src/main/java/com/neademo/api/model`, and Hibernate creates the tables from them at startup. This note explains the shape and the reasoning.

## Known limitation: MySQL is not the ideal store for telemetry

This is a deliberate, recognised tradeoff, not an oversight.

- Telemetry is time-series data: append-heavy, queried by time range, and growing without bound. A time-series database such as TimescaleDB is built for exactly this, with automatic time partitioning, compression, and continuously maintained rollups.
- The scalability risk in the original plan (a general-purpose relational database holding all readings) was identified with the AI's help while designing this model.
- **For a production-grade system I would use a time-series store for the raw readings.** For this exercise I stayed with MySQL: I know it well, and learning and debugging an unfamiliar product inside a 2–3 hour budget was a risk to finishing at all.
- The design limits the cost of that choice. Screens read small rollup tables, not raw readings, so the raw store can be replaced later without changing the API or the UI (see "How it would evolve").

Status: farms and turbines are loaded. The telemetry tables exist but are empty until the loader is built (next step). I have reviewed and accepted the model; the decisions below marked "AI-proposed" originated with the AI.

## Tables

```
farm ──< turbine ──< reading            raw telemetry, one row per turbine per 5 minutes
              │──── turbine_latest      newest reading per turbine
              │──< turbine_hourly       rollups per turbine
              │──< turbine_daily
              └──< anomaly              detected events
farm ──< farm_hourly, farm_daily        rollups per farm
import_file                             one row per telemetry file loaded
```

| Table | Rows at 6 months, 316 turbines | Purpose |
| --- | --- | --- |
| `farm`, `turbine` | 10, 316 | Reference data. `turbine` carries rated power. |
| `reading` | 16.2 million | Every reading as received. Source of truth; everything below can be rebuilt from it. |
| `turbine_latest` | 316 | "What is each turbine doing now, and which are late or silent." |
| `turbine_hourly`, `turbine_daily` | about 1.4 million, 58,000 | Charts over ranges too long for raw readings. |
| `farm_hourly`, `farm_daily` | about 44,000, 1,840 | Fleet overview and farm comparison. |
| `anomaly` | about 43,000 at worst-case data quality | One row per anomaly event. |
| `import_file` | 184 | Load tracking and resume. |

## Key decisions

**1. Raw readings are keyed by turbine and timestamp.** The primary key is `(turbine_id, ts)`.

- A reading can exist only once, so loading a file twice, or receiving the same reading twice, cannot create duplicates.
- MySQL stores rows in primary-key order, so one turbine's readings for a time range sit together on disk. That is exactly the drill-down page's query.
- Both `ts` (measured) and `received_at` (arrived) are kept, so lateness is never lost.

**2. Screens read rollups, not raw readings.** Fleet and farm views read the farm rollups; long-range turbine charts read the turbine rollups. Only a single turbine over a short range reads `reading`.

- This is the main answer to growth. The overview's cost depends on the number of farms and time buckets, not on the number of readings or turbines.
- Rollups store sums and counts, not averages, so buckets combine correctly: average power is `power_sum / reading_count`, capacity factor is `power_sum / rated_power_sum`, completeness is `reading_count / expected_count`.
- Missing readings do not distort capacity factor, because the rated-power sum only counts readings that arrived.

**3. Late data is handled by recalculating, not adjusting.** When readings arrive for an hour, that hour's rollup is recomputed from the raw readings and replaced. The result is the same whether data arrives on time, late, in any order, or twice.

**4. Internal numeric ids, external codes (AI-proposed).** Tables join on small integer ids; the API and the files use the codes (`FARM01`, `TURB014`). With tens of millions of readings, a 4-byte key instead of a text code makes the largest table and its index noticeably smaller. Cost: a lookup from code to id when loading.

**5. Anomalies are stored as events, found at load time (AI-proposed).** A run of consecutive anomalous readings is one row, with start, end, peak value and severity. The anomalies page then pages over a small indexed table instead of scanning readings. A unique key on turbine, type and start time makes detection repeatable. There is no acknowledge or close state yet; an event is "ongoing" if it reaches the latest data.

**6. All times are UTC**, stored as `DATETIME`. The database connection is pinned to UTC so the machine's time zone cannot shift them.

**7. Spring Data JPA, with Hibernate creating the tables (my decision).** I chose JPA over plain JDBC with Flyway migrations for the demo: it is familiar, and the entity classes are the single definition of the schema. Tradeoffs accepted:

- There is no versioned migration history. Hibernate adds tables and columns but never renames or removes them, which is fine for a demo and not for production, where migrations (Flyway or Liquibase) would be used.
- Only the reference tables have a foreign key (turbine to farm). The high-volume tables hold plain ids, which keeps bulk loading cheap.
- JPA is not suited to set-based work, so rollup recalculation will use native SQL statements through JPA, not entity-by-entity updates.

**8. Measurements are fixed-point decimals** with one decimal place, matching the source files exactly. Floating point would introduce rounding differences between what was loaded and what is shown.

## Not done, and why

- **No table partitioning.** Partitioning `reading` by month would make dropping or archiving old data instant and help fleet-wide scans by time. Hibernate cannot declare partitions, and at this size the rollups already keep queries fast. If the data stayed in MySQL, this would be the first change as the fleet grows.
- **No user tables.** Website logins are in configuration by design.
- **No upload batches.** Importing through the website was dropped to save time; `import_file` tracks files loaded at startup.

## How it would evolve for a much larger fleet

1. Move raw telemetry to a time-series store (TimescaleDB is the natural first candidate, being PostgreSQL-based; ClickHouse for very large fleets), keeping reference data and anomalies relational. Its built-in continuous aggregates would replace the hand-maintained rollup tables. The rollups are the seam: the API's queries change, the screens do not.
2. Introduce versioned schema migrations.
3. Replace file loading with a stream (for example Kafka), with rollups and anomaly detection updated continuously. Recalculating by bucket already tolerates late and repeated data, so the logic carries over.
