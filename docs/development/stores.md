# Publish in F-Droid and Google Play

State of 2026-12-23. What is ready, what is missing, and what only the owner can do.

**Both stores are postponed (2026-12-23).** Metron ships on GitHub releases, for Obtainium or by hand. Look again when it
has users or has been public for six months, from 2027-06-22.

| | F-Droid | Google Play |
| --- | --- | --- |
| Store texts, icon, screenshots | ready in `fastlane/metadata/android/` | the same files; the title picture is not picked |
| Privacy policy | not needed | `PRIVACY.md` ready; a link inside the app is missing |
| App changes | none known | see "Changes for Google Play" |
| Owner | a GitLab account | 25 USD, ID check, 12 testers for 14 days |
| Biggest risk | six months in public, or an exception | the permission to see all apps |

## F-Droid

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
5. Open a merge request named `New app: Metron`. Name the exception for the six months, and that Metron works without
   Shizuku.
6. Answer the questions of the packagers. Recent requests took 5 to 127 days.

## Google Play

### Owner

1. Open a [personal developer account](https://support.google.com/googleplay/android-developer/answer/6112435):
   25 USD once, ID check, a phone. Google shows your legal name, country and an e-mail address to everyone.
2. Take "bring your own key" in Play App Signing before the first open release, so that all installs share one signature.
3. Run a closed test with [at least 12 testers for 14 days in a row](https://support.google.com/googleplay/android-developer/answer/14151465),
   then apply for production.

### Changes for Google Play

- **All apps:** Google allows [QUERY_ALL_PACKAGES](https://support.google.com/googleplay/android-developer/answer/10158779)
  for file managers, browsers, antivirus and device search. A battery app is not named. The Play build likely has to do
  without it: apps without a launcher icon may then have no name.
- **Consent:** a page that says what usage access reads, right before the switch.
- **Privacy policy:** a link in the settings of the app.
- **Format:** an app bundle instead of an APK.

### Answers for the forms

| Form | Answer |
| --- | --- |
| Data safety | collects no data, shares no data |
| Ads | none |
| Health, financial features | none |
| Target audience | 18 and older |
| Content rating | utility app; no violence, no contact between users |
| Privacy policy | `https://github.com/Weegee/metron/blob/master/PRIVACY.md` |

## Outside the stores: developer verification

From January 2027 Google begins to ask for a
[verified developer](https://developer.android.com/developer-verification) behind every app, also outside Google Play. No
date for Germany is known. Unverified apps then install only through adb or a slower way with a one-day wait. This also
concerns the APKs on GitHub. Phones without Google's services, such as with GrapheneOS, are likely not affected; that is
not checked.
