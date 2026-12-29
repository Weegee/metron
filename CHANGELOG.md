# Changelog

All notable changes to Metron are listed here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow
[Semantic Versioning](https://semver.org/).

## Unreleased

- **Every page under Hardware and Android explains itself** at the top: what it is, and after a tap what draws power,
  what usually uses a lot and what you can do. Where nothing is proven, it says so. So do the pages of Android's
  services, such as System UI and Google Play services.
- **A note for right now** where Metron can tell without a new permission: weak mobile reception, a very bright screen
  set by hand, a screen redrawing 120 times a second, the always-on display. It is read only while the page is open and
  goes away when it stops being true.
- **Plain words** all over the app, chosen by comparing two texts at a time: "Processor active", "Kept the phone active",
  "Scheduled wake-ups", "Small tasks done on their own", "Phone at rest" and more.
- "Not captured by Android" is now **Not assigned by Android**, and Metron says why Android cannot assign it: what is
  estimated, what is probably in it and why it can be large.
- The page of an app says below the values what keeping the phone active and scheduled wake-ups mean, also under the
  timeline.
- Where Android gives no processor value, Metron now says that an app keeping the processor busy can partly be in that
  rest.
- **Debug log**, on from the start and only on your phone: what Metron did, for finding errors. In the settings you can
  turn it off, hide or keep private data, and save, share or delete it.

## 0.7.0 - 2026-12-26

- The Overview separates **Apps**, **Android**, **Hardware** and **Cannot be attributed**, each with its sum; together they are
  100 %. "Other hardware" is gone: calls, processor, camera and others have rows of their own. History shows the same groups.
- The page of a part shows only that part, no longer the shares of other parts, which looked like shares of it.
- Hardware pages show which apps used the part, such as the screen or the mobile network. Tap an app to open it, or a
  part on an app's page to get back (needs Android 16 or newer, except for the screen).
- Every percentage says what it is of, also with TalkBack.
- What kept the phone awake and what woke it stand on the Android pages only.
- "Not attributed" is now called **Not captured by Android**.
- The app icon follows light and dark, if your launcher does: dark mark on pink, or pink mark on dark.

## 0.6.1 - 2026-12-25

- New icon: only the battery, larger and without the eye.

## 0.6.0 - 2026-12-25

- **Language** in the settings: System default, English or Deutsch, the same choice as in Android's settings.
- The page of **Not attributed** shows how the value comes about, with the figures of the period: what the battery gave
  out, minus what Android estimates for apps and parts. It says why it can be large and what that means for you.
- **Not attributed** stands last in the system parts and is grey, however large it is. The report (Markdown) shows the
  same sum.

## 0.5.1 - 2026-12-25

- Metron asks Android for less while the screen is off: the battery use of the apps is read once an hour instead of every
  30 minutes. In an hour of rest that is, calculated from times measured on a Pixel 8 Pro, about 38 % less work for Android's system service. Mobile network times stay as
  exact as before.
- In History, you pick such a time in steps of about an hour, so that the shares are right.

## 0.5.0 - 2026-12-23

- A short tour shows the main places in at most five steps: your apps, History, Findings, the way to more detail and
  the settings. It starts once by itself, also after this update.
- **Tour** in the settings shows it again. Later updates show only the steps that are new.

## 0.4.0 - 2026-12-23

- The Findings page has **For your phone**: settings that could save battery on this phone, with an estimate where a
  measurement shows one, what you lose and a button to the settings page. **Fine as it is** hides a tip.
- A setting you change is followed: after 7 days Metron says what your own days show, or that they cannot tell.
- More recommendations: apps often above a limit, doing much more in the background than usual, not used for 4 weeks
  but active, or exempt from battery optimisation.
- An app's page lists its recommendations and says why when there are none; **Show all** opens the rest on Findings.
- Fixed: Metron no longer recommends to stop Google Play services or another app that brings other apps their messages.

## 0.3.0 - 2026-12-23

- A setup guide shows what each level brings and leads you there on the phone, one step per screen, without a
  computer. Once Shizuku is connected, Metron can keep the reading rights: use per app then stays after a restart.
- Recommendations open the fitting settings page. With Shizuku, Metron restricts an app or its background data after
  you confirm, and takes it back. When a change fails, it says what applies and lets you try again.
- Apps that must keep running get no recommendation: VPN, phone, alarm clock, calendar, keyboard, home screen,
  accessibility services and apps that read notifications. Neither do apps you have already restricted.
- Recommendations without a measured saving are marked "saving not proven" and name what stops working.
- Results under Followed say "Less than before" instead of "It helped" and stay provisional until they rest on 28 days.
- Metron itself does less in the background: no WorkManager, fewer usage events and, with full access, hardly any
  readings while the battery rests on the charger.
- The wheel at the top turns only when you pull down, and recommendations no longer vanish for a moment on return.
- Fixed: a restriction you lift in Android's settings yourself no longer stays under Followed.
- Fixed: a change can be tried again or taken back when it broke off or Metron does not understand the current setting.
- Fixed: wake-ups, Wi-Fi scans and jobs say "per hour", and a newly sorted list no longer mixes up icons.

## 0.2.0 - 2026-12-23

- The Findings page says what helps: recommendations for today, 7 days and from 4 weeks on, each with the measured and
  your normal value.
- What you did is measured again after 7 days.
- Metron keeps daily values for two years, including the time with weak reception; the settings change that and show
  the storage it takes.
- When the newest deep values cannot be read, the last good ones stay with their time. The period no longer jumps.
- Metron itself needs less computing time in the background. It no longer reads the names of all apps on every run.

## 0.1.3 - 2026-12-22

- Four pages with a bar at the bottom: Overview with a ring of the battery use, History, Findings and Battery.
- Findings can be hidden until the next charge or called fine, and brought back.
- History: tap a lane or the battery curve for a large chart. What kept the phone awake is grouped and explained.
- Battery health knows the capacity when new of about 900 phone models. Your own value still comes first.
- Fixed: shares were too high when the phone was charged for a while in between, and right after a charge.
- Fixed: Shizuku access never worked in the released versions.
- Fixed: the use per hour was too low when a charge went unseen, and the mobile radio finding counted screen time.
- Fixed: Metron closed when the storage was full or the phone lacked a page of the system settings.
- Fixed: periods and the order of readings hold after a clock change or a restart.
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
