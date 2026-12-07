#!/usr/bin/env python3
"""Generate synthetic wind-fleet telemetry in the same format as the seed dataset.

Usage (run from anywhere; paths default relative to this file):

    python3 data_generator/generate_data.py --range 30d
    python3 data_generator/generate_data.py --range 3m --end 2026-06-30T00:00:00Z \
        --data-quality-factor 0.5 --overwrite

Output (default: <project>/data):

    farms.csv                          same schema as the example
    turbines.csv                       the example's schema plus rated_power_kw
    telemetry/YYYY-MM-DD.csv           one file per UTC day, same schema as the example
    ground_truth/anomaly_events.csv    which anomalies were injected, for evaluating detection
    generation_manifest.json           parameters used and counts of every injected issue

Data quality issues
-------------------
The example data is treated as the worst case. --data-quality-factor scales
every issue rate linearly: 0 reproduces the example's rates, 1 produces none.

    Missing intervals   single absent readings per turbine, plus slots missing
                        for the whole fleet at once
    Late arrival        received_at 7-25 minutes after timestamp
    Anomalies           zero output in strong wind (3 frozen rows)
                        blade pitch spike (1 row)
                        gearbox overheating (3 frozen rows)

Design notes
------------
* Standard library only, so there is nothing to install.
* Every (turbine, day) is generated from its own seeded random stream, and wind
  is a pure function of time. A given day therefore comes out identical
  whatever --range or --end is used, and days can be generated in parallel.
* Clean values and issues use separate random streams, so the same seed with a
  different --data-quality-factor gives the same underlying readings.
* Rows are partitioned by measurement time (timestamp). A late row's
  received_at can fall on the next day, or slightly after --end.
"""

from __future__ import annotations

import argparse
import calendar
import csv
import json
import math
import os
import random
import re
import shutil
import sys
from bisect import bisect_right
from concurrent.futures import ProcessPoolExecutor
from datetime import date, datetime, timedelta, timezone
from functools import lru_cache
from pathlib import Path

HERE = Path(__file__).resolve().parent
EXAMPLE_DIR = HERE / "example_data"
DEFAULT_OUTPUT = HERE.parent / "data"

INTERVAL_MIN = 5
SLOTS_PER_DAY = 24 * 60 // INTERVAL_MIN  # 288
EPOCH = datetime(1970, 1, 1, tzinfo=timezone.utc)

# --------------------------------------------------------------------------
# Worst-case issue rates, measured from example_data/telemetry.csv
# (2 turbines x 2 days = 1,152 expected readings; see docs/data_quality_examples.md)
# --------------------------------------------------------------------------

# 30 readings were missing. 2 slots were missing for both turbines at once
# (4 readings), which is modelled as a fleet-wide dropout; the other 26 are
# modelled as independent per-turbine gaps.
P_MISSING_FLEET_SLOT = 2 / 576
P_MISSING_INDIVIDUAL = 26 / 1152

# Delay between timestamp and received_at, in minutes -> number of sample rows.
ON_TIME_LAGS = {1: 268, 2: 283, 4: 122}
LATE_LAGS = {7: 131, 10: 6, 11: 135, 12: 7, 15: 9, 18: 148, 22: 10, 25: 3}
P_LATE = sum(LATE_LAGS.values()) / (sum(LATE_LAGS.values()) + sum(ON_TIME_LAGS.values()))  # 0.40

# In the example each anomaly type occurred once in 4 turbine-days (0.25). The
# generator uses half of that: across a full fleet the example's rate gives about
# 240 events a day, which looked too high to be useful. Neither figure is based on
# real turbine fault rates.
EXAMPLE_ANOMALY_EVENTS_PER_TURBINE_DAY = 0.25
ANOMALY_EVENTS_PER_TURBINE_DAY = EXAMPLE_ANOMALY_EVENTS_PER_TURBINE_DAY / 2
ZERO_OUTPUT, PITCH_SPIKE, OVERHEAT = "zero_output_in_wind", "pitch_spike", "gearbox_overheat"
ANOMALY_ROWS = {ZERO_OUTPUT: 3, PITCH_SPIKE: 1, OVERHEAT: 3}
ZERO_OUTPUT_MIN_WIND = 8.0  # only inject where the wind makes zero output clearly wrong

