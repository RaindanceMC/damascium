#!/usr/bin/env -S uv run -q --no-project --script
# /// script
# dependencies = ["fonttools"]
# ///
"""Builds the interface fonts: tools/ui/fonts.py <dir with PlusJakartaSans.ttf, lucide.ttf, lucide-info.json>

Icons and the D of the logo are glyphs too, so text and icons share one way of drawing.
"""

import json
import re
import sys
from pathlib import Path

from fontTools.pens.cu2quPen import Cu2QuPen
from fontTools.pens.transformPen import TransformPen
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.subset import Options, Subsetter
from fontTools.svgLib.path import parse_path
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont

ICONS = (
    "play users settings-2 languages accessibility log-out search undo-2 check chevron-right "
    "mountain image monitor hammer globe x puzzle cloud gauge sun leaf"
).split()
ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "fabric/src/main/resources/assets/damascium/ui"


def subset(font, codepoints):
    for table in ("GSUB", "GPOS", "GDEF"):
        if table in font.reader.tables:
            del font[table]
    options = Options()
    options.layout_features = []
    options.name_IDs = [0, 1, 2, 13, 14]
    options.hinting = False
    tool = Subsetter(options)
    tool.populate(unicodes=codepoints)
    tool.subset(font)


def main(source):
    source = Path(source)
    OUT.mkdir(parents=True, exist_ok=True)
    latin = [
        *range(0x20, 0x7F),
        *range(0xA0, 0x250),
        *range(0x1EA0, 0x1EFA),
        *range(0x2010, 0x2027),
        0x2030,
        0x2039,
        0x203A,
        0x20AC,
        0x2192,
        0x2212,
        0x00D7,
    ]
    for name, weight in {"text": 500, "strong": 600}.items():
        font = instantiateVariableFont(TTFont(source / "PlusJakartaSans.ttf"), {"wght": weight})
        subset(font, latin)
        # Its own space is so narrow that words run together without kerning
        font["hmtx"][font.getBestCmap()[0x20]] = (250, 0)
        font.save(OUT / f"{name}.ttf")

    info = json.loads((source / "lucide-info.json").read_text())
    points = {name: int(info[name]["encodedCode"][1:], 16) for name in ICONS}
    font = TTFont(source / "lucide.ttf")
    subset(font, points.values())
    # The D, on the same square as the icons
    em = font["head"].unitsPerEm
    logo = re.findall(r'd="([^"]+)"', (ROOT / "docs/marke/icon/icon.svg").read_text())[1]
    glyph = TTGlyphPen(None)
    scale = em / 512
    parse_path(logo, TransformPen(Cu2QuPen(glyph, 1, reverse_direction=False), (scale, 0, 0, -scale, 0, em + font["hhea"].descent)))
    font.setGlyphOrder([*font.getGlyphOrder(), "damascium"])
    font["glyf"]["damascium"] = glyph.glyph()
    font["hmtx"]["damascium"] = (em, 0)
    for table in font["cmap"].tables:
        if table.isUnicode():
            table.cmap[0xF000] = "damascium"
    font.save(OUT / "icons.ttf")
    print(font["hhea"].ascent, font["hhea"].descent, em)
    for name, point in points.items():
        print(f"{name} \\u{point:04x}")


main(sys.argv[1])
