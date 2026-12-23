#!/usr/bin/env bash
# Startup test: starts the game with the finished jar, creates a world and compares every pixel Damascium draws with the picture it
# gets without leaving anything out. Needs a display with OpenGL 4.5, on a server for example:
# LIBGL_ALWAYS_SOFTWARE=1 xvfb-run -a -s "-screen 0 1280x720x24 +extension GLX" tools/playtest.sh
# WITH=<folder with jars> adds other mods.
# Starts a second time with the shader pack in tools/playtest/pack, which paints the terrain pink.
set -euo pipefail
cd "$(dirname "$0")/.."
all=$PWD/fabric/build/playtest out=$PWD/fabric/build/playtest
rm -rf "$all"; mkdir -p "$out/game"
printf '%s\n' onboardAccessibility:false skipMultiplayerWarning:true tutorialStep:none simulationDistance:5 maxFps:260 enableVsync:false pauseOnLostFocus:false soundCategory_master:0.0 > "$out/game/options.txt"
export ALSOFT_DRIVERS=null SDL_AUDIODRIVER=dummy PULSE_SERVER=none WIDTH=${WIDTH:-854} HEIGHT=${HEIGHT:-480}
fail() { echo "startup test failed: $1"; tail -60 "$out/run.log"; exit 1; }
start() {
	timeout -k 10 "${LIMIT:-1200}" ./gradlew -p fabric duel --no-daemon --console=plain -Dduel.mod=damascium "-Dduel.dir=$all/game" "-Dduel.out=$out" \
		"-Dduel.spots=$PWD/tools/playtest/start.spots" -Dduel.rd=4 -Dduel.rounds=1 -Dduel.seconds=3 -Dduel.wait=0 -Dduel.heap=2G \
		${WITH:+"-Dduel.with=$WITH"} "$@" > "$out/run.log" 2>&1 || fail "the game ended with an error"
	grep -aq 'DUEL done' "$out/run.log" || fail "the game did not get to the end"
	grep -a 'DUEL' "$out/run.log" | sed 's/.*DUEL/DUEL/' | tee "$out/report.txt"
	if grep -aE '^\[[0-9:]+\] \[[^]]*/(ERROR|FATAL)\]|Mixin apply .*failed|InvalidInjection' "$out/run.log" | grep -v narrator; then fail "errors in the log"; fi
}
start -Dduel.proof=true
grep -aqE '[1-9][0-9]* frames.* missing 0, extra 0' "$out/report.txt" || fail "pixels are missing, or Damascium did not draw at all"

out=$all/pack
mkdir -p "$out" "$all/game/shaderpacks" "$all/game/config"
cp -r tools/playtest/pack "$all/game/shaderpacks/"
printf 'enableShaders=true\nshaderPack=pack\n' > "$all/game/config/iris.properties"
start
pink=$(java tools/playtest/Pink.java "$out/start-rd4.png")
echo "$pink % of the picture are from the shader pack"
[ "$pink" -ge 20 ] || fail "the shader pack did not draw the terrain"
echo "startup test passed"
