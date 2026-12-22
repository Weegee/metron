# Metron

Metron shows in depth what drains your Android battery, including hidden background use.

## Status

Not released yet; the first version will be 0.1.0.

## Build

You need JDK 17, JDK 21 or newer for the tests, and the Android SDK in `~/Android/Sdk`.

```sh
make build
make check
```

`make build` writes `app/build/outputs/apk/debug/app-debug.apk`; `make check` builds, tests and lints in one run.
Setting up the SDK and all gates: [docs/development/building.md](docs/development/building.md).

## Licence

GPL-3.0-or-later, see [LICENSE](LICENSE).
Includes code adapted from BatStats (https://github.com/mlm-games/batstats), GPL-3.0.
