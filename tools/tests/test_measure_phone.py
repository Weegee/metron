# SPDX-License-Identifier: GPL-3.0-or-later
"""The measurement on the phone against an invented one: adb is replaced by a script that answers from its arguments."""
import importlib.util
import json
import os
import subprocess
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).resolve().parent.parent / "measure-phone.py"
_spec = importlib.util.spec_from_file_location("measure_phone", SCRIPT)
measure = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(measure)

RAILS = """
============= PowerStats HAL 2.0 energy meter ==============
                           Channel    Cumulative Energy
                       VSYS_MODEM        %d.00 mWs
                     S2M_VDD_CPU          10.50 mWs
========== End of PowerStats HAL 2.0 energy meter ==========
  some_entity 5.00 mWs
"""

# Each dump adds to the counters, kept in a file beside the script; COUNT is what one costs system_server, in 1/100 s.
ADB = r"""#!/bin/sh
d=$(dirname "$0")
echo "$*" >> "$d/log"
[ "$1" = get-state ] && exit "${OFFLINE:-0}"
n=$(cat "$d/count" 2>/dev/null || echo 0)
case $2 in
  "pm path"*) echo package:/data/app/base.apk ;;
  *isKeyguardShowing) echo "isKeyguardShowing=${LOCKED:-false}" ;;
  *thermalservice*) echo "Thermal Status: ${HEAT:-0}" ;;
  *mCurrentFocus) echo "  mCurrentFocus=Window{1 u0 ${FOCUS:-de.wg.metron}/de.wg.metron.MainActivity}" ;;
  "wm size") echo "Physical size: 1008x2244" ;;
  "uiautomator dump"*) echo '<?xml version="1.0"?><hierarchy rotation="0"><node text="Verlauf" package="de.wg.metron" bounds="[0,100][400,200]"><node text="Verlauf" package="de.wg.metron" bounds="[252,2000][504,2100]"/></node></hierarchy>UI hierchary dumped to: /dev/tty' ;;
  "cut -d"*) echo "$n 0"; echo "cpu  $((n * 2)) 0 0 9999 5 0 0 0 0 0" ;;
  "am start"*) echo "LaunchState: COLD"; echo "TotalTime: ${START:-500}" ;;
  "dumpsys package"*) echo "      arm64: [status=speed-profile] [reason=install]" ;;
  *gfxinfo*reset*) ;;
  *gfxinfo*) printf 'Total frames rendered: 200\nJanky frames: %s (1.00%%)\n50th percentile: 5ms\n90th percentile: 7ms\n99th percentile: 12ms\n' "${JANKY:-2}" ;;
  *meminfo*) echo "           TOTAL PSS:   150000            TOTAL RSS:   200000" ;;
  *IPowerStats*) [ -n "$NORAILS" ] || cat "$d/rails" ;;
  *"--charged"*) printf '  Time on battery: 1d 0h 0m 0s 0ms (90%%) realtime, 2h 0m 0s 0ms (9%%) uptime\n    Job de.wg.metron/.work.SnapshotJob: 1m 12s 0ms realtime (%s times), 1m 0s 0ms background (9 times)\n' "${JOBS:-20}" ;;
  *--checkin*--usage*) echo $((n + 2 * ${COUNT:-40})) > "$d/count" ;;
  *--checkin*|*--usage*) echo $((n + ${COUNT:-40})) > "$d/count" ;;
esac
"""


class ReadingTest(unittest.TestCase):
    def test_times_of_the_processor(self):
        self.assertEqual(measure.cpu_ms("100 50\ncpu  10 1 9 5000 7 2 3 0 0 0\n"), (1500, 250))
        for text in ("", "100 50", "cut: no such file\ncpu 1 2 3 4 5 6 7", "a b\ncpu 1 2 3 4 5 6 7"):
            self.assertIsNone(measure.cpu_ms(text), text)

    def test_only_the_energy_meter_counts(self):
        self.assertEqual(measure.rails_mws(RAILS % 7), {"VSYS_MODEM": 7.0, "S2M_VDD_CPU": 10.5})
        self.assertEqual(measure.rails_mws("Can't find service"), {})

    def test_a_warm_start_is_no_cold_one(self):
        self.assertEqual(measure.total_time("Status: ok\nLaunchState: COLD\nTotalTime: 431\nWaitTime: 433"), 431)
        self.assertIsNone(measure.total_time("Status: ok\nLaunchState: WARM\nTotalTime: 90"))

    def test_spans(self):
        self.assertAlmostEqual(measure.span_s("1d 2h 3m 4s 500ms "), 93784.5)
        self.assertEqual(measure.span_s("0ms"), 0)

    def test_no_run_since_the_charge(self):
        self.assertIsNone(measure.own_jobs("  Time on battery: 1h 0m 0s 0ms (90%) realtime"))

    def test_the_text_of_another_app_is_no_tab(self):
        self.assertIsNone(measure.tab_centre('<node text="Verlauf" package="org.example.other" bounds="[0,0][2,2]"/>'))


