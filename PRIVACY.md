# Privacy policy

This is the privacy policy of the Android app Metron (`de.wg.metron`). Last changed: 2026-12-28.

**Metron collects no data and sends none. Everything it reads stays on your phone.**

Metron has no internet permission, so it cannot reach a server. It has no account, no ads, no analytics and no
crash reports.

## What Metron reads, and why

| What | Why | When |
| --- | --- | --- |
| Battery level, temperature, charge cycles, capacity | battery curve and battery health | always |
| Names and icons of installed apps | to name the apps that use the battery | always |
| Time on screen, services and data per app | use per app | only after you allow usage access |
| Settings of the phone: always-on display, refresh rate, brightness, dark theme, screen timeout, Wi-Fi and Bluetooth scanning | tips and what changing them saved | always |
| Which apps have a role on the phone (phone, SMS, home screen, keyboard, alarm clock, device administrator, accessibility service, notification access, VPN, delivering messages) and whether an app is exempt from battery optimisation | apps that must keep running get no recommendation; one rule names exempt apps | always, not stored |
| Android's battery statistics | share of the battery use per app, time with weak reception | only after you unlock them with adb or Shizuku |

## Debug log

Metron records what it does, so that errors can be found: starts, background runs, how long the statistics took to
read, failures, and how an earlier run ended. It stays on the phone, takes at most 10 MB and keeps nothing longer
than 14 days. It names no app. The copy made for sharing is deleted a day later, when Metron next starts or runs in
the background.

In the settings you can turn it off, save, share or delete it. **Hide private data** is on from the start: error
messages are left out and private details are replaced. With it off, error messages are written as they are and may
name apps or files; turning it on again deletes the log. Passwords and keys are removed either way.

## Where it is kept

In Metron's own storage on the phone, which other apps cannot read. Values per day and app stay for two years unless
you choose otherwise. Metron takes no part in Android's backup. How long
each value is kept: [Export, How long Metron keeps values](docs/export.md#how-long-metron-keeps-values).

To delete everything, uninstall Metron or clear its storage in Android's settings.

## What Metron changes

With Shizuku and after you confirm, Metron gives itself the rights to read Android's battery statistics. They stay
until you uninstall it.

Only with Shizuku, and only after you confirm: whether an app may use the battery and data in the background. The list
of these changes stays on the phone.

## Notifications

Only while you pair Shizuku, and only if you allow it: one notification with the three steps. It names no app and no
value, and disappears after 15 minutes at the latest.

## When data leaves the phone

Only in these cases, and only when you tap:

- You export a report and share it. It contains the names of your apps. The app you share it with then handles it by its
  own rules.
- You save or share the debug log. It goes where you put it.
- You tap **Search in browser** to find the capacity of your battery when new. Your browser then opens a search at
  DuckDuckGo with the maker and model of your phone.
- You tap the link of a source in a tip. Your browser then opens that page.

## Questions

Open an [issue](https://github.com/Weegee/metron/issues) on GitHub. Issues are public, so leave out private details.
