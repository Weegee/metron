#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Device probe: install Metron and its probe test on the connected phone, grant the four
# permissions with adb and report which data sources the app reaches. Prints numbers only,
# never package names; the dump used for the parser check is deleted at the end.
set -euo pipefail

prog=${0##*/}
here=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$here/.." && pwd)
pkg=de.wg.metron
runner=de.wg.metron.test/androidx.test.runner.AndroidJUnitRunner

usage() {
  cat <<EOF2
Usage: $prog [run]

Check data access of Metron on the connected phone (needs adb and an unlocked phone).
Installs the debug app and the probe test, grants DUMP, BATTERY_STATS,
PACKAGE_USAGE_STATS and INTERACT_ACROSS_USERS with adb, runs the probe and checks the parser against the
phone's checkin dump. Set ANDROID_SERIAL to pick one of several phones.

Exit status: 0 all needed checks passed, 1 dumpsys or parse failed,
2 wrong usage, 3 no phone or the phone is locked.

Example:
  $prog
EOF2
}

case ${1:-run} in
  -h | --help) usage; exit 0 ;;
  run) ;;
  *) printf '%s: error: unknown argument %s\nTry: %s --help\n' "$prog" "$1" "$prog" >&2; exit 2 ;;
esac

if ! adb get-state >/dev/null 2>&1; then
  echo "probe: BLOCKED device: no phone connected"
  exit 3
fi
if grep -q 'isKeyguardShowing=true' < <(adb shell dumpsys window </dev/null); then
  echo "probe: BLOCKED device: phone is locked; unlock it and run make probe again"
  exit 3
fi

tmp=$(mktemp -d "${TMPDIR:-$HOME/Temp}/metron-probe.XXXXXX")
# Keep the screen on while plugged in, unless something else already set it: then leave it as it is.
stayon_before=$(adb shell settings get global stay_on_while_plugged_in </dev/null | tr -d '\r')
cleanup() {
  rm -rf "$tmp"
  if [ "$stayon_before" = 0 ]; then adb shell svc power stayon false </dev/null >/dev/null 2>&1 || true; fi
}
trap cleanup EXIT
if [ "$stayon_before" = 0 ]; then adb shell svc power stayon usb </dev/null; fi

echo "$prog: installing the app and the probe test" >&2
(cd "$root" && ./gradlew --console=plain -q :app:installDebug :app:installDebugAndroidTest </dev/null >&2)
for permission in DUMP BATTERY_STATS PACKAGE_USAGE_STATS INTERACT_ACROSS_USERS; do
  adb shell pm grant "$pkg" "android.permission.$permission" </dev/null
done

echo "$prog: running the probe" >&2
results=$(adb shell am instrument -w -e class de.wg.metron.ProbeTest "$runner" </dev/null |
  tr -d '\r' | sed -n 's/^.*\(probe: [A-Z]* [a-z]*: .*\)$/\1/p')

echo "$prog: checking the parser against the phone's dump" >&2
adb shell dumpsys batterystats --checkin </dev/null >"$tmp/checkin.txt"
if (cd "$root" && ./gradlew --console=plain -q :core:test --tests '*LiveDumpTest*' --rerun \
  -Dmetron.liveDump="$tmp/checkin.txt" </dev/null >"$tmp/live.log" 2>&1); then
  live="probe: PASS live-parse: the parser reads the phone's dump"
else
  live="probe: FAIL live-parse: see the test report in core/build/reports/tests/test/"
fi
lines=$(wc -l <"$tmp/checkin.txt")
types=$(cut -d, -f4 "$tmp/checkin.txt" | sort | uniq -c | awk '{printf "%s=%s ", $2, $1}')
printf '%s\n%s\n' "$results" "$live"
echo "$prog: dump lines=$lines types: $types" >&2

count() { printf '%s\n' "$results" "$live" | grep -c "^probe: $1 " || true; }
printf 'probe: %s PASS, %s FAIL, %s SKIP\n' "$(count PASS)" "$(count FAIL)" "$(count SKIP)"
if grep -qE '^probe: FAIL (dumpsys|parse|live-parse):' <<<"$results"$'\n'"$live" || [ -z "$results" ]; then
  exit 1
fi
