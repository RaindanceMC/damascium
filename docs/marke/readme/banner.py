# /// script
# requires-python = ">=3.11"
# dependencies = ["numpy", "contourpy", "shapely", "fonttools"]
# ///
"""The banner of the README: layered steel in the raindrop pattern. The last blow still glows and cools down to steel.

uv run banner.py  ->  banner.svg
"""
import re
from pathlib import Path

import numpy as np
from contourpy import contour_generator
from letters import STRONG, outline
from shapely.geometry import LineString

HERE = Path(__file__).parent
WIDTH, HEIGHT = 1280, 420
EMBER = "#c8432b"
PLATE = "#16181b"
STEEL = ["#2a2e33", "#363b41", "#454b52", "#59616a"]
MARK = 176
MARK_X, MARK_Y = 96, (HEIGHT - MARK) // 2
# Where the hammer hit last: right on top of the D
BLOW = (MARK_X + MARK * 0.40, MARK_Y - 6)
GLOW = 300


def layers():
    """Rest height of the layer that ended up at each point. Every blow pushes the layers below it down."""
    x, y = np.meshgrid(np.linspace(-20, WIDTH + 20, 660), np.linspace(-20, HEIGHT + 20, 230))
    rest = y + 9 * np.sin(x / 173 + 0.6) + 5 * np.sin(x / 71 + y / 90) + 3 * np.sin(x / 37 - y / 60 + 2)
    random = np.random.default_rng(118)
    drops = []
    while len(drops) < 15:
        at = random.uniform((330, -10), (WIDTH + 10, HEIGHT + 10))
        # Room for the words, and none on top of each other
        if 300 < at[0] < 980 and 118 < at[1] < 300 or any(np.hypot(*(at - other[:2])) < 118 for other in drops):
            continue
        width = random.uniform(22, 38)
        # More than 1.65 of the width and the layers close into rings
        drops.append((*at, width, width * random.uniform(1.5, 2.7)))
    for cx, cy, width, depth in drops:
        rest -= depth * np.exp(-((x - cx) ** 2 + (y - cy) ** 2) / (2 * width ** 2))
    cx, cy = BLOW
    deep = np.where(y > cy, np.exp(-(y - cy) / 170), np.exp(-((y - cy) ** 2) / (2 * 60 ** 2)))
    rest -= 64 * np.exp(-((x - cx) ** 2) / (2 * 66 ** 2)) * deep
    return x, y, rest


def path(line):
    line = LineString(line).simplify(0.35)
    points = np.round(np.array(line.coords), 1)
    steps = np.diff(points, axis=0)
    number = lambda v: f"{v:.1f}".rstrip("0").rstrip(".").replace("-0.", "-.").removeprefix("0") or "0"
    return f"M{number(points[0][0])} {number(points[0][1])}l" + " ".join(f"{number(a)} {number(b)}" for a, b in steps)


x, y, rest = layers()
contours = contour_generator(x, y, rest)
random = np.random.default_rng(7)
steel = {colour: [] for colour in STEEL}
hot = []
for level in np.arange(rest.min(), rest.max(), 7.5):
    colour = STEEL[random.choice(4, p=[.36, .32, .22, .10])]
    for line in contours.lines(level):
        if len(line) < 6:
            continue
        steel[colour].append(path(line))
        near = np.hypot(line[:, 0] - BLOW[0], line[:, 1] - BLOW[1]) < GLOW
        for run in np.split(np.arange(len(line)), np.flatnonzero(np.diff(near.astype(int))) + 1):
            if near[run[0]] and len(run) > 5:
                hot.append(path(line[run]))

mark = re.search(r'd="([^"]+)"', (HERE.parent / "icon/mark.svg").read_text()).group(1)
name = outline("Damascium", 112, 328, HEIGHT / 2 + 40, STRONG, -0.024)
scale = MARK / 328
svg = [f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {WIDTH} {HEIGHT}" role="img" aria-label="Damascium">',
       "<style>",
       "@keyframes cool{0%{opacity:0}5%{opacity:1}100%{opacity:0}}@keyframes ember{0%{fill:#fff}7%{fill:#ffc2ae}100%{fill:#fff}}",
       ".h{fill:none;stroke:url(#e);stroke-width:2;opacity:0;animation:cool 5s cubic-bezier(.3,.5,.4,1) .4s both}",
       ".m{animation:ember 3s cubic-bezier(.2,.6,.3,1) .4s both}",
       "@media(prefers-reduced-motion:reduce){.h,.m{animation:none}}",
       "</style>",
       # The steel is polished flat where the words stand
       '<radialGradient id="q" cx="635" cy="212" r="1" gradientUnits="userSpaceOnUse" gradientTransform="translate(635 212) scale(390 104) translate(-635 -212)"><stop offset=".62"/><stop offset="1" stop-color="#fff"/></radialGradient>'
       f'<radialGradient id="e" cx="{BLOW[0]:.0f}" cy="{BLOW[1]:.0f}" r="{GLOW}" gradientUnits="userSpaceOnUse"><stop stop-color="#ff7a52"/><stop offset=".3" stop-color="{EMBER}"/><stop offset="1" stop-color="{EMBER}" stop-opacity="0"/>',
       f'<animate attributeName="r" from="{GLOW}" to="{GLOW // 3}" begin=".4s" dur="5s" fill="freeze"/></radialGradient>',
       f'<mask id="w"><path fill="url(#q)" d="M0 0h{WIDTH}v{HEIGHT}H0z"/></mask>',
       f'<clipPath id="p"><rect width="{WIDTH}" height="{HEIGHT}" rx="14"/></clipPath><g clip-path="url(#p)"><path fill="{PLATE}" d="M0 0h{WIDTH}v{HEIGHT}H0z"/><g mask="url(#w)">']
svg += [f'<path fill="none" stroke="{colour}" stroke-width="1.6" d="{"".join(lines)}"/>' for colour, lines in steel.items()]
svg += [f'<path class="h" d="{"".join(hot)}"/></g>']
svg += [f'<path class="m" fill="#fff" transform="translate({MARK_X - 106 * scale:.2f} {MARK_Y - 92 * scale:.2f}) scale({scale:.4f})" d="{mark}"/>',
        f'<path fill="#fff" d="{name}"/></g></svg>\n']
(HERE / "banner.svg").write_text("".join(svg))
