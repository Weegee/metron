# Debug log template for Android apps

One Kotlin file that gives an app a local debug log: JSON Lines, at most 5 files of 2 MiB and 14 days, redacted, no
permission, no library, nothing sent. It works without the internet permission and in a keyboard. Needs `minSdk` 26.

## Copy

1. Copy these two files and change nothing in them:
   - `app/src/main/java/de/wg/debuglog/DebugLog.kt`
   - `app/src/test/java/de/wg/debuglog/DebugLogTest.kt` (JUnit 4 only)
2. In the header of each copy add the one line `// Copied from Metron, commit <hash>`, with the hash of
   `git log -1 --format=%h -- app/src/main/java/de/wg/debuglog` in Metron.

A fault in either file is fixed in Metron, then copied again.

## Adapt

1. In `Application.onCreate`:
   `log = DebugLogAndroid.create(this, FIELDS)`, then `DebugLogAndroid.start(this, log)`.
2. List in `FIELDS` only fields that never hold private data: names from your code, figures, states. Everything else
   shows as `(hidden)` while redaction is on.
3. Log with fixed event names: `log.info("sync", "sync.end", "dur_ms" to ms)`, `log.error(..., error = e)`.
   `debug` lines reach the file only together with an error or a crash.
4. Add to the settings you have: two switches (`log.enabled`, `log.redact`), save, share, delete (ask first). See
   `ui/DebugLogRows.kt`. Saving uses `ActivityResultContracts.CreateDocument`; sharing needs a `FileProvider`.
   Delete the copy made for sharing after a day, and together with the log (`MetronApp.kt`).
5. With R8, add `-keepattributes SourceFile,LineNumberTable`. Names in stack traces stay renamed: build the released
   tag again and feed the trace and its `app/build/outputs/mapping/release/mapping.txt` to `retrace` of the SDK.
6. Say in the privacy policy what is recorded.

Never pass what a person typed, read or named: no text fields, clipboard, suggestions, file or app names, not even in
an allowed field. A keyboard logs no key and no word. Without redaction a secret is only removed where it can be
recognised (`password=`, `Bearer`, known token forms, user and password in a URL), so never pass one.

## Check

1. `./gradlew testDebugUnitTest --tests 'de.wg.debuglog.*'`
2. Add one test of your own settings rows, as `ui/DebugLogRowsTest.kt` does.
3. On a phone: save the log in the settings and read it.

## Cost

What a call costs the caller, best of 30 rounds on a desktop JVM (JDK 21, x86-64, 2026-12-28): `info` 290 ns, `debug`
200 ns, switched off 15 ns. Writing happens on a background thread. Not measured on a phone.
