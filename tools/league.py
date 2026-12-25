#!/usr/bin/env python3
"""Table of all fighters from the reports below a folder of tools/league.sh.

  league.py <folder>                    prints everything
  league.py <folder> README.md          also puts the rows players care about into that file, between two marks
  league.py <folder> README.md newest   the same for the newest Minecraft, whose numbers have a table of their own

Other programs only ever make a launch slower, so the smallest value of all launches and rounds counts. The folder of a
launch ends with its scenes, as in "1-shader": those with a shader pack count on their own.
"""

import re
import sys
from collections import defaultdict
from pathlib import Path

ORDER = ["vanilla", "sodium", "sodiumextra", "iris", "stack", "stackiris", "honeydusk", "honeyduskplain", "damascium"]
PACKED = {"shader": "pack ", "small": "pack small ", "far": "pack far ", "voxel": "pack voxel "}
best = defaultdict(dict)
behind = 0
group = ""


def keep(what, fighter, value):
    what = group + what
    best[what][fighter] = min(value, best[what].get(fighter, float("inf")))


for report in Path(sys.argv[1]).glob("**/report.txt"):
    fighter = report.parent.name
    group = PACKED.get(report.parent.parent.name.rsplit("-", 1)[-1], "")
    for line in report.read_text().splitlines():
        if found := re.match(r"DUEL start ([\d.]+) s, cpu ([\d.]+) s", line):
            keep("to the title screen, s", fighter, float(found[1]))
            keep("to the title screen, cpu s", fighter, float(found[2]))
        elif found := re.match(r"DUEL join ([\d.]+) s", line):
            keep("into the world, s", fighter, float(found[1]))
        elif found := re.match(r"DUEL (\S+)\s+memory heap (\d+) MB, other java (\d+) MB, process (\d+) MB, graphics card (\d+)", line):
            for what, value in zip(("heap", "other java", "process", "graphics card"), found.groups()[1:]):
                keep(f"{found[1]} {what}, MB", fighter, float(value))
        elif found := re.match(r"DUEL (\S+)\s+tick ([\d.]+) ms  cpu ([\d.]+) ms", line):
            keep(f"{found[1]} tick, cpu ms", fighter, float(found[3]))
        elif found := re.match(r"DUEL (\S+)\s+rebuild ([\d.]+) s \| cpu seconds(.*)", line):
            # Minecraft goes on with the old picture and counts as done before it has begun
            if float(found[2]) > 0:
                keep(f"{found[1]} rebuild, s", fighter, float(found[2]))
            keep(f"{found[1]} rebuild, cpu s", fighter, sum(float(n) for n in re.findall(r" ([\d.]+);", found[3])))
        elif found := re.match(r"DUEL (\S+)\s+behind the player ([\d.]+) s", line):
            behind = float(found[2])
        elif found := re.match(r"DUEL (\S+)\s+turned around ([\d.]+) s", line):
            # Some build what is behind the player right away, others only when it is in view
            keep(f"{found[1]} rebuild all around, s", fighter, behind + float(found[2]))
        elif found := re.match(r"DUEL (\S+)\s+frame ([\d.]+) ms  fps \d+  p99 ([\d.]+) ms  cpu ([\d.]+) ms(?:  gpu ([\d.]+) ms)?", line):
            for what, value in zip(("frame", "p99", "cpu", "gpu"), found.groups()[1:]):
                if value:
                    keep(f"{found[1]} {what}, ms", fighter, float(value))
            if delay := re.search(r"input delay ([\d.]+) ms", line):
                keep(f"{found[1]} input delay, ms", fighter, float(delay[1]))

for distance in ("rd8", "rd16"):
    for what in ("rebuild, s", "rebuild all around, s"):
        places = [best[key] for key in list(best) if key.endswith(f"/{distance} {what}") and not key.startswith("pack ")]
        for fighter in ORDER:
            if places and all(fighter in place for place in places):
                best[f"average/{distance} {what}"][fighter] = sum(place[fighter] for place in places) / len(places)

