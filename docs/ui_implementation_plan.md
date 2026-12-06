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
| `/turbines/{turbineId}` | Turbine drill-down: fleet tree, three stacked charts, readings table | C inside B shell | all |
| `/anomalies` | Full anomalies table with filters | B | all |
| `/import` | Bulk upload and batch status | Import | OPERATOR, ADMIN |

Deferred: a separate Trends page and auto-refresh. Farm and turbine pages already show trends over the selected range.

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
| `POST /imports` | import | Multipart upload of files or a ZIP; returns a batch id immediately |
| `GET /imports`, `GET /imports/{id}`, `GET /imports/{id}/files` | import | Batch list, progress, paged per-file results |

Paging is keyset-based (a cursor from the last row), not offset-based, so it stays fast on large tables. Responses are `{ items, nextCursor }`.

## 5. What the UI assumes about the data model

To be designed in the next phase; these are requirements from the UI, not a schema.

- Raw readings are unique per turbine and timestamp, and keep `received_at`. Uploading the same reading twice is harmless.
- Pre-aggregated hourly and daily rollups exist per turbine and per farm, including expected and received reading counts. The overview and long ranges read rollups, never raw rows.
- Late readings update the affected rollups, and a "data through" time is tracked.
- Anomalies are stored as events (turbine, type, severity, start, end, peak value, state), detected at import time.
- Each turbine has a rated power, needed for capacity factor. The seed `turbines.csv` lacks it.
- Import batches and their files are tracked with status and row counts.

## 6. Import flow

1. The operator selects files or a ZIP. The browser posts them to `web-ui`, which streams them to the API without holding them in memory.
2. The API stores the upload, creates a batch with one entry per CSV (a ZIP is unpacked as a stream), and returns at once.
3. A background worker loads files one at a time: validate the header, parse rows in a stream, insert in batches, record counts (loaded, duplicates, late, rejected), then update rollups and detect anomalies for the affected time span.
4. The page polls batch progress every few seconds and shows per-file results, with error details for failed files.

## 7. Build order

Each step ends with something demonstrable. Steps 1 to 4 are the core for the interview; later steps are documented as next steps if time runs out.

1. **Shell:** restyle the existing layout to Option B (top navigation, filter bar, time range in the URL, role-aware Import link).
2. **Data model and import:** schema, rollups, the import endpoints and the import page. Nothing else can show real data until this works.
3. **Fleet overview:** summary strip, capacity-factor ranking, farm map, anomalies table with paging.
4. **Turbine drill-down:** charts with gap and anomaly shading, readings table with "Load older", CSV export, fleet tree.
5. **Anomalies page** and **farm pages**.
6. Deferred: trends page, auto-refresh, compare view, acknowledging anomalies.

## 8. Open questions

- Confirm ECharts and the system font stack.
- Anomaly detection rules and thresholds (for example, the gearbox limit shown as 100 °C in the mock-up is a placeholder).
- How "expected" output is calculated (a power curve per turbine model, or learned from history).
- Whether OPERATOR can acknowledge or close anomalies, or only ADMIN.
