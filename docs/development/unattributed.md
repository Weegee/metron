# What "Not assigned by Android" consists of, and what Metron can do about it

State: 2026-12-29. Sources in brackets refer to the list in [power-explained.md](power-explained.md). Nothing here was
tried on a phone; what is said about Android's code was read in the android16-release source.

## Result

- The rest is one measured total minus many estimates. Android measures nothing that would name its parts.
- Metron now splits it by screen on and screen off on the page of "Not assigned by Android". It says **when** the rest
  arose, not who used it.
- No other way without a new permission is worth building today. One way may give real measurements and needs a test
  on the phone first (power rails, below).

## How large it is

Unknown. No published figure was found, and the repository holds no real measurements, only invented ones. Invented
data can check the arithmetic, not say what is typical. To find out: note "Battery gave out" and the rest from the page
on a real phone for a week, on ordinary days.

## What is in it

| Part | What Android says about it | Can it be separated? |
| --- | --- | --- |
| Processor, on a phone without a `cpu` value (Pixel 8 Pro) | computing time per app, no charge | no, see below |
| Consumers without any estimate, such as memory (assumed) | nothing | no |
| Error of the estimates against the charge counter | one total for the battery, none per part | no; an estimate that is too high hides part of the rest |
| Charge counted late around switching the screen (assumed) | the counter is read at battery events | no |

Times without measurement add nothing: Android's counters and its estimates run on battery only, and they add up
whether Metron runs or not. When Android starts its statistics again between two readings of Metron, what came before
is missing on both sides. What the battery loses while the phone is switched off: unknown.

## The split by screen on and off

- Measured: `dc` in the checkin holds the charge given out with the screen off. The counter runs whenever the screen is
  not on, so dozing and the always-on display count as off (`BatteryStatsImpl.updateTimeBasesLocked`, android16-release).
- Estimated: the `(on battery, screen off/doze)` section of `--usage`.
- Rest with the screen off = measured minus estimated. Rest with the screen on = the whole rest minus that.
- Both come from output Metron reads anyway: no new permission, no extra call, two stored numbers per snapshot (rows of
  `system_total`, so no database migration).
- Not shown when a value is missing (snapshots of earlier versions, no usable counter), or when the estimates of one of
  the two states are larger than what was measured in it. Metron then does not guess.

Invented example: the battery gave out 200 mAh, 120 of them with the screen off; Android estimates 170 mAh, 100 of them
with the screen off. The rest of 30 mAh splits into 20 with the screen off and 10 with the screen on.

## Ways not built

| Way | What it would bring | What it costs | What Android gives | Why not |
| --- | --- | --- | --- | --- |
| Processor share from computing time | a figure per app | a wrong figure is likely | time per app, not per speed on this phone; currents from a hidden class | about a factor of 130 uncertain [13, 15, 16] |
| Scaling the estimates up to the measured total | no rest any more | every app value changes | nothing to base it on | would claim what Android does not measure |
| Fitting the rest to radio, processor or wake lock time over many days | a likely cause | weeks of data, own model | the times, not the link | a correlation, easily read as a measurement |
| Power rails from `dumpsys powerstats` | **measured** energy per rail of the chip, if the phone has meters | a test, a parser, a new block on a page | the service dumps meter channels and takes `--proto meter`; it checks the DUMP permission, which Metron's deep access already has (`PowerStatsService`, android16-release) | untested: which rails a Pixel 8 Pro reports, whether Metron may call it, and the cost. Test first |
| Split in the exported report | the two figures in Markdown and JSON | new export texts | as above | not asked for; easy to add |

The test for the rails, with the phone unlocked: `adb shell dumpsys powerstats` and look for "available Channels".
