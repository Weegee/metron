# SPDX-License-Identifier: GPL-3.0-or-later
"""Tests for tools/build-capacity-table.py."""

import importlib.util
import unittest
from pathlib import Path

SPEC = importlib.util.spec_from_file_location(
    "build_capacity_table", Path(__file__).resolve().parents[1] / "build-capacity-table.py"
)
table = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(table)

HEAD = "brand,name,mah,source\n"
URL = "https://example.org/"


def play(*rows):
    lines = ["Retail Branding,Marketing Name,Device,Model", *rows]
    return table.read_play("\n".join(lines).encode("utf-16"))


def join(capacities, *rows):
    return table.join(table.read_capacities(HEAD + capacities), play(*rows))


class BuildCapacityTableTest(unittest.TestCase):
    def test_names_meet_across_spellings(self):
        found, missing, torn = join(
            f"Samsung,Galaxy One+,5000,{URL}\nMotorola,Motorola edge 1,4500,{URL}\nOPPO,OPPO A1,5100,{URL}\n",
            "Samsung,Galaxy One+ 5G,one,SM-1", "Motorola,motorola edge 1,edgy,motorola edge 1", "Oppo,A1,OP1,CPH1",
        )
        self.assertEqual({("one", "SM-1"): 5000, ("edgy", "motorola edge 1"): 4500, ("OP1", "CPH1"): 5100}, found)
        self.assertEqual(([], []), (missing, torn))

    def test_5g_is_not_guessed_when_both_phones_are_listed(self):
        found, missing, _ = join(
            f"Xiaomi,Redmi Note 1,5500,{URL}\nXiaomi,Redmi Note 1 5G,5110,{URL}\n", "Redmi,Redmi Note 1 5G,five,1234G",
        )
        self.assertEqual({("five", "1234G"): 5110}, found)
        self.assertEqual(["Xiaomi Redmi Note 1"], missing)

    def test_models_of_another_region_stay_out(self):
        found, _, _ = join(
            f"Xiaomi,Xiaomi 1,6330,{URL}\nHONOR,HONOR 1,5200,{URL}\n",
            "Xiaomi,Xiaomi 1,x,25113PN0EC", "Xiaomi,Xiaomi 1,x,25113PN0EG", "Honor,HONOR 1,h,ELI-AN00", "Honor,HONOR 1,h,ELI-NX9",
        )
        self.assertEqual({("x", "25113PN0EG"): 6330, ("h", "ELI-NX9"): 5200}, found)

    def test_a_name_without_a_value_keeps_its_phones_out(self):
        found, missing, torn = join(f"OnePlus,Nord 1,,{URL}\n", "OnePlus,Nord 1,n,CPH1")
        self.assertEqual(({}, [], []), (found, missing, torn))

    def test_two_values_for_one_phone_are_reported_unless_its_own_name_decides(self):
        rows = f"Motorola,moto 1,5000,{URL}\nMotorola,moto 2,4000,{URL}\n"
        found, _, torn = join(rows, "Motorola,moto 1,m,moto 1", "Motorola,moto 2,m,moto 1")
        self.assertEqual(({("m", "moto 1"): 5000}, []), (found, torn))
        found, _, torn = join(rows, "Motorola,moto 1,m,XT1", "Motorola,moto 2,m,XT1")
        self.assertEqual(({}, [("m", "XT1")]), (found, torn))

    def test_unusable_lines_are_refused(self):
        for line in (f"A,b,many,{URL}", f"A,b,300,{URL}", "A,b,5000,", f"A,b,5000,{URL}\nA,B,5000,{URL}"):
            with self.assertRaises(table.Problem):
                table.read_capacities(HEAD + line + "\n")


if __name__ == "__main__":
    unittest.main()
