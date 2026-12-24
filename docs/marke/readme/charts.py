# /// script
# requires-python = ">=3.11"
# dependencies = ["fonttools"]
# ///
"""The bar charts of the README, straight from the reports of tools/league.sh.

uv run charts.py ../../../run/out/final  ->  terrain-light.svg, terrain-dark.svg, shaders-….svg, more-….svg
"""

import contextlib
import io
import runpy
import sys
from pathlib import Path

from letters import STRONG, outline, width

HERE = Path(__file__).parent
WIDTH = 880
LABELS, BARS, ROOM = 236, 248, 70
BAR, GAP, GROUP, HEAD, TITLE = 15, 2, 22, 46, 40
INK = {
    "light": {"text": "#1f2328", "quiet": "#59636e", "line": "#d1d9e0", "ours": "#c8432b", "first": "#5f6b78", "second": "#a9b3be"},
    "dark": {"text": "#f0f6fc", "quiet": "#9198a1", "line": "#3d444d", "ours": "#e2593d", "first": "#8d98a5", "second": "#525c67"},
}

CHARTS = {
    "terrain": (
        "Time per frame in milliseconds, shorter is faster",
        {"damascium": "Damascium", "sodium": "Sodium", "stack": "17 mods with Sodium"},
        [
            (
                "16 chunks",
                [
                    ("Jungle", "hills/rd16/turn"),
                    ("Below the trees", "ground/rd16/turn"),
                    ("Cliff", "cliff/rd16/turn"),
                    ("In flight", "flight/rd16"),
                ],
            ),
            (
                "8 chunks",
                [
                    ("Jungle", "hills/rd8/turn"),
                    ("Below the trees", "ground/rd8/turn"),
                    ("Cliff", "cliff/rd8/turn"),
                    ("In flight", "flight/rd8"),
                ],
            ),
        ],
    ),
    "shaders": (
        "Time per frame in milliseconds with Complementary Reimagined, shorter is faster",
        {"damascium": "Damascium", "iris": "Iris and Sodium", "stackiris": "17 mods with Iris"},
        [
            (
                "8 chunks",
                [
                    ("Jungle", "pack hills/rd8/turn"),
                    ("Below the trees", "pack ground/rd8/turn"),
                    ("Cliff", "pack cliff/rd8/turn"),
                    ("In flight", "pack flight/rd8"),
                    ("240 animals", "pack mobs/rd8"),
                ],
            )
        ],
    ),
}


def figures(folder):
    sys.argv = ["league.py", str(folder)]
    with contextlib.redirect_stdout(io.StringIO()):
        return runpy.run_path(str(HERE.parents[2] / "tools/league.py"))["best"]


def bar(x, y, length, colour):
    """Square where it starts, round where it ends."""
    r = min(4, length)
    return f'<path fill="{colour}" d="M{x} {y}h{length - r:.1f}a{r} {r} 0 0 1 {r} {r}v{BAR - 2 * r}a{r} {r} 0 0 1-{r} {r}h-{length - r:.1f}z"/>'


def draw(best, title, names, panels, ink):
    out, y = [], 24
    out.append((outline(title, 15, 0, y), "quiet"))
    x = 0
    y += 30
    for fighter, name in names.items():
        out.append(f'<rect x="{x}" y="{y - 11}" width="12" height="12" rx="3" fill="{ink[slot(names, fighter)]}"/>')
        out.append((outline(name, 15, x + 19, y, STRONG if fighter == "damascium" else "text.ttf"), "text"))
        x += 19 + width(name, 15, STRONG) + 26
    top = y + 34
    bottoms = []
    side_by_side = len(panels) > 1
    for column, (panel, rows) in enumerate(panels):
        left = column * (WIDTH / 2 + 10) if side_by_side else 0
        labels = 126 if side_by_side else 150
        room = (WIDTH / 2 - 10 if side_by_side else WIDTH) - labels - 52
        rows = [(name, best.get(f"{key} frame, ms", {})) for name, key in rows]
        rows = [(name, values) for name, values in rows if "damascium" in values]
        most = max(max(values[f] for f in names if f in values) for _, values in rows)
        y = top
        if side_by_side:
            out.append((outline(panel, 17, left, y, STRONG), "text"))
            y += 20
        for name, values in rows:
            shown = [f for f in names if f in values]
            height = len(shown) * (BAR + GAP) - GAP
            out.append((outline(name, 15, left, y + height / 2 + 5), "text"))
            for fighter in shown:
                length = values[fighter] / most * room
                out.append(bar(round(left + labels, 1), y, length, ink[slot(names, fighter)]))
                value = f"{values[fighter]:.1f}" if values[fighter] >= 10 else f"{values[fighter]:.2f}"
                out.append(
                    (
                        outline(value, 12.5, left + labels + length + 7, y + BAR - 3.2, STRONG if fighter == "damascium" else "text.ttf"),
                        "text" if fighter == "damascium" else "quiet",
                    )
                )
                y += BAR + GAP
            y += GROUP - GAP
        bottoms.append(y - GROUP)
    height = max(bottoms) + 8
    body = "".join(part if isinstance(part, str) else f'<path fill="{ink[part[1]]}" d="{part[0]}"/>' for part in out)
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="-2 0 {WIDTH + 2} {height}" role="img" aria-label="{title}">{body}</svg>\n'


def slot(names, fighter):
    return ("ours", "first", "second")[list(names).index(fighter)]


best = figures(Path(sys.argv[1]).resolve())
for name, (title, names, panels) in CHARTS.items():
    for mode, ink in INK.items():
        (HERE / f"{name}-{mode}.svg").write_text(draw(best, title, names, panels, ink))
