#!/usr/bin/env python3
"""Compares the screenshots of the companion's benchmark with its first variant: tools/diff.py run/out/<name> [base]"""

import sys
from pathlib import Path

import numpy as np
from PIL import Image


def load(path):
    return np.asarray(Image.open(path).convert("RGB")).astype(int)


def main(folder, base="base"):
    for reference in sorted(Path(folder).glob(f"*_{base}.png")):
        spot = reference.name.removesuffix(f"_{base}.png")
        expected = load(reference)
        for other in sorted(Path(folder).glob(f"{spot}_*.png")):
            if other == reference or other.name.startswith("diff"):
                continue
            difference = np.abs(load(other) - expected).max(axis=2)
            shares = "  ".join(f">{limit}: {(difference > limit).mean():8.4%}" for limit in (0, 2, 8))
            print(f"{other.stem:28} {shares}  max {difference.max():3}  mean {difference.mean():.4f}")
            Image.fromarray(np.clip(difference * 16, 0, 255).astype(np.uint8)).save(Path(folder) / f"diff_{other.stem}.png")


main(*sys.argv[1:])
