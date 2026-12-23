# Unlock deep values

Metron shows more the more access it has; the [README](../README.md#what-metron-shows-with-which-access) lists what
each level adds. Usage access needs only the phone. Deep values need adb from a computer once, or Shizuku on the
phone.

## Allow usage access

1. In Metron, tap the hint "Access missing" on the **Overview** page, then **Allow in Settings** under **Usage access**.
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

Metron asks for all four grants. Android 14 to 17 refuse the battery statistics without `DUMP` or
`PACKAGE_USAGE_STATS`, and the detailed part of them without `INTERACT_ACROSS_USERS`. `BATTERY_STATS` is there to read
the battery health where the phone reports one. The grants stay after restarts.

## Unlock deep values with Shizuku

1. Install Shizuku and start it; its own instructions say how.
2. In Metron, open the access sheet (the hint "Deep values missing") and tap **Connect with Shizuku**.
3. Allow the permission request.

After each restart of the phone, start Shizuku and connect again.

With Shizuku, Metron can also [change two settings of an app](findings.md#change-a-setting-from-metron), each time
only after you confirm.

## Check it

The row "Deep values missing" is gone. The **Overview** page draws the ring "Battery use" and shows the
share of each app; right after a charge it first says "Not enough battery use for shares yet". The row comes back when
a grant is missing, or when Shizuku is not connected after a restart of the phone.

## What else Metron asks for

Metron declares `QUERY_ALL_PACKAGES` to show the name and icon of every app in the list. It has no internet
permission: the values stay on the phone until you export them.

## Take it back

First take back the settings Metron changed, under **Findings › Followed**. Then revoke the grants, or uninstall
Metron:

```sh
adb shell pm revoke de.wg.metron android.permission.DUMP
adb shell pm revoke de.wg.metron android.permission.BATTERY_STATS
adb shell pm revoke de.wg.metron android.permission.PACKAGE_USAGE_STATS
adb shell pm revoke de.wg.metron android.permission.INTERACT_ACROSS_USERS
```

Usage access is switched off in Settings.
