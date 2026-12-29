# What draws power, and what "Not assigned by Android" holds

State: 2026-12-28. Phone in mind: Pixel 8 Pro with GrapheneOS (Android 17). This is research for later texts and
features; it changes nothing in the app.

## In short, for everyone

1. Your phone counts how much charge left the battery, but what each app and part used is mostly only worked out:
   from how long it was busy and from typical values the manufacturer entered.
2. "Not assigned by Android" is what remains when all those worked-out values are taken away from the total; on a
   Pixel 8 Pro with GrapheneOS it also holds the processor's computing, because Android there gives no value for it.
3. It is no extra, secret app, but an app that computes a lot can be partly hidden in it, and the phone's data does
   not say how much of it belongs to what.

## How to read the marks

| Mark | Meaning |
| --- | --- |
| proven | a source or Metron's code says so; not necessarily tried on the phone |
| assumed | follows from code or sources, but no page says it and it was not tried |
| unknown | no source was found; this does not show that there is none |

## 1. "Not assigned by Android"

Metron computes it as: charge the battery gave out minus all of Android's values for apps and parts, when
positive (`Analysis.kt`). Every value that is missing or too low ends up there; values that are too high make it
smaller.

### How Android forms its values

- Values are estimates from how long parts are in use and the manufacturer's `power_profile` [1, 9] (proven).
- Where the phone has energy counters (PowerStats HAL), measured energy is split in proportion to the modelled
  use, for example for the processor [6] and the mobile network [7] (proven for Android 16).
- Android 16 mixes the old calculators with the new PowerStats processors, chosen by flags [2, 3, 4] (proven).
  Android 17 uses the new path only [5, 11] (assumed from the source tree).
- Android has parts for processor, screen, always-on display, mobile network, calls, Wi-Fi, Bluetooth, GPS,
  audio, video, torch, camera, sensors, kept awake, standby, system services and memory [8]. A maker can add
  counters of its own under other names [8]. Which ones the Pixel 8 Pro adds, such as graphics or AI chip, is
  unknown.

### What is in no estimate

| Consumer | Mark | Why |
| --- | --- | --- |
| Processor, on this phone | proven | the dump has no `cpu` part at all |
| Memory (DRAM) | assumed | the new processor for memory is marked unimplemented in Android 16 [4] |
| NFC, ultra-wideband, fingerprint sensor, vibration | assumed | Android has no part for them [8] |
| Graphics, AI chip | unknown | no part built into Android [8]; the maker may add one |
| Charging circuit, voltage conversion, self-discharge | assumed | no part for them [8]; no page says where they go |
| Kernel and interrupt time, display circuits in the main chip | unknown | they may sit inside other values |
| Mobile network waiting for calls (paging) | unknown | sleep, idle and searching are modelled [7]; paging is not named |

### Why there is no value for the processor

- Android leaves a part out of the dump only when both its totals are zero [10] (proven).
- The cause on the Pixel 8 Pro is unknown. No report from GrapheneOS or Pixel users was found.
- Likeliest (assumed): Android does not get the time each app spent at each processor speed. Android 17 collects
  nothing when this is off or the kernel check for it fails [12]. The device probe of 2026-12-22 saw 120 `cpu`
  lines in the checkin but no `ctf` line, which carries exactly that time when it exists [14]
  ([device-probe.md](device-probe.md)).
- Unlikely: an empty `power_profile`. The LineageOS file for this phone family has three groups of cores with
  values [13]; whether GrapheneOS ships the same file is unknown.
- To check on the phone: `adb shell aflags list` for `streamlined` flags, and `adb logcat` for errors about the
  processor's values.

**How large is the rest usually?** Unknown. No published figure was found, neither for the rest nor for how far
Android's values are from a power meter.

### Can Metron shrink or split it honestly?

**By screen on and screen off: yes, recommended first** (assumed, not tried). Android counts the charge given out
with the screen off (checkin `dc`; Metron parses it but does not use it yet), and `--usage` gives its values apart
for screen on and off ([usage-format.md](usage-format.md)). Metron could show how much of the rest arose with the
screen off. No new estimate and no new permission is needed. It says when, not who.

**Processor share from each app's computing time: possible, but very rough.**

- Available: computing time per app (checkin `cpu`) [14]. Missing on this phone: the time per speed (`ctf`).
- Current per core would come from `PowerProfile`, a hidden class that may break without notice [15, 16].
- In the LineageOS file, one busy core draws 1.89 to 254 mA, depending on core group and speed [13]. One hour of
  computing can therefore mean about 2 or about 254 mAh. That is a factor of about 130, before the cost of the
  core groups and the chip being awake.