MARKS = ("<!-- numbers from tools/league.py -->", "<!-- end of numbers -->")
NEWEST_MARKS = ("<!-- newest Minecraft, from tools/league.py -->", "<!-- end of newest Minecraft -->")
COLUMNS = {
    "vanilla": "Minecraft",
    "sodium": "Sodium",
    "sodiumextra": "Sodium and Sodium Extra",
    "stack": "17 mods together",
    "damascium": "Damascium",
}
PACK_COLUMNS = {"iris": "Iris and Sodium", "stackiris": "17 mods and Iris", "damascium": "Damascium"}
NEWEST_COLUMNS = {
    "vanilla": "Minecraft",
    "sodium": "Sodium",
    "honeydusk": "Honeydusk",
    "honeyduskplain": "Honeydusk without effects",
    "damascium": "Damascium",
}
NEWEST_ROWS = [
    ("Standing in the jungle, 8 chunks", "hills/rd8 frame, ms"),
    ("Looking around in the jungle, 8 chunks", "hills/rd8/turn frame, ms"),
    ("At the coast, 8 chunks", "coast/rd8 frame, ms"),
    ("Flying over the jungle, 8 chunks", "flight/rd8 frame, ms"),
    ("Looking around in the jungle, 16 chunks", "hills/rd16/turn frame, ms"),
    ("Below the trees, 16 chunks", "ground/rd16 frame, ms"),
    ("Flying over the jungle, 16 chunks", "flight/rd16 frame, ms"),
    ("The slowest 1 % of frames while flying", "flight/rd16 p99, ms"),
    ("Looking around in the jungle, 32 chunks", "hills/rd32/turn frame, ms"),
    ("Looking around at a cliff, 32 chunks", "cliff/rd32/turn frame, ms"),
    ("Flying over the jungle, 32 chunks", "flight/rd32 frame, ms"),
    ("Game start", "to the title screen, s"),
    ("Joining a world", "into the world, s"),
    ("Memory for the world, 16 chunks", "hills/rd16 heap, MB"),
    ("Memory of the graphics card, 16 chunks", "hills/rd16 graphics card, MB"),
]
ROWS = [
    ("Standing in the jungle, 8 chunks", "hills/rd8 frame, ms"),
    ("Looking around in the jungle, 8 chunks", "hills/rd8/turn frame, ms"),
    ("Looking around at a cliff, 8 chunks", "cliff/rd8/turn frame, ms"),
    ("Flying over the jungle, 8 chunks", "flight/rd8 frame, ms"),
    ("Looking around in the jungle, 16 chunks", "hills/rd16/turn frame, ms"),
    ("Below the trees, 16 chunks", "ground/rd16 frame, ms"),
    ("Flying over the jungle, 16 chunks", "flight/rd16 frame, ms"),
    ("The slowest 1 % of frames while flying", "flight/rd16 p99, ms"),
    ("From the mouse to the picture while flying", "flight/rd16 input delay, ms"),
    ("240 animals", "mobs/rd8 frame, ms"),
    ("Storage room with 320 chests, signs and banners", "storage/rd8 frame, ms"),
    ("Building the chunks in view anew, 16 chunks", "average/rd16 rebuild, s"),
    ("Until those behind you are built too", "average/rd16 rebuild all around, s"),
    ("Game start", "to the title screen, s"),
    ("Joining a world", "into the world, s"),
    ("A tick with 300 animals, hoppers and redstone", "farm/rd8 tick, cpu ms"),
    ("Memory for the world, 16 chunks", "hills/rd16 heap, MB"),
]
PACK_ROWS = [
    ("Standing in the jungle", "pack hills/rd8 frame, ms"),
    ("Looking around in the jungle", "pack hills/rd8/turn frame, ms"),
    ("Looking at a cliff", "pack cliff/rd8 frame, ms"),
    ("On the ground below the trees", "pack ground/rd8 frame, ms"),
    ("Flying over it", "pack flight/rd8 frame, ms"),
    ("The slowest 1 % of frames while flying", "pack flight/rd8 p99, ms"),
    ("From the mouse to the picture while flying", "pack flight/rd8 input delay, ms"),
    ("240 animals", "pack mobs/rd8 frame, ms"),
    ("Standing in the jungle, 854 × 480", "pack small hills/rd8 frame, ms"),
    ("Standing in the jungle, with colored light", "pack voxel hills/rd8 frame, ms"),
    ("On the ground below the trees, with colored light", "pack voxel ground/rd8 frame, ms"),
    ("Standing in the jungle, with Distant Horizons", "pack far hills/rd8 frame, ms"),
    ("At the coast, with Distant Horizons", "pack far coast/rd8 frame, ms"),
]


def number(value, unit):
    return (
        "–" if value is None else f"{value:.0f} {unit}" if value >= 100 else f"{value:.1f} {unit}" if value >= 10 else f"{value:.2f} {unit}"
    )


def table(columns, rows):
    """Only rows and columns that were measured. The best of each row is bold."""
    columns = {f: name for f, name in columns.items() if any(f in best.get(key, {}) for _, key in rows)}
    lines = ["| | " + " | ".join(columns.values()) + " |", "| --- |" + " ---: |" * len(columns)]
    for name, key in rows:
        if "damascium" not in best.get(key, {}) or len(best[key]) < 2:
            continue
        unit = key.rsplit(" ", 1)[1]
        cells = {f: number(best[key].get(f), unit) for f in columns}
        winner = min(columns, key=lambda f: best[key].get(f, float("inf")))
        cells[winner] = f"**{cells[winner]}**"
        lines.append(f"| {name} | " + " | ".join(cells.values()) + " |")
    return "\n".join(lines) if len(lines) > 2 else "Not measured for this version yet."


def write_into(file, marks, numbers):
    text = file.read_text()
    start, end = (text.index(mark) for mark in marks)
    file.write_text(f"{text[:start]}{marks[0]}\n{numbers}\n{text[end:]}")


fighters = [f for f in ORDER if any(f in values for values in best.values())]
rivals = [f for f in fighters if f != "damascium"]
print(f"{'':34}" + "".join(f"{f:>11}" for f in fighters) + "   damascium against the best of the others")
for what, values in sorted(best.items()):
    row = f"{what:34}" + "".join(f"{values[f]:11.3f}" if f in values else f"{'-':>11}" for f in fighters)
    others = [values[f] for f in rivals if f in values]
    if others and values.get("damascium"):
        row += f"   {(min(others) / values['damascium'] - 1) * 100:+6.0f} %"
    print(row)
if len(sys.argv) > 3:
    write_into(Path(sys.argv[2]), NEWEST_MARKS, table(NEWEST_COLUMNS, NEWEST_ROWS))
elif len(sys.argv) > 2:
    packs = "With a shader pack (Complementary Reimagined, 8 chunks):"
    write_into(Path(sys.argv[2]), MARKS, f"{table(COLUMNS, ROWS)}\n\n{packs}\n\n{table(PACK_COLUMNS, PACK_ROWS)}")
