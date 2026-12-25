#!/usr/bin/env bash
# A game that stays open to work on a shader pack: tools/studio.sh start [pack folder [duel options…]], then tools/studio.sh 'place 0 0 25 -45 10' 'shot coast'
# The steps are listed in Studio.java. Each call waits until its steps are done and shows what the game has said about them.
set -euo pipefail
cd "$(dirname "$0")/.."
folder=$PWD/run/lab/studio out=$PWD/run/out/dev/studio/damascium
if [ "${1:-}" = start ]; then
	mkdir -p "$folder"; rm -f "$folder/do" "$out/run.log"
	PACK=${2:-fabric/src/main/resources/damascium/shaderpack} LANE=${LANE:-look} LIMIT=${LIMIT:-14000} setsid nohup tools/duel.sh dev/studio damascium \
		-Dduel.show=true "-Dduel.studio=$folder" "-Dduel.rd=${RD:-8}" "${@:3}" > /dev/null 2>&1 < /dev/null &
	for _ in $(seq 100); do
		sleep 1
		if grep -aq 'STUDIO ready' "$out/run.log" 2> /dev/null; then echo ready; exit; fi
	done
	echo 'not ready yet'; exit
fi
before=$(wc -l < "$out/run.log")
printf '%s\n' "$@" > "$folder/do.new"; mv "$folder/do.new" "$folder/do"
for _ in $(seq 400); do
	[ -e "$folder/do" ] || break
	sleep 0.25
done
[ ! -e "$folder/do" ] || echo 'still busy'
tail -n "+$((before + 1))" "$out/run.log" | grep -aE 'STUDIO|PRICE|WARN|ERROR|rror|Caused' | grep -av 'narrator\|Teleported' | cut -c1-400 | head -${LINES_SHOWN:-40}
