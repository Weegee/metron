# Screenshots

The README shows the pictures from `fastlane/metadata/android/en-US/images/phoneScreenshots/`, the folder F-Droid and
IzzyOnDroid read. They are drawn from the invented data of the tests, never taken on a phone: Metron lists the owner's
apps.

| File | Shows |
| --- | --- |
| `1_overview.jpg` | Overview with deep values: ring and apps |
| `2_history.jpg` | History with a picked section |
| `3_findings.jpg` | Findings with recommendations for today, 7 days and 4 weeks, and what was followed |
| `4_battery.jpg` | Battery with health and capacity |
| `5_app.jpg` | Detail of one app |

The pictures of the [setup guide](../grant-access.md) are in `docs/images/setup/en/` and `de/`, drawn by `SetupScreenshotTest.kt`.

## Take them again

1. Run `make screenshots`. It needs ImageMagick 7 and takes about a minute.
2. Look at each picture: no text cut off, no name of an app that exists.

The screens and names are in `app/src/test/java/de/wg/metron/ui/StoreScreenshotTest.kt`, the data in `UiFixtures.kt`.
