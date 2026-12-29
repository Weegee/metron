# Usage format of batterystats

Metron takes the charge from `dumpsys batterystats --usage`, because only this output splits it by power state.
The checkin keeps the counters ([checkin-format.md](checkin-format.md)).

Source: `BatteryUsageStats.dump`, `UidBatteryConsumer.dump`, `PowerComponents.dump` and `UserHandle.formatUid` in
AOSP `android16-release`, read on 2026-12-22, and the shape of the output on Android 17. Only facts about the format
were taken, no code. The test dump in `core/src/test/resources/usage/` is invented.

## Shape

```text
  Estimated power use (mAh):
    Capacity: 4000, Computed drain: 200, actual drain: 200
    Global
      screen: 300 apps: 300 duration: 5h 0m 0s 0ms
      (on battery, screen on)
        screen: 50.0 apps: 50.0
      (not on battery, screen on)
        screen: 250 apps: 250
    UID u0a101: 65.0 fg: 65.0 (18m 43s 307ms)
      screen=50.0 cpu=15.0
      (on battery, screen on) screen=50.0 cpu=15.0 cpu:fg=15.0
```

- `actual drain` falls while the phone charges: on a Pixel 8 Pro with Android 17 it said 987 mAh after a charge in between,
  while the battery had given out 1834 mAh (42 %). Metron uses it only where the checkin has no usable discharge counter
  (`dc`), which runs on battery only. `Computed drain` repeats `actual drain` in Android 17; Metron ignores it.
- Lines before the first state label add up all states, charging included. Metron does not count them.
- Under `Global` a component is left out only when both its values are 0 mAh in every state. So a component that is
  named nowhere there was not estimated at all: without `cpu`, the dump holds no estimate for computing.
- Under `Global`, `name: total apps: billed`. `apps` is the part billed to UIDs, system UIDs included.
- Under a `UID`, `name=mAh`; `name:state=mAh` is a part of `name` and is skipped.
- UID forms: `1000`, `u0a188` (app), `u10a188` (other user), `u0i5` and `u0ai5` (isolated), `u10s1000` (system UID
  of another user).

## From the values to the shares

- An app: its components without `screen`.
- The screen: a part of its own with all of its charge on battery.
- Every other part of the system: `total - apps`.
- `systemRows` gives each component without a part of its own a row, `SystemPlace.group` puts every row under Android,
  Hardware or "Not assigned by Android" (a name Metron does not know). The export keeps `OTHER` as one part.
- "Not assigned by Android" (`UNATTRIBUTED`): what the battery gave out minus all of the above, when positive. The base is the larger of the two, so the
  shares add up to 100 % and nothing is scaled up. It stands last in the system parts however large it is, in grey, and
  its page shows the sum in whole mAh (`restSum`).
  It also splits it by screen on and off ([unattributed.md](unattributed.md)).

An output without any `on battery` section (Android 14 and 15) makes Metron use the checkin's `pwi` values: an app
without its screen part, plus `scrn` and `idle`. `cell`, `wifi`, `blue` and `gnss` are left out, because their charge
is inside the app values already. On these versions the `pwi` values count time on battery only.

## What the checkin counters cover

In `BatteryStatsImpl` (same branch) the counters run on on-battery time bases: CPU time, foreground service time,
process states, network bytes, screen and mobile radio times only on battery; partial wakelocks and scheduled wake-ups
only on battery with the screen off.

## Limits of the parser

`UsageDumpParser` never throws, drops lines longer than 64 KiB, stops after 32 MiB, keeps at most 5000 UIDs and 100
components, and counts what it drops.
