# Architecture

Metron has two modules. `:core` is plain Kotlin: the checkin parser, analysis, findings and export formats, tested
without Android. `:app` holds everything that needs Android: data sources, storage, background work and the screens.

## Three access levels

Metron is useful without any grant; each level adds data.

| Level | Granted by | Sources (`app/src/main/java/de/wg/metron/data/`) |
| --- | --- | --- |
| `BASIC` | nothing | `BatteryReader`: level, current, charge counter, temperature, voltage, cycle count |
| `USAGE` | usage access in Settings | `UsageReader` (time on screen, foreground services), `NetworkReader` (bytes per UID) |
| `DEEP` | adb grant or Shizuku | `DumpsysRunner`: `dumpsys batterystats --checkin` and `--usage`, parsed by `:core` |

`AccessDetector` reads the state; `AccessState.level` gives the level.

## Two ways to deep values

1. **adb grant** (first choice: it survives restarts and needs no running service). Four grants, given once from a
   computer: `DUMP`, `BATTERY_STATS`, `PACKAGE_USAGE_STATS` and `INTERACT_ACROSS_USERS`. Metron then runs
   `/system/bin/dumpsys batterystats --checkin` and `--usage` in its own process with `ProcessBuilder`, no shell.
   With Shizuku running, Metron gives itself the four rights after the person confirms (`data/SelfGrant.kt`);
   `BuildConfig.APPLICATION_ID` fixes the package in these commands.
   Android 14 to 17 refuse the battery statistics without `DUMP` or `PACKAGE_USAGE_STATS`, and the detailed part of
   them without `INTERACT_ACROSS_USERS`. `BATTERY_STATS` is there to read the battery health where the phone reports one.
2. **Shizuku**: Metron binds `ShellUserService` as a Shizuku user service with shell rights. The service runs only
   commands from the fixed list `CommandId`; only the command number, a package name and a UID cross the binder,
   never command text.

Both ways end in `DefaultDumpsysRunner`, which caps the output at 32 MiB, stops after 20 s and rejects outputs with
the error markers of `DumpOutput`.

## Changing a setting

`change/SettingChanges` writes the row of a change before the first command and only closes it once the old state is
read again. `SettingControl` reads and sets two settings of one app through the fixed commands of `CommandId`; the helper checks
the package name and UID (`ShellTarget`) again and passes each as one argument. Only apps of the first user.

- Taking a restriction back sets appops to `allow`, never `default`: Android kept the app restricted for over an hour
  after `default`, although appops showed it.
- Battery use is appops and the list exempt from battery optimisation together, as in Android Settings: a listed app
  stays free despite `ignore`.
- After a change the level Android acts on (`am get-bg-restriction-level --user 0`) is read too, because it follows with
  a delay. Without a user Android 17 answers `unknown`.
- `endLifted`, which closes the changes lifted in Android's settings, runs only when the app reaches `RESUMED`, never in
  the background.

## Counters and charge

The checkin gives the counters (times, bytes, alarms) and the package names, `--usage` the charge, on battery only
([usage-format.md](usage-format.md)). A failed `--usage` counts as a failed dump: no made-up shares. Until
the next good one, or a charge, the app shows the last good snapshot with its time (`upToLastDeep`). Each snapshot
stores the source of its charge (`USAGE` or `CHECKIN`); a range only subtracts and adds snapshots of one source.

`--usage` costs Android more than the checkin: 1955 ms of `system_server` for both, 460 ms for the checkin alone (Pixel 8 Pro,
2026-12-24). So while the screen stays off, a background run reads the checkin every time and `--usage` at most once an
hour. In between, the snapshot has fresh counters and carries the charge of the last `--usage`
(`core/.../analysis/CarriedCharge.kt`); `chargeElapsedMs` names when that was read. Nothing is lost: `--usage` always
counts from the start of the statistics, so the next one holds all of it. `CarriedChargeAccuracyTest` compares this with
reading everything on 20 invented phones: radio times and days are equal, a share is at most 3 points off until the next
`--usage`. Such a snapshot is no point of an app's share curve and no end of a section picked in History: between any two
readings the shares of a short section were up to 40 points off. Leaving out whole readings instead moved radio times by
up to 77 %.

The database is at schema 7 (`app/schemas/`). Migration 1 to 2 keeps all rows; the charge values of 0.1.1 have no
source and are not used, and its times on screen from the usage statistics are set to 0, because they were counted
several times over. Migration 2 to 3 adds what tells new statistics from older ones (`startsNewStatistics` in
`core/.../analysis/Windows.kt`): their age (`bt` totalRealtime), the time since the phone started and the kernel's boot id.
Rows without these are compared by their counters.
Migration 3 to 4 adds the reception times and the tables `day`, `app_day` and `reaction`; nothing is changed or dropped.
Migration 4 to 5 adds the table `setting_change`, the log of what Metron changed; nothing else is touched.
Migration 5 to 6 adds the table `tip_change`; 6 to 7 adds `chargeElapsedMs` to `snapshot`, empty in all rows until then.

## Daily values

The background run turns finished days into rows of `day` and `app_day` (`store/DayKeeper.kt`, `core/.../analysis/Days.kt`);
opening the app does not. A step between two snapshots belongs to the day its middle lies in. Within one set of
statistics the counters go on, so only the snapshots at the ends of a run and at a restart are read in full. After the
update the days still covered by the 10 days of snapshots are written at once. The person chooses how long they are
kept (`DayRetention`, 2 years by default). When yesterday is there, and on the first day, a run costs one query. What
was called fine stays in the preferences of `FindingMarks`; other reactions to recommendations are rows of `reaction`.
Recommendations of a week and longer are worked out when a new day is there or a reaction changes, those of today with
each state.

