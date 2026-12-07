# The web-ui shell: a guide for building pages

The shell is everything a page gets for free: the top navigation, the global time range, the filter bar, shared fragments, API access, chart helpers and the styles. Build a page on top of it; do not edit it. If a page needs something the shell lacks, put it in the page's own files.

| Shell piece | Where |
| --- | --- |
| Layout, filter bar and other fragments | `templates/fragments/*.html` |
| Time range, model attributes, formatting, help texts | `com.neademo.web.shell` (`TimeRange`, `ShellAdvice`, `Format`, `Stat`, `HelpText`) |
| API access and the `/ui/data` proxy | `com.neademo.web.api` (`ApiClient`, `ApiException`, `FleetStatus`, `DataProxyController`) |
| Styles | `static/css/site.css` |
| Browser helpers (`App`) | `static/js/app.js` |
| Working examples | `overview.html` + `fleet/OverviewController` (server-rendered strip, charts, table); `turbine.html` (charts, "load older" paging) |

**Rule: page-specific CSS and JavaScript go in the page's own files** (`static/css/<page>.css`, `static/js/<page>.js`), linked from that page only. Do not add to `site.css`, `app.js` or the fragments.

## A minimal page

```java
@Controller
public class FarmsController {

    private final ApiClient api;

    public FarmsController(ApiClient api) {
        this.api = api;
    }

    @GetMapping("/farms")
    public String farms(TimeRange range, Model model) {          // TimeRange is resolved for you
        List<Farm> farms = api.get("/farms", range.apiParams(),  // GET /api/v1/farms?from=...&to=...
                new ParameterizedTypeReference<List<Farm>>() { });
        model.addAttribute("farms", farms);
        return "farms";
    }

    record Farm(String code, String name, String status, int turbineCount) { }   // only the fields you use
}
```

```html
<!DOCTYPE html>
<html lang="en" xmlns:th="http://www.thymeleaf.org">
<head>
    <th:block th:replace="~{fragments/layout :: head('Farms')}"/>
    <link rel="stylesheet" th:href="@{/css/farms.css}">            <!-- optional page CSS -->
</head>
<body>
<header th:replace="~{fragments/layout :: navbar}"></header>

<main class="shell-container shell-main">
    <h1 class="page-title">Farms</h1>
    <form th:replace="~{fragments/filterbar :: filterbar(~{})}"></form>

    <section class="panel">
        <div class="panel-header"><h2 class="panel-title">All farms</h2></div>
        <div class="table-scroll">
            <table class="data-table">
                <thead><tr><th>Farm</th><th>Status</th><th class="num">Turbines</th></tr></thead>
                <tbody>
                <tr th:each="f : ${farms}">
                    <td><a th:href="@{/farms/{code}(code=${f.code})} + '?' + ${timeRange.query()}" th:text="${f.name}">Name</a></td>
                    <td><span th:replace="~{fragments/status :: status(${f.status})}"></span></td>
                    <td class="num" th:text="${f.turbineCount}">32</td>
                </tr>
                </tbody>
            </table>
        </div>
    </section>
</main>

<footer th:replace="~{fragments/layout :: footer}"></footer>
<script th:src="@{/js/farms.js}"></script>                         <!-- optional page script, after the footer -->
</body>
</html>
```

Every page needs a signed-in user already (`SecurityConfig`); nothing to add. `.shell-main` stacks its children with even gaps, so panels need no margins.

## What every page's model already holds

`ShellAdvice` adds these before each page controller runs:

| Attribute | Type | Use |
| --- | --- | --- |
| `timeRange` | `TimeRange` | the range chosen in the URL |
| `fleetStatus` | `FleetStatus` | `available`, `hasData()`, `dataThrough`, `dataFrom`, `farmCount`, `turbineCount`, `reportingTurbines`, `thresholds` (`gearboxTempC`, `pitchDeg`, `zeroOutputMinWindMs`) |
| `currentPath` | `String` | the request path |
| `help` | `HelpText` | the explanations for help markers: `${help.CAPACITY_FACTOR}` (see "Help markers") |

