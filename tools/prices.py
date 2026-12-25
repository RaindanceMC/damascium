#!/usr/bin/env python3
"""What each value of the settings costs, from the PRICE lines of tools/duel.sh … -Dduel.prices=true.

prices.py <run.log>…              one line per value: its picture against that of the cheapest value, and the bars it gets
prices.py --living <run.log>      the table of the living world, from -Dduel.prices=living
prices.py --doc <run.log>…        the same as the table of docs/LOAD.md, a later file only adds what the ones before it lack
"""

import re
import sys
from collections import OrderedDict

LINE = re.compile(
    r"PRICE (\S+) (\S+): mean ([\d.]+) ms, middle ([\d.]+) ms, worst hundredth ([\d.]+) ms, tick ([\d.]+) ms(?:, built in ([\d.]+) s)?"
)
STEPS = (0.02, 0.08, 0.20, 0.50)
# Their bars follow the number, docs/LOAD.md says why
OTHER_RULE = {"renderDistance", "simulationDistance", "entityDistance"}


def read(path):
    found = OrderedDict()
    for line in open(path, errors="replace"):
        match = LINE.search(line)
        # Not a setting, but the rain as Minecraft draws it
        if match and match.group(1) != "streaks":
            name, value = match.group(1, 2)
            middle, tick, built = float(match.group(4)), float(match.group(6)), float(match.group(7) or 0)
            found.setdefault(name, OrderedDict()).setdefault(value, []).append((middle, tick, built))
    return found


def bars(more):
    return 1 + sum(more >= step for step in STEPS)


def least(rounds):
    """Whatever else runs on the machine only ever adds to a round."""
    return [min(column) for column in zip(*rounds)]


def rows(path):
    for name, values in read(path).items():
        numbers = {value: least(rounds) for value, rounds in values.items()}
        cheapest = min(middle for middle, _, _ in numbers.values())
        for value, (middle, tick, built) in numbers.items():
            yield name, value, middle, middle / cheapest - 1, tick, built


if sys.argv[1] == "--doc":
    known = {}
    for path in sys.argv[2:]:
        fresh = {}
        for row in rows(path):
            if row[0] not in known:
                fresh.setdefault(row[0], []).append(row)
        known.update(fresh)
    order = max((list(read(path)) for path in sys.argv[2:]), key=len)
    print("| Setting | Value | Picture in ms | More | Bars |\n|---|---|---:|---:|---:|")
    for found in sorted(known.values(), key=lambda found: order.index(found[0][0]) if found[0][0] in order else len(order)):
        for name, value, middle, more, _, _ in found:
            print(f"| {name} | {value} | {middle:.3f} | {100 * more:.1f} % | {'' if name in OTHER_RULE else bars(more)} |")
elif sys.argv[1] == "--living":
    print("| Setting | Value | Picture in ms | More | Tick in µs | Bars |\n|---|---|---:|---:|---:|---:|")
    for name, value, middle, more, tick, _ in rows(sys.argv[2]):
        print(f"| {name} | {value} | {middle:.3f} | {100 * more:.1f} % | {1000 * tick:.0f} | {bars(more)} |")
else:
    for path in sys.argv[1:]:
        print(path)
        for name, value, middle, more, tick, built in rows(path):
            print(
                f"  {name:20} {value:10} {middle:7.3f} ms {100 * more:+6.1f} %  {'|' * bars(more):5}  tick {tick:5.2f} ms"
                + (f"  built {built:.3f} s" if built else "")
            )
