#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Check that every app text lives in the string catalogs, in every language.

Checks: (a) every <string> and <plurals> name of values/strings.xml is in every
values-*/strings.xml and the other way round; (b) no value is empty; (c) no string
literal is passed to Text(), text =, label =, contentDescription =, title = or
placeholder = in app/src/main (only "" is allowed).
"""

import argparse
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

PROG = "check-strings"
LITERAL = re.compile(
    r'(?:\bText\(\s*|\b(?:text|label|contentDescription|title|placeholder)\s*=\s*)"((?:[^"\\]|\\.)+)"'
)


def load_catalog(path):
    """Return {name: (line, value)} for <string> and <plurals> entries of one strings.xml."""
    entries = {}
    lines = path.read_text(encoding="utf-8").splitlines()
    root = ET.parse(path).getroot()
    for element in root:
        if element.tag not in ("string", "plurals"):
            continue
        name = element.get("name", "")
        line = next((i for i, text in enumerate(lines, 1) if f'name="{name}"' in text), 0)
        if element.tag == "string":
            value = "".join(element.itertext()).strip()
        else:
            value = " ".join("".join(item.itertext()).strip() for item in element)
            if any(not "".join(item.itertext()).strip() for item in element) or len(element) == 0:
                value = ""
        entries[name] = (line, value)
    return entries


def check(root):
    """Return the list of problems as (path, line, text)."""
    problems = []
    res = root / "app" / "src" / "main" / "res"
    default_path = res / "values" / "strings.xml"
    if not default_path.is_file():
        return None, [(default_path, 0, "default catalog not found")]
    others = sorted(res.glob("values-*/strings.xml"))
    catalogs = {default_path: load_catalog(default_path)}
    for path in others:
        catalogs[path] = load_catalog(path)
    default = catalogs[default_path]
    for path in others:
        catalog = catalogs[path]
        for name, (line, _) in default.items():
            if name not in catalog:
                problems.append((path, 0, f'missing "{name}" (in {default_path.relative_to(root)}:{line})'))
        for name, (line, _) in catalog.items():
            if name not in default:
                problems.append((path, line, f'"{name}" is not in the default catalog'))
    for path, catalog in catalogs.items():
        for name, (line, value) in catalog.items():
            if not value:
                problems.append((path, line, f'"{name}" is empty'))
    for source in sorted((root / "app" / "src" / "main").rglob("*.kt")):
        for number, text in enumerate(source.read_text(encoding="utf-8").splitlines(), 1):
            for match in LITERAL.finditer(text):
                problems.append((source, number, f'hard-coded text "{match.group(1)}"; move it to strings.xml'))
    return len(catalogs), problems


def main(argv=None):
    parser = argparse.ArgumentParser(
        prog=PROG,
        description="Check that every app text is in the string catalogs, in every language.",
        epilog="Example: python3 -I tools/check-strings.py",
    )
    parser.add_argument("root", nargs="?", default=".", help="project folder (default: current folder)")
    try:
        args = parser.parse_args(argv)
    except SystemExit as exit_:
        return 0 if exit_.code == 0 else 2
    root = Path(args.root)
    if not root.is_dir():
        print(f"{PROG}: error: {root} is not a folder", file=sys.stderr)
        print("Run it in the project folder or pass the folder.", file=sys.stderr)
        return 2
    try:
        languages, problems = check(root)
    except ET.ParseError as error:
        print(f"{PROG}: error: a strings.xml cannot be read: {error}", file=sys.stderr)
        return 1
    for path, line, text in problems:
        try:
            shown = path.relative_to(root)
        except ValueError:
            shown = path
        print(f"{PROG}: error: {shown}:{line}: {text}")
    if problems:
        print(f"{PROG}: {len(problems)} problem{'s' if len(problems) != 1 else ''}")
        return 1
    print(f"{PROG}: all strings are in the catalogs ({languages} languages)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