# --------------------------------------------------------------------------
# Normal behaviour, fitted to the non-anomalous sample rows
# --------------------------------------------------------------------------

# power = rated * (A + B * wind), capped at rated. Fits both sample turbines.
POWER_A, POWER_B, POWER_NOISE = 0.152, 0.060, 0.0165  # noise as a fraction of rated
RPM_A, RPM_B, RPM_NOISE = 8.45, 0.58, 0.57
PITCH_A, PITCH_B, PITCH_NOISE = 7.45, -0.45, 0.46
TEMP_A, TEMP_B, TEMP_NOISE = 72.9, 1.01, 1.5
WIND_NOISE = 0.65  # per-reading gust noise, m/s

# The sample never drops below 5.9 m/s. Assumption: output ramps from zero at a
# 3 m/s cut-in speed up to the fitted line at 6 m/s.
CUT_IN_WIND, RAMP_END_WIND, MAX_WIND = 3.0, 6.0, 25.0

# Rated power seen in the sample, and the pool used for the other farms.
SAMPLE_RATED_KW = {"FARM01": 3500.0, "FARM02": 3360.0}
RATED_KW_CHOICES = (3000.0, 3360.0, 3500.0, 4200.0)

# The sample's wind is a daily cycle (about 10.8 +/- 3.9 m/s, peaking at 12:00 UTC).
SAMPLE_WIND = {"mean": 10.8, "amplitude": 3.9, "peak_hour": 12.0}


# --------------------------------------------------------------------------
# Argument helpers
# --------------------------------------------------------------------------

def floor_to_interval(moment: datetime) -> datetime:
    moment = moment.astimezone(timezone.utc).replace(second=0, microsecond=0)
    return moment - timedelta(minutes=moment.minute % INTERVAL_MIN)


def parse_end(text: str) -> datetime:
    try:
        moment = datetime.fromisoformat(text)
    except ValueError:
        raise argparse.ArgumentTypeError(
            f"invalid datetime {text!r}; use ISO 8601, e.g. 2026-06-30T12:00:00Z"
        )
    if moment.tzinfo is None:
        moment = moment.replace(tzinfo=timezone.utc)
    return floor_to_interval(moment)


def parse_range(text: str) -> tuple[int, str]:
    match = re.fullmatch(r"(\d+)([ymwd])", text.strip().lower())
    if not match or int(match.group(1)) == 0:
        raise argparse.ArgumentTypeError(
            f"invalid range {text!r}; use a number and a unit: "
            "y (years), m (months), w (weeks), d (days), e.g. 3y, 2m, 9w, 123d"
        )
    return int(match.group(1)), match.group(2)


def parse_factor(text: str) -> float:
    try:
        value = float(text)
    except ValueError:
        value = -1.0
    if not 0.0 <= value <= 1.0:
        raise argparse.ArgumentTypeError("must be a number between 0 and 1")
    return value


def subtract_range(end: datetime, amount: int, unit: str) -> datetime:
    """Go back by the range. Years and months are calendar units."""
    if unit == "d":
        return end - timedelta(days=amount)
    if unit == "w":
        return end - timedelta(weeks=amount)
    months = amount * 12 if unit == "y" else amount
    index = end.year * 12 + (end.month - 1) - months
    year, month = divmod(index, 12)
    month += 1
    day = min(end.day, calendar.monthrange(year, month)[1])
    return end.replace(year=year, month=month, day=day)


