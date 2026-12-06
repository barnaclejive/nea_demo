# Data quality examples in the seed dataset

The seed README says the telemetry "intentionally includes missing intervals, late-arriving records, and a few obvious anomalies." This document shows where each of those appears in `Take Home Exercise Files/telemetry.csv`, with the actual rows.

All three issues are in `telemetry.csv`. `farms.csv` and `turbines.csv` are clean.

## Summary

| Issue | TURB001 | TURB002 |
| --- | --- | --- |
| Rows present (576 expected per turbine) | 562 | 560 |
| Missing 5-minute readings | 14 | 16 |
| Rows received 7+ minutes after measurement | 229 (41%) | 220 (39%) |
| Longest delay | 25 min | 25 min |
| Anomaly events | 1 (3 rows) | 2 (4 rows) |

The data covers 2026-01-01 00:00 to 2026-01-02 23:55 UTC. A complete series is 288 readings per day, so 576 per turbine.

Column abbreviations used in the tables below: `timestamp` is when the reading was measured, `received_at` is when it arrived.

## 1. Missing intervals

A missing interval is a 5-minute slot with no row at all. There are no blank cells or null values anywhere in the file; the row is simply absent.

**Example: TURB001 on 2026-01-01, 01:55 to 02:50.** Three readings are missing (02:05, 02:30, 02:40):

| timestamp | received_at | power_output_kw | wind_speed_ms |
| --- | --- | --- | --- |
| 01:55 | 02:13 | 1795.5 | 6.1 |
| 02:00 | 02:01 | 1757.2 | 6.3 |
| *02:05 missing* | | | |
| 02:10 | 02:12 | 1954.6 | 6.1 |
| 02:15 | 02:26 | 1819.7 | 6.4 |
| 02:20 | 02:38 | 1765.3 | 6.0 |
| 02:25 | 02:32 | 1880.5 | 6.4 |
| *02:30 missing* | | | |
| 02:35 | 02:36 | 1816.3 | 6.3 |
| *02:40 missing* | | | |
| 02:45 | 02:47 | 2220.5 | 8.2 |
| 02:50 | 02:57 | 2109.6 | 7.6 |

**Every missing slot:**

| Turbine | 2026-01-01 | 2026-01-02 |
| --- | --- | --- |
| TURB001 | 02:05, 02:30, 02:40, 07:25, 07:55, 08:40, 09:30, 11:50, 18:35, 19:00, 20:50, 23:25 | 12:00, 22:30 |
| TURB002 | 00:30, 02:15, 13:15, 13:35, 16:55, 18:20, 18:45, 19:50, 23:40 | 05:00, 11:45, 12:00, 14:15, 19:05, 22:30, 23:50 |

Patterns worth knowing:

- Every gap is exactly one reading long. No turbine is ever missing two consecutive readings.
- Two slots are missing for both turbines at once: 2026-01-02 12:00 and 2026-01-02 22:30.
- Overall, 30 of 1,152 expected readings are missing (2.6%).

## 2. Late-arriving records

Every row has two times: `timestamp` (measurement) and `received_at` (arrival). The delay between them takes only a handful of values:

| Delay (minutes) | TURB001 rows | TURB002 rows |
| --- | --- | --- |
| 1 | 132 | 136 |
| 2 | 142 | 141 |
| 4 | 59 | 63 |
| 7 | 68 | 63 |
| 10 | 4 | 2 |
| 11 | 72 | 63 |
| 12 | 4 | 3 |
| 15 | 3 | 6 |
| 18 | 72 | 76 |
| 22 | 4 | 6 |
| 25 | 2 | 1 |

About 60% of rows arrive within 4 minutes, before the next reading is due. The other 40% arrive after at least one newer reading has already been measured.

**Example: TURB001 on 2026-01-01, 20:00 to 20:30.** The 20:05 reading arrives 25 minutes late, after the readings for 20:10, 20:15 and 20:20 have already arrived:

| timestamp | received_at | Delay (min) | power_output_kw |
| --- | --- | --- | --- |
| 20:00 | 20:07 | 7 | 2433.0 |
| **20:05** | **20:30** | **25** | 2450.4 |
| 20:10 | 20:11 | 1 | 2610.1 |
| 20:15 | 20:26 | 11 | 2479.2 |
| 20:20 | 20:27 | 7 | 2764.3 |
| 20:25 | 20:36 | 11 | 2719.8 |
| 20:30 | 20:48 | 18 | 2828.9 |

Sorted by arrival, this window reads 20:00, 20:10, 20:15, 20:20, 20:05, 20:25, 20:30.

**The three rows that are 25 minutes late:**

| Turbine | timestamp | received_at |
| --- | --- | --- |
| TURB001 | 2026-01-01 20:05 | 2026-01-01 20:30 |
| TURB001 | 2026-01-02 01:25 | 2026-01-02 01:50 |
| TURB002 | 2026-01-01 08:45 | 2026-01-01 09:10 |

Patterns worth knowing:

