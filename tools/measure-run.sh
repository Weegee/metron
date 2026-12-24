#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Measure what one background run of Metron costs on the connected phone: end Metron's process, start the
# run as Android would, and read the CPU time of the new process and of Android's system service.
# Prints times only, never package names of other apps. Changes nothing on the phone.
set -euo pipefail

prog=${0##*/}
pkg=de.wg.metron
# 0.2.0 took 1080 and 1240 ms with a reading, 0.3.0 1260 and 1360 ms (Pixel 8 Pro, 2026-12-23): the time changes
# with the clock speed of the processor, so the limit lies about a tenth above the highest.
max=1500
# Android's system service in the seconds of the run, other work of the phone included: 3400 and 3470 ms with a reading
# (0.2.0 and 0.3.0, same phone and day). About a tenth above.
max_server=3800
usage() {
  cat <<EOF
Usage: $prog [--package NAME] [--max-ms N] [--max-server-ms N]

Measure the CPU time of one background run on the connected phone (needs adb): of Metron, and of Android for it.
Close Metron first. A run within 5 minutes of the last reading takes no new one and costs less, and so
does a run on a charger (USB too) at an unchanged level, for up to 2 hours; the output says which kind it was.
For a reading, connect adb over Wi-Fi, unplug the cable and wait 5 minutes. The first run after an update
may take twice as long: run it again. With the screen off since the last reading a run asks Android for less.

  --package NAME  the app to measure (default $pkg)
  --max-ms N      fail when Metron itself needs more than N ms with a reading (default $max, for a Pixel 8 Pro)
  --max-server-ms N
                  fail when Android's system_server needs more than N ms with a reading (default $max_server)
  -h, --help      show this help

Exit status: 0 measured, and under the limits when there was a reading,
1 over a limit or no run seen, 2 wrong usage, 3 no phone.

Example: $prog --max-ms 900
EOF
}

while [ $# -gt 0 ]; do
  case $1 in
    -h | --help) usage; exit 0 ;;
    --package | --max-ms | --max-server-ms)
      [ $# -ge 2 ] || { printf '%s: error: %s needs a value\n' "$prog" "$1" >&2; exit 2; }
      case $1 in --package) pkg=$2 ;; --max-ms) max=$2 ;; *) max_server=$2 ;; esac
      shift ;;
    *) printf '%s: error: unknown argument %s\nTry: %s --help\n' "$prog" "$1" "$prog" >&2; exit 2 ;;
  esac
  shift
done
case $pkg in *[!A-Za-z0-9._]* | "") printf '%s: error: %s is no package name\n' "$prog" "$pkg" >&2; exit 2 ;; esac
case $max in *[!0-9]* | "") printf '%s: error: --max-ms needs a whole number\n' "$prog" >&2; exit 2 ;; esac
case $max_server in *[!0-9]* | "") printf '%s: error: --max-server-ms needs a whole number\n' "$prog" >&2; exit 2 ;; esac

if ! adb get-state >/dev/null 2>&1; then
  printf '%s: error: no phone connected\nConnect it and allow USB debugging: adb devices\n' "$prog" >&2
  exit 3
fi

printf '%s: starting a background run, this takes up to 60 s\n' "$prog" >&2
# On the phone in one go, so that adb adds nothing to the times. Fields 14 to 17 of /proc/PID/stat, in 1/100 s:
# user, system, and both of the children that have ended (dumpsys). The run is over when 5 readings are the same.
# shellcheck disable=SC2016
result=$(adb shell "PKG=$pkg" '
  am kill "$PKG"; sleep 2
  if pidof "$PKG" >/dev/null; then echo open; exit; fi
  server=$(pidof system_server)
  before=$(cut -d" " -f14,15 "/proc/$server/stat")
  cmd jobscheduler run -f "$PKG" 1 >/dev/null || { echo nojob; exit; }
  last=; same=0; i=0
  while [ $i -lt 55 ] && [ $same -lt 5 ]; do
    i=$((i + 1)); sleep 1
    pid=$(pidof "$PKG") || continue
    now=$(cut -d" " -f14-17 "/proc/$pid/stat" 2>/dev/null) || continue
    if [ "$now" = "$last" ]; then same=$((same + 1)); else same=0; last=$now; fi
  done
  echo "run $last server $before $(cut -d" " -f14,15 "/proc/$server/stat") seconds $i"
' </dev/null | tr -d '\r')

case $result in
  open) printf '%s: error: Metron is open on the phone\nClose it and run %s again.\n' "$prog" "$prog" >&2; exit 1 ;;
  nojob) printf '%s: error: the phone has no background run for %s\nOpen Metron once and run %s again.\n' "$prog" "$pkg" "$prog" >&2; exit 1 ;;
esac
read -r word user system child_user child_system _ before_user before_system after_user after_system _ seconds <<<"$result" || true
if [ "$word" != run ] || [ -z "${seconds:-}" ]; then
  printf '%s: error: the run was not seen on the phone\nRun %s again.\n' "$prog" "$prog" >&2
  exit 1
fi
own=$(((user + system) * 10))
children=$(((child_user + child_system) * 10))
server=$(((after_user + after_system - before_user - before_system) * 10))
kind="with a reading"
[ "$children" -gt 0 ] || kind="without a reading"
printf 'Metron          %5d ms, %s\n' "$own" "$kind"
printf 'dumpsys         %5d ms\n' "$children"
printf 'system_server   %5d ms in %d s, other work of the phone included\n' "$server" "$seconds"
if [ "$children" -eq 0 ]; then
  printf '%s: note: the limits were not checked, the run took no reading\nConnect adb over Wi-Fi, unplug the cable, wait 5 minutes and run %s again.\n' "$prog" "$prog" >&2
fi
failed=0
if [ "$children" -gt 0 ] && [ "$own" -gt "$max" ]; then
  printf '%s: error: Metron needed more than %d ms\n' "$prog" "$max" >&2
  failed=1
fi
if [ "$children" -gt 0 ] && [ "$server" -gt "$max_server" ]; then
  printf '%s: error: system_server needed more than %d ms\nIt also works for other apps: run %s again before you look for a cause.\n' "$prog" "$max_server" "$prog" >&2
  failed=1
fi
exit "$failed"
