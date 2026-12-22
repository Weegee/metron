# Changelog

All notable changes to Metron are listed here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow
[Semantic Versioning](https://semver.org/).

## Unreleased

- A bar at the bottom splits Metron into four pages: Overview with a ring of where the power went, History, Findings
  and Battery. The gear opens the settings.
- Findings can be hidden until the next charge or called fine, both with Undo. Their number stands at the icon.
- On the History page, the name of a lane or the battery curve opens a large chart with its numbers and apps.
- Shizuku access never worked in 0.1.0 to 0.1.2: the release build removed the helper it needs.
- Updating to 0.1.2 set the screen times stored before to 0.
- Shares wait for enough time on battery, and Metron says when Android does not estimate computing.
- Services started up to a week ago are found, and a VPN app gets no card for its long service.
- Battery health: measurements break off less often and can overrule a clearly higher value from the phone.
- Raw data carries no account names any more and is deleted when deep values are gone.
- A screen reader can step through the timeline. A Shizuku link that nothing can open no longer crashes Metron.
- Picking a period in the timeline no longer stutters, and "Whole period" with an arrow leads back.
- The timeline explains what the height of a bar means. The bars for data and alarms had no real scale; they are now
  measured against the busiest section.
- What woke the phone and what kept it awake is grouped by cause and explained. Findings stand below the timeline.
- Wrong explanations are corrected, and the period since the charge holds after a clock change or restart, as does the order of
  the readings.
- A picked section names the source of its own shares. Without deep values the time on battery is named only when it is known.
- The first reading after a charge no longer shows the statistics from before it.
- Shares were too high when the phone was charged for a while in between. They now refer to all the battery gave out.
- Metron knows the capacity when new of about 1,100 phone models, among them every Pixel phone that runs Android 14 or
  newer. Battery health needs no entry there, and your own value still comes first.
- An app that is installed only in another profile is no longer called removed.
- An exported raw text is deleted together with the one it was made from.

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
