# SPDX-License-Identifier: GPL-3.0-or-later
"""Tests for tools/check-strings.py."""

import contextlib
import importlib.util
import io
import tempfile
import unittest
from pathlib import Path

SPEC = importlib.util.spec_from_file_location("check_strings", Path(__file__).resolve().parents[1] / "check-strings.py")
check_strings = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(check_strings)

EN = """<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">Metron</string>
    <string name="hello">Hello</string>
    <plurals name="apps"><item quantity="one">%d app</item><item quantity="other">%d apps</item></plurals>
</resources>
"""
DE = """<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">Metron</string>
    <string name="hello">Hallo</string>
    <plurals name="apps"><item quantity="one">%d App</item><item quantity="other">%d Apps</item></plurals>
</resources>
"""
CLEAN_KT = 'Text(stringResource(R.string.hello))\nval x = Text("")\n'


class CheckStringsTest(unittest.TestCase):
    def tree(self, en=EN, de=DE, kotlin=CLEAN_KT):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        root = Path(tmp.name)
        res = root / "app" / "src" / "main" / "res"
        (res / "values").mkdir(parents=True)
        (res / "values-de").mkdir()
        (res / "values" / "strings.xml").write_text(en, encoding="utf-8")
        (res / "values-de" / "strings.xml").write_text(de, encoding="utf-8")
        src = root / "app" / "src" / "main" / "java"
        src.mkdir(parents=True)
        (src / "Main.kt").write_text(kotlin, encoding="utf-8")
        return root

    def run_check(self, root):
        out = io.StringIO()
        with contextlib.redirect_stdout(out), contextlib.redirect_stderr(io.StringIO()):
            code = check_strings.main([str(root)])
        return code, out.getvalue()

    def test_clean_tree_passes(self):
        code, out = self.run_check(self.tree())
        self.assertEqual(0, code)
        self.assertIn("all strings are in the catalogs (2 languages)", out)

    def test_missing_german_key_fails(self):
        code, out = self.run_check(self.tree(de=DE.replace('    <string name="hello">Hallo</string>\n', "")))
        self.assertEqual(1, code)
        self.assertIn('missing "hello"', out)
        self.assertIn("check-strings: 1 problem", out)

    def test_hard_coded_text_fails(self):
        code, out = self.run_check(self.tree(kotlin='Text("Hallo")\n'))
        self.assertEqual(1, code)
        self.assertIn("Main.kt:1", out)

    def test_hard_coded_content_description_fails(self):
        code, _ = self.run_check(self.tree(kotlin='Icon(x, contentDescription = "Lock")\n'))
        self.assertEqual(1, code)

    def test_empty_value_fails(self):
        code, out = self.run_check(self.tree(en=EN.replace(">Hello<", "><")))
        self.assertEqual(1, code)
        self.assertIn('"hello" is empty', out)

    def test_missing_folder_is_usage_error(self):
        code, _ = self.run_check(Path("/nonexistent-metron-folder"))
        self.assertEqual(2, code)


if __name__ == "__main__":
    unittest.main()
