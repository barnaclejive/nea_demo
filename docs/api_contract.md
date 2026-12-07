# API contract for the fleet screens

The agreed shape of every endpoint the website needs. It was written before the endpoints and pages were built, so that the API and the pages could be built at the same time by separate AI agents. `api-service` implements it; `web-ui` consumes it. If code and this document disagree, fix one of them in the same change.

## Conventions

- Base path `/api/v1`. Every request needs the `X-API-Key` header.
- Farms and turbines are identified by code (`FARM01`, `TURB014`), never by numeric id.
- Times are ISO-8601 UTC instants (`2026-12-06T20:30:00Z`). `from` is inclusive, `to` is exclusive.
- `from` and `to` are required where listed. `to` must be after `from`; otherwise `400`.
- Ratios (capacity factor, completeness, late share) are numbers from 0 to 1. A value with no data behind it is `null`, never 0.
- Energy in MWh: sum of power (kW) × 5 minutes ÷ 60 ÷ 1000.
- Errors: `{ "error": "NOT_FOUND" | "BAD_REQUEST", "message": "..." }` with status 404 or 400.
- Paged lists return `{ "items": [...], "nextCursor": "..." | null }`. The cursor is opaque to the caller; pass it back unchanged.

### Which table answers a request

The API picks the source, and reports it as `resolution`:

- Farm and fleet figures: `farm_hourly` when the range is 14 days or shorter, otherwise `farm_daily`. Range bounds are widened to whole buckets.
- Turbine series: the finest of `RAW` (5-minute readings), `HOURLY`, `DAILY` that yields at most `maxPoints` points.
- `reading` is only ever queried for one turbine and a bounded time range.

### "Now" is the end of the data

The dataset is historical, so the website does not use the wall clock. `dataThrough` (the newest reading in the fleet) is "now": range presets such as "last 24 hours" end there. A turbine is **reporting** if its latest reading is within 30 minutes of `dataThrough`.

### Status

`OK`, `WARNING` or `CRITICAL`, for a turbine or a farm, describing the last hour before `dataThrough` (not the selected range):

- `CRITICAL`: a critical anomaly overlaps the last hour.
- `WARNING`: a warning anomaly overlaps the last hour, or (turbine) it is not reporting, or (farm) at least one turbine is not reporting.
- `OK`: otherwise.

### Details settled during implementation

- **Completeness counts only readings that are due.** Slots after `dataThrough` or before `dataFrom` are not expected, so the hour still filling does not look incomplete. Series averages divide by due slots for the same reason.
- **Figures cover whole buckets.** `/fleet/summary` returns the widened `from` and `to` it actually used; `previous` is the equal-length range before that.
- `dataFrom` is the start of the first hour with data.
- Series omit buckets that have no data; they do not send null points.
- Limits: `limit` and `size` 1 to 500, `maxPoints` 1 to 2000; outside that is a `400`. An unknown farm or turbine code is a `404`, including as a filter.
- Cursors: for readings, pass `nextCursor` back as `before`; for anomalies, as `cursor`.
- A reading's `anomalyTypes` lists events whose start-to-end span contains its timestamp.

## Shared objects

```jsonc
// Period: figures for one time range
{ "energyMwh": 1234.5, "expectedEnergyMwh": 1250.1, "capacityFactor": 0.62,
  "completeness": 0.975, "lateShare": 0.40, "avgWindMs": 8.1,
  "anomalyCount": 12, "criticalCount": 8 }

// Latest: a turbine's most recent reading (null if it has none)
{ "ts": "...", "receivedAt": "...", "powerKw": 2100.0, "windMs": 8.3,
  "rotorRpm": 12.9, "pitchDeg": 3.1, "gearboxTempC": 82.4 }

// Anomaly
{ "id": 991, "turbineCode": "TURB014", "farmCode": "FARM02", "farmName": "…",
  "type": "GEARBOX_OVERHEAT" | "ZERO_OUTPUT_IN_WIND" | "PITCH_SPIKE",
  "severity": "CRITICAL" | "WARNING",
  "startedAt": "...", "endedAt": "...", "durationMinutes": 15, "readingCount": 3,
  "peakValue": 126.5, "peakUnit": "°C" | "°" | "kW", "contextValue": 10.7,
  "description": "Gearbox at 126.5 °C (limit 105 °C)" }
```

`endedAt` is the last anomalous reading; `durationMinutes` is `endedAt − startedAt + 5`.

## Endpoints

### `GET /fleet/status`

No parameters. Cheap; every page calls it for the filter bar.

```jsonc
{ "dataThrough": "...", "dataFrom": "...", "farmCount": 10, "turbineCount": 316,
  "reportingTurbines": 309,
  "thresholds": { "gearboxTempC": 105, "pitchDeg": 20, "zeroOutputMinWindMs": 6 } }
```

`dataThrough` and `dataFrom` are `null` when no data is loaded.

### `GET /fleet/summary?from&to`

```jsonc
{ "from": "...", "to": "...", "resolution": "HOURLY" | "DAILY",
  "current": Period, "previous": Period }
```

`previous` is the range of equal length immediately before `from`.

### `GET /fleet/series?from&to&maxPoints=300` and `GET /farms/{code}/series?from&to&maxPoints=300`

