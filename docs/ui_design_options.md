# UI design options

A record of the UI/UX design investigation: what was asked, how the options were produced, what they look like, and what was chosen. The build plan that follows from the decision is in `ui_implementation_plan.md`.

## How the options were produced

- **Tool:** Claude Code, publishing to a Claude design canvas (a shared, editable board of mock-up screens).
- **Input:** one prompt containing the five goals from the exercise brief, plus my own requirements:
  - bulk import of CSV or ZIP files by operators;
  - controls that keep the UI fast as data grows: time ranges, paging, streamed data;
  - built for technical operations users, polished, modelled on established monitoring tools, and not a generic "AI-generated" look.
- **Output:** three distinct directions and an import screen, within a few minutes of the prompt, before any feature code existed. The mock-ups use the real farm names, turbine counts and anomaly types from the generated dataset, so they read as the actual product. The numbers shown are illustrative.
- **Live canvas:** https://claude.ai/artifact/WyqwBEC2jvLYjjSc5JqouT (private to my account).
- **Screenshots below** were rendered locally from the same design source files (kept in `design/source/`), with headless Chrome at 1440 px wide.

Why do this before building: comparing three concrete screens took minutes and settled the navigation model, the home page's purpose and the data each screen needs. Those answers shape the API and data model, which are far more expensive to change later.

## Option A: Control room

Dark, dense, side navigation, in the spirit of Grafana and SCADA displays. The home page is for **watching**: KPI tiles, a farm comparison table with trend lines, open anomalies, and fleet output against expected.

![Option A: Control room](design/option-a-control-room.png)

- **Strengths:** the most information per screen; suits a wall display or a second monitor.
- **Weaknesses:** a dark theme means overriding most of Bootstrap's defaults; weakest for investigating one turbine.

## Option B: Workbench

Light, top navigation with a filter bar, in the spirit of Datadog and cloud consoles. The home page is for **triage**: a map of farms, capacity factor ranked against the previous period, and a filterable, paged anomalies table.

![Option B: Workbench](design/option-b-workbench.png)

- **Strengths:** best for comparing farms and working through anomalies; closest to stock Bootstrap 5.3, so the least work to build; filter bar makes the time range and scope explicit.
- **Weaknesses:** the least visually distinctive of the three.

## Option C: Explorer

A fleet tree on the left and an investigation view on the right, in the spirit of an IDE. The home page is for **investigating**: one turbine's power, gearbox temperature and blade pitch on a shared time axis, with the raw readings below.

![Option C: Explorer](design/option-c-explorer.png)

- **Strengths:** best for root-cause work on a single turbine; anomalies, gaps and late readings are visible in both the charts and the table.
- **Weaknesses:** no fleet-wide summary on the first screen.

## Data import

Drawn once, in Option B's style. A drop zone for CSV or ZIP files, options for duplicate and invalid rows, a running batch with per-file status and counts, and a history of previous batches.

![Data import](design/data-import.png)

## How the requirements appear in the designs

| Requirement | Where it shows |
| --- | --- |
| Monitor fleet health | Summary strip (A, B); status marks on every farm and turbine |
| Compare farms | Comparison table (A); ranking against previous period and map (B) |
| Investigate a turbine | Stacked charts and readings table (C) |
| Identify anomalies | Open anomalies list (A); filterable table (B); shaded bands and flagged rows (C) |
| Trends over time | Global time range on every screen; trend lines (A); shared time axis (C) |
| Delayed or missing data | "Data through" line with late and missing counts; shaded gaps in charts; "Arrived late" and "No reading received" rows (C) |
| Growth in data volume | Time-range presets, paged tables with row counts, "Load older" on readings, chart resolution control, CSV export as a download |
| Bulk import | Import screen: multiple files or a ZIP, background processing, per-file results |

## Decision

**Combine B and C.** Option B is the application shell and the fleet overview; Option C's investigation view is the drill-down page for a single turbine.

- The brief asks for watching, triage and investigation. B covers the first two on the home page; C covers the third where it is needed.
- B is the closest match to Bootstrap 5.3, which matters in a time-boxed exercise.
- Option A is not being built. Its farm comparison table is the one idea worth carrying over, for the Farms page.
