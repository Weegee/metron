# Unlock deep values

Metron shows more the more access it has. Without a grant it shows battery level, current and temperature. Deep
values (CPU, wakelocks, wake-up alarms, jobs, mobile radio and the share of each app) need one of two ways: adb
from a computer, or Shizuku on the phone.

| Level | What you get | How |
| --- | --- | --- |
| Basic values | battery level, current, temperature, history | nothing to do |
| Usage access | time on screen and data per app | **Allow in Settings** on the access sheet |
| Deep values | CPU, wakelocks, wake-up alarms, jobs, modem, share per app, findings | adb or Shizuku |

## Allow usage access

1. In Metron, tap the hint "Access missing" on the start screen, then **Allow in Settings** under **Usage access**.
2. Switch Metron on in the list and go back.

## Unlock deep values with adb

You need: USB debugging on in the developer options, the phone connected by USB, adb on the computer. Metron
shows the same commands on its access sheet under **With adb from a computer**; **Copy** puts them on the clipboard.

1. Install Metron and open it once.
2. Connect the phone and confirm the USB debugging prompt on the phone.
3. Run on the computer:

   ```sh
   adb shell pm grant de.wg.metron android.permission.DUMP
   adb shell pm grant de.wg.metron android.permission.BATTERY_STATS
   adb shell pm grant de.wg.metron android.permission.PACKAGE_USAGE_STATS
   adb shell pm grant de.wg.metron android.permission.INTERACT_ACROSS_USERS
   ```

4. Open Metron again. It checks the access when you come back.

All four grants are needed: without `INTERACT_ACROSS_USERS` Android refuses the dump with a security exception.
The grants stay after restarts.

## Unlock deep values with Shizuku

1. Install Shizuku and start it; its own instructions say how.
2. In Metron, open the access sheet (the hint "Deep values missing") and tap **Connect with Shizuku**.
3. Allow the permission request.

After each restart of the phone, start Shizuku and connect again.

## Check it

The list "Since the last charge" on the start screen shows the share per app (caption: "Value on the right: share
of the drain"), and the row "Deep values missing" is gone. The row comes back when a grant is missing, or when
Shizuku is not connected after a restart of the phone.

## What else Metron asks for

Metron declares `QUERY_ALL_PACKAGES` to show the name and icon of every app in the list. It has no internet
permission: the values stay on the phone until you export them.

## Take it back

Revoke the grants, or uninstall Metron:

```sh
adb shell pm revoke de.wg.metron android.permission.DUMP
adb shell pm revoke de.wg.metron android.permission.BATTERY_STATS
adb shell pm revoke de.wg.metron android.permission.PACKAGE_USAGE_STATS
adb shell pm revoke de.wg.metron android.permission.INTERACT_ACROSS_USERS
```

Usage access is switched off in Settings.
