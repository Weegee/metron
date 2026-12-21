# Building Metron

Build Metron on Linux with `make`; every target prints what it runs.

## What you need

- JDK 17 for the build, at `/usr/lib/jvm/java-17-openjdk` (or set `JAVA_HOME`).
- JDK 21 or newer for the Robolectric tests; `make` picks the newest under `/usr/lib/jvm`, or set `METRON_TEST_JDK`.
- The Android SDK in `~/Android/Sdk` (or set `ANDROID_HOME`) with the packages in `tools/sdk-packages.txt`.

Install the SDK packages:

```sh
tools/setup-android-sdk.sh --dry-run
tools/setup-android-sdk.sh --accept-licenses
```

## Gates

| Command | Checks |
| --- | --- |
| `make build` | the debug APK builds (`app/build/outputs/apk/debug/app-debug.apk`) |
| `make test` | `:core` tests, Robolectric tests, the manifest check and the tool tests |
| `make lint` | Android lint, `shellcheck tools/*.sh` and the string check |
| `make check` | all of the above in one Gradle run, plus the shrunk release build |
| `make render` | records the screens as PNG files in `app/build/outputs/roborazzi/` |

`make` passes the job count from `claude-jobs` (or `nproc`) to Gradle; set `JOBS=4` to choose it yourself.

## Screens as images

`make render` runs the Roborazzi tests in record mode. Open the PNG files in
`app/build/outputs/roborazzi/` to check the screens light and dark.
