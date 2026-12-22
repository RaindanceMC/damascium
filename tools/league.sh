#!/usr/bin/env bash
# Every fighter plays the same launches in turn, then tools/league.py makes one table of it.
# tools/league.sh <name> <launches> <fighter> [<fighter> ...]    RD="8 16" SCENES="scenes stages" choose what is played
main() {
	set -euo pipefail
	cd "$(dirname "$0")/.."
	local name=$1 launches=$2 launch fighter scenes; shift 2
	# From a copy, so that nobody has to stop programming meanwhile
	local copy=run/lab/league
	mkdir -p "$copy"
	rsync -a --delete --exclude '.env' --exclude '/run' --exclude build --exclude .gradle --exclude .git ./fabric ./tools ./gradle ./gradlew ./gradle.properties ./settings.gradle ./build.gradle "$copy/"
	ln -sfn ../.. "$copy/run"
	cd "$copy"
	for launch in $(seq "$launches"); do
		for fighter in "$@"; do
			for scenes in ${SCENES:-scenes stages}; do
				local rd=${RD:-8,16}; [ "$scenes" = scenes ] || rd=8
				LIMIT=${LIMIT:-5400} tools/duel.sh "$name/$launch-$scenes" "$fighter" "-Dduel.spots=$PWD/tools/duel/$scenes.spots" "-Dduel.rd=$rd" -Dduel.rounds=2 \
					"-Dduel.seconds=${SECONDS_EACH:-2}" "-Dduel.wait=${WAIT:-3600}" > /dev/null
				echo "$launch $scenes $fighter: $(wc -l < "run/out/$name/$launch-$scenes/$fighter/report.txt") lines"
			done
		done
	done
	python3 -I tools/league.py "run/out/$name"
}
main "$@"; exit
