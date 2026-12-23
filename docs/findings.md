# Findings

A finding is a measurement above a limit, not a verdict: Metron shows what an app did and the limit it crossed. The
limits are in `core/src/main/kotlin/de/wg/metron/core/analysis/Thresholds.kt`, each with its source.

## Rules for all findings

- No finding is made for a period shorter than 60 minutes: the rates would be noise.
- Basic values give no findings. Usage access gives the two marked **usage**; deep values give all ten.
- Limits "per day" are scaled to the length of the period. For processor, GPS and services "in the background"
  means more than twice the time the app was on screen.
- Findings are ordered by how far the value is above its limit; at twice the limit the card stands out more. A
  service that keeps running never does. An app that offers a VPN gets no card for its long service: a VPN runs all day.
- With deep values Android counts CPU time, jobs, GPS and data only while the phone runs on battery, and wakelocks
  and wake-up alarms only while the screen is off too.

## Put a finding away

The **Findings** page lists the open findings, and the number at its icon counts them. On each card:

- **Hide until next charge** takes away this finding (this kind for this app) until the phone comes off the charger the next time.
  **Undo** brings it back. It returns earlier when it gets twice as bad; the mobile radio finding hardly can. Below the
  cards the page says how many are hidden, and **Show** brings them back.
- **This is fine** takes away every finding about this app for good. For the mobile radio finding, which names no app,
  it takes away that kind. **Report again** below the cards takes it back.

Both only change what the app shows: the [export](export.md) still names every finding.

## Daily values

Metron keeps one value per day for the phone and for each app, for two years. "Keep daily values" in the settings
changes that and shows the storage it takes. The values stay on the phone.

## Finding kinds

| Finding | Level | Shown when | Source of the limit |
| --- | --- | --- | --- |
| Background CPU | deep | CPU time is at least 30 min and 10 % of the period, and more than twice the screen time | derived from [LibrePods issue 911](https://github.com/librepods-org/librepods/issues/911): 142 min CPU in 330 min with the screen off |
| Stuck wakelock | deep | one partial wakelock held for 60 min or more | [Android vitals, wake locks](https://developer.android.com/topic/performance/vitals/wakelock) |
| Long wakelocks | deep | partial wakelocks add up to 2 h per day or more | [Android vitals, wake locks](https://developer.android.com/topic/performance/vitals/wakelock) |
| Frequent wake-ups | deep | more than 10 wake-up alarms per hour | [Android vitals, wake-ups](https://developer.android.com/topic/performance/vitals/wakeup) |
| Wi-Fi scans in the background | deep | more than 4 scans per hour | [Android vitals, background Wi-Fi scans](https://developer.android.com/topic/performance/vitals/bg-wifi) |
| Frequent jobs | deep | 120 jobs and syncs per hour or more | [Battery Historian](https://developer.android.com/topic/performance/power/battery-historian) |
| GPS in the background | deep | GPS on for 30 min or more, and more than twice the screen time | derived by Metron |
| Mobile radio active with the screen off | deep | the radio was active for at least 50 % of the screen-off time, after at least 60 min with the screen off. Android counts the radio as a whole, so between two readings Metron takes off all the time with the screen on and adds up what is left: the radio was active at least that long | derived from a documented case |
| Long foreground service | usage | a foreground service ran for 2 h per day or more, more than twice the screen time, and it is not known to have ended | derived by Metron |
| Mobile data in the background | usage | 200 MB per day or more of mobile data in the background | derived from a documented case: 283 MB in the background |

"Derived" limits come from cases in which the drain was measured, not from a vendor rule. They are guesses with a
reason; the limit and its source are listed in every [export](export.md) next to the value.

## When no finding appears

Without deep values eight of the ten kinds are locked; the **Findings** page then says that deep values are missing. See
[Unlock deep values](grant-access.md).
