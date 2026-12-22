# Changelog

All notable changes to Metron are listed here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow
[Semantic Versioning](https://semver.org/).

## Unreleased

### Fixed

- Shares were counted twice and included time on the charger. They now cover what the battery gave out, with a row
  "Not attributed" for what Android names no cause for. Old shares are not shown any more.
- Values are read again when you return to Metron and every 5 minutes while it is open; pull down to read them now.
  The start screen says when they were read.
- With usage access, time on screen is no longer counted several times; the old, wrong times are dropped.
- An app's details say whether it is running right now or until when it ran, and whether you have restricted its
  background use. A service that has ended is no longer listed as a finding.
- The button in an app's details opens its battery settings, not the app info, and says what you can change there.
- Apps show their own icon; the parts of the system have symbols.
- Going back slides the screen away instead of shrinking it.
- Battery health, and an (i) beside the values that says what they mean and what is normal. Periods carry date and time.
- Android's own services moved from Apps to System; both tabs show their sum.
- Colours say what is what: screen, data, processor, location and more look the same in chart, list and details.
  Charging is marked in the battery curve, and each row has a bar for its share.
- Apps and their details name the largest cause, such as mobile radio or graphics.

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
