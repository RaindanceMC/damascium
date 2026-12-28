#!/usr/bin/env python3
"""Which classes the start, the first world and playing need, in that order: tools/classes.py <folder for the lists> <log> [<log> ...]

Each log comes from a duel without other mods that meets everything once. With several of them, one for each version that shares the
lists, a class only has to be in one:
tools/duel.sh classes damascium -Dduel.meet=true -Ddamascium.off=start.Main,start.SelectWorld,start.WorldLoader,start.ClientPacketListener \\
	-Dduel.jvm=-Xlog:class+load:file=<log>

Up to 1.21.11 classes have other names on NeoForge than on Fabric. Its list, which is only the last one, comes from the one for Fabric:
tools/classes.py <folder for the list> <play.classes of Fabric> <mappings.tiny of Loom>
"""

import re
import sys
from pathlib import Path

GAME = ("client-intermediary", "minecraft-client")
PARTS = ("first", "start", "join", "play")


def read(logs):
    found = {part: [] for part in PARTS}
    for log in logs:
        part = "start"
        for line in open(log):
            if match := re.search(r"(?:load *\] |^)(\S+) source: (.*)", line):
                name, source = match.groups()
                # The duel asks for the time once the title screen is there, and flies off once it is in the world
                if name.endswith(".duel.Costs"):
                    part = "join"
                elif name.endswith(".duel.FirstTimes"):
                    part = "play"
                # What they extend and mention comes along
                file = source.rsplit("/", 1)[-1]
                if any(jar in file for jar in GAME) and not name.startswith("net.minecraft.client.main."):
                    found[part].append(name)
                elif part == "play" and name.startswith("net.fabricmc.fabric.") and ".mixin." not in name and file.endswith(".jar"):
                    found[part].append(name)
                # Used by the mixin transformer as well as by the game that comes out of it
                elif name.startswith("com.llamalad7.mixinextras.") and "mixinextras-" in file:
                    found["first"].append(name)
    # These a class of the game can mention without the start of that launch having shown it
    found["first"] += [
        f"com.llamalad7.mixinextras.sugar.ref.Local{kind}Ref"
        for kind in ("", "Boolean", "Byte", "Char", "Double", "Float", "Int", "Long", "Short")
    ]
    return found


def translate(play, mappings):
    classes = (line.split("\t") for line in open(mappings) if line.startswith("c\t"))
    names = {fabric.replace("/", "."): neoforge.strip().replace("/", ".") for _, _, fabric, neoforge in classes}
    return [names.get(name, name) for name in Path(play).read_text().split() if not name.startswith("net.fabricmc.")]


folder, *sources = sys.argv[1:]
lists = {"play": translate(*sources)} if sources[-1].endswith(".tiny") else read(sources)
if "first" in lists:
    # What MixinExtras needs from elsewhere is loaded by others, too, so a log does not tell. TransformerTest does
    known = (Path(folder) / "first.classes").read_text().split()
    lists["first"] += [name for name in known if not name.startswith("com.llamalad7.")]
earlier = set()
for part, names in lists.items():
    # The first one tells whether the game has these names at all, and Fabric API may be missing
    names = sorted((name for name in dict.fromkeys(names) if name not in earlier), key=lambda name: name.startswith("net.fabricmc."))
    earlier.update(names)
    (Path(folder) / f"{part}.classes").write_text("\n".join(names) + "\n")
    print(part, len(names))