class RunTest(unittest.TestCase):
    def run_with(self, *args, **phone):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.folder = Path(folder.name)
        adb = self.folder / "adb"
        adb.write_text(ADB)
        adb.chmod(0o755)
        (self.folder / "rails").write_text(RAILS % 7)
        env = dict(os.environ, PATH=f"{folder.name}:{os.environ['PATH']}", **phone)
        return subprocess.run([SCRIPT, "--pause", "0", "--repeat", "3", *args], env=env, capture_output=True, text=True,
                              stdin=subprocess.DEVNULL, check=False)

    def log(self):
        path = self.folder / "log"
        return path.read_text() if path.exists() else ""

    def test_all_within_the_limits(self):
        with tempfile.TemporaryDirectory() as folder:
            result = Path(folder, "result.json")
            done = self.run_with("--json", str(result))
            numbers = json.loads(result.read_text())
        self.assertEqual(done.returncode, 0, done.stdout + done.stderr)
        self.assertEqual([line.split()[:2] for line in done.stdout.splitlines()],
                         [["PASS", "jobs"], ["PASS", "dumps"], ["PASS", "start"], ["PASS", "scroll"]])
        self.assertIn("0.8 background runs per hour", done.stdout)
        self.assertIn("system_server 800 ms and the phone 1600 ms, 0 mWs", done.stdout)
        self.assertIn("speed-profile", done.stdout)
        self.assertEqual(numbers["dumps"]["net"]["checkin"]["server_ms"], 400)
        self.assertIn("input tap 378 2050", self.log())

    def test_each_limit(self):
        for part, phone in (("jobs", {"JOBS": "40"}), ("dumps", {"COUNT": "60"}), ("start", {"START": "900"}), ("scroll", {"JANKY": "30"})):
            done = self.run_with(part, **phone)
            self.assertEqual(done.returncode, 1, part)
            self.assertTrue(done.stdout.startswith("FAIL"), done.stdout)

    def test_what_stops_it(self):
        for phone in ({"OFFLINE": "1"}, {"LOCKED": "true"}, {"HEAT": "2"}):
            done = self.run_with(**phone)
            self.assertEqual(done.returncode, 3, phone)
            self.assertIn("error:", done.stderr)
            self.assertNotIn("input", self.log())
        self.assertEqual(self.run_with("nonsense").returncode, 2)
        self.assertEqual(self.run_with("--repeat", "1").returncode, 2)

    def test_nothing_is_swiped_in_another_app(self):
        done = self.run_with("scroll", FOCUS="org.example.chat")
        self.assertIn("SKIP", done.stdout)
        self.assertNotIn("input swipe", self.log())
        self.assertNotIn("input tap", self.log())

    def test_without_power_rails(self):
        self.assertIn("no power rails to read", self.run_with("dumps", NORAILS="1").stdout)

    def test_a_dry_run_sends_nothing(self):
        done = self.run_with("--dry-run")
        self.assertEqual(done.returncode, 0, done.stderr)
        self.assertEqual(self.log(), "")
        self.assertIn("adb shell am start -W -n de.wg.metron/.MainActivity", done.stdout)

    def test_never_harms_the_app(self):
        text = self.run_with("--dry-run").stdout
        for word in ("install", "pm clear", "force-stop", "screencap", "settings put", "battery unplug", "battery reset"):
            self.assertNotIn(word, text)


if __name__ == "__main__":
    unittest.main()