Trend for the fleet or one farm. Buckets are merged if there would be more than `maxPoints`.

```jsonc
{ "resolution": "HOURLY" | "DAILY", "bucketSeconds": 3600,
  "points": [ { "t": "...", "avgPowerKw": 81234.0, "expectedPowerKw": 82000.0,
                "capacityFactor": 0.61, "completeness": 0.97, "avgWindMs": 8.0 } ] }
```

`avgPowerKw` is the combined output of all turbines, averaged over the bucket: power sum ÷ number of 5-minute slots in the bucket (12 per hour). `expectedPowerKw` is calculated the same way from the expected-power sum.

### `GET /farms?from&to`

All farms (not paged; there are few). Sorted by code.

```jsonc
[ { "code": "FARM01", "name": "…", "latitude": 41.2, "longitude": -98.1,
    "turbineCount": 32, "reportingTurbines": 31, "ratedPowerKw": 112000.0,
    "status": "OK", "current": Period, "previousCapacityFactor": 0.58 } ]
```

### `GET /farms/{code}?from&to`

One element of the list above. `404` for an unknown code.

### `GET /farms/{code}/turbines?from&to&page=0&size=50`

Offset paging is acceptable here: a farm has at most a few hundred turbines. Sorted by code.

```jsonc
{ "items": [ { "code": "TURB014", "ratedPowerKw": 3500.0, "status": "OK",
               "latest": Latest, "capacityFactor": 0.63, "completeness": 0.97,
               "anomalyCount": 4 } ],
  "page": 0, "size": 50, "total": 32 }
```

### `GET /fleet/tree`

For the drill-down's fleet tree. No range.

```jsonc
[ { "code": "FARM01", "name": "…", "status": "OK",
    "turbines": [ { "code": "TURB001", "status": "OK" } ] } ]
```

### `GET /turbines/{code}`

```jsonc
{ "code": "TURB014", "farmCode": "FARM02", "farmName": "…", "latitude": 41.2,
  "longitude": -98.1, "ratedPowerKw": 3500.0, "status": "OK", "latest": Latest }
```

### `GET /turbines/{code}/series?from&to&maxPoints=600`

```jsonc
{ "resolution": "RAW" | "HOURLY" | "DAILY", "bucketSeconds": 300,
  "points": [ { "t": "...", "powerKw": 2100.0, "expectedPowerKw": 2150.0, "windMs": 8.3,
                "rotorRpm": 12.9, "pitchDeg": 3.1, "pitchMaxDeg": 3.1,
                "gearboxTempC": 82.4, "gearboxTempMaxC": 82.4,
                "readingCount": 1, "expectedCount": 1 } ],
  "gaps": [ { "from": "...", "to": "..." } ],
  "anomalies": [ Anomaly ] }
```

- For `RAW`, each point is one reading; `pitchMaxDeg` and `gearboxTempMaxC` equal the values. For rollups the plain values are bucket averages and the `Max` values are bucket maximums, so a spike stays visible when zoomed out.
- `gaps`: for `RAW`, each run of missing 5-minute slots between `from` and `min(to, dataThrough)`; for rollups, buckets with no readings. `from` inclusive, `to` exclusive.
- `anomalies`: this turbine's events overlapping the range (at most 500, newest first).

### `GET /turbines/{code}/readings?from&to&before&limit=100`

Raw readings, newest first. `before` is the cursor (omit for the first page). `limit` at most 500.

```jsonc
{ "items": [ { "ts": "...", "receivedAt": "...", "delayMinutes": 18, "late": true,
               "powerKw": 2100.0, "expectedPowerKw": 2150.0, "windMs": 8.3, "rotorRpm": 12.9,
               "pitchDeg": 3.1, "gearboxTempC": 82.4, "anomalyTypes": ["GEARBOX_OVERHEAT"] } ],
  "nextCursor": "..." }
```

`late` means received 7 or more minutes after measurement. `anomalyTypes` lists the events the reading falls inside (empty array if none).

### `GET /turbines/{code}/readings.csv?from&to`

The same rows, oldest first, as `text/csv` with a header row, streamed (not built in memory). `Content-Disposition: attachment`.

### `GET /anomalies?from&to&farm&turbine&type&severity&cursor&limit=50`

Events that started in the range, newest first. `farm`, `turbine`, `type`, `severity` are optional filters. `limit` at most 500.

```jsonc
{ "items": [ Anomaly ], "nextCursor": "..." }
```

### `GET /anomalies/summary?from&to&farm&turbine`

```jsonc
{ "total": 240, "bySeverity": { "CRITICAL": 160, "WARNING": 80 },
  "byType": { "GEARBOX_OVERHEAT": 80, "ZERO_OUTPUT_IN_WIND": 80, "PITCH_SPIKE": 80 } }
```

### `GET /anomalies.csv?from&to&farm&turbine&type&severity`

The same events, newest first, streamed as `text/csv`.

## How the website reaches these

The browser never calls `api-service`. `web-ui` exposes `GET /ui/data/**`, which forwards to `/api/v1/**` with the API key attached, for signed-in users only. The page's JavaScript calls `/ui/data/turbines/TURB014/series?from=…&to=…` and receives exactly the JSON above. Server-rendered parts of a page call the API through `ApiClient`.
