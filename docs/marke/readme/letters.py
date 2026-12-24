"""Words as outlines: GitHub shows pictures without any font of ours."""

from pathlib import Path

from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.transformPen import TransformPen
from fontTools.ttLib import TTFont

FOLDER = Path(__file__).parents[3] / "fabric/src/main/resources/assets/damascium/ui"
TEXT, STRONG = "text.ttf", "strong.ttf"
_loaded = {}


def number(value, digits=1):
    return f"{value:.{digits}f}".rstrip("0").rstrip(".") if "." in f"{value:.{digits}f}" else f"{value:.{digits}f}"


def _font(name):
    if name not in _loaded:
        font = TTFont(FOLDER / name)
        _loaded[name] = font, font.getGlyphSet(), font.getBestCmap(), font["hmtx"]
    return _loaded[name]


def width(words, size, font=TEXT, tracking=0.0):
    file, _, names, widths = _font(font)
    return sum(widths[names[ord(letter)]][0] for letter in words) * size / file["head"].unitsPerEm + tracking * size * len(words)


def outline(words, size, x, y, font=TEXT, tracking=0.0, end=False):
    """The path of the words, starting at x or, with end, ending there."""
    file, glyphs, names, widths = _font(font)
    scale = size / file["head"].unitsPerEm
    if end:
        x -= width(words, size, font, tracking)
    parts = []
    for letter in words:
        name = names[ord(letter)]
        pen = SVGPathPen(glyphs, ntos=number)
        glyphs[name].draw(TransformPen(pen, (scale, 0, 0, -scale, x, y)))
        parts.append(pen.getCommands())
        x += widths[name][0] * scale + tracking * size
    return "".join(parts)
