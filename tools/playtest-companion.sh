#!/usr/bin/env bash
# Startup test of the companion for NeoForge: plays a new world with DH, a shader pack and Create, with and without Damascium's changes, then reads the log.
# Needs a display with OpenGL, for example: xvfb-run -a tools/playtest-companion.sh
set -euo pipefail
cd "$(dirname "$0")/.."
out=$PWD/companion/build/playtest
rm -rf "$out" run/playtest/saves; mkdir -p "$out"
./gradlew -p companion playtestFiles -q
timeout -k 10 "${LIMIT:-1200}" ./gradlew -p companion runBench --no-daemon -Ddamascium.runDir=run/playtest -Ddamascium.heap=3G -Ddamascium.bench.out="$out" \
	-Ddamascium.bench.spots="$PWD/tools/playtest/plains.spots" "-Ddamascium.bench.variants=base;full;full+noshader" \
	-Ddamascium.bench.rounds=1 -Ddamascium.bench.seconds=2 -Ddamascium.bench.settle=20 -Ddamascium.bench.wait=0 > "$out/run.log" 2>&1 || { tail -80 "$out/run.log"; exit 1; }
for line in 'working on: .*create.*' 'LOD pixels are lit once' 'invisible LOD water is not shaded' 'BENCH done'; do
	grep -aqE "$line" "$out/run.log" || { echo "missing in the log: $line"; tail -80 "$out/run.log"; exit 1; }
done
if grep -aE 'damascium.*(Mixin apply|InvalidInjection)|Could not split|Box shader failed|\[Damascium/\]: .*Exception' "$out/run.log"; then exit 1; fi
cat "$out/report.txt"
