# Checkin format of batterystats

Metron reads the output of `dumpsys batterystats --checkin`. This page lists the line types it uses.

Source: [BatteryStats.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/java/android/os/BatteryStats.java)
in AOSP main, read on 2026-12-21 (`CHECKIN_VERSION` 36, line format 9). Only facts about the format were taken, no code.
Line numbers refer to that file on that day.

The test dumps in `core/src/test/resources/checkin/` are invented. A real dump lists the apps of the phone's owner:
never commit one.

## Lines

Every line is `9,UID,CAT,TYPE,ARG1,ARG2,...`. UID is 0 for global lines. CAT is `i` (info) or `l` (since Android
last started its statistics again, which needs no full charge). Names in double quotes may contain commas (jobs, syncs, processes, kernel wakelocks), so the parser
splits lines with a quote-aware splitter. Wakelock names (`wl`) and alarm names (`wua`) are not quoted; their commas
are already replaced by `_`. Unknown types and extra fields at the end are ignored, because the format only grows.
Times are in milliseconds. One output can hold several blocks, each starting with a `vers` line; the last block is
the current one.

| Type | Line (AOSP) | Fields after the type | Use |
| --- | --- | --- | --- |
| `vers` | 7889 | checkinVersion, parcelVersion, startPlatformVersion, endPlatformVersion | version check |
| `uid` | 7932 | appId, packageName (one line per package; several packages may share one appId) | label UIDs |
| `bt` | 4510 | startCount, batteryRealtime, batteryUptime, totalRealtime, totalUptime, startClockTime (epoch ms), screenOffRealtime, screenOffUptime, estimatedCapacity (mAh), minLearnedCapacity, maxLearnedCapacity (µAh), screenDozeTime | window length, screen-off time, start of window |
| `gn` | 4559 | mobileRxBytes, mobileTxBytes, wifiRxBytes, wifiTxBytes, mobileRxPackets, mobileTxPackets, wifiRxPackets, wifiTxPackets, btRxBytes, btTxBytes | parsed, not used |
| `m` | 4582 | screenOnTime, phoneOnTime, fullWakeLockTime, partialWakeLockTime, mobileRadioActiveTime, mobileRadioActiveAdjustedTime, interactiveTime, powerSaveModeTime, connectivityChanges, deepIdleTime, deepIdleCount, deepIdlingTime, deepIdlingCount, mobileRadioActiveCount, mobileRadioActiveUnknownTime, lightIdleTime, lightIdleCount, lightIdlingTime, lightIdlingCount, longestLightIdle, longestDeepIdle | screen-on time, modem active time, Doze times |
| `dc` | 4669 | dischargeLow (%), dischargeHigh (%), dischargeScreenOn (%), dischargeScreenOff (%), dischargeMah, dischargeScreenOffMah, dischargeScreenDoze (%), dischargeScreenDozeMah, dischargeLightDozeMah, dischargeDeepDozeMah | drain summary |
| `kwl` | 4683 | "name", totalTime, count, currentDuration, maxDuration | system part "Kernel wakelocks" |
| `wr` | 4694 | "reason", totalTime, count | system part "Wake-up reasons" |
| `pws` | 4725 | capacityMah, consumedMah, dischargedMinMah, dischargedMaxMah | totals |
| `pwi` (UID 0, label not `uid`) | 4738 | label (`scrn`, `cpu`, `blue`, `camera`, `audio`, `video`, `flashlight`, `cell`, `sensors`, `gnss`, `wifi`, `memory`, `phone`, `ambi`, `idle`, `???`), mAh, hidden (0/1), `0`, `0` | system parts |
| `pwi` (label `uid`) | 4755 | `uid`, mAh, isSystem (0/1), screenMah, proportionalMah | share per app |
| `nt` | 4815 | mobileRxBytes, mobileTxBytes, wifiRxBytes, wifiTxBytes, mobileRxPackets, mobileTxPackets, wifiRxPackets, wifiTxPackets, mobileActiveTime (ms), mobileActiveCount, btRxBytes, btTxBytes, mobileWakeups, wifiWakeups, then the same eight byte and packet values for background only | data per app, background data |
| `wfl` | 4843 | fullWifiLockTime, wifiScanTime, wifiRunningTime, wifiScanCount, 0, 0, 0, wifiScanCountBg, wifiScanActualTime, wifiScanActualTimeBg | Wi-Fi scans |
| `awl` | 4914 | totalPartialWakelockTime, backgroundPartialWakelockTime | wakelock totals per app |
| `wl` | 4944 | name, then four groups of six fields for the types f (full), p (partial), bp (background partial), w (window): `time,TYPE,count,currentDuration,maxDuration,totalDuration` (printWakeLockCheckin, line 3941) | wakelocks per app; maxDuration of `p` finds stuck wakelocks |
| `sy` | 4971 | "name", totalTime, count, backgroundTime, backgroundCount | syncs |
| `jb` | 4987 | "name", totalTime, count, backgroundTime, backgroundCount | jobs |
| `sr` | 5041 | sensorNumber (-10000 = GPS), totalTime, count, backgroundCount, actualTime, backgroundActualTime | GPS time per app |
| `fg` | 5056 (dumpTimer, line 4022) | totalTime, count | time with an activity in front |
| `fgs` | dumpTimer | totalTime, count | foreground service time |
| `st` | 5064 | time in process states TOP, FOREGROUND_SERVICE, FOREGROUND, BACKGROUND, TOP_SLEEPING, HEAVY_WEIGHT, CACHED (lines 906 to 942) | on screen (TOP) vs background |
| `cpu` | 5070 | userTime, systemTime, 0 | CPU per app |
| `pr` | 5139 | "processName", userTime, systemTime, foregroundTime, starts, anrs, crashes | parsed, not used |
| `wua` | 5154 | alarmName, count | wake-up alarms per app |
| `sgt` | 4609 | time per signal strength of the mobile network: none or unknown, poor, moderate, good, great | time with weak reception; stands still in airplane mode |
| `dsd`, `dtr`, `csd`, `ctr`, `h`, `br` and the rest | | | ignored |

## Limits of the parser

The output comes from another process and counts as untrusted text. `CheckinParser` never throws on bad data: it
drops a line that is longer than 64 KiB, has too few fields or a bad number, and counts it in `droppedLines`. It stops
reading after 32 MiB.
