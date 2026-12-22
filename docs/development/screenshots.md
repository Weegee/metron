# Screenshots

The README shows the screenshots from `fastlane/metadata/android/en-US/images/phoneScreenshots/`, the folder
F-Droid and IzzyOnDroid read. They come from an emulator, never from a real phone: Metron lists the owner's apps.

| File | Shows | Access level |
| --- | --- | --- |
| `1_start.jpg` | Overview page: ring and app list with the share per app | Deep values |
| `2_app.jpg` | Detail of one app | Deep values |
| `3_timeline.jpg` | History page with a picked section | Deep values |
| `4_access.jpg` | Access sheet: Basic values, Usage access, Deep values | Usage access |
| `5_basic.jpg` | Overview page with the locked hints | Basic values |

## Take them again

The emulator uses the Pixel 8 Pro profile, at most 2 GB of RAM and the Android 17 image
`system-images;android-37.0;default;x86_64`. Pass `-s emulator-5554` to every adb command, so that a connected
phone is never touched.

1. Install `emulator` and the image with `sdkmanager`, create the AVD, then start it with
   `emulator -avd NAME -no-window -gpu host -no-audio -no-snapshot`. Wait for `sys.boot_completed`.
2. Build and install the app: `make build`, then `adb -s emulator-5554 install -r app/build/outputs/apk/debug/app-debug.apk`.
3. Grant deep values as in [Unlock deep values](../grant-access.md), and
   `adb -s emulator-5554 shell appops set de.wg.metron GET_USAGE_STATS allow`.
4. Make the battery look used: `adb -s emulator-5554 shell dumpsys battery unplug`, then
   `adb -s emulator-5554 emu power ac off`. Reset the statistics with `dumpsys batterystats --reset`.
5. For about 25 minutes, open the apps that come with the image (Settings, Camera, Clock, Calendar, Messaging)
   and swipe in them. Every 5 minutes lower the level with `adb -s emulator-5554 emu power capacity N` (88, 81, 74,
   67) and force a snapshot with `adb -s emulator-5554 shell cmd jobscheduler run -f -n androidx.work.systemjobscheduler de.wg.metron JOBID`.
   Metron skips a snapshot less than 5 minutes after the last one. Find JOBID with `dumpsys jobscheduler de.wg.metron`; it changes after a force-stop.
6. Turn on the clean status bar: `settings put global sysui_demo_allowed 1`, then the `com.android.systemui.demo`
   broadcasts `enter`, `clock -e hhmm 0826` (a time that matches the timeline), `battery -e level 67`,
   `network -e mobile hide` and `network -e wifi show -e level 4 -e fully true`. Navigation is by gesture.
7. Take screens 1 to 3 with `adb -s emulator-5554 exec-out screencap -p > OUT.png`. Screen 3: open the History page and drag across the timeline.
8. For screen 4, revoke `DUMP`, `BATTERY_STATS` and `INTERACT_ACROSS_USERS` with `pm revoke`, open Metron again
   (it takes a new snapshot when the access changed) and tap the hint "Deep values missing". For screen 5, also run
   `appops set de.wg.metron GET_USAGE_STATS deny` and open Metron again.
9. Scale to 1080 px wide and save as JPEG, for example with
   `magick IN.png -resize 1080x -strip -sampling-factor 4:4:4 -quality 90 OUT.jpg`.

Check each image: no text cut off, no real app names. The emulator's power profile is tiny, so the percentages
per hour are far higher than on a phone; do not quote them.
