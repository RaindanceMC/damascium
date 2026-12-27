#!/usr/bin/env -S uv run -q --no-project --script
# /// script
# dependencies = ["pillow"]
# ///
"""Paints the little pictures of the living world: tools/effects/sprites.py

Each is a drawing in letters below. A letter stands for how bright a pixel is, the color comes from the game. `Sprite` names the places.
"""

import math
from pathlib import Path

from PIL import Image

OUT = Path(__file__).resolve().parents[2] / "fabric/src/main/resources/assets/damascium/effects/sprites.png"
SIZE = 128
CELL = 8
SHADES = {
    ".": None,
    "1": (110, 255),
    "2": (150, 255),
    "3": (190, 255),
    "4": (225, 255),
    "5": (255, 255),
    "a": (255, 60),
    "b": (255, 120),
    "c": (255, 180),
}

# Eight pixels wide and high, from the left to the right
SMALL = [
    # Broad leaves
    "...55...|..5443..|.544433.|.544333.|.443332.|..33322.|...232..|....1...",
    "..4.....|.5544...|.54443..|..544332|..443332|...33322|....22.1|........",
    "....4...|..4553..|.4454332|..544332|.4443322|..33322.|...221..|....1...",
    # Needles
    "......5.|.....5..|...45...|..44....|..3.....|.3......|........|........",
    "..5.....|..54....|...43...|....43..|.....3..|........|........|........",
    # Petals
    "........|..55....|.5554...|.5544...|..443...|........|........|........",
    "........|........|..455...|..5554..|...43...|........|........|........",
    # Long leaves
    ".....55.|....554.|...554..|..5443..|.4433...|.332....|.2......|........",
]
LINES = [
    # Mote, spark, drop, glint in three sizes
    "........|........|........|...55...|...55...|........|........|........",
    "",
    "........|........|...cc...|..c55c..|..c55c..|...cc...|........|........",
    "........|...b....|...5....|..555...|..555...|...4....|........|........",
    "",
    "........|........|...c....|..c5c...|...c....|........|........|........",
    "...a....|...c....|...5....|.ac5ca..|...5....|...c....|...a....|........",
    "...b....|...c....|..b5b...|bc555cb.|..b5b...|...c....|...b....|........",
]
MOTHS = [
    # Moths with their wings up, half and down
    "........|.4....4.|.54..45.|.55335..|..5335..|...33...|........|........",
    "........|........|..4..4..|.553355.|.5.33.5.|...33...|........|........",
    "........|........|...33...|..5335..|.553355.|.54..45.|........|........",
    "",
    # Splash on the ground in four pictures
    "........|........|........|........|........|...b....|..c5c...|..555...",
    "........|........|........|...c....|.c...c..|..c.c...|.b555b..|..b5b...",
    "........|........|..b..b..|.b....b.|........|b..c...b|.c...c..|..bcb...",
    "........|.a....a.|........|a......a|........|........|b..a...b|.a.a.a..",
]


def paint(image, x, y, drawing):
    for row, line in enumerate(drawing.split("|")):
        for column, letter in enumerate(line):
            if SHADES[letter]:
                shade, alpha = SHADES[letter]
                image.putpixel((x + column, y + row), (shade, shade, shade, alpha))


def ring(image, x, y, size, radius, width, alpha):
    """A circle of pixels, brighter on the side of the sky."""
    middle = (size - 1) / 2
    for row in range(size):
        for column in range(size):
            distance = math.hypot(column - middle, row - middle)
            if abs(distance - radius) <= width / 2:
                shade = 255 if row < middle else 215
                image.putpixel((x + column, y + row), (shade, shade, shade, alpha))


def cloud(image, x, y, size, blobs, alpha):
    """Something soft in three steps, because more of them would not look like Minecraft."""
    for row in range(size):
        for column in range(size):
            inside = max(1 - math.hypot(column - cx, row - cy) / radius for cx, cy, radius in blobs)
            if inside > 0:
                step = min(3, 1 + int(inside * 4))
                image.putpixel((x + column, y + row), (255, 255, 255, alpha * step // 3))


def main():
    image = Image.new("RGBA", (SIZE, SIZE), (255, 255, 255, 0))
    for row, drawings in enumerate((SMALL, LINES, MOTHS)):
        for column, drawing in enumerate(drawings):
            paint(image, column * CELL, row * CELL, drawing)
    # What falls or flies: a streak one pixel wide. Its upper end goes first and is the brightest
    for row in range(16):
        image.putpixel((64, row), (255, 255, 255, 240 - 15 * row))
    # A plain area for whatever only has a color
    for row in range(4):
        for column in range(4):
            image.putpixel((72 + column, row), (255, 255, 255, 255))
    # A light in the dark: the body and what glows around it
    for row in range(16):
        for column in range(16):
            distance = math.hypot(column - 7.5, row - 7.5)
            alpha = 255 if distance < 1.5 else int(150 * max(0, 1 - distance / 7.5) ** 2)
            if alpha > 3:
                image.putpixel((80 + column, row), (255, 255, 255, alpha))
    for step, (radius, alpha) in enumerate(((2.2, 230), (4.1, 200), (5.6, 150), (7.2, 95))):
        ring(image, step * 16, 24, 16, radius, 1.1, alpha)
    # For waves, which get much larger
    ring(image, 0, 48, 32, 15.2, 1.2, 150)
    cloud(image, 64, 24, 16, [(7.5, 7.5, 7), (4.5, 9, 4), (11, 6, 4)], 255)
    cloud(image, 80, 24, 16, [(6, 6.5, 5.5), (10.5, 9, 5)], 255)
    cloud(image, 96, 24, 16, [(8, 9, 6), (6, 5, 4), (11, 5.5, 3.5)], 255)
    # Foam, and a bubble of lava in four pictures
    foam = [
        "..c55...|.5..c5..|5....5c.|.5..5..5|..55.c.5|.c...55.|..c55...|........",
        "........|..55.c..|.5..5...|.c..55..|..55..5.|....c5..|........|........",
        "........|...c....|..5.5...|...5..c.|.c..55..|..55....|........|........",
    ]
    for column, drawing in enumerate(foam):
        paint(image, column * CELL, 40, drawing)
    lava = [
        "........|........|........|........|........|........|..2332..|.233332.",
        "........|........|........|........|..2332..|.234332.|.233332.|22333322",
        "........|........|..2333..|.244333.|.243333.|23333332|23333332|22333322",
        "........|...3....|.3....3.|3......3|2......2|2.3..3.2|2......2|22333322",
    ]
    for column, drawing in enumerate(lava):
        paint(image, 32 + column * CELL, 40, drawing)
    OUT.parent.mkdir(parents=True, exist_ok=True)
    image.save(OUT, optimize=True)


main()