## Names of apps

Every snapshot notes the installed apps (table `known_app`: UID, package, label, last seen, and a small icon for apps
a person can remove), so a removed app keeps its name; rows go 60 days after they were last seen. `ui/AppNames.kt`
names a row from the installed app, else from that table, else from a short list of widespread apps
(`ui/KnownApps.kt`), else from the number of the UID: another user, an SDK sandbox (20000 to 29999) or an isolated
process (90000 to 99999). Nothing is looked up outside the phone. The apps are read again only after an app was
installed, updated or removed, the language changed or the phone was restarted, and once a day (`store/AppsNoted.kt`):
every name costs a look into another app. Android's own count of package changes does not serve here: it also rises
when an app switches one of its components on or off.

## Battery health and the two lists

Health compares the capacity the battery has now with the capacity it had when new.

- Now, first that exists: the learned capacity of `bt` (what the battery reports as full; deep access, stored per
  snapshot); the median of the last five runs; the charge counter at the current level, which reads a few percent high.
- A run is worked out from snapshots alone (`core/.../analysis/Capacity.kt`): charging or discharging over at least 20
  points of level. Finished runs stay in the table `capacity_run` (newest 20), longer than the snapshots.
- When new: what the person entered (preferences), else the carried list ([capacity-list.md](capacity-list.md)), unless
  the battery measures more than 1.1 times its value; else `battery.capacity` of the framework's `power_profile`, where a
  value of 1000 mAh or less is a placeholder. `pws` in the checkin is the learned capacity, not this value.
- The percentage is the first that can be told: learned against new; the state of health the phone reports
  (`BatteryManager` property 10, hidden, needs `BATTERY_STATS`), unless it says 100 % after more than 300 cycles or the
  person entered the capacity when new; runs against new; charge against new. Above
  100 % is shown as 100 %, under 30 % counts as a wrong value. From 80 % on it is called normal.
- Without a value when new the row offers to enter it. The search button opens the results at DuckDuckGo in the default
  browser (`ui/BrowserSearch.kt`); Metron has no network permission.

The list splits apps with an app ID: a package with a system image and no launcher icon is part of Android and stands
under Android. Both tabs of the history show their sum; together they are 100 %. Overview and history group the rest alike
(`systemSections`): Android, Hardware, "Not assigned by Android". A detail page begins with the share of the whole; percentages
below it are shares of that part only, and who used a piece of the phone stands there in mAh or time.

## Colours

`ui/ChartColors.kt` holds the colours with a meaning, light and dark. `ChartColorsTest` requires 3:1 against the
surfaces and a colour difference between neighbouring lanes under deuteranopia and protanopia; a label or symbol
always says the same as the colour.

## Code adapted from BatStats

These files come from BatStats (https://github.com/mlm-games/batstats, commit 75f9b62, GPL-3.0) and keep that
licence (`SPDX-License-Identifier: GPL-3.0-only`) with a header naming the source and the changes:

- `data/shell/ShizukuBridge.kt`
- `data/shell/ShellUserService.kt`
- `data/shell/DumpOutput.kt`
- `data/shell/PrivilegeChecker.kt`

All other files are GPL-3.0-or-later; the app as a whole is distributed under GPL-3.0.

## When a snapshot is taken

- `work/SnapshotJob` every 30 minutes through `JobScheduler`, with a gap of at least 5 minutes to the newest one.
  Not WorkManager: its own database and self-checks in every new process cost about as much as the reading.
- Off the charger a background run asks for the charge only when it was last read an hour ago, or after anything but rest:
  the screen was on, the phone was plugged in or out or restarted, or more than 5 % of the use since the charge would be
  missing. Opening the app always reads it.
- On the charger with an unchanged level a background run reads nothing for up to 2 hours: Android counts only the time
  on battery, so the next reading holds all of it. Off the charger every run reads, also with an unchanged level: longer
  steps would change what is told step by step (radio time and drain with the screen off). The pause holds only with deep
  access; below it the period since the charge begins at the last reading on the charger, and app times count by the clock.
- While the app is in front (`ui/Navigation.kt`): on every return when the newest snapshot is older than 60 s, then
  every 5 minutes; no alarm and no service. Pull to refresh always takes one.
- A change of the access level takes one at once.

Time on screen and foreground service time come from the usage events (`data/UsageWalk.kt`), clipped to the time
since the previous snapshot. `UsageStatsManager.queryAndAggregateUsageStats` is not used: it returns whole stored
buckets that are not clipped to the asked range, so adding up slices counted the same time again and again.

## What a run costs

`RunCostTest` counts what a run asks of the phone (commands, SQL, app lists) and fails when that grows,
also what a night with the screen off costs Android's `system_server`: at most 2500 ms per hour by the times measured on a phone.
`make measure` reads the CPU time on a connected phone and fails above 1500 ms for Metron or 3800 ms for `system_server`. What was read of the service starts of the last week is kept
in a small file (`data/UsageReader.kt`), because a run is often a new process.

## Read live, not stored

`data/LiveReader.kt`, again with every refresh:

- Foreground services: running since, or ended at (from the usage events; a shutdown ends all).
- Background restriction of an app: app op `android:run_any_in_background`, read with
  `AppOpsManager.unsafeCheckOpNoThrow`. The op is not in the public SDK; anything but a clear answer is "unknown" and
  shows nothing.