A controller method can take `TimeRange` and `FleetStatus` as plain parameters (no annotation). `fleetStatus` is never null; when the API is down, `available` is false and the counts are 0.

## The time range

It lives in the URL: `?range=6h|24h|7d|30d|6m` (default `24h`), or `?from=…&to=…` for a custom range (ISO instants, or the `datetime-local` form `2026-06-01T00:00`, read as UTC). Presets end at the **end of the data** (`fleetStatus.dataThrough`, rounded up to the next 5 minutes), not at the wall clock. Invalid input gives the default. `from` is inclusive, `to` exclusive, as in the API.

| `TimeRange` member | Example | For |
| --- | --- | --- |
| `from()`, `to()` | `Instant` | calculations |
| `preset()` | `"24h"`, or `"custom"` | |
| `custom()` | `false` | |
| `label()` | `"Last 24 hours"`, `"Custom range"` | headings |
| `description()` | `"Jun 29 00:00 → Jun 30 00:00 UTC"` | |
| `comparisonLabel()` | `"vs previous 24h"` | stat notes |
| `query()` | `"range=24h"` or `"from=…&to=…"` | **links to pages** |
| `apiQuery()` | `"from=…&to=…"` | links to `/ui/data/…` (CSV downloads) |
| `apiParams()` | mutable map with `from`, `to` | `ApiClient.get`; add your filters to it |
| `length()` | `Duration` | |

**Every link to another page must carry the range**, or the user's selection is lost:

```html
<a th:href="@{/turbines/{code}(code=${t.code})} + '?' + ${timeRange.query()}">…</a>
<a th:href="@{/anomalies} + '?' + ${timeRange.query()} + '&farm=' + ${farm.code}">…</a>
<a th:href="@{/ui/data/anomalies.csv} + '?' + ${timeRange.apiQuery()}">Export CSV</a>
```

In JavaScript: `App.pageUrl('/turbines/' + code)` and `App.dataUrl('anomalies.csv', {farm: code})`.

## Calling the API

**Server-side** (for what the page renders), through `ApiClient` only:

```java
FleetSummary summary = api.get("/fleet/summary", range.apiParams(), FleetSummary.class);

Map<String, Object> params = range.apiParams();
params.put("farm", farm);            // null values are left out
params.put("limit", 50);
AnomalyPage page = api.get("/anomalies", params, AnomalyPage.class);

List<Farm> farms = api.get("/farms", range.apiParams(), new ParameterizedTypeReference<List<Farm>>() { });
```

- The path is relative to `/api/v1`. Declare a record with just the fields you use; unknown JSON fields are ignored. Use `Double`/`Integer` (not primitives) for values the contract says may be `null`.
- `get` throws `ApiException` (`status()`, `notFound()`). **If you do not catch it**, the shell shows a "Not found" page (404, e.g. unknown turbine code) or an "API unavailable" page (503). Catch it only if the page can usefully render without that data.
- `api.fleetStatus()` and `api.status()` never throw; you rarely need them, since `fleetStatus` is already in the model.
- In a test with `@MockitoBean ApiClient`, an unstubbed `fleetStatus()` is treated as "API unavailable"; stub it to get a data-anchored range (see `ShellPagesTest`).

**From JavaScript** (charts, "load more", anything fetched after the page loads), through the proxy: `GET /ui/data/<path>?<query>` answers with the API's `GET /api/v1/<path>?<query>`: same JSON, status and headers. It is GET only and needs a signed-in user. Use `App.fetchData`, below. For a download, a plain link to `/ui/data/….csv` streams the file.

## Fragments

**Layout** (`fragments/layout.html`)

```html
<head><th:block th:replace="~{fragments/layout :: head('Page title')}"/></head>
<header th:replace="~{fragments/layout :: navbar}"></header>
<footer th:replace="~{fragments/layout :: footer}"></footer>   <!-- loads Bootstrap JS, ECharts, app.js -->
```

The navigation highlights Overview on `/`, Farms on `/farms…` and `/turbines…`, Anomalies on `/anomalies…`.

**Filter bar** (`fragments/filterbar.html`): `filterbar(filters)`. Range presets, custom from/to, your filters, and the "Data through … · N of M turbines reporting" line (or "API unavailable").

