#!/usr/bin/env bash
# Start, join and memory of everyone, taking turns: tools/start.sh [rounds]. Only worth something while the computer is idle.
# "before" is Damascium without the parts for start and memory of this area.
set -euo pipefail
cd "$(dirname "$0")/.."
off=start,memory.ModelBakery,memory.SimpleBakedModel,memory.PalettedContainer,memory.StructureTemplate
for round in $(seq "${1:-3}"); do
	for who in vanilla lean stack before damascium; do
		mod=$who; extra=()
		[ "$who" != before ] || { mod=damascium; extra=("-Ddamascium.off=$off"); }
		tools/duel.sh "start-q$round-$who" "$mod" -Dduel.rd=8 -Dduel.rounds=1 -Dduel.seconds=2 -Dduel.wait=0 "-Dduel.spots=$PWD/tools/duel/start.spots" ${extra[@]+"${extra[@]}"} > /dev/null
	done
done
for who in vanilla lean stack before damascium; do
	echo "== $who"
	cat run/out/start-q*-"$who"/*/report.txt | grep -E 'DUEL (start|join|ground.*memory)|FAILED' | sort || echo "nothing, see run/out/start-q*-$who/*/run.log"
	tail -qn 1 run/out/start-q*-"$who"/*/ground-rd8-heap.txt | awk '{ printf "live objects %.0f MB\n", $3 / 1048576 }'
done
