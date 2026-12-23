# Metron

Android app that shows in depth what drains the battery, in Kotlin and Jetpack Compose, package `de.wg.metron`, GPL-3.0-or-later.

- Gates: `make build`, `make test`, `make lint`; `make check` runs all; `make probe` checks data access on the connected phone. JDK 17 and `~/Android/Sdk` come from `tools/setup-android-sdk.sh`; Robolectric tests need JDK 21 or newer.
- Language: code, comments, docs and commit subjects in English. App texts only in `app/src/main/res/values*/strings.xml`: English default plus German (`values-de`); every new user-visible string goes there, and `make lint` runs `tools/check-strings.py`.
- Commit subjects: English, imperative, at most 72 characters, for example `Add checkin parser`.
- Tour: every new visible control or view brings its step in `ui/Tour.kt` (permanent id, texts in English and German, `tourTarget` at its element, test).
- Versions: Semantic Versioning in `gradle.properties` (`metron.versionName`); `metron.versionCode` = MAJOR*10000 + MINOR*100 + PATCH, change both; store changelogs in `fastlane/metadata/android/*/changelogs/CODE.txt`; tags `vX.Y.Z`.
- Never commit a real `dumpsys` output, bugreport or export from a device: it lists the owner's apps. Test dumps in `core/src/test/resources/checkin/` are invented.
- Device work on voyager (Pixel 8 Pro, GrapheneOS): only when it is unlocked. Leave `svc power stayon` as it is: the owner keeps it on (2026-12-16).
- p94-hig: parts mobile (app screens), text (script and Makefile output) and doku (README, CHANGELOG, docs/) apply.

claude-post: lokal startet es von selbst; ohne Hook-Ausgabe `claude-post start`. In der Cloud zuerst `add_repo Weegee/claude-post` und
`add_repo Weegee/claude-tools`, dann `CLAUDE_POST_DIR=<Klon von claude-post> python3 -I <Klon von claude-tools>/post/claude_post_main.py start`. Regeln: Skill claude-post.