```html
<form th:replace="~{fragments/filterbar :: filterbar(~{})}"></form>             <!-- no page filters -->

<form th:replace="~{fragments/filterbar :: filterbar(~{::#pageFilters})}">     <!-- with page filters -->
    <th:block id="pageFilters">
        <select th:replace="~{fragments/filterbar :: farmselect(${farms}, ${selectedFarm})}"></select>
        <select name="severity" class="form-select filter-select" aria-label="Severity" data-autosubmit>
            <option value="">Severity: Any</option>
            <option value="CRITICAL" th:selected="${severity == 'CRITICAL'}">Critical</option>
        </select>
    </th:block>
</form>
```

The bar is one GET form to the current page, so your controls arrive as ordinary request parameters (`@RequestParam(required = false) String farm`) together with the range. Give a control `data-autosubmit` to apply it on change. `farmselect(farms, selected)` takes any list of objects with `code` and `name`, and sends `farm`. Changing the range or a filter drops other parameters (such as a paging cursor), which is what you want.

**Summary strip** (`fragments/statstrip.html`): `statstrip(stats)`, a `List<Stat>`; `Stat(label, value, unit, note, help)`, all text; `unit`, `note` and `help` may be null. `help` is a `HelpText` and puts an "i" marker next to the label; `Stat(label, value, unit, note)` gives a figure without one.

```java
model.addAttribute("stats", List.of(
        new Stat("Capacity factor", fmt.percent(cur.capacityFactor(), 1), "%",
                 note(fmt.changePoints(cur.capacityFactor(), prev.capacityFactor()), range), HelpText.CAPACITY_FACTOR),
        new Stat("Turbines reporting", fmt.number(fleet.reportingTurbines(), 0), "of " + fleet.turbineCount(), null)));
// fmt.changePoints / changePercent return null when a value is missing: build the note only if non-null,
// e.g.  change == null ? null : change + " " + range.comparisonLabel()
```
```html
<section th:replace="~{fragments/statstrip :: statstrip(${stats})}"></section>
```

**Status** (`fragments/status.html`): level is `'OK'`, `'WARNING'` or `'CRITICAL'`. Circle, triangle, square: shape and label, never color alone.

```html
<span th:replace="~{fragments/status :: status(${farm.status})}"></span>        <!-- mark + label -->
<span th:replace="~{fragments/status :: severity(${anomaly.severity})}"></span> <!-- filled badge -->
<span th:replace="~{fragments/status :: mark(${farm.status})}"></span>          <!-- mark only; add your own text -->
```

**Pager** (`fragments/pager.html`): `pager(label, prevUrl, nextUrl)`. You build the links (remember the range and your filters); `null` disables a button; `label` may be null. Place it in a `.panel-footer`.

```html
<div class="panel-footer">
    <nav th:replace="~{fragments/pager :: pager(${pageLabel}, ${prevUrl}, ${nextUrl})}"></nav>
</div>
```

**Chart panel** (`fragments/chartpanel.html`): `chartpanel(title, chartId, height, legend, helpText)`. `legend` is markup for the right of the heading, or `~{}`. `helpText` is the explanation behind an "i" marker next to the title, or `null`.

```html
<section th:replace="~{fragments/chartpanel :: chartpanel('Fleet output', 'outputChart', 260, ~{::#outputLegend}, ${help.OUTPUT_TREND})}">
    <span id="outputLegend">
        <span class="legend-item"><span class="legend-line"></span>Actual</span>
        <span class="legend-item"><span class="legend-line dashed" style="color: #55606e"></span>Expected</span>
        <span class="legend-item"><span class="legend-box" style="color: #c62f3a"></span>Anomaly</span>
    </span>
</section>
```

Legend ids must be unique in the page. For a panel that is not a single chart, write the panel markup yourself (CSS classes below).

## Help markers

A help marker is the small "i" after a label. On hover, keyboard focus or tap it shows a short explanation of the figure: what it is and how it is calculated. Use one where a newcomer would not know the term (capacity factor, completeness, blade pitch); not on every label.

