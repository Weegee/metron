#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Write the capacities when new that the app carries.

Joins tools/capacity-when-new/capacities.csv (maker, name, mAh, source) with Google Play's list of supported
devices, which names the Build.DEVICE and Build.MODEL of each phone.
"""

import argparse
import csv
import io
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SOURCE = ROOT / "tools/capacity-when-new/capacities.csv"
TARGET = ROOT / "app/src/main/assets/capacity_when_new.csv"
PLAY_LIST = "https://storage.googleapis.com/play_public/supported_devices.csv"
PLAUSIBLE = range(2000, 12001)

# How Play spells a maker: sub-brands have a name of their own there.
PLAY_BRANDS = {
    "xiaomi": {"xiaomi", "redmi", "poco"},
    "oneplus": {"oneplus", "oppo"},
    "hmd": {"hmd", "hmd global", "nokia"},
    "t-mobile": {"t-mobile", "deutsche telekom", "telekom"},
    "nothing": {"nothing", "cmf by nothing", "cmf"},
}
# Models for China (and for Xiaomi also India) often carry another battery under the same name.
OTHER_REGION = {
    "xiaomi": re.compile(r"\d{2,}[0-9A-Z]*[CI]$"),
    "oppo": re.compile(r"P[A-Z]{2}\d{3}$"),
    "oneplus": re.compile(r"P[A-Z]{2}\d{3}$"),
    "honor": re.compile(r".*-[AT]N\d\d[a-z]?$"),
    "vivo": re.compile(r"V\d{4}[A-Z]?A$"),
}
BRAND_WORDS = re.compile(r"^(google|samsung|xiaomi|motorola|oppo|oneplus|honor|realme|vivo|sharp|tcl|zte|sony|nothing|hmd)\s+")


class Problem(Exception):
    """An input that cannot be used."""


def plain(name):
    """A name without case, spaces, signs and the maker in front of it."""
    name = name.lower().replace("+", " plus ")
    short = BRAND_WORDS.sub("", name.strip())
    return re.sub(r"[^a-z0-9]", "", short)


def read_capacities(text):
    rows = []
    for number, row in enumerate(csv.DictReader(io.StringIO(text)), start=2):
        try:
            mah = int(row["mah"]) if row["mah"] else None
        except ValueError:
            raise Problem(f"line {number}: {row['mah']!r} is no number") from None
        if mah is not None and mah not in PLAUSIBLE:
            raise Problem(f"line {number}: {mah} mAh is no phone battery")
        if not row["source"].startswith("https://"):
            raise Problem(f"line {number}: {row['name']} has no source")
        rows.append((row["brand"], row["name"], mah))
    names = [(brand, plain(name)) for brand, name, _ in rows]
    double = {name for name in names if names.count(name) > 1}
    if double:
        raise Problem("named twice: " + ", ".join(sorted(f"{brand} {name}" for brand, name in double)))
    return rows


def read_play(data):
    """Maker to plain name to the pairs of device and model."""
    phones = {}
    for row in list(csv.reader(io.StringIO(data.decode("utf-16"))))[1:]:
        if len(row) == 4:
            brand, name, device, model = (cell.strip() for cell in row)
            phones.setdefault(brand.lower(), {}).setdefault(plain(name), set()).add((device, model))
    return phones


def join(capacities, phones):
    """The table as {(device, model): mAh}, the names without a phone and the pairs with two values."""
    found, missing, listed = {}, [], {(brand, plain(name)) for brand, name, _ in capacities}
    for brand, name, mah in capacities:
        makers = PLAY_BRANDS.get(brand.lower(), {brand.lower()})
        key = plain(name)
        # "5G" is often left out of one of the two names; not when the other name is a phone of its own.
        other = key[:-2] if key.endswith("5g") else key + "5g"
        keys = [key]
        if not any(key in phones.get(maker, {}) for maker in makers) and (brand, other) not in listed:
            keys = [other]
        pairs = {pair for maker in makers for k in keys for pair in phones.get(maker, {}).get(k, ())}
        if not pairs:
            missing.append(f"{brand} {name}")
        elsewhere = OTHER_REGION.get(brand.lower())
        for device, model in pairs:
            if elsewhere and elsewhere.match(model):
                continue
            # Play files some phones under several names; the model's own name decides then.
            own = (brand, plain(model))
            if own == (brand, key) or own not in listed:
                found.setdefault((device, model), set()).add(mah)
    torn = sorted(pair for pair, values in found.items() if len(values) > 1)
    # A row without a value holds a name whose capacity differs by region: its phones stay out.
    table = {pair: next(iter(values)) for pair, values in found.items() if len(values) == 1 and None not in values}
    return table, missing, torn


def write(table):
    out = io.StringIO()
    writer = csv.writer(out, lineterminator="\n")
    for (device, model), mah in sorted(table.items()):
        writer.writerow([device, model, mah])
    return out.getvalue()


def main(argv=None):
    parser = argparse.ArgumentParser(
        description="Write the capacities when new that the app carries.",
        epilog=f"PLAY_CSV is Google Play's list of supported devices: {PLAY_LIST}",
    )
    parser.add_argument("play_csv", metavar="PLAY_CSV", type=Path)
    parser.add_argument("-n", "--dry-run", action="store_true", help="show the result and write nothing")
    args = parser.parse_args(argv)
    try:
        capacities = read_capacities(SOURCE.read_text(encoding="utf-8"))
        table, missing, torn = join(capacities, read_play(args.play_csv.read_bytes()))
    except (OSError, UnicodeError, Problem) as error:
        print(f"build-capacity-table: error: {error}", file=sys.stderr)
        return 1
    for name in missing:
        print(f"not in Play's list: {name}", file=sys.stderr)
    for device, model in torn:
        print(f"two capacities, left out: {device} {model}", file=sys.stderr)
    if not args.dry_run:
        TARGET.parent.mkdir(parents=True, exist_ok=True)
        TARGET.write_text(write(table), encoding="utf-8")
    verb = "would write" if args.dry_run else "wrote"
    print(f"{verb} {len(table)} models with {len(set(table.values()))} capacities to {TARGET.relative_to(ROOT)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