- **The file hides the problem.** Rows are sorted by `timestamp`, so reading the file top to bottom looks perfectly ordered. Sorting by `received_at` reveals the real arrival order: a reading arrives before its predecessor 132 times for TURB001 and 130 times for TURB002.
- **Late and missing look the same at first.** At 20:12, the 20:05 reading above is indistinguishable from a missing one. It only becomes clear which it is after the longest observed delay (25 minutes) has passed.
- **Late readings carry normal values.** None of the delayed rows are anomalous, so lateness and anomalies are independent in this dataset.

## 3. Anomalies

There are three anomaly events, covering seven rows. In each, the values break sharply from the readings immediately before and after.

### 3a. TURB001: zero output in strong wind (2026-01-01 13:40 to 13:50)

| timestamp | power_output_kw | wind_speed_ms | rotor_rpm | blade_pitch_deg | gearbox_temp_c |
| --- | --- | --- | --- | --- | --- |
| 13:30 | 3500.0 | 14.2 | 16.8 | 1.7 | 87.3 |
| 13:35 | 3500.0 | 15.4 | 18.0 | 1.0 | 89.1 |
| **13:40** | **0.0** | 15.8 | **4.2** | **12.5** | **68.0** |
| **13:45** | **0.0** | 15.8 | **4.2** | **12.5** | **68.0** |
| **13:50** | **0.0** | 15.8 | **4.2** | **12.5** | **68.0** |
| 13:55 | 3318.7 | 13.3 | 16.2 | 2.2 | 86.6 |
| 14:00 | 3500.0 | 14.6 | 17.9 | 0.4 | 89.5 |

The turbine goes from full output to 0 kW for 15 minutes while wind is at its strongest (15.8 m/s). Rotor speed drops from about 17 RPM to 4.2, blade pitch jumps from about 1° to 12.5°, and gearbox temperature falls about 20 °C. Then it returns to full output in a single step. The combination looks like a stop or curtailment, though a gearbox would not cool 20 °C in five minutes, so the readings themselves may be faulty.

### 3b. TURB002: blade pitch spike (2026-01-01 18:10)

| timestamp | power_output_kw | wind_speed_ms | rotor_rpm | blade_pitch_deg | gearbox_temp_c |
| --- | --- | --- | --- | --- | --- |
| 18:00 | 3011.1 | 12.5 | 15.3 | 1.7 | 84.8 |
| 18:05 | 3046.2 | 12.7 | 14.9 | 1.6 | 86.1 |
| **18:10** | **2100.0** | 9.9 | **11.4** | **44.0** | **70.2** |
| 18:15 | 2682.8 | 10.9 | 13.7 | 3.4 | 84.4 |
| 18:25 | 2544.0 | 10.5 | 14.7 | 2.2 | 84.3 |

A single reading shows blade pitch of 44°, against a maximum of 5.5° in every other TURB002 row. Power drops about 950 kW and gearbox temperature drops about 16 °C in the same reading, and everything is back to normal five minutes later. (The 18:20 reading is one of the missing intervals.)

### 3c. TURB002: gearbox overheating (2026-01-02 03:20 to 03:30)

| timestamp | power_output_kw | wind_speed_ms | rotor_rpm | blade_pitch_deg | gearbox_temp_c |
| --- | --- | --- | --- | --- | --- |
| 03:10 | 2221.0 | 8.3 | 13.1 | 3.9 | 82.2 |
| 03:15 | 2046.0 | 7.8 | 12.8 | 3.9 | 82.1 |
| **03:20** | 2200.0 | 10.7 | 12.8 | 3.8 | **126.5** |
| **03:25** | 2200.0 | 10.7 | 12.8 | 3.8 | **126.5** |
| **03:30** | 2200.0 | 10.7 | 12.8 | 3.8 | **126.5** |
| 03:35 | 2160.0 | 8.3 | 12.7 | 3.4 | 81.9 |
| 03:40 | 2146.7 | 8.5 | 12.9 | 3.2 | 82.6 |

Gearbox temperature jumps from 82 °C to 126.5 °C for 15 minutes, then drops straight back. The highest temperature in any other TURB002 row is under 92 °C. Power, rotor speed and pitch stay in their normal range, so only the temperature column gives this event away.

### Patterns worth knowing

- **Values freeze during multi-row events.** In 3a and 3c, all five measurements are identical across three consecutive rows. Normal readings never repeat like this, so a flatline check would catch both events independently of any threshold.
- **Each event needs a different kind of check.** 3c is caught by a simple range limit on one column. 3b is caught by a range limit on pitch. 3a is best caught by comparing columns: zero power is only wrong because wind speed is high.
- **Anomalies start and end abruptly.** There is no ramp into or out of any event, so rate-of-change checks would also flag all three.
- **The power cap is not an anomaly.** TURB001 reports exactly 3500.0 kW in 105 rows and TURB002 reports exactly 3360.0 kW in 94 rows. These repeated values are the turbines reaching rated output in strong wind and should not be flagged as flatlines.
