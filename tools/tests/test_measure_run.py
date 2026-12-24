# SPDX-License-Identifier: GPL-3.0-or-later
"""The measuring script against an invented phone: adb is replaced by a script that prints one answer."""
import os
import subprocess
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).resolve().parent.parent / "measure-run.sh"


class MeasureRunTest(unittest.TestCase):
    def run_with(self, answer, *args, connected=True):
        with tempfile.TemporaryDirectory() as folder:
            adb = Path(folder, "adb")
            adb.write_text(
                "#!/bin/sh\n"
                f'[ "$1" = get-state ] && exit {0 if connected else 1}\n'
                f"echo '{answer}'\n"
            )
            adb.chmod(0o755)
            env = dict(os.environ, PATH=f"{folder}:{os.environ['PATH']}")
            return subprocess.run([SCRIPT, *args], env=env, capture_output=True, text=True, stdin=subprocess.DEVNULL)

    def test_a_run_with_a_reading(self):
        done = self.run_with("run 40 30 3 9 server 100 50 160 90 seconds 9")
        self.assertEqual(done.returncode, 0, done.stderr)
        self.assertIn("700 ms, with a reading", done.stdout)
        self.assertIn("120 ms", done.stdout)
        self.assertIn("1000 ms in 9 s", done.stdout)

    def test_over_the_limit(self):
        done = self.run_with("run 96 60 3 14 server 0 0 0 0 seconds 9")
        self.assertEqual(done.returncode, 1)
        self.assertIn("more than 1500 ms", done.stderr)
        self.assertEqual(self.run_with("run 96 60 3 14 server 0 0 0 0 seconds 9", "--max-ms", "1600").returncode, 0)

    def test_android_over_its_limit(self):
        done = self.run_with("run 40 30 3 9 server 100 50 400 151 seconds 9")
        self.assertEqual(done.returncode, 1)
        self.assertIn("system_server needed more than 3800 ms", done.stderr)
        self.assertNotIn("Metron needed", done.stderr)
        self.assertEqual(self.run_with("run 40 30 3 9 server 100 50 400 130 seconds 9").returncode, 0)
        self.assertEqual(self.run_with("run 40 30 3 9 server 0 0 400 1 seconds 9", "--max-server-ms", "4010").returncode, 0)
        self.assertEqual(self.run_with("run 40 30 0 0 server 0 0 900 0 seconds 9").returncode, 0)

    def test_without_a_reading_there_is_no_limit(self):
        done = self.run_with("run 84 52 0 0 server 0 0 0 0 seconds 9")
        self.assertEqual(done.returncode, 0)
        self.assertIn("without a reading", done.stdout)
        self.assertIn("note: the limits were not checked", done.stderr)

    def test_what_can_go_wrong(self):
        self.assertEqual(self.run_with("", connected=False).returncode, 3)
        for answer in ("open", "nojob", "run server 0 0 0 0 seconds 55"):
            done = self.run_with(answer)
            self.assertEqual(done.returncode, 1, answer)
            self.assertIn("error:", done.stderr)
        self.assertEqual(self.run_with("", "--nonsense").returncode, 2)
        self.assertEqual(self.run_with("", "--package", "a;b").returncode, 2)
        self.assertEqual(self.run_with("", "--max-server-ms", "many").returncode, 2)


if __name__ == "__main__":
    unittest.main()
