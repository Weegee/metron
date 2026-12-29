# Findings

A finding is a measurement above a limit, not a verdict: Metron shows what an app did and the limit it crossed. The
limits are in `core/src/main/kotlin/de/wg/metron/core/analysis/Thresholds.kt`, each with its source.

## Rules for all findings

- No finding is made for a period shorter than 60 minutes: the rates would be noise.
- Basic values give no findings. **Time per app** gives the two marked **usage**; **Use per app** gives all ten.
- Limits "per day" are scaled to the length of the period. For processor, GPS and services "in the background"
  means more than twice the time the app was on screen.
- Findings are ordered by how far the value is above its limit; at twice the limit the card stands out more. A
  service that keeps running never does. An app that offers a VPN gets no card for its long service and no
  recommendation of any kind: a VPN has to keep running.
  Metron itself, Shizuku, parts of Android, your phone and SMS app, home screen and keyboard, device admins,
  accessibility services, apps that may read your notifications (such as the one of a watch), alarm clock and
  calendar apps, and apps that bring other apps their messages (Google Play services, microG, UnifiedPush) get no
  recommendation either, but their findings stay visible. A restricted app's alarms do not fire.
  Metron knows these apps by what they offer or ask of Android, and by who set the next alarm.
- An app you have already restricted is not advised to be restricted again.
- An app that was removed gets neither a card nor a recommendation. What you followed stays under **Followed**.
- With **Use per app**, Android counts CPU time, jobs, GPS and data only while the phone runs on battery, and wakelocks
  and scheduled wake-ups only while the screen is off too.

## Put a finding away

The **Findings** page lists one line per recommendation or finding, and the number at its icon counts them. A tap
opens a sheet with these answers:

- **Done, measure again**: you did what it says. Metron measures again, see below. Where the days after it cannot show
  a change, the button reads **Done, hide for 4 weeks**: for Wi-Fi calling, which does not change the reception, and
  where the amount is nothing on most days.
- **This is fine** takes away everything about this app for good. For the mobile radio and reception, which name no
  app, it takes away that kind. **Report again** below the list takes it back.
- **Hide**: today's until the phone comes off the charger the next time, a week's for 7 days, a longer one for 4
  weeks. Today's returns earlier when it gets twice as bad; below the list the page says how many are hidden.

- **Open ... page**: the sheet opens the settings page that fits the recommendation, and the next best one where the
  phone lacks it. There you change the setting yourself, then come back and tap **Done, measure again**.

**Undo** takes an answer back. The answers only change what the app shows: the [export](export.md) still names every
finding.

## Change a setting from Metron

Without Shizuku, the sheet opens the settings page and you change the setting yourself.

