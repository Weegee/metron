#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Measure on the connected phone what a computer cannot tell: what Metron costs Android, how fast it opens and scrolls.

Prints numbers only, never names of other apps. Installs, clears, stops and uninstalls nothing, and changes no setting.
What the numbers decide stands in docs/development/measure-phone.md.
"""
from __future__ import annotations

import argparse
import json
import re
import statistics
import subprocess
import sys
import time
from pathlib import Path

PACKAGE = "de.wg.metron"
ACTIVITY = f"{PACKAGE}/.MainActivity"
CHECKIN = "dumpsys batterystats --checkin >/dev/null"
USAGE = "dumpsys batterystats --usage >/dev/null"
RAILS = "dumpsys android.hardware.power.stats.IPowerStats/default"
PARTS = ("jobs", "dumps", "start", "scroll")
#: Limits that decide; docs/development/measure-phone.md says what follows from each.
DUMPS_MS = 1000
START_MS = 700
JANKY_PERCENT = 5.0
RUNS_PER_HOUR = 1.0
TICK_MS = 10
HISTORY_TAB = ("History", "Verlauf")


class Blocked(Exception):
    """The phone cannot be measured as it is now."""


class Phone:
    def __init__(self, dry_run: bool = False, pause: float = 1.0) -> None:
        self.dry_run = dry_run
        self.pause = pause

    def wait(self, seconds: float) -> None:
        if not self.dry_run:
            time.sleep(seconds * self.pause)

    def shell(self, command: str, timeout: int = 60) -> str:
        if self.dry_run:
            print(f"  adb shell {command}")
            return ""
        try:
            done = subprocess.run(["adb", "shell", command], capture_output=True, text=True, timeout=timeout,
                                  stdin=subprocess.DEVNULL, check=False)
        except FileNotFoundError:
            raise Blocked("adb is not installed") from None
        except subprocess.TimeoutExpired:
            raise Blocked("the phone did not answer in time") from None
        return done.stdout.replace("\r", "")

    def connected(self) -> bool:
        try:
            return subprocess.run(["adb", "get-state"], capture_output=True, stdin=subprocess.DEVNULL, check=False,
                                  timeout=20).returncode == 0
        except (FileNotFoundError, subprocess.TimeoutExpired):
            return False


# What the phone prints, turned into numbers.

def cpu_ms(text: str) -> tuple[int, int] | None:
    """(system_server, whole phone without idle) in ms, from the two lines the command in [Dumps.sample] prints."""
    lines = text.split("\n")
    server = lines[0].split() if lines else []
    whole = lines[1].split() if len(lines) > 1 else []
    if len(server) != 2 or len(whole) < 8 or whole[0] != "cpu":
        return None
    try:
        # user nice system idle iowait irq softirq: idle and iowait are no work.
        busy = sum(int(whole[i]) for i in (1, 2, 3, 6, 7))
        return sum(map(int, server)) * TICK_MS, busy * TICK_MS
    except ValueError:
        return None


def rails_mws(text: str) -> dict[str, float]:
    """Energy per power rail in mWs, as Pixel phones print it; empty when the phone does not tell."""
    section = text.partition("energy meter")[2].partition("End of PowerStats")[0]
    return {name: float(value) for name, value in re.findall(r"^\s*(\S+)\s+([0-9.]+) mWs", section, re.MULTILINE)}


def total_time(text: str) -> int | None:
    """Milliseconds to the first frame of a cold start; None when the app was still there."""
    if "LaunchState: COLD" not in text:
        return None
    found = re.search(r"^TotalTime: (\d+)", text, re.MULTILINE)
    return int(found[1]) if found else None


def frames(text: str) -> dict[str, float] | None:
    total = re.search(r"Total frames rendered: (\d+)", text)
    janky = re.search(r"Janky frames: (\d+)", text)
    if not total or not janky or int(total[1]) == 0:
        return None
    result = {"frames": float(total[1]), "janky_percent": 100.0 * int(janky[1]) / int(total[1])}
    for share in (50, 90, 99):
        found = re.search(rf"\b{share}th percentile: (\d+)ms", text)
        if found:
            result[f"p{share}_ms"] = float(found[1])
    return result


def span_s(text: str) -> float:
    """Seconds in "1d 2h 3m 4s 5ms", as batterystats writes a time."""
    units = {"d": 86400.0, "h": 3600.0, "m": 60.0, "s": 1.0, "ms": 0.001}
    return sum(int(number) * units[unit] for number, unit in re.findall(r"(\d+)(ms|[dhms])\b", text))


def own_jobs(text: str) -> tuple[float, int, float] | None:
    """(hours on battery, runs on battery, seconds they took) from `dumpsys batterystats --charged PACKAGE`."""
    battery = re.search(r"Time on battery: ([0-9dhms ]+)\(", text)
    job = re.search(rf"Job {re.escape(PACKAGE)}/\S+: ([0-9dhms ]+)realtime \((\d+) times\)", text)
    if not battery or not job:
        return None
    return span_s(battery[1]) / 3600, int(job[2]), span_s(job[1])


def tab_centre(xml: str) -> tuple[int, int] | None:
    """Where the page with the list is tapped. The text of the screen is only searched, never kept or printed."""
    places = []
    for node in re.findall(r"<node [^>]*>", xml):
        values = dict(re.findall(r'([a-z-]+)="([^"]*)"', node))
        found = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", values.get("bounds", ""))
        if found and values.get("package") == PACKAGE and values.get("text") in HISTORY_TAB:
            left, top, right, bottom = map(int, found.groups())
            places.append(((left + right) // 2, (top + bottom) // 2))
    # The bar at the bottom, not a title of the same name.
    return max(places, key=lambda place: place[1], default=None)


class Measurement:
    def __init__(self, phone: Phone, repeat: int) -> None:
        self.phone = phone
        self.repeat = repeat
        self.results: dict[str, dict[str, object]] = {}

    def note(self, text: str) -> None:
        print(f"{Path(sys.argv[0]).name}: {text}", file=sys.stderr, flush=True)

    def verdict(self, part: str, word: str, text: str, **numbers: object) -> None:
        self.results[part] = {"verdict": word, "text": text, **numbers}
        print(f"{word:<5} {part:<7} {text}", flush=True)

    # Safety: nothing is typed or swiped unless Metron has the focus.

    def ready(self) -> None:
        if self.phone.dry_run:
            return
        if not self.phone.connected():
            raise Blocked("no phone connected. Connect it and allow USB debugging")
        if not self.phone.shell(f"pm path {PACKAGE}").startswith("package:"):
            raise Blocked("Metron is not installed on the phone")

    def unlocked(self) -> None:
        if not self.phone.dry_run and "isKeyguardShowing=true" in self.phone.shell("dumpsys window | grep isKeyguardShowing"):
            raise Blocked("the phone is locked. Unlock it and run this again")

    def in_front(self) -> bool:
        return self.phone.dry_run or f" {PACKAGE}/" in self.phone.shell("dumpsys window | grep mCurrentFocus")

    def heat(self) -> int | None:
        found = re.search(r"Thermal Status: (\d+)", self.phone.shell("dumpsys thermalservice | grep 'Thermal Status'"))
        return int(found[1]) if found else None

    # The four questions.

    def jobs(self) -> None:
        own = own_jobs(self.phone.shell(f"dumpsys batterystats --charged {PACKAGE}"))
        if self.phone.dry_run:
            return
        if own is None or own[0] < 6:
            self.verdict("jobs", "SKIP", "less than 6 h on battery since the last charge, or no run in that time")
            return
        hours, runs, seconds = own
        rate = runs / hours
        word = "FAIL" if rate > RUNS_PER_HOUR else "PASS"
        self.verdict("jobs", word, f"{rate:.1f} background runs per hour on battery ({runs} in {hours:.1f} h, "
                     f"{seconds / runs:.1f} s each), limit {RUNS_PER_HOUR:.1f}", runs=runs, hours=hours, seconds=seconds)

    def sample(self) -> tuple[tuple[int, int] | None, dict[str, float]]:
        cpu = cpu_ms(self.phone.shell('cut -d" " -f14,15 /proc/$(pidof system_server)/stat; head -n 1 /proc/stat'))
        return cpu, rails_mws(self.phone.shell(RAILS))

    def window(self, command: str | None) -> tuple[int, int, float | None] | None:
        """What ten seconds with [command] cost: (system_server ms, whole phone ms, mWs of all rails)."""
        before, rails_before = self.sample()
        # Beside the ten seconds and not before them, so that each window is as long as the idle one.
        self.phone.shell(f"({command}) & sleep 10; wait" if command else "sleep 10")
        after, rails_after = self.sample()
        if before is None or after is None:
            return None
        energy = sum(rails_after[name] - rails_before[name] for name in rails_before if name in rails_after)
        return after[0] - before[0], after[1] - before[1], energy if rails_before else None

    def dumps(self) -> None:
        self.phone.shell("input keyevent KEYCODE_HOME")
        self.phone.wait(5)
        kinds: dict[str, str | None] = {"idle": None, "checkin": CHECKIN, "usage": USAGE, "both": f"{CHECKIN}; {USAGE}"}
        seen: dict[str, list[tuple[int, int, float | None]]] = {kind: [] for kind in kinds}
        for turn in range(self.repeat):
            self.note(f"dumps {turn + 1} of {self.repeat}, about {(self.repeat - turn) * 50 // 60 + 1} min left")
            for kind, command in kinds.items():
                found = self.window(command)
                if found:
                    seen[kind].append(found)
            if self.phone.dry_run:
                return
        if any(len(values) < 3 for values in seen.values()):
            self.verdict("dumps", "SKIP", "the phone does not let the shell read the processor times")
            return

        def median(kind: str, index: int) -> float | None:
            values = [float(value) for value in (row[index] for row in seen[kind]) if value is not None]
            return statistics.median(values) if values else None

        net: dict[str, dict[str, float]] = {}
        for kind in ("checkin", "usage", "both"):
            net[kind] = {}
            for index, name in enumerate(("server_ms", "phone_ms", "mws")):
                value, idle = median(kind, index), median("idle", index)
                if value is not None and idle is not None:
                    net[kind][name] = value - idle
        both = net["both"]
        energy = f", {both['mws']:.0f} mWs on all rails" if "mws" in both else ", no power rails to read"
        self.verdict("dumps", "FAIL" if both["server_ms"] > DUMPS_MS else "PASS",
                     f"both dumps cost system_server {both['server_ms']:.0f} ms and the phone {both['phone_ms']:.0f} ms{energy}, "
                     f"limit {DUMPS_MS} ms", net=net, turns=self.repeat)

    def start(self) -> None:
        times = []
        for turn in range(self.repeat):
            self.note(f"start {turn + 1} of {self.repeat}")
            # Home first: `am kill` ends only what is in the background, and keeps the background job.
            self.phone.shell("input keyevent KEYCODE_HOME")
            self.phone.wait(3)
            self.phone.shell(f"am kill {PACKAGE}")
            self.phone.wait(2)
            found = total_time(self.phone.shell(f"am start -W -n {ACTIVITY}"))
            if found is not None:
                times.append(found)
            self.phone.wait(6)
            if self.phone.dry_run:
                break
        profile = re.search(r"status=(\S+?)\]", self.phone.shell(f"dumpsys package {PACKAGE} | grep -m 1 'status='"))
        if self.phone.dry_run:
            return
        if len(times) < 3:
            self.verdict("start", "SKIP", f"only {len(times)} of {self.repeat} starts were cold ones")
            return
        middle = statistics.median(times)
        compiled = profile[1] if profile else "unknown"
        self.verdict("start", "FAIL" if middle > START_MS else "PASS",
                     f"{middle:.0f} ms to the first frame ({min(times)} to {max(times)}, {len(times)} cold starts), "
                     f"compiled: {compiled}, limit {START_MS} ms", times=times, compiled=compiled)

    def scroll(self) -> None:
        self.phone.shell(f"am start -W -n {ACTIVITY}")
        self.phone.wait(8)
        size = re.search(r"(\d+)x(\d+)\s*$", self.phone.shell("wm size").strip()) if not self.phone.dry_run else None
        width, height = (int(size[1]), int(size[2])) if size else (1008, 2244)
        place = tab_centre(self.phone.shell("uiautomator dump /dev/tty"))
        if self.phone.dry_run:
            place = (width * 3 // 8, height * 19 // 20)
        if place is None or not self.in_front():
            self.verdict("scroll", "SKIP", "the page History was not found on the screen")
            return
        self.phone.shell(f"input tap {place[0]} {place[1]}")
        self.phone.wait(3)
        rounds = []
        for turn in range(max(3, self.repeat // 2)):
            self.note(f"scroll {turn + 1} of {max(3, self.repeat // 2)}")
            self.phone.shell(f"dumpsys gfxinfo {PACKAGE} reset >/dev/null")
            for up in (True, True, True, False, False, False):
                if not self.in_front():
                    raise Blocked("another app came to the front, nothing more was swiped")
                low, high = height * 7 // 10, height * 3 // 10
                self.phone.shell(f"input swipe {width // 2} {low if up else high} {width // 2} {high if up else low} 200")
                self.phone.wait(0.7)
            found = frames(self.phone.shell(f"dumpsys gfxinfo {PACKAGE}"))
            if found:
                rounds.append(found)
            if self.phone.dry_run:
                break
        memory = re.search(r"TOTAL PSS:\s+(\d+)", self.phone.shell(f"dumpsys meminfo {PACKAGE}"))
        self.phone.shell("input keyevent KEYCODE_HOME")
        if self.phone.dry_run:
            return
        if not rounds:
            self.verdict("scroll", "SKIP", "the phone counted no frames")
            return
        # The first round also loads the icons; it is told on its own.
        later = rounds[1:] or rounds
        janky = statistics.median(value["janky_percent"] for value in later)
        slow = statistics.median(value.get("p99_ms", 0.0) for value in later)
        self.verdict("scroll", "FAIL" if janky > JANKY_PERCENT else "PASS",
                     f"{janky:.1f} % of the frames late, 99 of 100 within {slow:.0f} ms (first round "
                     f"{rounds[0]['janky_percent']:.1f} %), memory {int(memory[1]) // 1024 if memory else '?'} MB, "
                     f"limit {JANKY_PERCENT:.0f} %", rounds=rounds, pss_kb=int(memory[1]) if memory else None)

    def run(self, parts: list[str]) -> int:
        self.ready()
        if set(parts) & {"dumps", "start", "scroll"}:
            self.unlocked()
        heat = self.heat()
        if heat:
            raise Blocked(f"the phone is warm (thermal status {heat}). Let it cool down and run this again")
        for part in parts:
            if self.phone.dry_run:
                print(f"{part}, {'once' if part == 'jobs' else 'repeated, shown once'}:")
            getattr(self, part)()
        if self.phone.dry_run:
            return 0
        heat_after = self.heat()
        if heat_after:
            self.note(f"warning: the phone became warm (thermal status {heat_after}), the times may be too long")
        return 1 if any(result["verdict"] == "FAIL" for result in self.results.values()) else 0


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        description="Measure on the connected phone what Metron costs Android, and how fast it opens and scrolls.",
        epilog="Parts: jobs (runs per hour since the last charge), dumps (cost of the two dumpsys calls), start (cold "
               "starts), scroll (late frames).\nExit status: 0 all within the limits, 1 one is not, 2 wrong usage, "
               "3 the phone cannot be measured now.\n\nExample: tools/measure-phone.py --json result.json",
        formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("parts", nargs="*", metavar="PART", help="what to measure: jobs, dumps, start, scroll (default all)")
    parser.add_argument("--repeat", type=int, default=10, metavar="N", help="measure each part N times (default 10, at least 3)")
    parser.add_argument("--json", type=Path, metavar="FILE", help="also write the numbers to FILE")
    parser.add_argument("-n", "--dry-run", action="store_true", help="show the commands and send none to the phone")
    parser.add_argument("--pause", type=float, default=1.0, help=argparse.SUPPRESS)
    options = parser.parse_args(argv)
    unknown = [part for part in options.parts if part not in PARTS]
    if unknown:
        parser.error(f"unknown part {unknown[0]}, choose from {', '.join(PARTS)}")
    if options.repeat < 3:
        parser.error("--repeat needs at least 3")
    parts = [part for part in PARTS if part in options.parts] or list(PARTS)
    measurement = Measurement(Phone(options.dry_run, options.pause), options.repeat)
    try:
        code = measurement.run(parts)
    except Blocked as reason:
        print(f"{parser.prog}: error: {reason}", file=sys.stderr)
        code = 3
    except KeyboardInterrupt:
        print(f"{parser.prog}: stopped", file=sys.stderr)
        code = 130
    if options.json and measurement.results:
        options.json.write_text(json.dumps(measurement.results, indent=2) + "\n", encoding="utf-8")
    return code


if __name__ == "__main__":
    sys.exit(main())
