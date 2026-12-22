#!/usr/bin/env python3
"""Compares benchmark screenshots with the first variant: tools/diff.py run/out/<name> [base]"""
import sys, pathlib
import numpy as np
from PIL import Image

out = pathlib.Path(sys.argv[1])
base = sys.argv[2] if len(sys.argv) > 2 else 'base'
load = lambda p: np.asarray(Image.open(p).convert('RGB')).astype(int)
for reference in sorted(out.glob(f'*_{base}.png')):
    spot = reference.name[:-len(f'_{base}.png')]
    a = load(reference)
    for other in sorted(out.glob(f'{spot}_*.png')):
        if other == reference or other.name.startswith('diff'):
            continue
        d = np.abs(load(other) - a).max(axis=2)
        print(f'{other.stem:28} changed {100 * (d > 0).mean():7.3f} %  >2: {100 * (d > 2).mean():7.4f} %  >8: {100 * (d > 8).mean():7.4f} %  max {d.max():3}  mean {d.mean():.4f}')
        Image.fromarray(np.clip(d * 16, 0, 255).astype('uint8')).save(out / f'diff_{other.stem}.png')
