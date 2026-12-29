# Metron

Metron shows what drains your Android battery, app by app, including use in the background. It needs Android 14
or newer and has no internet permission.

<p>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1_overview.jpg" alt="Overview page: ring with the battery use of apps, screen, mobile network and Android, and the list of apps" width="19%">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2_history.jpg" alt="History page: battery level with bars for screen, mobile, processor and GPS, and a picked section" width="19%">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3_findings.jpg" alt="Findings page: what to do today, for the last 7 days and the last 4 weeks, each with the normal value and whether a saving is proven, and a changed setting under Followed" width="19%">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4_battery.jpg" alt="Battery page: health 87 %, charge cycles, temperature and capacity" width="19%">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5_app.jpg" alt="App detail: share of the battery use over time and what used the power" width="19%">
</p>

The bar at the bottom has four pages: **Overview** (where the power went), **History** (the course over time),
**Findings** (what stands out, what to do about it, which settings of your phone could save and whether it is less since then) and **Battery** (health and capacity).
The **?** button opens the help: every term explained, with a search, a guide that needs no internet, and the tour.
Words with a dotted line can be tapped anywhere in the app and open their explanation.
The gear opens the settings; **Tour** there shows the main places again, as on the first start.
Each page under Hardware and Android also says what that part is and what you can do.

## Install

1. On the phone, with [Obtainium](https://obtainium.imranr.dev/) installed, tap the badge below.
2. Tap **Install** in Obtainium. It adds Metron with the right settings and keeps it up to date.

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22de.wg.metron%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2FWeegee%2Fmetron%22%2C%22author%22%3A%22Weegee%22%2C%22name%22%3A%22Metron%22%2C%22preferredApkIndex%22%3A0%2C%22additionalSettings%22%3A%22%7B%5C%22includePrereleases%5C%22%3Afalse%2C%5C%22apkFilterRegEx%5C%22%3A%5C%22metron-.%2A%5C%5C%5C%5C.apk%24%5C%22%7D%22%7D"><img src="docs/images/badge-obtainium.png" alt="Get it on Obtainium" height="48"></a>

Without Obtainium: download `metron-VERSION.apk` from the newest [release](https://github.com/Weegee/metron/releases),
open it and allow your browser to install apps when Android asks.

## What Metron shows with which access

**Metron shows the battery right away and, with one switch, how long each app ran. How much battery each app took,
and why, needs a setup of six steps, once.**

| What you see | Basic values | Time per app | Use per app |
| --- | :---: | :---: | :---: |
| Battery level since the last charge, temperature | ✓ | ✓ | ✓ |
| Battery health and capacity, charge cycles (where the phone reports them) | ✓ | ✓ | ✓ |
| Time on screen and as a foreground service per app | | ✓ | ✓ |
| Mobile and Wi-Fi data per app | | ✓ | ✓ |
| Warnings about hidden drain: long foreground service, mobile data in the background | | ✓ | ✓ |
| Share of the battery drain per app | | | ✓ |
| Per app: processor active, phone kept active, scheduled wake-ups, small tasks done on their own, GPS | | | ✓ |
| Share of Android and of hardware such as screen and mobile network, and which apps used it | | | ✓ |
| The other eight [warnings](docs/findings.md), such as an app keeping the phone active for a long stretch | | | ✓ |

Sometimes Android does not say what it costs when the processor works for your apps. Metron then says so.
**Not assigned by Android** is what remains of the measured total after Android's estimates; its page shows why, and how
much with the screen on or off.

Tap the hint on the **Overview** page, or **Set up** in the settings: Metron leads you there on the phone, one step per
screen. The same guide with pictures: [Set up Metron](docs/grant-access.md) ([Deutsch](docs/de/grant-access.md)); it
also covers the way with a computer.

## Read on

- [Findings](docs/findings.md): each finding, its limit and the source of the limit.
- Debug log: on from the start, stays on the phone; turn it off, save, share or delete it in the settings.
- [Export](docs/export.md): report (Markdown), data (JSON) and raw data, and what they contain.
- [Roadmap](ROADMAP.md): what comes next.
- [Privacy policy](PRIVACY.md): Metron collects no data and sends none.
- [Developer docs](docs/development/): build, architecture, release, stores, screenshots.

The app is in English and German. It follows the phone's language; **Language** in the settings picks the other one.

## Made with an LLM

Claude, a large language model (LLM) from Anthropic, wrote the code, tests and documentation of this project. The maintainer
set the direction and made the decisions.

## Licence

GPL-3.0-or-later, see [LICENSE](LICENSE).
Includes code adapted from BatStats (https://github.com/mlm-games/batstats), GPL-3.0.
