# Power rails: can Metron read measured energy?

State: 2026-12-29. **Yes, probably, and without a new permission** from Android 15 on. Nothing was tried from Metron
itself; no function is built.

Marks: **read** = in the AOSP source, branch `android17-release`; **phone** = seen on a Pixel 8 Pro (SDK 37) through
the adb shell, which has more rights than an app; **assumed** = concluded, not checked.

## What the phone has (phone)

`dumpsys powerstats` lists 24 channels under "available Channels". Among them: the three processor clusters, GPU, TPU,
AUR, memory (MIF, DDR), INT, AOC, camera, display (2), Wi-Fi/Bluetooth, modem, the mobile power amplifier (RFFE), PLL
and LDOs. The exact channel names were not noted; the command shows them.

Android counts only the three processor clusters, the GPU and the display as energy consumers of their own. Wi-Fi,
modem, RFFE, TPU, AOC, camera and memory are measured but belong to no consumer. That this is a source of part of
"Not assigned by Android" is assumed.

## Two ways to read them

| | Public API | `dumpsys powerstats --proto meter` |
| --- | --- | --- |
| What | `SystemHealthManager.getSupportedPowerMonitors` and `getPowerMonitorReadings` | the meter log Android keeps |
| From | Android 15 (API 35); Metron starts at API 34 | every Android Metron runs on, if the phone has meters (assumed) |
| Permission | none (read) | `android.permission.DUMP` (read), one of the [adb grants](../grant-access.md) |
| Values | the counter of each rail now | the counters about every 2 minutes, up to 48 hours back |
| Parser | none | protobuf, see below |

The API is the better way for Metron (assumed): read it with each snapshot and subtract. Only the log can fill the
time before Metron's first reading.

## Permissions (read)

- Apps may look up the `powerstats` service: SELinux declares it `app_api_service`.
- The dump checks `DUMP` and nothing else. The API checks no permission.
- Without `ACCESS_FINE_POWER_MONITORS` the API blurs a reading: it returns a value between the previous and the current
  one, close to the current one, never more than 10 J (about 0.7 mAh at 3.85 V) below it. A reading is at most 20
  seconds old. Metron does not need the fine permission.
- A device setting (`power_monitor_api_enabled`) can switch the API's list off; it is on by default.

## What the call costs

Nothing was measured: **the cost is unverified.**

- Android writes the log whether Metron reads it or not (read).
- API: one call to the system server, which asks the hardware only when its last reading is older than 20 seconds
  (read). Small, assumed.
- Dump: the system server reads every stored entry, unpacks and packs it again (read). The output was about 520 KB for
  about two days (phone). Metron would have to start `dumpsys` and read bytes; its runner reads text and merges errors
  into it.

## Limits of the numbers

- A counter runs from the start of the phone, in microwatt-seconds (read). It starts again after a restart (assumed
  from that): subtract only two readings of the same start, so Metron would store the start with each reading.
- It also runs while charging (assumed); Android's battery statistics count on battery only. Compare only times without
  a charger.
- A rail is measured at the chip's voltage regulators, not at the battery (assumed). The rails do not add up to what
  the battery gave out, and turning energy into mAh needs the voltage.
- Rail names differ between phone models (read, `PowerMonitor`). A name alone does not say what draws on it.
- The log is written by a timer that does not wake the phone (read): in sleep the steps are longer, the totals stay.
  Two minutes is the default in the code; a phone may set another period.

## Layout of `--proto meter` (read)

One `PowerStatsServiceMeterProto` (`core/proto/android/server/powerstatsservice.proto`):

| Field | Message | Fields |
| --- | --- | --- |
| 1, repeated | `ChannelProto` | 1 `id`, 2 `name`, 3 `subsystem` |
| 2, repeated | `EnergyMeasurementProto` | 1 `id` (of the channel), 2 `timestamp_ms` (Unix time), 3 `energy_uws` (since the start of the phone), 4 `duration_ms` |

`--proto model` holds the energy consumers (1: `id`, `ordinal`, `type`, `name`) and their readings (2: `id`,
`timestamp_ms`, `energy_uws`, and in the hourly entries `attribution` with `uid` and `energy_uws`). Whether this phone
attributes energy to apps there: unverified. `--proto residency` holds the time in power states, not energy.

## Still to check on the phone

From Metron's own process, with the phone unlocked:

1. The API returns monitors of the type measurement; note their names.
2. With `DUMP` granted, `dumpsys powerstats` lists the channels instead of "Permission Denial".

## Sources

All under `https://android.googlesource.com/platform/`, at `refs/heads/android17-release`:

- `frameworks/base`, `services/core/java/com/android/server/powerstats/`: `PowerStatsService.java`,
  `PowerStatsLogger.java`, `PowerStatsDataStorage.java`, `TimerTrigger.java`, `ProtoStreamUtils.java`,
  `IntervalRandomNoiseGenerator.java`
- `frameworks/base`, `core/java/android/os/`: `PowerMonitor.java`, `health/SystemHealthManager.java`
- `system/sepolicy`: `public/service.te`, `private/untrusted_app_all.te`
- `hardware/interfaces`, `power/stats/aidl/android/hardware/power/stats/EnergyMeasurement.aidl`

API levels: `platforms/android-37.1/data/api-versions.xml` of the Android SDK.
