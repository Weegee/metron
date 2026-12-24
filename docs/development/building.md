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
| `make lint-workflows` | `actionlint` on `.github/workflows/` (skipped with a warning if `actionlint` is not installed) |
| `make check` | all of the above in one Gradle run, plus the workflow lint and the shrunk release build |
| `make release-smoke` | the shrunk release APK, signed with the debug key, passes `tools/check-release.sh --debug-key` |
| `make release` | the release APK, signed with `METRON_KEYSTORE`; CI runs it, see [release.md](release.md) |
| `make probe` | the data access on a connected, unlocked phone ([device-probe.md](device-probe.md)) |
| `make measure` | the CPU time of one background run on a connected phone; fails above 1500 ms with a reading; on a charger there is often none, so connect adb over Wi-Fi and unplug |
| `make measure-phone` | what a reading costs Android, cold starts and scrolling on a connected phone, see [Measure on the phone](measure-phone.md) |
| `make render` | records the screens as PNG files in `app/build/outputs/roborazzi/` |

`make` passes the job count from `claude-jobs` (or `nproc`) to Gradle; set `JOBS=4` to choose it yourself.

## Screens as images

`make render` runs the Roborazzi tests in record mode. Open the PNG files in
`app/build/outputs/roborazzi/` to check the screens light and dark.