**1. The text goes in `com.neademo.web.shell.HelpText`, nowhere else.** One constant per concept (or a static method, if the text quotes an anomaly limit from `fleetStatus.thresholds`). One to three short sentences in plain words: what it is, then how it is calculated or why it matters. Check it against `docs/api_contract.md`. Reuse the existing constant when the concept already has one, so every page words it the same.

**2. Place the marker** right after the label, with the fragment `help(topic, text)` (`fragments/help.html`). `topic` names what is explained, for screen readers ("Help: Capacity factor"); a null `text` renders nothing.

```html
<th class="num">Capacity factor <button th:replace="~{fragments/help :: help('Capacity factor', ${help.CAPACITY_FACTOR})}"></button></th>
<th class="num">Pitch ° <button th:replace="~{fragments/help :: help('Blade pitch', ${help.bladePitch(fleetStatus.thresholds)})}"></button></th>
```

- Summary strip: pass the text as the `Stat`'s fifth value. Chart panel: pass it as the fragment's last parameter.
- `help` is a model attribute (from `ShellAdvice`), not a bean like `@fmt`: Thymeleaf refuses bean references inside a fragment's parameters.
- Rows built in JavaScript: do not copy the text into the script. Render it into a data attribute and build the marker with `App.helpHtml(topic, text)`, as the readings table does (`data-help-gap` in `turbine.html`, `gapRowHtml` in `turbine.js`).
- A marker inside something clickable must not trigger it: `farms.js` ignores clicks and key presses that come from `.help` when sorting. Do not put a marker inside a link.

**How it works.** The marker is a `<button class="help">` with the text in `data-bs-title` and an `aria-label`. `app.js` creates one Bootstrap tooltip on `<body>` that serves every `.help`, including markers added later; it opens on hover and on focus, a click or tap focuses the marker (so it works on touch screens), and Escape closes it. The tooltip is drawn at the end of `<body>`, so it does not move the layout and a scrolling table cannot clip it. Styles: `.help` and `.help-tip` in `site.css`.

## Formatting in Java and templates: `Format` (bean name `fmt`)

