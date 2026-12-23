# Publish in F-Droid

**Not submitted yet; look again from 2027-06-22**, when Metron has been public for six months. Until then it ships on
GitHub releases, for Obtainium or by hand. Google Play is not planned (2026-12-23).

Store texts, icon and screenshots are ready in `fastlane/metadata/android/`. The owner needs a GitLab account.

## What F-Droid needs

F-Droid builds Metron itself and publishes our signed APK when its own build is the same. So one signature covers GitHub
and F-Droid.

- F-Droid asks for [six months of public development](https://f-droid.org/docs/Inclusion_Policy/), unless the app is
  proven to have some users or the author has other apps there. Metron is public since 2026-12-22.
- The version code is a plain number in `gradle.properties`, because F-Droid does not run Gradle to find it.
- The APK carries neither Google's library list nor the commit, so it can be built again bit by bit.
- `tools/store/de.wg.metron.yml` is the draft of the entry. `fdroid lint` passes.

### Submit it

1. Make a release first: the entry needs a tag that has `metron.versionCode`, so 0.2.0 or later.
2. Fork [fdroiddata](https://gitlab.com/fdroid/fdroiddata) and make a branch.
3. Copy `tools/store/de.wg.metron.yml` to `metadata/` without its first line. Put in the version, the code and the full
   commit hash of the release.
4. Run `fdroid lint de.wg.metron` and `fdroid checkupdates --allow-dirty de.wg.metron`.
5. Open a merge request named `New app: Metron`. Say that Metron is public since 2026-12-22 and works without Shizuku.
6. Answer the questions of the packagers. Recent requests took 5 to 127 days.

## Developer verification by Google

From January 2027 Google begins to ask for a
[verified developer](https://developer.android.com/developer-verification) behind every app, also outside Google Play. No
date for Germany is known. Unverified apps then install only through adb or a slower way with a one-day wait. This also
concerns the APKs on GitHub. Phones without Google's services, such as with GrapheneOS, are likely not affected; that is
not checked.