- Models that know the speed still erred by up to 34 %; models that also know the idle states reached 96 to 98 %
  on average [17] (2015, older phones). Without the speed, expect worse (assumed).

Recommendation: do not take a processor estimate out of "Not assigned by Android" and do not add it to Android's
values. If it is built at all, show it as a range in a row of its own, named "Processor, Metron's rough estimate",
and only after a comparison with measured drain on the phone. Until then, the computing time per app is the
honest value.

### How others name the same rest

| Who | Wording |
| --- | --- |
| Android 7.0 Settings | "Miscellaneous is the difference between the computed approximate power use and the actual drain observed on the battery." The opposite case: "Over-counted" [18] |
| Android Settings today | "System apps", "Uninstalled apps", "Others"; no name for the rest was seen [19] |
| BetterBatteryStats | no name for the rest found [20] |
| GSam, AccuBattery | no name for the rest found [21, 22] |
| Apple iOS | "App and System Activity"; no "Other" [23] |

## 2. What each part is, and what you can do

"In everyday words" is plain wording for later app texts, not a sourced claim. Everything else carries a source
or says unknown. No source gave a measured figure for a single part of the Pixel 8 Pro.

| Part (string) | In everyday words | What draws power | Usually uses a lot | What you can do |
| --- | --- | --- | --- | --- |
| Screen (`component_screen`) | the lit display | brightness and refresh rate [24, 35] | high brightness: +86.5 % energy at 100 % instead of 0 % in one study [24]; 120 Hz [24, 35] | lower brightness, 60 Hz, dark theme (saves little except when very bright; an OLED screen draws less for dark pixels, an LCD has a backlight; phones that came out after 2017 likely have OLED) [24, 26, 34] |
| Always-on display (`component_ambient_display`) | the faint clock while locked | lit pixels [25] | about 36 mA instead of 10 mA in one lab test [25] | turn it off [26] |
| Processor (`component_cpu`) | the chip doing the computing | cores running, faster costs more [9] | apps that keep computing with the screen off [40] | keep apps on "Optimized", keep Adaptive Battery on [26] |
| Graphics (`component_gpu`) | the chip that draws pictures | unknown | games with heavy graphics (assumed) [28] | play them less when the battery is low [28] |
| AI chip (`component_tpu`) | the chip for AI features | unknown | unknown | unknown |
| Mobile network (`component_mobile_radio`) | calls and data over the phone network | the radio; more with weak reception (no size found); it stays on for some seconds after a transfer ("tail time", set by the network) [74] | 5G more than LTE: 31 % against 25 % battery use on phones with a Snapdragon 8 Gen 2 chip, not the Pixel 8 Pro's Tensor; weak evidence [36] | use Wi-Fi where possible [27]; LTE for light use [36]; airplane mode when not needed [27] |
| Wi-Fi (`component_wifi`) | internet over a home or public network | sending, receiving, searching for networks [38] | weak signal, frequent searching [38] | stay near the router; turn off when unused (assumed) |
| Bluetooth (`component_bluetooth`) | headphones, watch, car | the radio | little: 1.8 points more in 26 hours when on without a device [37] | nothing needed for the battery [37] |
| GPS (`component_gnss`) | finding where you are | accuracy and how often the place is updated [32] | navigation and other precise tracking [32]; indoors more in a 2019 test [49] | turn off location or restrict it per app [33] |
| Kept the phone active (`component_wakelock`) | an app keeps the phone from sleeping | the processor cannot rest [40] | apps holding it for hours [40], frequent wake-up alarms [41] | restrict heavy apps [42]; withdraw "Alarms & reminders" [52] |
| Sound (`component_audio`) | speaker and headphones | decoding the sound [9] | unknown; little during playback with the screen on [29] | unknown |
| Video (`component_video`) | playing and recording films | mostly the screen and decoding [29] | long watching [28]; depends on format and phone [50] | watch less or dimmer when the battery is low [28] |
| Camera (`component_camera`) | photos and filming | preview and pictures [9] | heavy use [28] | use it less when the battery is low [28] |
| Torch (`component_flashlight`) | the lamp on the back | the camera flash [9] | unknown | switch it off after use (assumed) |
| Sensors (`component_sensors`) | feeling movement, turning, fingerprint | the sensors and waking the processor [31] | apps that leave sensors on [30] | no setting found; restrict the app (assumed) |
| Memory (`component_memory`) | the working memory | unknown | unknown | unknown |
| Android working for apps (`component_system_services`) | work Android does on an app's behalf, counted to that app where possible [46] | that work | unknown | restrict the app that causes it (assumed) |
| Phone calls (`component_phone`) | talking on the phone | the mobile radio during the call | unknown | Wi-Fi calling exists; its effect is unknown [44] |
| Standby (`component_idle`) | the phone resting with the screen off | staying reachable and short wake-ups [39] | apps that wake up often [51] | Adaptive Battery, Battery Saver, airplane mode [42] |
| System UI | status bar, notifications, lock screen [45] | unknown | unknown | unknown |
| Android services | Android itself and its background helpers; Google Play services if installed | system work, location, sync, backup [48] | unknown; Google says Play services does not drain faster [47] | if "Android OS" stays high while the phone lies unused, ask support [43]; fewer accounts [26] |