Inject `Format` in a controller, or call it in a template: `th:text="${@fmt.percent(f.capacityFactor, 1)} + '%'"`. Null (the API's "no data") gives `–`, never 0.

| Method | Result |
| --- | --- |
| `number(value, decimals)` | `12,345.7` |
| `percent(ratio, decimals)` | `67.1` (from 0.671; no sign, so it can go in a `Stat` with unit `%`) |
| `dateTime(instant)` | `2026-12-06 20:25` (UTC) |
| `shortDateTime(instant)` | `Dec 6 20:25` (UTC) |
| `changePercent(current, previous)` | `+3.1%`, or null |
| `changePoints(currentRatio, previousRatio)` | `+2.0 pts`, or null |

## JavaScript: the `App` global (`static/js/app.js`)

Loaded by the footer on every page, after ECharts (global `echarts`, version 6.1, from `/webjars/echarts/dist/echarts.min.js`).

| Member | What it does |
| --- | --- |
| `App.range` | `{from, to, preset, query}` for this page (ISO strings) |
| `App.fetchData(path, params)` | Promise of JSON from `/ui/data/<path>`. Adds the page's `from`/`to`; `params` are extra query parameters (null/empty ones are skipped) and may override `from`/`to`. Pass `{from: null, to: null}` for endpoints without a range (`fleet/tree`, `turbines/TURB014`). Rejects with an `Error` whose `message` can be shown to the user. |
| `App.dataUrl(path, params)` | the same URL as a string, e.g. for a CSV link |
| `App.pageUrl(path, params)` | a link to another page, keeping the range |
| `App.fmt.number(v, decimals)`, `.percent(ratio, decimals)`, `.dateTime(t)`, `.shortDateTime(t)`, `.time(t)` | as `Format`, but `percent` includes the `%` sign; times UTC; null gives `–` |
| `App.colors` | `text, muted, border, grid, surface, accent, ok, warning, critical`, and band fills `warningBand, criticalBand, gapBand` |
| `App.palette` | series colors in order; status colors are deliberately not in it |
| `App.baseChartOptions()` | fresh ECharts options: UTC time x-axis, value y-axis, axis tooltip, site fonts and colors, no animation, built-in legend off |
| `App.chart(target, options)` | draws into an element or id, keeps it sized to its container, returns the ECharts instance |
| `App.showMessage(target, text)` | text in place of a chart: no data, or an error |
| `App.statusHtml(level)`, `App.severityHtml(level)`, `App.markHtml(level)` | the status fragments, as HTML strings for rows built in JavaScript |
| `App.escapeHtml(text)` | use on any API text put into `innerHTML` |
| `App.helpHtml(topic, text)` | a help marker for rows built in JavaScript; the text comes from a data attribute the template rendered |

```js
App.fetchData('turbines/' + code + '/series', {maxPoints: 600}).then(function (series) {
    if (!series.points.length) { App.showMessage('powerChart', 'No readings in this range'); return; }
    var options = App.baseChartOptions();
    options.yAxis.name = 'kW';
    options.series = [
        {name: 'Power', type: 'line', showSymbol: false,
            data: series.points.map(function (p) { return [p.t, p.powerKw]; })},
        {name: 'Expected', type: 'line', showSymbol: false, color: App.colors.muted, lineStyle: {type: 'dashed', width: 1.5},
            data: series.points.map(function (p) { return [p.t, p.expectedPowerKw]; })}
    ];
    var chart = App.chart('powerChart', options);
}).catch(function (error) { App.showMessage('powerChart', error.message); });
```

Notes: a `null` value breaks the line, which is how missing data should look (do not set `connectNulls`). For a non-time chart (bars by farm, the map scatter), replace `options.xAxis` and `options.tooltip.trigger`. Shade anomalies and gaps with `markArea` using the `…Band` colors. To link zoom or the cursor across charts, use `echarts.connect([a, b, c])`.

## CSS classes (`static/css/site.css`)

Bootstrap 5.3 is loaded too (grid, utilities, dropdowns), restyled through variables: 13px text, the site's colors. Site classes:

| Class | Use |
| --- | --- |
| `shell-container`, `shell-main` | page width (1400px max) and the vertical stack of panels; put both on `<main>` |
| `page-title` | the page's `<h1>` |
| `panel`, `panel-header`, `panel-title`, `panel-note`, `panel-body`, `panel-footer` | white bordered card; header holds title left and a note or controls right |
| `panel-row` | wrapper that puts panels side by side, wrapping below about 1000px |
| `message-panel`, `empty` | a panel with only a message; a centered "nothing to show" block or table cell |
| `data-table` (+ `table-scroll` wrapper) | compact table; `num` on `th`/`td` for right-aligned figures |
| `mono` | monospace with tabular figures: codes, times, numbers outside tables |
| `text-muted-2` | secondary text color |
| `btn btn-control` (+ `btn-sm`, `active`) | the standard white button; `btn btn-primary` for the one main action |
| `form-select filter-select` | a drop-down sized for the filter bar |
| `statstrip`, `stat`, `stat-label`, `stat-value`, `stat-unit`, `stat-note`, `stat-line` | the summary strip, if you need it by hand |
| `status status-ok|warning|critical`, `severity severity-…`, `status-mark` | produced by the status fragments and `App.*Html` |
| `chart`, `chart-message` | a chart div; the message `App.showMessage` writes |
| `legend-item`, `legend-line` (+ `dashed`), `legend-box` | legend entries; set the key's color with inline `style="color: …"` |
| `pager`, `pager-label` | produced by the pager fragment |
| `help`, `help-tip` | the help marker and its tooltip; produced by the help fragment and `App.helpHtml` |

Colors are CSS variables: `--page`, `--surface`, `--surface-alt`, `--border`, `--border-soft`, `--border-control`, `--text`, `--muted`, `--accent`, `--accent-dark`, `--accent-soft`, `--ok`, `--warning`, `--critical` (each with a `-soft` background), and `--font-mono`. Use them in page CSS instead of repeating hex values.

## Tests

`./mvnw -pl web-ui test`. `ShellPagesTest` shows how to test a page with a mocked `ApiClient`; `DataProxyTest` runs the real `ApiClient` against a stand-in HTTP server. Neither needs api-service or MySQL.
