"""Makes the textures of our shader pack: uv run --with numpy --with pillow tools/shaderpack/textures.py

waves.bin   an ocean that repeats itself: its slopes along x and z, its height, and how much the crests are pressed together
clouds.png  red: where clouds are, green: their bulges, blue: fine wisps, alpha: the web that foam draws on water
smoke.png   four soft noises that have nothing to do with each other, each value as often as any other
blocks.png  how far it is to the edge of the nearest cloud, for clouds made of blocks. The edge itself is 0.5, inside is brighter
"""

from pathlib import Path

import numpy as np
from PIL import Image

FOLDER = Path(__file__).parents[2] / "fabric/src/main/resources/damascium/shaderpack/shaders/textures"
GRAVITY = 9.81


def grid(size):
    k = np.fft.fftfreq(size, 1 / size)
    return np.meshgrid(k, k, indexing="xy")


def waves(size=256, meters=32.0, wind=7.5, seed=7):
    """Tessendorf's way: random waves, each as high as the wind would make it, added up by a Fourier transform."""
    random = np.random.default_rng(seed)
    x, z = grid(size)
    kx, kz = 2 * np.pi * x / meters, 2 * np.pi * z / meters
    k = np.hypot(kx, kz)
    k[0, 0] = 1
    longest = wind**2 / GRAVITY
    along = (kx * 0.8 + kz * 0.6) / k
    spectrum = np.exp(-1 / (k * longest) ** 2) / k**4 * (0.25 + 0.75 * along**2) * np.exp(-((k * 0.09) ** 2))
    spectrum[0, 0] = 0
    tones = random.normal(size=(size, size)) + 1j * random.normal(size=(size, size))
    tones *= np.sqrt(spectrum)

    def field(factor):
        return np.fft.ifft2(tones * factor).real * size * size

    height = field(1)
    scale = 1 / height.std()
    slope_x, slope_z = field(1j * kx) * scale, field(1j * kz) * scale
    # Where water is pushed together from both sides, crests break
    xx, zz, xz = (field(-kx * kx / k) * scale, field(-kz * kz / k) * scale, field(-kx * kz / k) * scale)
    squeezed = 1 - ((1 + 0.5 * xx) * (1 + 0.5 * zz) - 0.25 * xz * xz)
    return np.stack([slope_x, slope_z, height * scale, squeezed], axis=-1)


def smooth_noise(size, cells, random):
    """Perlin noise that repeats itself after so many cells."""
    angles = random.uniform(0, 2 * np.pi, (cells, cells))
    at = np.arange(size) * cells / size
    x, y = np.meshgrid(at, at)
    x0, y0 = x.astype(int), y.astype(int)
    fx, fy = x - x0, y - y0

    def corner(dx, dy):
        angle = angles[(y0 + dy) % cells, (x0 + dx) % cells]
        return np.cos(angle) * (fx - dx) + np.sin(angle) * (fy - dy)

    u, v = (f * f * f * (f * (f * 6 - 15) + 10) for f in (fx, fy))
    top = corner(0, 0) * (1 - u) + corner(1, 0) * u
    bottom = corner(0, 1) * (1 - u) + corner(1, 1) * u
    return top * (1 - v) + bottom * v


def bubbles(size, cells, random):
    """1 in the middle of round cells, 0 between them."""
    points = random.uniform(0, 1, (cells, cells, 2))
    at = (np.arange(size) + 0.5) * cells / size
    x, y = np.meshgrid(at, at)
    nearest = np.full((size, size), 9.0)
    for dy in (-1, 0, 1):
        for dx in (-1, 0, 1):
            cx, cy = np.floor(x).astype(int) + dx, np.floor(y).astype(int) + dy
            point = points[cy % cells, cx % cells]
            nearest = np.minimum(nearest, np.hypot(cx + point[..., 0] - x, cy + point[..., 1] - y))
    return np.clip(1 - nearest, 0, 1)


def layered(noise, size, cells, octaves, random, loss=0.5):
    total = sum(loss**i * noise(size, cells << i, random) for i in range(octaves))
    return ranked(total)


