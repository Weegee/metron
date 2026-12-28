# Set up Metron

[Deutsch](de/grant-access.md)

After the setup, Metron shows which app drains your battery, and why. You do it once, on the phone, usually without
a computer. Each level adds to the one before:

| Level | What you see | What it costs |
| --- | --- | --- |
| **Basic values** | battery level, current, temperature | nothing |
| **Time per app** | how long each app ran and how much data it used | 1 switch |
| **Use per app** | which app takes how much battery, and why | 6 steps, once |
| **Change from Metron** | you restrict apps in the background from Metron | debugging stays on, Shizuku has to run |

<img src="images/setup/en/1_levels.jpg" alt="Page Set up with the four levels and the button Unlock use per app" width="270">

## Before you start

- You need Wi-Fi and about 10 minutes (an estimate), on the main user of the phone.
- [Shizuku](https://shizuku.rikka.app/) is a free app that passes on rights to Metron that otherwise need a computer.
- Debugging is Android's access for developers: while it is on, a computer you allow can reach into the phone.
- Some banking apps do not start while debugging is on. After the setup you may turn it off again.
- Android 17: Shizuku 13.6.0 can crash from the second start on. Then set up [with a computer](#with-a-computer). This
  also limits **Change from Metron** after a restart.

## Time per app

1. In Metron, tap the gear, then **Set up**, then **Allow usage access**.
2. Switch Metron on in the list and go back.

## Use per app, on the phone

In Metron, tap the gear, then **Set up**, then **Unlock use per app**. Each screen is one step, and steps already done
are skipped. Where Metron cannot see the result, you tap **Done, continue**.
The six steps include the access for **Time per app**, so you need not set that up first.

1. **Install Shizuku:** tap **Open the Shizuku page**, then **Google Play** (without the Play Store: **GitHub Release**
   and there the file ending in .apk). Install it and come back.

2. **Unlock developer options:** tap **Open “About phone”**, then seven times on **Build number** at the very bottom.
   Enter your PIN if Android asks, and come back.

   <img src="images/setup/en/2_options.jpg" alt="Step 2 with the note on banking apps, the row Build number and the button Open About phone" width="270">

3. **Turn on debugging:** tap **Open developer options**, turn on **USB debugging** and, with Wi-Fi connected,
   **Wireless debugging** right below. Allow it for this network and come back.

   <img src="images/setup/en/3_debugging.jpg" alt="Step 3 with the state of both switches and the button Open developer options" width="270">

4. **Pair Shizuku:** do the nine lines on this screen from top to bottom; they lead to **Pairing** in Shizuku, then to
   **Wireless debugging** and **Pair device with pairing code** in the developer options. Type the six digits into
   Shizuku's notification, send them, and tap **Paired, continue** in Metron.

   <img src="images/setup/en/4_pairing.jpg" alt="Step 4 with nine lines and an example of Shizuku's notification with the code field" width="270">

5. **Start Shizuku:** tap **Open Shizuku**, there under **Start via Wireless debugging** tap **Start**. Wait until
   **Shizuku is running** stands at the top, and come back.

6. **Unlock Metron:** tap **Unlock …**, then **Allow all the time** when Shizuku asks. Then tap **Allow for good**, so
   that the values stay without Shizuku.

   <img src="images/setup/en/5_unlock.jpg" alt="Step 6 with the button Unlock" width="270">

## Afterwards

Tap **See the use** on the page **Done**. On the **Overview** page, the list **Apps** under the ring **Battery use**
starts with the app that drains the most. Tap an app and read **What used the power**.

Shares need the phone to run on battery: they appear after at least 15 minutes off the charger, once some battery was
used.

- **May go off:** USB debugging, Wireless debugging and the developer options (on a Xiaomi with **USB debugging
  (Security settings)**), and your browser's permission to install apps. The values stay, also after a restart.
- **May be uninstalled:** Shizuku, if you do not want **Change from Metron**.
- **Stays on:** **Time per app**.
- **For Change from Metron:** tap **Set up changing from Metron** on the page **Set up**. Keep Shizuku and debugging, and
  start Shizuku again after each restart.

<img src="images/setup/en/6_done.jpg" alt="Page Done: debugging may be off again, and what restricting apps needs" width="270">

## Not working?

| If | Then |
| --- | --- |
| Android blocks the installation of Shizuku | Allow your browser to install apps when Android asks. |
| Nothing happens when you tap the build number | Tap quickly, seven times in a row. A message counts along. |
| Metron does not see the switches of steps 2 and 3 | Android does not tell apps whether they are on. Check them yourself and tap **Done, continue**. |
| **Wireless debugging** turns itself off | It needs Wi-Fi and turns off when the network changes. Turn it on again. |
| Shizuku shows no notification | Allow notifications for Shizuku, then tap **Pairing** there again. |
| Shizuku finds nothing and you use a VPN | In Android’s VPN settings, turn off **Block connections without VPN** until Shizuku runs, or use a computer. |
| Pairing fails | Each code works once. Close the window with the code and open it again. |
| Shizuku keeps searching | Turn **Wireless debugging** off and on, then tap **Start** again. |
| Shizuku asks for pairing again | In Metron, tap **Not working?**, then **Pair again**. |
| Shizuku closes by itself (Android 17) | It can crash from the second start on ([Shizuku issue 2869](https://github.com/RikkaApps/Shizuku/issues/2869)). Use a computer. |
| Shizuku stops by itself | Let it run in the background (**Not working?**, **Open Shizuku’s battery page**) and leave debugging on until the end. |
| Shizuku does not ask, or unlocking fails | Tap **Start** in Shizuku, then **Unlock …** again. If it does not start, turn **Wireless debugging** off and on. |
| Shizuku did not allow Metron | Open Shizuku and allow Metron under the authorised apps. |
| You have a Samsung | In step 2, tap **Software information**, then seven times on **Build number**. |
| You have a Xiaomi | In step 2, tap **OS version** (older: **MIUI version**). In step 3, also turn on **USB debugging (Security settings)**; a Xiaomi account may be needed. |
| You cannot type into the notification (Xiaomi) | Set the notification style to **Android** in the settings. |
| You have an OPPO or OnePlus | Turn off **Permission monitoring** in the developer options if it is there. |

## With a computer

In Metron, tap the gear, then **Set up**, then **Use a computer instead**.

1. On the phone, turn on the developer options and **USB debugging**; **Show me how** leads there.
2. On the computer, download the [SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools) for
   your system and unpack them.
3. Open the unpacked folder `platform-tools`. In Windows, type `cmd` into the address bar and press Enter; on a Mac or
   Linux, open a terminal in it.
4. Connect the phone by cable and confirm **Allow USB debugging?** on the phone.
5. Paste these four lines and press Enter. **Send** and **Copy** in Metron bring them to the computer.

   ```sh
   adb shell pm grant de.wg.metron android.permission.DUMP
   adb shell pm grant de.wg.metron android.permission.BATTERY_STATS
   adb shell pm grant de.wg.metron android.permission.PACKAGE_USAGE_STATS
   adb shell pm grant de.wg.metron android.permission.INTERACT_ACROSS_USERS
   ```

6. Come back to Metron. It checks it itself.

| If | Then |
| --- | --- |
| `adb` is not found | On a Mac or Linux, write `./adb` instead of `adb`; in PowerShell `.\adb`. |
| Windows does not see the phone | Install the [driver of the maker](https://developer.android.com/studio/run/oem-usb). |
| A Samsung blocks the commands | Turn off **Auto Blocker** in the settings while you do this. |

To change apps from Metron, Shizuku can also be started from the computer: in Shizuku, tap **View command** and paste
that line into the same terminal.

## Take it back

First take back the settings Metron changed, under **Findings › Followed**. Then uninstall Metron, or revoke the
rights from a computer:

```sh
adb shell pm revoke de.wg.metron android.permission.DUMP
adb shell pm revoke de.wg.metron android.permission.BATTERY_STATS
adb shell pm revoke de.wg.metron android.permission.PACKAGE_USAGE_STATS
adb shell pm revoke de.wg.metron android.permission.INTERACT_ACROSS_USERS
```

Usage access is switched off in Android's settings.

Metron declares `QUERY_ALL_PACKAGES` to show the name and icon of every app in the list. It has no internet
permission: the values stay on the phone until you export them. In step 4 it shows the steps as a notification, which
goes away after the step, at the latest after 15 minutes.
