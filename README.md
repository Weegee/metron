# Metron

Metron shows what drains your Android battery, app by app, including use in the background. It needs Android 14
or newer and has no internet permission.

<p>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1_overview.jpg" alt="Overview page: ring with the battery use of apps, screen, mobile network and Android, and the list of apps" width="19%">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2_history.jpg" alt="History page: battery level with bars for screen, mobile, CPU and GPS, and a picked section" width="19%">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3_findings.jpg" alt="Findings page: what to do today, for the last 7 days and the last 4 weeks, each with the normal value, whether earlier steps helped, and changed settings with Take back" width="19%">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4_battery.jpg" alt="Battery page: health 87 %, charge cycles, temperature and capacity" width="19%">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5_app.jpg" alt="App detail: share of the battery use over time and what used the power" width="19%">
</p>

The bar at the bottom has four pages: **Overview** (where the power went), **History** (the course over time),
**Findings** (what stands out, what to do about it and whether it helped) and **Battery** (health and capacity).
The gear opens the settings.

## Install

1. On the phone, with [Obtainium](https://obtainium.imranr.dev/) installed, tap the badge below.
2. Tap **Install** in Obtainium. It adds Metron with the right settings and keeps it up to date.

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22de.wg.metron%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2FWeegee%2Fmetron%22%2C%22author%22%3A%22Weegee%22%2C%22name%22%3A%22Metron%22%2C%22preferredApkIndex%22%3A0%2C%22additionalSettings%22%3A%22%7B%5C%22includePrereleases%5C%22%3Afalse%2C%5C%22apkFilterRegEx%5C%22%3A%5C%22metron-.%2A%5C%5C%5C%5C.apk%24%5C%22%7D%22%7D"><img src="docs/images/badge-obtainium.png" alt="Get it on Obtainium" height="48"></a>

Without Obtainium: download `metron-VERSION.apk` from the newest [release](https://github.com/Weegee/metron/releases),
open it and allow your browser to install apps when Android asks.

## What Metron shows with which access

**On the phone alone, Metron shows the battery and, with usage access, how long each app ran and how much data
it used. How much battery each app took, and why, needs deep values: adb from a computer once, or Shizuku.**

| What you see | No access | Usage access | Deep values |
| --- | :---: | :---: | :---: |
| Battery level since the last charge, temperature | ✓ | ✓ | ✓ |
| Battery health and capacity, charge cycles (where the phone reports them) | ✓ | ✓ | ✓ |
| Time on screen and as a foreground service per app | | ✓ | ✓ |
| Mobile and Wi-Fi data per app | | ✓ | ✓ |
| Warnings about hidden drain: long foreground service, mobile data in the background | | ✓ | ✓ |
| Share of the battery drain per app | | | ✓ |
| CPU, wakelocks (keeping the phone awake), wake-up alarms, jobs and GPS per app | | | ✓ |
| Share of screen, mobile network and system | | | ✓ |
| The other eight [warnings](docs/findings.md), such as a stuck wakelock | | | ✓ |

Sometimes Android does not estimate what the apps’ computing takes. Metron then says so, and the share per app leaves it out.

How you get each level:

- **No access:** nothing to do.
- **Usage access:** on the phone alone. Tap **Access missing** on the **Overview** page, then **Allow in Settings**,
  and switch Metron on.
- **Deep values with adb:** once from a computer, see below. The grants stay after restarts.
- **Deep values with [Shizuku](https://shizuku.rikka.app/):** an app that gives apps adb rights right on the phone.
  Start it, then tap **Connect with Shizuku** in Metron; again after each restart.

## Unlock deep values with adb

You need adb on the computer ([platform tools](https://developer.android.com/tools/releases/platform-tools)) and
USB debugging on in the developer options. Connect the phone, allow the computer when the phone asks, then run:

```sh
adb shell pm grant de.wg.metron android.permission.DUMP
adb shell pm grant de.wg.metron android.permission.BATTERY_STATS
adb shell pm grant de.wg.metron android.permission.PACKAGE_USAGE_STATS
adb shell pm grant de.wg.metron android.permission.INTERACT_ACROSS_USERS
```

Metron's access sheet shows the same commands with a **Copy** button. Open Metron again: the hint "Access missing" or
"Deep values missing" is gone, and the app list shows the share per app once enough battery was used.

Step by step with adb or Shizuku, and how to take it back: [Unlock deep values](docs/grant-access.md).

## Read on

- [Findings](docs/findings.md): each finding, its limit and the source of the limit.
- [Export](docs/export.md): report (Markdown), data (JSON) and raw data, and what they contain.
- [Roadmap](ROADMAP.md): what comes next.
- [Privacy policy](PRIVACY.md): Metron collects no data and sends none.
- [Developer docs](docs/development/): build, architecture, release, stores, screenshots.

The app is in English and German.

## Licence

GPL-3.0-or-later, see [LICENSE](LICENSE).
Includes code adapted from BatStats (https://github.com/mlm-games/batstats), GPL-3.0.