def ranked(values):
    """The same order, but every value as often as any other. So a threshold of 0.4 always covers 40 %."""
    order = values.ravel().argsort().argsort().reshape(values.shape)
    return order / (values.size - 1)


def web(size, cells, random):
    """1 on the lines where two cells meet. The cells are pulled out of shape, foam has no straight lines."""
    points = random.uniform(0, 1, (cells, cells, 2))
    pull = [smooth_noise(size, cells // 2, random) + 0.5 * smooth_noise(size, cells * 2, random) for _ in range(2)]
    at = (np.arange(size) + 0.5) * cells / size
    x, y = np.meshgrid(at, at)
    x, y = x + pull[0], y + pull[1]
    first, second = np.full((size, size), 9.0), np.full((size, size), 9.0)
    for dy in (-1, 0, 1):
        for dx in (-1, 0, 1):
            cx, cy = np.floor(x).astype(int) + dx, np.floor(y).astype(int) + dy
            point = points[cy % cells, cx % cells]
            away = np.hypot(cx + point[..., 0] - x, cy + point[..., 1] - y)
            second = np.minimum(second, np.maximum(first, away))
            first = np.minimum(first, away)
    return np.clip(1 - (second - first) * 1.6, 0, 1)


def foam(size, random):
    """Wide meshes with narrow ones in between, thicker in some places than in others."""
    lines = web(size, 8, random) ** 2 + 0.55 * web(size, 20, random) ** 2 + 0.25 * web(size, 44, random) ** 2
    return ranked(lines * (0.75 + 0.6 * ranked(smooth_noise(size, 6, random))))


def clouds(size=512, seed=3):
    random = np.random.default_rng(seed)
    shapes = layered(smooth_noise, size, 5, 5, random)
    bulges = layered(bubbles, size, 12, 3, random)
    wisps = layered(smooth_noise, size, 32, 3, random, 0.6)
    return np.stack([shapes * 0.75 + bulges * 0.25, bulges, wisps, foam(size, random)], axis=-1)


def smoke(size=256, cells=16, seed=5):
    random = np.random.default_rng(seed)
    return np.stack([layered(smooth_noise, size, cells, 2, random, 0.3) for _ in range(4)], axis=-1)


def blocks(cells=128, texels=4, reach=2.0, seed=11):
    """Squares that are cloud or sky, and the distance to where one becomes the other, up to so many squares."""
    random = np.random.default_rng(seed)
    noise = layered(smooth_noise, cells, 20, 2, random, 0.45) * 0.75 + ranked(smooth_noise(cells, 6, random)) * 0.25
    full = ranked(noise) > 0.72
    size, most = cells * texels, int(reach * texels) + 1
    cloud = np.repeat(np.repeat(full, texels, 0), texels, 1)
    distance = np.full((size, size), 9.0 * texels)
    for dy in range(-most, most + 1):
        for dx in range(-most, most + 1):
            other = np.roll(cloud, (dy, dx), (0, 1)) != cloud
            # From the middle of this texel to the closest side of that one
            away = np.hypot(max(abs(dx) - 0.5, 0), max(abs(dy) - 0.5, 0))
            distance[other] = np.minimum(distance[other], away)
    signed = np.where(cloud, distance, -distance) / texels
    return np.clip(signed / reach * 0.5 + 0.5, 0, 1)


def main():
    FOLDER.mkdir(parents=True, exist_ok=True)
    waves().astype("<f2").tofile(FOLDER / "waves.bin")
    Image.fromarray((blocks() * 255 + 0.5).astype(np.uint8), "L").save(FOLDER / "blocks.png", optimize=True)
    Image.fromarray((smoke() * 255 + 0.5).astype(np.uint8), "RGBA").save(FOLDER / "smoke.png", optimize=True)
    Image.fromarray((clouds() * 255 + 0.5).astype(np.uint8), "RGBA").save(FOLDER / "clouds.png", optimize=True)


if __name__ == "__main__":
    main()
