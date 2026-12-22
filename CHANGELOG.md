# Changelog

All notable changes to Metron are listed here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow
[Semantic Versioning](https://semver.org/).

## 0.1.3 - 2026-12-23

- Four pages with a bar at the bottom: Overview with a ring of the battery use, History, Findings and Battery.
- Findings can be hidden until the next charge or called fine, and brought back. A hidden one returns when it gets
  twice as bad, and the page says how many are hidden.
- History: tap a lane or the battery curve for a large chart. What kept the phone awake is grouped and explained.
- Battery health knows the capacity when new of about 900 phone models. Your own value still comes first. A phone
  that seems to count only one of two battery cells no longer looks half worn.
- Fixed: shares were too high when the phone was charged for a while in between, and right after a charge.
- Fixed: Shizuku access never worked in the released versions.
- Fixed: the use per hour was too low when a charge went unseen. The mobile radio finding counted screen time; it
  now looks at each stretch between two readings.
- Fixed: Metron closed when the storage was full or the phone lacked a page of the system settings.
- Fixed: periods and the order of readings hold after a clock change or a restart.
- Fixed: an app that is installed only in another profile was called removed.
- Raw data no longer carries account names and is deleted when deep values are gone.

## 0.1.2 - 2026-12-22

### Fixed

- Shares were counted twice and included time on the charger. They now cover what the battery gave out; what Android
  names no cause for is "Not attributed". Old shares are not shown any more.
- Values are read again when you return to Metron, and the start screen says when. Pull down to read them now.
- With usage access, time on screen is no longer counted several times.
- A service that has ended is no longer shown as running.
- The button in an app's details opens its battery settings, not the app info, and says what you can change there.
- Going back slides the screen away instead of shrinking it.
- A swipe up that starts on the timeline scrolls the page.

### Added

- Battery health on every phone that has a charge counter, without any grant. You may have to enter the capacity when
  new once; a tap searches for it in your browser.
- An (i) beside the values that says what they mean and what is normal. Periods carry date and time.
- App icons, colours with a meaning, a bar per row and the largest cause of each app, such as mobile radio.
- Removed apps keep their name. Android's own services moved from Apps to System, and both tabs show their sum.

## 0.1.1 - 2026-12-22

### Fixed

- The access hint now disappears as soon as you return to Metron after granting access, also after a restart of the app.
- After you revoke a grant, the start screen no longer shows values that are gone.

## 0.1.0 - 2026-12-22

First release.

- Battery level history, charge cycles, temperature and capacity, without any grant.
- With usage access: time on screen and mobile or Wi-Fi data per app.
- With adb or Shizuku (deep values): share of the drain, CPU, wakelocks, wake-up alarms, jobs and mobile radio per app.
- Findings for hidden drain: background CPU, stuck wakelocks, frequent wake-ups, Wi-Fi scans, jobs, GPS, the modem
  with the screen off, foreground services and background data, each with its limit and source.
- Timeline since the last charge: pick a section to see what ran in it.
- Export as Markdown report, JSON and raw batterystats data through the share sheet.
- English and German.