While [Shizuku runs](grant-access.md#use-per-app-on-the-phone) (**Change from Metron**), **Restrict …** and **Turn off …** do it
for you, after a question that says what changes and what stops working:

- battery use of an app in the background
- background data of an app

Protected apps (see the rules above) are never offered. Metron reads the setting again and says so when Android did
not take it over. Each change is listed under **Followed**, with the result after 7 days and **Take back**, which
returns the setting as it was.

If you lift a restriction in Android's settings yourself, Metron notices it the next time you open it.
Background data applies to all apps that share an app ID; the question names them.

**Before you uninstall Metron, take back what you do not want to keep:** the settings stay with Android.

## Recommendations

A recommendation names what to do, the measured value, your normal value or the limit, and the reason. The normal value
is the middle value (median), so that one unusual day does not move it. Days under 4 hours do not count. An app gets
each action once, from the shortest period that asks for it; while you follow or hide it, no other rule asks for the
same. Of a week and of four weeks, the **Findings** page shows three each; **Show all** opens the rest.

## Recommendations on an app's page

The page of an app, opened from the overview, lists under **Recommendations** everything that applies to it: since the
charge, over 7 days and over 4 weeks. An action stands there once, from the shortest of these. A tap opens the same
sheet as on **Findings**, and what you followed for this app stands below. Opening a page with values older than 5
minutes reads them again.

Where nothing is recommended, one line says why: the app needs to keep running or was removed, it is restricted or
being measured, you called it fine or hid it (with a button to bring it back), days are still missing for the
comparison, the access level does not allow it, or nothing stands out.

| Rule | When it appears | Normal value |
| --- | --- | --- |
| Today's finding | a finding below is open | your daily values of the last 28 days, at least 7 |
| More battery use | an app needed twice its usual and more than in any week before, at least 5 % of the week's use more, not explained by longer screen time | 3 to 8 earlier weeks of at least 5 days and 48 hours |
| More background data | the same for mobile data, at least 350 MB a week more | the same |
| More in the background | an app without either of the two needed twice its usual and more than in any week before of processor time, time kept active, location, wake-ups, Wi-Fi scans or jobs, at least the amount below more; processor time and location not explained by longer screen time. Named is the one with the largest ratio. An app that had none of it in more than half of the earlier weeks has no normal and is not named | the same |
| Always in the background | 5 % of the use over 4 weeks, at least 3 % in each, screen time at most 10 minutes a day, processor or service time more than twice the screen time | the other apps |
| Often above a limit | a [finding's limit](#finding-kinds) crossed on at least half of the days of 4 weeks and on at least 5, with at least 7 days; per app and action the limit with the most days. Today's finding starts over at every charge | the limit |
| Not used | never on screen on the days of 4 weeks (at least 20), yet 1 % of their battery use, or in a week on average 100 MB of mobile data in the background, over 1 h of processor time or over 2 h kept active. Only your own apps with an icon, installed for at least 4 weeks. It replaces "Always in the background" | none |
| Exempt from battery optimisation | an exempt app with 1 % of the battery use of 4 weeks (at least 7 days) and processor or service time above twice its screen time. Only your own apps | none |
| Weak reception | weak or no signal for a quarter of the time on at least 20 days of 4 weeks, on workdays or weekends twice as much as on the others, or on all days | the other days; for all days the value that a quarter of the days stay below |

The limits are in `core/src/main/kotlin/de/wg/metron/core/advice/AdviceLimits.kt`. Sources: at least 7 days as in
[Apple Vitals](https://support.apple.com/en-us/120142), three weeks for a weekly comparison as in Garmin's HRV status,
the median as the
[NIST handbook](https://www.itl.nist.gov/div898/handbook/eda/section3/eda35h.htm) advises; the rest is derived by
Metron.

The amounts worth naming in a week are 1 h of processor time or location, 2 h kept active, 500 wake-ups, 5000 jobs and
300 Wi-Fi scans.

A day's limit is scaled to the time the day's values cover, which with **Use per app** is the time on battery. A day is
counted from the values Metron has kept, so these rules read nothing more in the background.

- **Kept active**: Android calls partial wakelocks
  [excessive](https://developer.android.com/topic/performance/vitals/excessive-wakelock) from 2 hours in 24. It leaves
  out those of audio, of location and of jobs the user started; Metron cannot tell these apart and counts them all.
- **Not used**: it may serve a widget, a watch, a car or another app. With **Use per app** the daily values count the
  screen only on battery, so Metron also asks Android which apps were on screen in the last 4 weeks. Android itself
  holds back an [app unused for 8 days](https://developer.android.com/topic/performance/appstandby) (Android 13 and
  later) and stops the background work of one
  [unused for a few months](https://developer.android.com/topic/performance/app-hibernation).
- **Exempt**: an exempt app [can use the network and hold wakelocks](https://developer.android.com/training/monitoring-device-state/doze-standby)
  while the phone rests, and the [limits for rarely used apps](https://developer.android.com/topic/performance/appstandby)
  do not hold for it. After the change, messages or syncing may arrive later. Metron asks Android whether an app is
  exempt only when it shows recommendations, and the recommendation goes once it is not. It does not change this
  through Shizuku.

After **Done, measure again** the line moves to **Followed**. After 7 days with values it says **Less than before**
when it is at least 30 % less, else that there is no clear difference. Until it has 28 such days the result is marked
**Provisional** with the count, for example "Provisional, 9 of 28 days", and can still change; from 28 days on it
stays. Battery use is only compared between days whose values come from the same source of Android. Other reasons for
the change are possible. **Stop following** in that line's sheet ends the measurement; **Undo** brings it back.

## What "saving not proven" means

A recommendation marked **saving not proven** does something known, but we found no measurement of how much battery it saves
on a current phone. That is not the same as saving nothing. Today every recommendation carries the mark.

| Recommendation | What it does | Saving |
| --- | --- | --- |
| Stop an app, end its service | until you open it again, [push messages are dropped](https://firebase.blog/posts/2024/07/understand-fcm-delivery-rates/); from Android 15, [its widgets are off](https://developer.android.com/about/versions/15/behavior-changes-all) | no measurement found |
| Restrict battery use | [alarms do not fire, jobs do not run](https://developer.android.com/topic/performance/background-optimization) | no measurement found for Android's setting |
| Turn off background data | without Wi-Fi, the app loads nothing while it is closed | no measurement found |
| Uninstall an app you do not need | its data on this phone is deleted with it | no measurement found |
| Set battery use to "Optimised" | while the phone rests, Android holds back its network use and wakelocks | no measurement found |
| Location only while in use | the app gets no location in the background | no measurement found |
| Wi-Fi calling in weak reception | calls go over Wi-Fi where the carrier offers it | no measurement found |
| Wi-Fi at home, airplane mode at night | the mobile radio has less to do; in airplane mode no calls arrive | no measurement found |

Alarm clock and calendar apps are never offered for restricting, and neither are the other protected apps above.
Metron cannot tell which apps warn about health or safety: do not restrict those.

## Tips for your phone

Under **For your phone** the Findings page names settings that could save battery on this phone. Metron reads them
without any permission: when you open the page, and with each reading to see what you changed. A tap opens a sheet with
who measured, what you lose and the way to the switch. **Fine as it is** hides a tip for good; **Report again** below
the list brings it back. The number at the page does not count tips.

| Tip | Offered when | Estimate applies to |
| --- | --- | --- |
| Turn off Always-on display | it is on | the time with the screen off |
| Lower the refresh rate to 60 Hz | the display may run at 120 Hz | the battery use of the screen |
| Lower the brightness | set by hand and very bright | the battery use of the screen |
| Turn on Dark theme | off, and the display is OLED | the battery use of the screen |
| Turn the screen off after 2 minutes | after more than 2 minutes, with at least an hour of screen time a day | not estimated |
| Turn off Wi-Fi scanning, Bluetooth scanning | on | not estimated |

An estimate takes a measurement on another phone and your own use of the last 28 days, at least 7, and your battery's
capacity. Use is counted for 24 hours on battery: a day with charging counts as if it had run on battery all day. The
estimate is shown from 1 % of the battery per day, in whole percents, half percents below 2. The estimates overlap and
must not be added up.

| Source | Measured | Phone | Year |
| --- | --- | --- | --- |
| [DXOMARK](https://www.dxomark.com/always-on-display-how-does-it-affect-battery-life/) | Always-on display about 36 mA (Xiaomi 47.3 mA), idle about 10 mA | iPhone 14 Pro Max, Pixel 7 Pro, Galaxy S22 Ultra, Xiaomi 12S Ultra | 2022/23 |
| [Preprint arXiv 2604.25587v1](https://arxiv.org/html/2604.25587v1), not reviewed | 30 to 60 Hz +3.7 %, 30 to 120 Hz +10.8 %; brightness +46 % at 50 % and +86.5 % at 100 %; dark theme 1.4 % | Galaxy S23 Ultra | 2026 |
| [Tom's Guide, read at Android Central](https://www.androidcentral.com/samsung-galaxy-s20-ultras-120hz-display-big-drain-battery) | 9 h 13 min at 120 Hz, 11 h 58 min at 60 Hz | Galaxy S20 Ultra | 2020 |
| [Purdue University](https://www.purdue.edu/newsroom/releases/2021/Q3/dark-mode-may-not-save-your-phones-battery-life-as-much-as-you-think,-but-there-are-a-few-silver-linings.html) | dark theme up to 9 % at 30 to 50 % brightness | Pixel 2, Moto Z3, Pixel 4, Pixel 5 | 2021 |

The savings of the screen settings are derived and cautious: the sources measured the whole phone, but Metron applies
their share only to the battery use of the screen. The limits are in
`core/src/main/kotlin/de/wg/metron/core/tips/TipLimits.kt`.

### Measured on your phone

When a setting becomes as a tip suggests, also without the tip, it stands under **Followed**. Metron compares the drain
of up to 28 days after the change with up to 28 days before it, and allows for how long the screen was on.

- **7 days** after the change give a first, provisional result: an early answer covers a whole week, weekend included.
- **28 days** give the final one. Metron keeps it, also when the daily values it rests on are dropped.
- **14 days** from before the change are needed: with fewer, the normal use is not known well enough.

A result is **less** or **more** than before, **no measurable difference**, or **not clear**. Another setting that can be
measured and was changed or set back in between makes it impossible to tell them apart. Days on which the same setting
was already as suggested do not count as days from before. **No measurable difference** means the change in either
direction is at most 1 % of the battery per day, with 95 % confidence. A fall does not prove that the change
is the reason. The screen timeout is not measured: it saves by less screen time, which looks like using the phone less.

Small savings often do not show: a saving of about 5 % of the drain is found in 30 % of cases, one of 8 % in about
65 %.

## Daily values

Metron keeps one value per day for the phone and for each app, for two years. "Keep daily values" in the settings
changes that and shows the storage it takes. The values stay on the phone.

## How long Metron looks back

| What for | Days it uses | Why |
| --- | --- | --- |
| Overview, history and findings | readings about every 30 minutes, kept for 10 days | enough for "since the last charge", 24 hours and 10 days |
| Normal value for today's finding | the last 28 days, at least 7 | below 7 days one unusual day weighs too much |
| Recommendation for the last 7 days | that week against the 8 weeks before, at least 3 | weekdays and weekends are in every week, so they compare fairly |
| Recommendation for the last 4 weeks | 28 days: at least 20 for reception and unused apps, 7 for limits often crossed and exempt apps, 5 in each week for apps always in the background | shows what is always so, not what happened once |
| Is it less since a step? | the first 28 days with values after it; a provisional result from 7 | an early answer that gets firmer |

Recommendations look back nine weeks at most, so three months of daily values are enough for them. Older values are
kept for longer comparisons, which Metron does not show yet.

## Finding kinds

| Finding | Level | Shown when | Source of the limit |
| --- | --- | --- | --- |
| Processor active in the background | deep | processor time is at least 30 min and 10 % of the period, and more than twice the screen time | derived from [LibrePods issue 911](https://github.com/librepods-org/librepods/issues/911): 142 min CPU in 330 min with the screen off |
| App keeps the phone active for a long stretch | deep | one partial wakelock held for 60 min or more | [Android vitals, wake locks](https://developer.android.com/topic/performance/vitals/wakelock) |
| App often keeps the phone active | deep | partial wakelocks add up to 2 h per day or more | [Android vitals, excessive wake locks](https://developer.android.com/topic/performance/vitals/excessive-wakelock) |
| Frequent scheduled wake-ups | deep | more than 10 scheduled wake-ups per hour | [Android vitals, wake-ups](https://developer.android.com/topic/performance/vitals/wakeup) |
| Wi-Fi scans in the background | deep | more than 4 scans per hour | [Android vitals, background Wi-Fi scans](https://developer.android.com/topic/performance/vitals/bg-wifi) |
| Frequent small tasks done on their own | deep | 120 jobs and syncs per hour or more | [Battery Historian](https://developer.android.com/topic/performance/power/battery-historian) |
| GPS in the background | deep | GPS on for 30 min or more, and more than twice the screen time | derived by Metron |
| Mobile network busy with the screen off | deep | the radio was active for at least 50 % of the screen-off time, after at least 60 min with the screen off. Android counts the radio as a whole, so between two readings Metron takes off all the time with the screen on and adds up what is left: the radio was active at least that long | derived from a documented case |
| Running all the time for long | usage | a foreground service ran for 2 h per day or more, more than twice the screen time, and it is not known to have ended | derived by Metron |
| Mobile data in the background | usage | 200 MB per day or more of mobile data in the background | derived from a documented case: 283 MB in the background |

"Derived" limits come from cases in which the drain was measured, not from a vendor rule. They are guesses with a
reason; the limit and its source are listed in every [export](export.md) next to the value.

## When no finding appears

Without **Use per app** eight of the ten kinds are locked; the **Findings** page then says **Use per app is missing**. See
[Set up Metron](grant-access.md#use-per-app-on-the-phone).
