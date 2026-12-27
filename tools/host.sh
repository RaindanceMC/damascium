#!/usr/bin/env bash
# One server without a screen under load, with players that come in over the network: tools/host.sh <name> <damascium|vanilla|servers> [-Dduel.x=y ...]
# SCENES=farm:4,crowd:50,spread:20,pioneers:8 says what happens there, and with how many players each. LOADER=neoforge plays the build for NeoForge.
# VIEW=128 LEVEL='minecraft\:flat' alone:1 lets one player see far over flat land.
# strongholds searches for those of a world with a fixed seed and says where they are.
# horizon:64 lets Distant Horizons build far terrain, 64 chunks in each direction (-Dduel.with=$PWD/run/lab/rivals/horizon brings it along).
# -Dduel.profile=true writes down what the threads do, for tools/hot.py. WORLD=<folder> starts with a copy of that world, KEEP=<folder> keeps the world
# afterwards. Ends with an error if anything went wrong, so this is the startup test of the server too. Only listens to this computer, and anybody may come in without an account: never open it to others.
main() {
	set -euo pipefail
	cd "$(dirname "$0")/.."
	local name=$1 mod=$2 loader=${LOADER:-fabric}; shift 2
	local out=$PWD/run/out/$name/$mod game=$PWD/run/host/$loader port=${PORT:-25599}
	mkdir -p "$out"; rm -rf "${game:?}"; mkdir -p "$game/mods"
	[ -z "${WORLD:-}" ] || cp -r --reflink=auto "$WORLD" "$game/world"
	echo eula=true > "$game/eula.txt"
	printf '%s\n' online-mode=false server-ip=127.0.0.1 "server-port=$port" gamemode=creative force-gamemode=true max-players=200 "view-distance=${VIEW:-10}" simulation-distance=8 "level-type=${LEVEL:-minecraft\:normal}" \
		level-seed=118 spawn-protection=0 enforce-secure-profile=false > "$game/server.properties"
	timeout -k 10 "${LIMIT:-1800}" ./gradlew -p "$loader" host --no-daemon --console=plain "-Dduel.mod=$mod" "-Dduel.dir=$game" "-Dduel.host=${SCENES:-farm:4,crowd:50,spread:20,pioneers:8}" \
		"-Dduel.bots=$PWD/fabric/src/bench/java/de/raindancer118/damascium/duel/Bots.java" "$@" > "$out/run.log" 2>&1 < /dev/null || echo "exit $?"
	{
		grep -a 'DUEL ' "$out/run.log" | sed 's/.*DUEL/DUEL/' || true
		grep -aE '^\[[0-9:]+\] \[[^]]*/(ERROR|FATAL)\]|Mixin apply .*failed|InvalidInjection' "$out/run.log" | sed 's/^/FAILED /' | head -20 || true
		grep -aq 'DUEL done' "$out/run.log" || echo 'FAILED the server did not get to the end'
	} > "$out/report.txt"
	[ -z "${KEEP:-}" ] || { rm -rf "${KEEP:?}"; mv "$game/world" "$KEEP"; }
	find "$game" -maxdepth 1 -name '*.jfr' -exec mv -t "$out" {} +
	rm -rf "${game:?}"
	cat "$out/report.txt"
	! grep -q FAILED "$out/report.txt" || { tail -60 "$out/run.log"; exit 1; }
}
main "$@"