def to_minutes(moment: datetime) -> int:
    return int((moment - EPOCH).total_seconds() // 60)


def format_minutes(minutes: int) -> str:
    return (EPOCH + timedelta(minutes=minutes)).strftime("%Y-%m-%dT%H:%M:%SZ")


# --------------------------------------------------------------------------
# Fleet
# --------------------------------------------------------------------------

def build_fleet(seed: int, min_turbines: int, max_turbines: int) -> tuple[list[dict], list[dict]]:
    """Return (farms, turbines). The example's turbines keep their ids and positions."""
    with open(EXAMPLE_DIR / "farms.csv", newline="") as handle:
        farms = list(csv.DictReader(handle))
    with open(EXAMPLE_DIR / "turbines.csv", newline="") as handle:
        example_turbines = list(csv.DictReader(handle))

    by_farm: dict[str, list[dict]] = {farm["farm_id"]: [] for farm in farms}
    for turbine in example_turbines:
        by_farm[turbine["farm_id"]].append(dict(turbine))

    next_number = len(example_turbines) + 1
    for farm in farms:
        rng = random.Random(f"{seed}|fleet|{farm['farm_id']}")
        target = rng.randint(min_turbines, max_turbines)
        members = by_farm[farm["farm_id"]]
        while len(members) < target:
            members.append({
                "turbine_id": f"TURB{next_number:03d}",
                "farm_id": farm["farm_id"],
                "farm_name": farm["farm_name"],
                "latitude": f"{float(farm['latitude']) + rng.uniform(-0.03, 0.03):.3f}",
                "longitude": f"{float(farm['longitude']) + rng.uniform(-0.03, 0.03):.3f}",
            })
            next_number += 1

    turbines = [turbine for farm in farms for turbine in by_farm[farm["farm_id"]]]
    return farms, turbines


def farm_profile(seed: int, farm_id: str) -> dict:
    """Wind climate and turbine model for a farm."""
    rng = random.Random(f"{seed}|profile|{farm_id}")
    profile = {
        "mean": rng.uniform(8.5, 11.5),
        "amplitude": rng.uniform(2.5, 4.5),
        "peak_hour": rng.uniform(10.0, 14.0),
        "rated_kw": rng.choice(RATED_KW_CHOICES),
    }
    if farm_id in SAMPLE_RATED_KW:  # keep the two sample farms looking like the sample
        profile.update(SAMPLE_WIND, rated_kw=SAMPLE_RATED_KW[farm_id])
    return profile


def turbine_wind_factor(seed: int, turbine_id: str) -> float:
    """Small fixed per-turbine difference in wind exposure."""
    return random.Random(f"{seed}|siting|{turbine_id}").uniform(0.96, 1.04)


# --------------------------------------------------------------------------
# Wind: a pure function of (seed, farm, time), so any day can be regenerated
# --------------------------------------------------------------------------

@lru_cache(maxsize=4096)
def _knot(seed: int, farm_id: str, layer: str, index: int) -> float:
    return random.Random(f"{seed}|wind|{farm_id}|{layer}|{index}").uniform(-1.0, 1.0)


def _smooth_noise(seed: int, farm_id: str, layer: str, minutes: int, period_min: int) -> float:
    """Random values at fixed knots, smoothly interpolated between them."""
    index, offset = divmod(minutes, period_min)
    t = offset / period_min
    t = t * t * (3 - 2 * t)
    a = _knot(seed, farm_id, layer, index)
    return a + (_knot(seed, farm_id, layer, index + 1) - a) * t


def farm_wind(seed: int, farm_id: str, profile: dict, day: date, day_start_min: int) -> list[float]:
    seasonal = 1 + 0.10 * math.cos(2 * math.pi * (day.timetuple().tm_yday - 75) / 365.25)
    wind = []
    for slot in range(SLOTS_PER_DAY):
        minutes = day_start_min + slot * INTERVAL_MIN
        hour = (minutes % 1440) / 60
        daily = profile["amplitude"] * math.cos(2 * math.pi * (hour - profile["peak_hour"]) / 24)
        weather = 2.5 * _smooth_noise(seed, farm_id, "weather", minutes, 24 * 60)
        hourly = 0.8 * _smooth_noise(seed, farm_id, "hourly", minutes, 60)
        wind.append(profile["mean"] * seasonal + daily + weather + hourly)
    return wind


# --------------------------------------------------------------------------
# One turbine-day
# --------------------------------------------------------------------------

def _cumulative(weights: dict[int, int]) -> tuple[list[int], list[float]]:
    total = sum(weights.values())
    lags, bounds, running = [], [], 0
    for lag, weight in sorted(weights.items()):
        running += weight
        lags.append(lag)
        bounds.append(running / total)
    return lags, bounds


ON_TIME_CHOICES = _cumulative(ON_TIME_LAGS)
LATE_CHOICES = _cumulative(LATE_LAGS)


def _pick(choices: tuple[list[int], list[float]], u: float) -> int:
    lags, bounds = choices
    return lags[min(bisect_right(bounds, u), len(lags) - 1)]


def clean_readings(rng: random.Random, wind_base: list[float], wind_factor: float, rated: float) -> list[list[float]]:
    """288 normal readings: [power_kw, wind_ms, rotor_rpm, pitch_deg, gearbox_temp_c]."""
    gauss = rng.gauss
    readings = []
    for base in wind_base:
        wind = min(MAX_WIND, max(0.0, base * wind_factor + gauss(0, WIND_NOISE)))
        ramp = min(1.0, max(0.0, (wind - CUT_IN_WIND) / (RAMP_END_WIND - CUT_IN_WIND)))
        power = rated * (POWER_A + POWER_B * wind) * ramp + gauss(0, POWER_NOISE * rated)
        power = min(rated, max(0.0, power)) if ramp > 0 else 0.0
        rpm = max(0.0, (RPM_A + RPM_B * wind) * ramp + gauss(0, RPM_NOISE))
        pitch = max(0.0, PITCH_A + PITCH_B * wind + gauss(0, PITCH_NOISE))
        temp = TEMP_A + TEMP_B * wind + gauss(0, TEMP_NOISE)
        readings.append([power, wind, rpm, pitch, temp])
    return readings


def inject_anomalies(rng: random.Random, readings: list[list[float]], severity: float) -> list[tuple[str, int, int]]:
    """Overwrite readings with anomalies. Returns (type, first_slot, last_slot)."""
    events = []
    occupied: set[int] = set()
    for kind in (ZERO_OUTPUT, PITCH_SPIKE, OVERHEAT):
        # Always draw the same numbers so other issues do not shift with severity.
        occurs, position, a, b = rng.random(), rng.random(), rng.random(), rng.random()
        if occurs >= ANOMALY_EVENTS_PER_TURBINE_DAY * severity:
            continue
        length = ANOMALY_ROWS[kind]
        candidates = [
            start for start in range(1, SLOTS_PER_DAY - length)
            if not occupied.intersection(range(start - 1, start + length + 1))
            and (kind != ZERO_OUTPUT or readings[start][1] >= ZERO_OUTPUT_MIN_WIND)
        ]
        if not candidates:
            continue  # e.g. a calm day has nowhere to put "zero output in strong wind"
        start = candidates[int(position * len(candidates))]
        power, wind, rpm, pitch, temp = readings[start]

        if kind == ZERO_OUTPUT:
            # Sample: 0 kW, 4.2 RPM, 12.5 deg, 68.0 C, wind frozen at 15.8 m/s.
            frozen = [0.0, wind, 3.5 + 1.5 * a, 11.0 + 3.0 * b, temp - 20.0]
        elif kind == PITCH_SPIKE:
            # Sample: pitch 44 deg; power, wind and rotor drop about 25-30%, temp about 16 C.
            frozen = [power * 0.70, wind * 0.78, rpm * 0.77, 38.0 + 12.0 * a, temp - 16.0]
        else:
            # Sample: 126.5 C against a normal maximum under 92 C; other values frozen.
            frozen = [power, wind, rpm, pitch, 115.0 + 20.0 * a]

        for slot in range(start, start + length):
            readings[slot] = list(frozen)
            occupied.add(slot)
        events.append((kind, start, start + length - 1))
    return events


# --------------------------------------------------------------------------
# One day for the whole fleet (runs in a worker process)
# --------------------------------------------------------------------------

_CONFIG: dict = {}


def _init_worker(config: dict) -> None:
    _CONFIG.update(config)


def generate_day(day_ordinal: int) -> dict | None:
    cfg = _CONFIG
    seed, severity = cfg["seed"], cfg["severity"]
    day = date.fromordinal(day_ordinal)
    day_start = to_minutes(datetime(day.year, day.month, day.day, tzinfo=timezone.utc))

    in_window = [
        cfg["start_min"] < day_start + slot * INTERVAL_MIN <= cfg["end_min"]
        for slot in range(SLOTS_PER_DAY)
    ]
    if not any(in_window):
        return None

    # Enough minute labels to cover the day plus the longest delay.
    labels = [format_minutes(day_start + minute) for minute in range(1440 + 30)]

    # Slots missing for every turbine. Slot 0 is never dropped, and neighbours
    # are never both dropped, so gaps stay one reading long as in the sample.
    fleet_rng = random.Random(f"{seed}|fleet-missing|{day}")
    fleet_missing: set[int] = set()
    for slot in range(SLOTS_PER_DAY):
        u = fleet_rng.random()
        if slot > 0 and u < P_MISSING_FLEET_SLOT * severity and slot - 1 not in fleet_missing:
            fleet_missing.add(slot)

    counts = {"expected": 0, "written": 0, "missing_individual": 0, "missing_fleet_wide": 0,
              "late": 0, ZERO_OUTPUT: 0, PITCH_SPIKE: 0, OVERHEAT: 0}
    events, lines, wind_by_farm = [], [], {}

    for turbine in cfg["turbines"]:
        turbine_id, farm_id = turbine["turbine_id"], turbine["farm_id"]
        profile = cfg["profiles"][farm_id]
        if farm_id not in wind_by_farm:
            wind_by_farm[farm_id] = farm_wind(seed, farm_id, profile, day, day_start)

        readings = clean_readings(
            random.Random(f"{seed}|values|{turbine_id}|{day}"),
            wind_by_farm[farm_id], turbine["wind_factor"], profile["rated_kw"],
        )
        issues = random.Random(f"{seed}|issues|{turbine_id}|{day}")

        for kind, first, last in inject_anomalies(issues, readings, severity):
            visible = [slot for slot in range(first, last + 1) if in_window[slot]]
            if visible:
                counts[kind] += 1
                events.append((turbine_id, farm_id, kind,
                               labels[visible[0] * INTERVAL_MIN], labels[visible[-1] * INTERVAL_MIN],
                               len(visible)))

        prefix = f"{turbine_id},{farm_id},"
        previous_missing = False
        for slot in range(SLOTS_PER_DAY):
            u_missing, u_late, u_lag = issues.random(), issues.random(), issues.random()
            if slot in fleet_missing:
                missing, cause = True, "missing_fleet_wide"
            else:
                missing = (slot > 0 and not previous_missing and slot + 1 not in fleet_missing
                           and u_missing < P_MISSING_INDIVIDUAL * severity)
                cause = "missing_individual"
            previous_missing = missing
            if not in_window[slot]:
                continue
            counts["expected"] += 1
            if missing:
                counts[cause] += 1
                continue

            late = u_late < P_LATE * severity
            lag = _pick(LATE_CHOICES if late else ON_TIME_CHOICES, u_lag)
            counts["late"] += late
            counts["written"] += 1
            minute = slot * INTERVAL_MIN
            power, wind, rpm, pitch, temp = readings[slot]
            lines.append(f"{prefix}{labels[minute]},{labels[minute + lag]},"
                         f"{power:.1f},{wind:.1f},{rpm:.1f},{pitch:.1f},{temp:.1f}\n")

    with open(Path(cfg["telemetry_dir"]) / f"{day}.csv", "w", newline="") as handle:
        handle.write("turbine_id,farm_id,timestamp,received_at,power_output_kw,"
                     "wind_speed_ms,rotor_rpm,blade_pitch_deg,gearbox_temp_c\n")
        handle.writelines(lines)
    return {"counts": counts, "events": events}


# --------------------------------------------------------------------------
# Main
# --------------------------------------------------------------------------

GENERATED = ("farms.csv", "turbines.csv", "telemetry", "ground_truth", "generation_manifest.json")


def prepare_output(output: Path, overwrite: bool) -> None:
    existing = [name for name in GENERATED if (output / name).exists()]
    if existing and not overwrite:
        sys.exit(f"error: {output} already contains generated data ({', '.join(existing)}).\n"
                 "Pass --overwrite to replace it.")
    for name in existing:  # only ever removes files this script creates
        path = output / name
        shutil.rmtree(path) if path.is_dir() else path.unlink()
    (output / "telemetry").mkdir(parents=True)
    (output / "ground_truth").mkdir()


def write_csv(path: Path, header: list[str], rows) -> None:
    with open(path, "w", newline="") as handle:
        writer = csv.writer(handle)
        writer.writerow(header)
        writer.writerows(rows)


def main() -> None:
    parser = argparse.ArgumentParser(
        description="Generate synthetic wind-fleet telemetry in the seed dataset's format.",
        formatter_class=argparse.ArgumentDefaultsHelpFormatter,
    )
    parser.add_argument("--end", type=parse_end, default=None, metavar="DATETIME",
                        help="last reading, ISO 8601 UTC, rounded down to a 5-minute mark "
                             "(default: now)")
    parser.add_argument("--range", type=parse_range, default="7d", dest="range_", metavar="RANGE",
                        help="how far back from --end to generate: 3y, 2m (months), 9w, 123d")
    parser.add_argument("--data-quality-factor", type=parse_factor, default=0.0, metavar="0..1",
                        help="1 = no data issues, 0 = issues at the example data's (worst-case) rate")
    parser.add_argument("--min-turbines", type=int, default=10, help="fewest turbines per farm")
    parser.add_argument("--max-turbines", type=int, default=50, help="most turbines per farm")
    parser.add_argument("--seed", type=int, default=42, help="same seed and options give the same data")
    parser.add_argument("--output", type=Path, default=DEFAULT_OUTPUT, help="folder to write to")
    parser.add_argument("--overwrite", action="store_true",
                        help="replace previously generated data in the output folder")
    parser.add_argument("--workers", type=int, default=os.cpu_count() or 1,
                        help="parallel processes (days are generated independently)")
    args = parser.parse_args()

    if isinstance(args.range_, str):
        args.range_ = parse_range(args.range_)
    if not 1 <= args.min_turbines <= args.max_turbines:
        parser.error("--min-turbines must be at least 1 and no more than --max-turbines")

    end = args.end or floor_to_interval(datetime.now(timezone.utc))
    start = subtract_range(end, *args.range_)  # readings cover start < timestamp <= end
    severity = 1.0 - args.data_quality_factor

    farms, turbines = build_fleet(args.seed, args.min_turbines, args.max_turbines)
    profiles = {farm["farm_id"]: farm_profile(args.seed, farm["farm_id"]) for farm in farms}
    output = args.output.resolve()
    prepare_output(output, args.overwrite)

    write_csv(output / "farms.csv", list(farms[0]), (farm.values() for farm in farms))
    # rated_power_kw is not in the seed file's schema. It is added because capacity
    # factor and expected output cannot be calculated without it.
    write_csv(output / "turbines.csv", [*turbines[0], "rated_power_kw"],
              ([*turbine.values(), f"{profiles[turbine['farm_id']]['rated_kw']:.0f}"] for turbine in turbines))

    config = {
        "seed": args.seed, "severity": severity,
        "start_min": to_minutes(start), "end_min": to_minutes(end),
        "telemetry_dir": str(output / "telemetry"), "profiles": profiles,
        "turbines": [{"turbine_id": t["turbine_id"], "farm_id": t["farm_id"],
                      "wind_factor": turbine_wind_factor(args.seed, t["turbine_id"])}
                     for t in turbines],
    }
    days = range(start.date().toordinal(), end.date().toordinal() + 1)
    print(f"Generating {start:%Y-%m-%d %H:%M} < timestamp <= {end:%Y-%m-%d %H:%M} UTC "
          f"for {len(turbines)} turbines on {len(farms)} farms "
          f"(data quality factor {args.data_quality_factor:g})")

    totals: dict[str, int] = {}
    events: list[tuple] = []
    files = 0
    with ProcessPoolExecutor(max_workers=max(1, min(args.workers, len(days))),
                             initializer=_init_worker, initargs=(config,)) as pool:
        for done, result in enumerate(pool.map(generate_day, days, chunksize=4), start=1):
            if result:
                files += 1
                events.extend(result["events"])
                for key, value in result["counts"].items():
                    totals[key] = totals.get(key, 0) + value
            if done % 50 == 0 or done == len(days):
                print(f"  {done}/{len(days)} days", flush=True)

    write_csv(output / "ground_truth" / "anomaly_events.csv",
              ["turbine_id", "farm_id", "anomaly_type", "first_timestamp", "last_timestamp", "rows"],
              events)

    expected = totals["expected"]
    turbine_days = expected / SLOTS_PER_DAY
    missing = totals["missing_individual"] + totals["missing_fleet_wide"]
    manifest = {
        "generated_at": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "parameters": {
            "end": format_minutes(to_minutes(end)), "range": "%d%s" % args.range_,
            "start_exclusive": format_minutes(to_minutes(start)),
            "data_quality_factor": args.data_quality_factor, "seed": args.seed,
            "min_turbines": args.min_turbines, "max_turbines": args.max_turbines,
        },
        "fleet": {
            "farms": len(farms), "turbines": len(turbines),
            "turbines_per_farm": {f["farm_id"]: sum(t["farm_id"] == f["farm_id"] for t in turbines)
                                  for f in farms},
            "rated_power_kw_per_farm": {fid: p["rated_kw"] for fid, p in profiles.items()},
        },
        "telemetry": {
            "day_files": files, "expected_readings": expected, "rows_written": totals["written"],
            "missing_readings": missing, "missing_individual": totals["missing_individual"],
            "missing_fleet_wide": totals["missing_fleet_wide"], "late_rows": totals["late"],
            "anomaly_events": {kind: totals[kind] for kind in ANOMALY_ROWS},
        },
        "rates": {
            "missing_fraction": round(missing / expected, 5),
            "late_fraction_of_rows": round(totals["late"] / max(1, totals["written"]), 5),
            "anomaly_events_per_turbine_day": {
                kind: round(totals[kind] / turbine_days, 5) for kind in ANOMALY_ROWS},
        },
        "example_data_rates": {
            "missing_fraction": round(30 / 1152, 5), "late_fraction_of_rows": round(P_LATE, 5),
            "anomaly_events_per_turbine_day": ANOMALY_EVENTS_PER_TURBINE_DAY,
        },
    }
    with open(output / "generation_manifest.json", "w") as handle:
        json.dump(manifest, handle, indent=2)
        handle.write("\n")

    print(f"\nWrote {totals['written']:,} rows in {files} day files to {output}")
    print(f"  missing readings  {missing:>10,}  ({missing / expected:.2%} of expected; example {30 / 1152:.2%})")
    print(f"  late rows (7+ min){totals['late']:>10,}  ({totals['late'] / max(1, totals['written']):.2%} of rows; example {P_LATE:.2%})")
    for kind in ANOMALY_ROWS:
        print(f"  {kind:<18}{totals[kind]:>10,}  ({totals[kind] / turbine_days:.3f} per turbine-day; example {EXAMPLE_ANOMALY_EVENTS_PER_TURBINE_DAY:.3f})")


if __name__ == "__main__":
    main()