A quick test from Pixel Help: charge fully, unplug, leave the phone idle overnight; losing more than 10 % points
to a problem [43].

## 3. What Metron can read now to give a hint

"None" means no permission beyond what Metron already declares. A `dumpsys` route uses the existing DUMP grant;
none of the routes marked "not yet" was tried on the phone. Android's estimated charge is read for every part and app
where Android gives one; the table lists what Metron can use to explain it.

| Part | What | How | Permission | Read today | A hint is right when |
| --- | --- | --- | --- | --- | --- |
| Screen | brightness, automatic mode | `Settings.System` [53] | none | yes (`PhoneStateReader`) | from 75 % of full (Metron's own limit, after [24]) |
| Screen | refresh rate | `Display`, `peak_refresh_rate` [53, 54] | none | yes | 120 Hz (`TipLimits`, after [24, 35]) |
| Screen | timeout, dark theme | `Settings.System`, `UiModeManager` [53, 72] | none | yes | timeout over 2 minutes (Metron's own); dark theme off |
| Always-on display | on or off | `doze_always_on` [53] | none | yes | on [25] |
| Mobile network | signal strength now | `TelephonyManager.getSignalStrength()` [55, 56] | none listed | not yet | level 0 or 1 of 4; LTE below -118 dBm [57]. Level 0 can also mean no signal. The battery effect has no measured size |
| Mobile network | time with weak signal | checkin `sgt` ([checkin-format.md](checkin-format.md)) | none | yes | "none" or "poor" for a quarter of the time or more (Metron's own, `AdviceLimits`) |
| Mobile network | radio busy with the screen off | checkin `m` | none | yes | half of the screen-off time, counted after 60 minutes of it (Metron's own, `Thresholds`) |
| Mobile network | 5G or LTE | `dumpsys telephony.registry` [58, 59], or `getDataNetworkType()` [55] | DUMP; the call needs `READ_BASIC_PHONE_STATE`, new [70] | not yet | 5G in light use, weak evidence [36] |
| Wi-Fi | signal strength | `WifiInfo.getRssi()` [60] | `ACCESS_WIFI_STATE`, new; `dumpsys wifi` not checked | not yet | below -77 dBm (Android's level 1 or lower) [62] |
| Wi-Fi, mobile | which one carries data | `NetworkCapabilities` [61] | `ACCESS_NETWORK_STATE`, new; works without internet permission (assumed) | bytes per app only | no limit needed |
| Wi-Fi, Bluetooth | scanning while off | `Settings.Global` [53] | none | yes | on |
| Wi-Fi | background scans per app | checkin `wfl` | none | yes | over 4 per hour [73] |
| GPS | time per app | checkin `sr` | none | yes | 30 minutes mostly off screen (Metron's own) |
| GPS | active now, by which app | `dumpsys location` [66] | DUMP | not yet | active without an app on screen (assumed) |
| Bluetooth | connected devices | `BluetoothManager` [69] | `BLUETOOTH_CONNECT`, new and asked from the user | no | no hint needed [37] |
| Kept awake | time held per app | checkin `awl`, `wl` | none | yes | 2 hours in 24 [40] |
| Kept awake | wake-ups | checkin `wua` | none | yes | over 10 per hour [41] |
| Kept awake | held now | `dumpsys power` [64] | DUMP | not yet | unknown for a single moment |
| Sensors | in use now | `dumpsys sensorservice` [65] | DUMP | not yet | unknown |
| Camera, torch | in use now | `CameraManager` callbacks [67] | none listed | not yet | unknown |
| Sound | playing now | `AudioManager` [68] | none seen | not yet | unknown |
| Battery saver | on or off | `PowerManager.isPowerSaveMode()` [63] | none | not yet | off while the battery is low (assumed) |
| Heat | thermal status, temperature | `PowerManager` [63], battery broadcast | none | temperature only | thermal status "severe" (3) or higher [63] |
| Processor | computing time per app (no current load found) | checkin `cpu` | none | yes | 30 minutes and a tenth of the period, more than twice the time on screen (Metron's own, `Thresholds`) |
| Graphics, AI chip, memory, video | current load | nothing found | | no | unknown |
| Phone calls | time in calls | checkin `m` | none | parsed, not used | unknown |
| Standby | drain with the screen off, per hour | battery level between runs; checkin `bt` for the screen-off time (`drainScreenOffPerHour`) | none | yes | more than 10 % in a night with the phone left alone [43] |
| System UI | its charge and computing time, like an app's (assumed: it has an app's ID) | `--usage`, checkin | none | yes | unknown |
| Android services | charge per system service | `--usage`, checkin (system IDs) | none | yes | unknown |
| Android working for apps | charge per app, where Android gives it | `--usage` | none | yes | unknown |

Whether an app process may reach each of these `dumpsys` services on GrapheneOS is assumed [59, 71], not tried.
Metron gets no internet permission; none of the routes needs it.

## 4. What the app says

The pages under Hardware and Android show the texts of section 2 (`PartExplained.kt`). "Wi-Fi helps the mobile
network" rests on Google's advice [27] and on the mobile radio not having to wake for data that goes over Wi-Fi
(assumed); how much it saves was not measured.

Hints for right now (`NowHints.kt`), each only with a value read without a new permission:

| Hint | Shown when |
| --- | --- |
| Weak reception | signal level 1 of 4; level 0 also means no signal or unknown, so it stays silent [56] |
| Very bright screen | automatic brightness off and the stored value at 75 % of the highest or more |
| Fast redrawing | peak rate of 119 Hz or more |
| Always-on display | switched on |

## Sources

Read on 2026-12-22 to 2026-12-28. Source code was read through a summarising tool: check the exact lines before
writing code against them.

- [1] <https://source.android.com/docs/core/power>
- [2] <https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android16-release/services/core/java/com/android/server/power/stats/>
- [3] <https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android16-release/services/core/java/com/android/server/power/stats/processor/>
- [4] <https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android16-release/services/core/java/com/android/server/am/BatteryStatsService.java>
- [5] <https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android17-release/services/core/java/com/android/server/power/stats>
- [6] <https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android16-release/services/core/java/com/android/server/power/stats/processor/CpuPowerStatsProcessor.java>
- [7] <https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android16-release/services/core/java/com/android/server/power/stats/processor/MobileRadioPowerStatsProcessor.java>
- [8] <https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android16-release/core/java/android/os/BatteryConsumer.java>
- [9] <https://source.android.com/docs/core/power/values>
- [10] <https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android16-release/core/java/android/os/BatteryUsageStats.java>
- [11] <https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android17-release/services/core/java/com/android/server/am/BatteryStatsService.java>
- [12] <https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android17-release/services/core/java/com/android/server/power/stats/CpuTimeInStateCollector.java>
- [13] <https://raw.githubusercontent.com/LineageOS/android_device_google_shusky/HEAD/overlay/FrameworkResOverlayVendorShusky/res/xml/power_profile.xml>
- [14] <https://raw.githubusercontent.com/aosp-mirror/platform_frameworks_base/HEAD/core/java/android/os/BatteryStats.java>
- [15] <https://raw.githubusercontent.com/aosp-mirror/platform_frameworks_base/HEAD/core/java/com/android/internal/os/PowerProfile.java>
- [16] <https://developer.android.com/guide/app-compatibility/restrictions-non-sdk-interfaces>
- [17] <https://www.microsoft.com/en-us/research/publication/accurate-cpu-power-modeling-for-multicore-smartphones/>
- [18] <https://raw.githubusercontent.com/aosp-mirror/platform_packages_apps_settings/android-7.0.0_r1/res/values/strings.xml>
- [19] <https://raw.githubusercontent.com/aosp-mirror/platform_packages_apps_settings/HEAD/res/values/strings.xml>
- [20] <https://raw.githubusercontent.com/asksven/BetterBatteryStats/HEAD/app/src/main/res/values/strings.xml>
- [21] <https://blogger.gsamlabs.com/2011/11/badass-battery-monitor-users-guide.html>
- [22] <https://accubattery.zendesk.com/api/v2/help_center/en-us/articles/210224685.json>
- [23] <https://support.apple.com/en-us/120745>
- [24] <https://arxiv.org/html/2604.25587v1>
- [25] <https://www.dxomark.com/always-on-display-how-does-it-affect-battery-life/>
- [26] <https://support.google.com/pixelphone/answer/6090612?hl=en>
- [27] <https://support.google.com/android/answer/7664692?hl=en>
- [28] <https://support.google.com/pixelphone/answer/6187455?hl=en>
- [29] <https://developer.android.com/media/media3/exoplayer/battery-consumption>
- [30] <https://developer.android.com/develop/sensors-and-location/sensors/sensors_overview>
- [31] <https://source.android.com/docs/core/interaction/sensors/batching>
- [32] <https://developer.android.com/develop/sensors-and-location/location/battery>
- [33] <https://support.google.com/pixelphone/answer/9083770?hl=en>
- [34] <https://www.purdue.edu/newsroom/releases/2021/Q3/dark-mode-may-not-save-your-phones-battery-life-as-much-as-you-think,-but-there-are-a-few-silver-linings.html>
- [35] <https://www.androidcentral.com/samsung-galaxy-s20-ultras-120hz-display-big-drain-battery>
- [36] <https://techradar.com/pro/using-5g-can-really-be-a-drain-on-your-smartphone-battery>
- [37] <https://www.androidauthority.com/does-bluetooth-drain-battery-1145853/>
- [38] <https://ar5iv.arxiv.org/html/1502.01222>
- [39] <https://developer.android.com/training/monitoring-device-state/doze-standby>
- [40] <https://developer.android.com/topic/performance/vitals/excessive-wakelock>
- [41] <https://developer.android.com/topic/performance/vitals/wakeup>
- [42] <https://support.google.com/android/answer/7664358>
- [43] <https://support.google.com/pixelphone/answer/14101646>
- [44] <https://support.google.com/pixelphone/answer/14116080?hl=en>
- [45] <https://raw.githubusercontent.com/aosp-mirror/platform_frameworks_base/HEAD/packages/SystemUI/README.md>
- [46] <https://raw.githubusercontent.com/aosp-mirror/platform_frameworks_base/HEAD/services/core/java/com/android/server/power/stats/SystemServicePowerCalculator.java>
- [47] <https://support.google.com/googleplay/answer/9037938?hl=en>
- [48] <https://support.google.com/android/answer/10546414?hl=en>
- [49] <https://ar5iv.labs.arxiv.org/html/1910.13041>
- [50] <https://arxiv.org/abs/2110.06529>
- [51] <https://www.purdue.edu/newsroom/releases/2015/Q3/new-tool-reduces-smartphone-battery-drain-from-faulty-apps.html>
- [52] <https://developer.android.com/develop/background-work/services/alarms>
- [53] <https://raw.githubusercontent.com/aosp-mirror/platform_frameworks_base/HEAD/core/java/android/provider/Settings.java>
- [54] <https://developer.android.com/reference/android/view/Display>
- [55] <https://developer.android.com/reference/android/telephony/TelephonyManager>
- [56] <https://developer.android.com/reference/android/telephony/SignalStrength>
- [57] <https://raw.githubusercontent.com/aosp-mirror/platform_frameworks_base/HEAD/telephony/java/android/telephony/CarrierConfigManager.java>
- [58] <https://raw.githubusercontent.com/aosp-mirror/platform_frameworks_base/HEAD/services/core/java/com/android/server/TelephonyRegistry.java>
- [59] <https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android16-release/core/java/com/android/internal/util/DumpUtils.java>
- [60] <https://developer.android.com/reference/android/net/wifi/WifiInfo>
- [61] <https://developer.android.com/reference/android/net/NetworkCapabilities>
- [62] <https://android.googlesource.com/platform/packages/modules/Wifi/+/refs/heads/main/service/ServiceWifiResources/res/values/config.xml>
- [63] <https://developer.android.com/reference/android/os/PowerManager>
- [64] <https://raw.githubusercontent.com/aosp-mirror/platform_frameworks_base/android16-release/services/core/java/com/android/server/power/PowerManagerService.java>
- [65] <https://android.googlesource.com/platform/frameworks/native/+/refs/heads/android16-release/services/sensorservice/SensorService.cpp>
- [66] <https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android16-release/services/core/java/com/android/server/location/LocationManagerService.java>
- [67] <https://developer.android.com/reference/android/hardware/camera2/CameraManager>
- [68] <https://developer.android.com/reference/android/media/AudioManager>
- [69] <https://developer.android.com/reference/android/bluetooth/BluetoothManager>
- [70] <https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/res/AndroidManifest.xml>
- [71] <https://android.googlesource.com/platform/system/sepolicy/+/refs/heads/android16-release/public/service.te>
- [72] <https://developer.android.com/reference/android/app/UiModeManager>
- [73] <https://developer.android.com/topic/performance/vitals/bg-wifi>
- [74] <https://developer.android.com/develop/connectivity/network-ops/network-access-optimization>
