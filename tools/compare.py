#!/usr/bin/env python3
"""Compares screenshots of two duel runs: tools/compare.py run/out/x/vanilla run/out/x/damascium [heatmap-dir]"""

import sys
from pathlib import Path

import numpy as np
from PIL import Image


def load(path):
    return np.asarray(Image.open(path).convert("RGB")).astype(np.int16)


def main(reference, other, heatmaps=None):
    for path in sorted(Path(reference).glob("*.png")):
        candidate = Path(other) / path.name
        if not candidate.exists():
            continue
        a, b = load(path), load(candidate)
        difference = np.abs(a - b).max(axis=2)
        h, w = (n // 40 * 40 for n in difference.shape)
        tiles = difference[:h, :w].reshape(h // 40, 40, w // 40, 40).mean(axis=(1, 3))
        y, x = np.unravel_index(tiles.argmax(), tiles.shape)
        print(
            f"{path.stem:14} >8: {(difference > 8).mean():7.3%}  >32: {(difference > 32).mean():7.3%}  "
            f"mean {difference.mean():.3f}  worst tile {tiles.max():.1f} at {x * 40},{y * 40}"
        )
        if heatmaps:
            Path(heatmaps).mkdir(parents=True, exist_ok=True)
            Image.fromarray(np.clip(difference * 8, 0, 255).astype(np.uint8)).save(Path(heatmaps) / path.name)


main(*sys.argv[1:])
