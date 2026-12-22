# Metron

Metron shows in depth what drains your Android battery, including hidden background use. It needs Android 14 or newer.

## Install

Download `metron-VERSION.apk` from the [GitHub releases](https://github.com/Weegee/metron/releases), or add
`https://github.com/Weegee/metron` to [Obtainium](https://obtainium.imranr.dev/) to get updates.

## Unlock deep values (optional)

Without any grant Metron shows the battery history, level, current and temperature; usage access adds time and data
per app. CPU, wakelocks, wake-up alarms, jobs, modem and the share per app need four grants once, from a computer
with adb, USB debugging on and the phone connected:

```sh
adb shell pm grant de.wg.metron android.permission.DUMP
adb shell pm grant de.wg.metron android.permission.BATTERY_STATS
adb shell pm grant de.wg.metron android.permission.PACKAGE_USAGE_STATS
adb shell pm grant de.wg.metron android.permission.INTERACT_ACROSS_USERS
```

Open Metron again: the start screen now shows the share of the drain per app, and the hint "Deep values missing"
is gone. Shizuku works instead of adb, right on the phone. Details: [docs/grant-access.md](docs/grant-access.md).

## Read on

- [Unlock deep values](docs/grant-access.md): usage access, adb, Shizuku, and how to take it back.
- [Findings](docs/findings.md): each finding, its limit and the source of the limit.
- [Export](docs/export.md): report (Markdown), data (JSON) and raw data, and what they contain.
- [Developer docs](docs/development/building.md): build, architecture, release.

The app is in English and German.

## Build

You need JDK 17, JDK 21 or newer for the tests, and the Android SDK in `~/Android/Sdk`.

```sh
make build
```

`make build` writes `app/build/outputs/apk/debug/app-debug.apk`; `make check` runs all gates.
Setting up the SDK: [docs/development/building.md](docs/development/building.md).

## Licence

GPL-3.0-or-later, see [LICENSE](LICENSE).
Includes code adapted from BatStats (https://github.com/mlm-games/batstats), GPL-3.0.
