# Export a report

Metron exports its report in three formats. Tap the **Export** icon on the **History** page or **Export** in the settings (gear), pick a format and choose where
to send it. The file goes through the Android share sheet; Metron has no network access and uploads nothing.

**The export contains the names of your apps.** Read it before you send it to someone.

| Format | Contains | Use it for |
| --- | --- | --- |
| **Report (Markdown)** | findings, apps with share, screen, background, processor time, time the phone was kept active, scheduled wake-ups and mobile data, system parts, charge cycles, temperature, capacity and access level | reading, or pasting into a message or issue |
| **Data (JSON)** | findings, apps, system parts and access level as numbers (schema 1), and the battery level curve; no cycles, temperature or capacity | scripts and other tools |
| **Raw data (batterystats)** | the last `dumpsys batterystats --checkin` text, without account names | your own analysis; needs **Use per app** |

## Details

- The period is the one the export sheet shows, with date and time.
- Shares are of what the battery gave out, time on the charger not counted. "Not assigned by Android" is that minus everything
  Android estimates per app and part; it stands last, and the report shows the sum in mAh below the system parts. Where Android does not say what the battery gave out (Android 14 and 15), shares
  are of all the use Android estimated on battery. Rarely Android 16 or 17 leaves out its values on battery; then
  shares are of its estimates too, and time on the charger may count.
- JSON names the source in `powerSource` (`USAGE` or `CHECKIN`) and lists the `components` of each app.
  `sharesPending` is true while there is too little time on battery for shares, `noCpu` when Android estimated no
  charge for the processor, so that the shares lack it.
- The JSON field names are English; missing values are `null` and never left out. Later versions only add fields.
- Without deep values (**Use per app** in the app) the app values that need them read "n/a (needs adb or Shizuku)", and **Raw data** shows "Needs more access"
  instead of a button. See [Set up Metron](grant-access.md#use-per-app-on-the-phone).
- Some Android 14 versions put the account name, often an e-mail address, into the names of syncs. Metron cuts it out before
  it keeps the raw text.
- Files are named `metron-YYYY-MM-DD-HHMM` plus `.md`, `.json` or `-checkin.txt`. Metron keeps only the newest one
  in its cache.

## How long Metron keeps values

| What | Kept |
| --- | --- |
| History: battery readings and app values | 10 days |
| Daily values of the phone and of each app | 2 years, or as long as you choose under **Keep daily values** in the settings |
| What you did with recommendations | until you delete Metron's storage |
| Tips: since when a setting is as a tip suggests, the final result, how each was last seen, and the tips you called fine | until you delete Metron's storage |
| Last starts and ends of foreground services, so that Android is not asked for them again | a week before the current period; gone when usage access is taken back |
| Which steps of the tour you have seen | until you delete Metron's storage |
| Capacity measurements from charging | the newest 20 |
| Names and icons of apps, also removed ones | 60 days after Metron last saw them |
| Raw text | until the access to deep values is lost, or 10 days pass without a new one |
| Exported file in the cache | until the next export; raw data at most as long as the raw text |
