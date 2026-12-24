# /// script
# requires-python = ">=3.11"
# dependencies = ["pillow"]
# ///
"""What the player sees, and how little of the world that takes: the moving picture of the README.

  LIMIT=700 tools/duel.sh reveal damascium -Dduel.direct=false -Dduel.reveal=-90,70,-20,70,-10 -Dduel.steps=60 -Dduel.spots=…
  uv run reveal.py ../../../run/out/reveal/damascium/hills  ->  reveal.webp, reveal-still.webp

The player's view loses its sky, the camera leaves the player's eyes, and at the end the rest of the world appears in steel.
"""

import sys
from pathlib import Path

from PIL import Image, ImageChops, ImageEnhance, ImageOps

HERE = Path(__file__).parent
SIZE = (880, 495)
FPS = 20
STEEL = ("#20262c", "#c3cbd3")
SHADOWED = 0.55

folder = Path(sys.argv[1])


def load(name):
    picture = Image.open(folder / f"{name}.png").convert("RGBA")
    # Clear pixels must not bleed into the edges while it shrinks
    return picture.convert("RGBa").resize(SIZE, Image.Resampling.LANCZOS).convert("RGBA")


def steel(picture):
    grey = ImageOps.colorize(ImageEnhance.Contrast(picture.convert("L")).enhance(1.15), *STEEL)
    grey.putalpha(picture.getchannel("A").point(lambda a: round(a * SHADOWED)))
    return grey


def faded(picture, share):
    result = picture.copy()
    result.putalpha(picture.getchannel("A").point(lambda a: round(a * share)))
    return result


def smooth(i, count):
    t = i / count
    return t * t * (3 - 2 * t)


sky, eyes, world = load("sky"), load("eyes"), load("world")
way = [load(path.stem) for path in sorted(folder.glob("way-*.png"))]
end = way[-1]
rest = steel(world)
# Where both show the same face, the coloured one covers the grey one completely
covered = ImageChops.multiply(rest.getchannel("A"), ImageChops.invert(end.getchannel("A")))
rest.putalpha(covered)

frames, times = [], []


def show(picture, milliseconds=1000 // FPS):
    frames.append(picture)
    times.append(milliseconds)


show(sky, 1400)
for i in range(1, 9):
    show(Image.alpha_composite(faded(sky, 1 - smooth(i, 8)), eyes))
for picture in way:
    show(picture)
for i in range(1, 13):
    show(Image.alpha_composite(faded(rest, smooth(i, 12)), end))
last = frames[-1]
times[-1] = 3200
for i in range(1, 9):
    show(Image.blend(last.convert("RGBa"), sky.convert("RGBa"), smooth(i, 8)).convert("RGBA"))

frames[0].save(
    HERE / "reveal.webp",
    save_all=True,
    append_images=frames[1:],
    duration=times,
    loop=0,
    quality=62,
    alpha_quality=80,
    method=6,
    minimize_size=True,
)
last.save(HERE / "reveal-still.webp", quality=82, method=6)
for name in ("reveal.webp", "reveal-still.webp"):
    print(name, (HERE / name).stat().st_size // 1024, "KB")
