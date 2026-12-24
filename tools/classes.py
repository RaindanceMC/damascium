#!/usr/bin/env python3
"""Which classes the start and the first world need, in that order: tools/classes.py <log>

The log comes from a duel without other mods:
tools/duel.sh classes damascium -Ddamascium.off=start.Main -Dduel.jvm=-Xlog:class+load:file=<log>
"""

import re
import sys
from pathlib import Path

lists = Path(__file__).parent.parent / "fabric/src/main/resources/damascium"
found = {"first": [], "start": [], "join": []}
part = "start"
for line in open(sys.argv[1]):
    if match := re.search(r"load *\] (\S+) source: (.*)", line):
        name, source = match.groups()
        # The duel asks for the time once the title screen is there
        if name.endswith(".duel.Costs"):
            part = "join"
        # Only Minecraft itself. What it extends and mentions comes along
        if "client-intermediary" in source and not name.startswith("net.minecraft.client.main."):
            found[part].append(name)
        # Used by the mixin transformer as well as by the game that comes out of it
        if name.startswith("com.llamalad7.mixinextras.") and "/mixinextras-" in source:
            found["first"].append(name)
# These a class of the game can mention without the start of that launch having shown it
found["first"] += [
    f"com.llamalad7.mixinextras.sugar.ref.Local{kind}Ref"
    for kind in ("", "Boolean", "Byte", "Char", "Double", "Float", "Int", "Long", "Short")
]
for part, names in found.items():
    (lists / f"{part}.classes").write_text("\n".join(dict.fromkeys(names)) + "\n")
    print(part, len(names))
