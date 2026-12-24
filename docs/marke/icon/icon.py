# /// script
# requires-python = ">=3.11"
# dependencies = ["numpy", "shapely", "pillow"]
# ///
"""Damascium icon: a D of forged steel; one hammer blow dents the layers below it.

uv run icon.py  ->  icon.svg, icon.png (512), pruefung.png (small sizes)
"""

import math
import subprocess
from pathlib import Path

import numpy as np
from PIL import Image
from shapely.geometry import LineString, Polygon
from shapely.ops import unary_union

OUT = Path(__file__).parent
EMBER, WHITE = "#c8432b", "#ffffff"
LEFT, RIGHT, TOP, BOTTOM = 106, 414, 92, 420
CORNER, TIP, GAP = 12, 5, 27
BLOW_X = 232
# rest height, depth of the dent, width of the dent: the blow fades out with depth
LAYERS = [(182, 88, 56), (296, 52, 72)]


def rounded(shape, r):
    return shape.buffer(-r, quad_segs=32).buffer(2 * r, quad_segs=32).buffer(-r, quad_segs=32)


def letter():
    r = (BOTTOM - TOP) / 2
    arc = [(RIGHT - r + r * math.cos(t), (TOP + BOTTOM) / 2 + r * math.sin(t)) for t in np.linspace(-math.pi / 2, math.pi / 2, 240)]
    return rounded(Polygon([(LEFT, TOP), *arc, (LEFT, BOTTOM)]), CORNER)


def seam(rest, depth, width):
    x = np.linspace(LEFT - 40, RIGHT + 40, 800)
    return LineString(np.column_stack([x, rest + depth * np.exp(-((x - BLOW_X) ** 2) / (2 * width**2))])).buffer(GAP / 2, quad_segs=32)


pieces = [rounded(p, TIP) for p in letter().difference(unary_union([seam(*l) for l in LAYERS])).geoms]
assert len(pieces) == 3, "the cuts must split the D into three layers"
d = "".join("M" + "L".join(f"{x:.2f} {y:.2f}" for x, y in p.simplify(0.04).exterior.coords[:-1]) + "Z" for p in pieces)
svg = OUT / "icon.svg"
svg.write_text(
    f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512"><path fill="{EMBER}" d="M0 0h512v512H0z"/><path fill="{WHITE}" d="{d}"/></svg>\n'
)


def png(size, to):
    subprocess.run(["rsvg-convert", "-w", str(size), "-o", to, svg], check=True)
    return Image.open(to).convert("RGB")


png(512, OUT / "icon.png")
sheet = Image.new("RGB", (1180, 552), "#1e1f22")
sheet.paste("#f2f3f5", (860, 0, 1180, 552))
sheet.paste(png(512, OUT / "_t.png"), (20, 20))
for x0 in (570, 890):
    y = 20
    for size in (256, 96, 64, 32, 16):
        sheet.paste(png(size, OUT / "_t.png"), (x0, y))
        y += size + 14
(OUT / "_t.png").unlink()
sheet.save(OUT / "pruefung.png")
