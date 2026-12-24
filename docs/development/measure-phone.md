# Measure on the phone

`tools/measure-phone.py` answers what a computer cannot: what a reading costs Android, how often the background run
really comes, and how fast Metron opens and scrolls. It prints numbers only. It installs, clears and uninstalls
nothing and changes no setting. It ends Metron's process before each cold start; the background run stays scheduled.

## Measure

1. Leave the phone off the charger for at least 6 hours, then connect it by USB and unlock it.
2. See what would be sent, without a phone if you like: `tools/measure-phone.py --dry-run`
3. Measure, about 15 minutes, and leave the phone alone meanwhile: `tools/measure-phone.py --json result.json`
4. Wait 5 minutes with Metron closed and run `make measure`. Repeat this step until it says "with a reading".

The script swipes only while Metron is in front, and stops when another app comes forward. It does not start on a
locked or warm phone.

## What the numbers decide

| Part | Question | Measured | Limit | Above it |
| --- | --- | --- | --- | --- |
| `jobs` | How many background runs does Doze leave? | once, since the last charge | 1.0 per hour on battery | together with `dumps`: read less often |
| `dumps` | What do `--checkin` and `--usage` cost Android? | 10 rounds of 10 s: idle, each alone, both; medians | 1000 ms in `system_server` for both | together with `jobs`: read less often |
| `start` | How long until the first frame? | 10 cold starts, median | 700 ms | look at the start with a trace; `compiled: verify` means the baseline profile is not used |
| `scroll` | Does the list on the page History keep up? | 5 rounds of 6 swipes, median without the first | 5 % late frames | look at the rows of the list with a trace |

- **Read less often** only when `jobs` and `dumps` are both above their limits. One alone saves too little.
- **Usage events and the app list**: take `system_server` from `make measure` with a reading, less that of a run
  without one, less `dumps`. Above 500 ms, ask Android only for the events since the last run.
- **Energy**: `dumps` adds up all power rails when the phone lets the shell read them. The value includes whatever else
  the phone did in those seconds, so read it only beside the idle rounds, never as Metron's use per day.

The limits are choices for a Pixel 8 Pro, not measured values. No run on a phone has been made yet.

## Side effect

After a charge Android keeps the old statistics and prints them to whoever asks for `--checkin` first. When the script is
that one, Metron no longer sees them. It does not need them: it reads again until it has the current ones.
