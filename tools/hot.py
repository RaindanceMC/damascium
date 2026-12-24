#!/usr/bin/env python3
"""Hot methods of one thread from a JFR file: tools/hot.py file.jfr "Render thread" [prefix]"""

import os
import re
import subprocess
import sys
from collections import Counter

JFR = f"{os.environ['JAVA_HOME']}/bin/jfr" if "JAVA_HOME" in os.environ else "jfr"
EVENTS = "jdk.ExecutionSample,jdk.NativeMethodSample"


def show(title, methods, samples, count):
    print(f"-- {title}")
    for method, times in methods.most_common(count):
        print(f"{100 * times / samples:5.1f}% {method}")


def main(recording, thread, prefix=""):
    command = [JFR, "print", "--stack-depth", "64", "--events", EVENTS, recording]
    events = subprocess.run(command, capture_output=True, text=True, check=True).stdout
    own, inclusive, samples = Counter(), Counter(), 0
    for event in events.split("\n\n"):
        name = re.search(r'sampledThread = "([^"]+)"', event)
        if not name or not name[1].startswith(thread):
            continue
        lines = event[event.find("stackTrace") :].split("\n")[1:]
        frames = [re.sub(r"\(.*", "", line.strip()) for line in lines if "(" in line]
        if frames:
            samples += 1
            own[frames[0]] += 1
            inclusive.update(frame for frame in set(frames) if prefix in frame)
    print(f"{samples} samples")
    show("self", own, samples, 18)
    show("inclusive", inclusive, samples, 60)


main(*sys.argv[1:])
