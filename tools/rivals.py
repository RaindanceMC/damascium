#!/usr/bin/env python3
"""Fetches the mods Damascium is measured against into run/lab/rivals/<fighter>/.

  rivals.py pin [<mod>…]        looks up the newest builds of the mods below, or only of these, and writes tools/duel/rivals.txt
  rivals.py fetch [<fighter>…]  downloads what is pinned there, for all fighters or only these, checks hash and viruses

GitHub has no virus scanner. There the hash alone has to do: only what was scanned at home is pinned.
"""

import hashlib
import json
import os
import subprocess
import sys
import tempfile
import urllib.parse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
PINS = ROOT / "tools/duel/rivals.txt"
TARGET = ROOT / "run/lab/rivals"
# What people put into a pack for frames, memory and loading, and what those mods need themselves
STACK = [
    "sodium",
    "entityculling",
    "ferrite-core",
    "lithium",
    "immediatelyfast",
    "modernfix",
    "moreculling",
    "badoptimizations",
    "krypton",
    "c2me-fabric",
    "scalablelux",
    "particle-core",
    "better-block-entities",
    "ixeris",
    "cloth-config",
    "fabric-language-kotlin",
    "fzzy-config",
]
# slug@version where the newest release is not the one to play: Nvidium only gets along with this Sodium
FIGHTERS = {
    "sodium": ["sodium"],
    "sodiumextra": ["sodium", "sodium-extra"],
    "iris": ["sodium", "iris"],
    "stack": STACK,
    "stackiris": STACK + ["iris"],
    # No rivals: these change how blocks look, and that has to go on working (-Dduel.with=run/lab/rivals/guests)
    "guests": ["continuity", "lambdynamiclights"],
    # What far terrain comes from, on servers too (-Dduel.with=run/lab/rivals/horizon)
    "horizon": ["distanthorizons@3.4.1-1.21.1"],
    # Who else can show the models and animations of resource packs like Fresh Animations (RESOURCES=<zip>)
    "animations": ["sodium", "entity-model-features", "entitytexturefeatures"],
    # On a server without a screen, tools/host.sh
    "servers": [
        "lithium",
        "ferrite-core",
        "modernfix",
        "krypton",
        "c2me-fabric",
        "scalablelux",
        "vmp-fabric",
        "noisium",
        "servercore",
        "alternate-current",
    ],
    "nvidium": ["sodium@mc1.21.1-0.6.13-fabric", "nvidium@0.4.1-beta10-1.21-1.21.1"],
    "vulkanmod": ["vulkanmod"],
}


def get(url):
    with urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "rivals-script"}), timeout=60) as answer:
        return answer.read()


def pin(*wanted):
    known = {line.split()[0]: line for line in PINS.read_text().splitlines()} if wanted else {}
    query = urllib.parse.urlencode({"loaders": '["fabric"]', "game_versions": '["1.21.1"]'})
    for slug in wanted or {slug for slugs in FIGHTERS.values() for slug in slugs}:
        project, _, version = slug.partition("@")
        found = json.loads(get(f"https://api.modrinth.com/v2/project/{project}/version?{query}"))
        if version:
            build = next(b for b in found if b["version_number"] == version)
        else:
            build = next((b for b in found if b["version_type"] == "release"), found[0])
        file = next((f for f in build["files"] if f["primary"]), build["files"][0])
        known[slug] = f"{slug} {build['version_number']} {file['hashes']['sha512']} {file['url']}"
        print(slug, build["version_number"], build["version_type"])
    PINS.write_text("\n".join(known[slug] for slug in sorted(known)) + "\n")


def fetch(*wanted):
    fighters = {fighter: FIGHTERS[fighter] for fighter in wanted or FIGHTERS}
    needed = {slug for slugs in fighters.values() for slug in slugs}
    pins = {line.split()[0]: line.split()[1:] for line in PINS.read_text().splitlines()}
    with tempfile.TemporaryDirectory(dir=ROOT / "run/lab") as folder:
        for slug in sorted(needed):
            _, expected, url = pins[slug]
            data = get(url)
            if hashlib.sha512(data).hexdigest() != expected:
                sys.exit(f"{slug}: wrong hash")
            Path(folder, slug + ".jar").write_bytes(data)
        if "GITHUB_ACTIONS" not in os.environ:
            scan = subprocess.run(["clamscan", "--infected", "--recursive", folder], capture_output=True, text=True)
            print(scan.stdout.strip())
            if scan.returncode != 0:
                sys.exit("scan failed, nothing installed")
        for fighter, slugs in fighters.items():
            place = TARGET / fighter
            place.mkdir(parents=True, exist_ok=True)
            for old in place.glob("*.jar"):
                old.unlink()
            for slug in slugs:
                (place / f"{slug}.jar").write_bytes(Path(folder, slug + ".jar").read_bytes())


{"pin": pin, "fetch": fetch}[sys.argv[1]](*sys.argv[2:])
