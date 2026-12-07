# UI implementation plan

The plan for building the website, following the decision in `ui_design_options.md`: **Option B is the shell and fleet overview; Option C is the turbine drill-down.** Screenshots are in `design/`, and the design source (exact markup and colors) is in `design/source/`.

Items marked **(proposed)** are AI suggestions not yet confirmed. The data model is not designed yet; section 5 lists what the UI assumes about it.

## 1. Principles

- **The browser never calls `api-service`.** Pages are rendered by `web-ui`. Charts and tables fetch JSON from `web-ui` endpoints under `/ui/data/…`, which call the API through `ApiClient` and add the API key.
- **Never load unbounded data.** Every query has a time range. Tables page. Charts receive at most about 600 points per series. Exports stream.
- **One global time range**, always UTC, carried in the URL (`?range=24h`, or `?from=…&to=…`), so every view is a shareable link and navigation keeps the range. Default: 24 hours.
- **Data quality is always visible:** how far the data runs, how many turbines are late, and where readings are missing.
- **Status never relies on color alone:** shape and a text label accompany it.

## 2. Pages

| Route | Page | Design | Roles |
| --- | --- | --- | --- |
| `/` | Fleet overview: summary strip, farm map, capacity-factor ranking, anomalies table | B | all |
| `/farms` | Farm comparison table (borrowed from Option A) | B shell | all |
| `/farms/{farmId}` | One farm: summary and a paged turbine table | B shell | all |
| `/turbines` | Turbines landing page: the fleet tree to pick a turbine from, nothing selected yet | C inside B shell | all |
| `/turbines/{turbineId}` | Turbine drill-down: fleet tree, three stacked charts, readings table | C inside B shell | all |
| `/anomalies` | Full anomalies table with filters | B | all |

Not being built: the data import page. It was designed (see `ui_design_options.md`) but dropped to save time; data is loaded at API startup instead (section 6). Deferred: a separate Trends page and auto-refresh. Farm and turbine pages already show trends over the selected range.

**How C fits inside B:** the turbine page keeps B's top navigation and filter bar. Below them it uses C's two-column body: the fleet tree on the left (collapsing above the content on narrow screens) and the charts and readings on the right. C's dark header and its own navigation are not used.

## 3. Shared building blocks

Thymeleaf fragments, added to `templates/fragments/`:

- `filterbar`: time-range presets (6h, 24h, 7d, 30d, 6m, custom), farm filter, and the "data through / late / missing" line.
- `statstrip`: the five summary figures.
- `status`: status mark and severity badge.
- `pager`: rows-per-page, range label, Previous and Next.
- `chartpanel`: a titled chart container with a legend.

Styling: Bootstrap 5.3 with a small set of overrides in `site.css` for Option B's colors (page `#f5f6f8`, borders `#dde1e7`, text `#18202b`, muted `#55606e`, accent `#1558c0`, ok `#1a7f5a`, warning `#b26a00`, critical `#c62f3a`). Fonts **(proposed)**: Bootstrap's system font stack with a system monospace for figures, instead of the Inter and IBM Plex Mono used in the mock-ups, to avoid hosting fonts.

Charts **(proposed)**: Apache ECharts from a WebJar. It supports linked zoom across charts, shaded bands for anomalies and gaps, and built-in downsampling. The farm map is a scatter plot on longitude and latitude with no map tiles, so it works offline.

## 4. API endpoints the UI needs

All under `/api/v1`, all taking `from` and `to` (UTC) unless noted.

| Endpoint | Used by | Notes |
| --- | --- | --- |
| `GET /fleet/summary` | overview | Output, capacity factor, reporting, open anomalies, completeness; each with previous-period value |
| `GET /farms` | overview, farms | Per farm: location, turbines, output, capacity factor (current and previous), status, completeness |
| `GET /farms/{id}/turbines` | farm page, tree | Paged; latest reading and status per turbine |
| `GET /turbines/{id}` | drill-down | Farm, rated power, last reading, current status |
| `GET /turbines/{id}/series` | charts | `metrics`, `maxPoints`; the API chooses the resolution (raw 5-minute, hourly or daily) and reports it; includes expected values, gap intervals and anomaly intervals |
| `GET /turbines/{id}/readings` | readings table | Newest first; keyset paging (`before`, `limit`); includes `receivedAt` and flags |
| `GET /turbines/{id}/readings.csv` | export | Streamed |
| `GET /anomalies` | overview, anomalies | Filters: type, severity, state, farm; keyset paging; `.csv` variant streamed |

Paging is keyset-based (a cursor from the last row), not offset-based, so it stays fast on large tables. Responses are `{ items, nextCursor }`.

## 5. What the UI assumes about the data model

These were the UI's requirements; the schema that meets them is now in `data_model.md`.

- Raw readings are unique per turbine and timestamp, and keep `received_at`. Uploading the same reading twice is harmless.
- Pre-aggregated hourly and daily rollups exist per turbine and per farm, including expected and received reading counts. The overview and long ranges read rollups, never raw rows.
- Late readings update the affected rollups, and a "data through" time is tracked.
- Anomalies are stored as events (turbine, type, severity, start, end, peak value, state), detected at import time.
- Each turbine has a rated power, needed for capacity factor. The seed `turbines.csv` lacks it.
- Loaded files are tracked with status and row counts.

## 6. Loading data

Importing through the website is not being built. For the demo, `api-service` loads a generated data folder at startup when `app.data-load.dir` is set, then keeps running:

1. Farms and turbines are loaded first (done).
2. Each telemetry file is read as a stream and inserted in batches. A reading that already exists is not duplicated.
3. After each file, the rollups for the hours and days it touched are recalculated and anomalies are detected.
4. Each file's result is recorded in `import_file`, so an interrupted load resumes where it stopped.

Load speed is not a goal for the demo. If loading six months is slow, that is recorded as a known limitation, with bulk loading (`LOAD DATA`) or a streaming pipeline as the next step. The designed upload screen would call this same loading code.

## 7. Build order

Each step ends with something demonstrable. Steps 1 to 5 are the core for the interview; later steps are documented as next steps if time runs out.

1. **Data model** (done): schema and reference data. See `data_model.md`.
2. **Telemetry loading** (done): readings loaded at startup, rollups built, anomalies detected and scored against the generator's labels.
3. **Shell** (done): restyle the existing layout to Option B (top navigation, filter bar, time range in the URL).
4. **Fleet overview** (done): summary strip, capacity-factor ranking, farm map, anomalies table with paging.
5. **Turbine drill-down** (done): charts with gap and anomaly shading, readings table with "Load older", CSV export, fleet tree.
6. **Anomalies page** and **farm pages** (done).

Steps 3 to 6 were built by AI agents working in parallel against `api_contract.md`; screenshots of the result are in `screenshots/`.
7. Deferred: website data import, trends page, auto-refresh, compare view, acknowledging anomalies.

## 8. Open questions

- ECharts (6.1, from a WebJar) and the system font stack were used as proposed; I have not reviewed that choice.
- Anomaly thresholds are now set in `AnomalyDetector` (gearbox 105 °C, pitch 20°, zero output at 6 m/s wind or more); the UI should show these, not the mock-up's placeholders.
- Whether OPERATOR can acknowledge or close anomalies, or only ADMIN.
