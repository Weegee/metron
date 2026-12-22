# Device probe

`make probe` checks on the connected phone which data sources Metron reaches after the adb grants. It prints
numbers only, never package names, and deletes the dump it reads at the end.

## Result on 2026-12-22

Phone: Pixel 8 Pro with GrapheneOS, build `2026121601` (`adb shell getprop ro.build.display.id`), no root,
no Shizuku.

```text
probe: PASS grants: DUMP=granted BATTERY_STATS=granted PACKAGE_USAGE_STATS=granted INTERACT_ACROSS_USERS=granted
probe: PASS battery: current_ua=-10937 charge_counter_uah=3670000 capacity=80 cycles=582
probe: PASS dumpsys: lines=2305 chars=144127 ms=917
probe: PASS parse: version=36 uids=139 packages=140 dropped=0 blocks=1
probe: PASS usage: apps=160
probe: PASS network: buckets=60
probe: SKIP shizuku: not installed
probe: PASS live-parse: the parser reads the phone's dump
probe: 7 PASS, 0 FAIL, 1 SKIP
```

- The dump from the app process took 917 ms; the parser dropped 0 of 2305 lines.
- `dumpsys batterystats --checkin` needs a fourth grant, `INTERACT_ACROSS_USERS`. With only DUMP, BATTERY_STATS and
  PACKAGE_USAGE_STATS the first probe failed with
  `Security exception: MATCH_ANY_USER flag requires INTERACT_ACROSS_USERS permission: UID 10279 requires android.permission.INTERACT_ACROSS_USERS_FULL or android.permission.INTERACT_ACROSS_USERS to access user 0.`
  BatStats grants the same permission. Metron declares it in the manifest, and the grant commands are:

  ```sh
  adb shell pm grant de.wg.metron android.permission.DUMP
  adb shell pm grant de.wg.metron android.permission.BATTERY_STATS
  adb shell pm grant de.wg.metron android.permission.PACKAGE_USAGE_STATS
  adb shell pm grant de.wg.metron android.permission.INTERACT_ACROSS_USERS
  ```

## Line types in the real dump

Counts from one dump of the phone (types only, no names):

```text
apk=256 awl=71 br=1 bt=1 cpu=120 csd=3 ctr=1 dc=1 dcc=1 dct=1 dsd=3 fg=23 fgs=10 gcf=1 gmcd=1 gn=1 gwfcd=1
gwfl=1 jb=65 jbc=65 jbd=2 kwl=186 m=1 nt=32 pr=433 pwi=132 pws=1 rpm=255 sgc=1 sgt=1 sr=26 sst=1 st=99 sy=8 ua=2
uid=141 vers=1 vib=3 wfcd=28 wfl=4 wl=272 wmct=1 wr=20 wsc=1 wsgc=1 wsgt=1 wssc=1 wsst=1 wst=1 wua=22
```

Every type the parser uses has the field count of `docs/development/checkin-format.md`: `bt` 12, `m` 21, `dc` 10,
`pws` 4, `pwi` 5, `nt` 22, `wfl` 10, `awl` 2, `wl` 25 (groups `f,p,bp,w`), `jb` and `sy` 5, `sr` 6, `st` 7, `cpu` 3,
`pr` 7, `wua` 2, `kwl` 5, `wr` 3, `gn` 10.

Differences found and fixed:

- `pwi` lines of UID 0 repeat the label `???` four times; the parser now adds repeated labels up instead of keeping
  only the last one.
- UID 0 also has a `pwi` line with the label `uid` (the root UID); it lands in `uids[0]`.

Seen but not explained: the first dump of the day from the shell had 3858 lines and more types (`cam`, `gble`), the
next ones about 2300. AOSP prints a saved checkin file once and deletes it afterwards. An emulator with Android 16
showed the same: after a new start of the statistics on unplugging, the first `--checkin` had the old ones. Metron therefore reads
again when the age of the statistics has not grown by the time since its last reading, or when the phone may have been
unplugged since. If the two texts do not follow each other either, the third is the current one.

## Run it

```sh
make probe
```

The phone must be connected and unlocked. Exit status 3 means no phone or a locked phone: the result is BLOCKED,
not PASS. Remove the probe from the phone with `adb uninstall de.wg.metron.test`.
