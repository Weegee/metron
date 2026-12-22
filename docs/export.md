# Export a report

Metron exports what it shows, in three formats. Tap the **Export** icon in the top bar of the start screen, pick a format and choose where
to send it. The file goes through the Android share sheet; Metron has no network access and uploads nothing.

**The export contains the names of your apps.** Read it before you send it to someone.

| Format | Contains | Use it for |
| --- | --- | --- |
| **Report (Markdown)** | findings, apps with share, screen, background, CPU, wakelocks, wake-ups and mobile data, system parts, battery and access level | reading, or pasting into a message or issue |
| **Data (JSON)** | the same values as numbers (schema 1), plus the battery level curve | scripts and other tools |
| **Raw data (batterystats)** | the last `dumpsys batterystats --checkin` text, without account names | your own analysis; needs deep values |

## Details

- The period is the one the export sheet shows, with date and time.
- Shares are of what the battery gave out, time on the charger not counted; what Android names no cause for is
  "Not attributed". The report says when an older Android version does not allow this.
- JSON names the source in `powerSource` (`USAGE` or `CHECKIN`) and lists the `components` of each app.
- The JSON field names are English; missing values are `null` and never left out. Later versions only add fields.
- Without deep values the app values that need them read "n/a (needs adb or Shizuku)", and **Raw data** shows "Needs deep values"
  instead of a button. See [Unlock deep values](grant-access.md).
- Some Android 14 versions put the account name, often an e-mail address, into the names of syncs. Metron cuts it out before
  it keeps the raw text.
- Metron deletes the raw text when it loses the access to deep values, and after 10 days without a new one.
- Files are named `metron-YYYY-MM-DD-HHMM` plus `.md`, `.json` or `-checkin.txt`. Metron keeps only the newest one
  in its cache.
