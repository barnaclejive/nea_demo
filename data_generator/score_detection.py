#!/usr/bin/env python3
"""Score the application's anomaly detection against the generator's ground truth.

The application never reads the ground-truth labels; this script is the only
thing that does, and it runs outside the application. It reads detected events
as tab-separated lines on standard input:

    turbine_code <TAB> type <TAB> started_at <TAB> ended_at

Usage (from the project root, after loading data):

    docker exec nea-demo-mysql mysql -N -unea_app -pnea_dev_password nea_demo -e \
      "SELECT t.code, a.type, a.started_at, a.ended_at FROM anomaly a JOIN turbine t ON t.id = a.turbine_id" \
      | python3 data_generator/score_detection.py

A labelled event counts as found if a detected event of the same type on the
same turbine overlaps it in time. A detected event that overlaps no labelled
event is a false alarm.
"""

import argparse
import csv
import sys
from collections import defaultdict
from datetime import datetime
from pathlib import Path

DEFAULT_LABELS = Path(__file__).resolve().parent.parent / "data" / "ground_truth" / "anomaly_events.csv"
TYPE_NAMES = {"zero_output_in_wind": "ZERO_OUTPUT_IN_WIND", "pitch_spike": "PITCH_SPIKE",
              "gearbox_overheat": "GEARBOX_OVERHEAT"}


def parse_time(text: str) -> datetime:
    return datetime.fromisoformat(text.strip().replace("Z", "").replace("T", " ")[:19])


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--labels", type=Path, default=DEFAULT_LABELS, help="ground-truth CSV from the generator")
    args = parser.parse_args()

    labelled = defaultdict(list)  # (turbine, type) -> [(start, end)]
    with open(args.labels, newline="") as handle:
        for row in csv.DictReader(handle):
            key = (row["turbine_id"], TYPE_NAMES[row["anomaly_type"]])
            labelled[key].append((parse_time(row["first_timestamp"]), parse_time(row["last_timestamp"])))

    detected = defaultdict(list)
    for line in sys.stdin:
        parts = line.rstrip("\n").split("\t")
        if len(parts) == 4:
            detected[(parts[0], parts[1])].append((parse_time(parts[2]), parse_time(parts[3])))
    if not detected:
        sys.exit("No detected events on standard input. See --help for the command to pipe in.")

    def overlaps(a, b):
        return a[0] <= b[1] and b[0] <= a[1]

    print(f"{'type':<22}{'labelled':>10}{'detected':>10}{'found':>9}{'missed':>8}{'false alarms':>14}{'recall':>9}{'precision':>11}")
    totals = [0, 0, 0, 0]
    for type_name in TYPE_NAMES.values():
        n_labelled = n_detected = found = false_alarms = 0
        for (turbine, kind) in set(labelled) | set(detected):
            if kind != type_name:
                continue
            truth, hits = labelled.get((turbine, kind), []), detected.get((turbine, kind), [])
            n_labelled += len(truth)
            n_detected += len(hits)
            found += sum(any(overlaps(t, h) for h in hits) for t in truth)
            false_alarms += sum(not any(overlaps(h, t) for t in truth) for h in hits)
        recall = found / n_labelled if n_labelled else 0
        precision = (n_detected - false_alarms) / n_detected if n_detected else 0
        print(f"{type_name:<22}{n_labelled:>10,}{n_detected:>10,}{found:>9,}{n_labelled - found:>8,}"
              f"{false_alarms:>14,}{recall:>9.2%}{precision:>11.2%}")
        for i, value in enumerate((n_labelled, n_detected, found, false_alarms)):
            totals[i] += value
    n_labelled, n_detected, found, false_alarms = totals
    print(f"{'ALL':<22}{n_labelled:>10,}{n_detected:>10,}{found:>9,}{n_labelled - found:>8,}{false_alarms:>14,}"
          f"{found / n_labelled:>9.2%}{(n_detected - false_alarms) / n_detected:>11.2%}")


if __name__ == "__main__":
    main()
