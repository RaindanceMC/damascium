#!/usr/bin/env bash
# Startup test: starts the game with the finished jar, creates a world and compares every pixel Damascium draws with the picture it
# gets without leaving anything out. Needs a display with OpenGL 4.5, on a server for example:
# LIBGL_ALWAYS_SOFTWARE=1 xvfb-run -a -s "-screen 0 1280x720x24 +extension GLX" tools/playtest.sh
# LOADER=neoforge plays the build for NeoForge. LOADER=fabric-26 or neoforge-26 with GAME=-Pminecraft_version=26.3 plays newer versions, there only the first of these comparisons and one of land beyond the render distance. WITH=<folder with jars> adds other mods to Fabric. GAME="-Pminecraft_version=1.21 -Pfabric_api_version=0.102.0+1.21" plays that version of Minecraft.
# Then as an old graphics card draws it, and with the shader pack in tools/playtest/pack, which paints the terrain pink, once with Minecraft drawing the terrain.
set -euo pipefail
cd "$(dirname "$0")/.."
loader=${LOADER:-fabric}
all=$PWD/$loader/build/playtest out=$PWD/$loader/build/playtest
# Not in the build folder, where Gradle empties what it does not know before it uses it for the first time
game=$PWD/$loader/run/playtest
rm -rf "$all" "$game"; mkdir -p "$all" "$game/config"
printf '%s\n' onboardAccessibility:false skipMultiplayerWarning:true tutorialStep:none simulationDistance:5 maxFps:260 enableVsync:false pauseOnLostFocus:false soundCategory_master:0.0 > "$game/options.txt"
export ALSOFT_DRIVERS=null SDL_AUDIODRIVER=dummy PULSE_SERVER=none WIDTH=${WIDTH:-854} HEIGHT=${HEIGHT:-480}
# A test has no narrator and no account, and a server no graphics card for Vulkan. Then the game takes OpenGL. Mojang's servers sometimes answer with a page about an error
harmless="narrator|Failed to (fetch user properties|fetch Realms feature flags|retrieve profile key pair|create backend Vulkan)|Couldn't connect to realms|html body connecting to https://sessionserver"
fail() { echo "startup test failed: $1"; tail -60 "$out/run.log"; exit 1; }
start() {
	timeout -k 10 "${LIMIT:-1200}" ./gradlew -p "$loader" duel --no-daemon --console=plain -Dduel.mod=damascium "-Dduel.dir=$game" "-Dduel.out=$out" \
		"-Dduel.spots=$PWD/tools/playtest/${SPOTS:-start}.spots" -Dduel.rd=4 -Dduel.rounds=1 -Dduel.seconds=3 -Dduel.wait=0 -Dduel.heap=2G \
		${GAME:-} ${WITH:+"-Dduel.with=$WITH"} "$@" > "$out/run.log" 2>&1 || fail "the game ended with an error"
	grep -aq 'DUEL done' "$out/run.log" || fail "the game did not get to the end"
	grep -a 'DUEL' "$out/run.log" | sed 's/.*DUEL/DUEL/' | tee "$out/report.txt"
	# Once the game is told to stop, the network may complain that nobody is there any more
	local errors
	errors=$(sed '/Stopping!$/q' "$out/run.log" | grep -aE '^\[[0-9:]+\] \[[^]]*/(ERROR|FATAL)\]|Mixin apply .*failed|InvalidInjection' | grep -vE "$harmless") || true
	if [ -n "$errors" ]; then
		echo "$errors"
		grep -aF -m 1 -A 5 -- "$(head -n 1 <<< "$errors")" "$out/run.log"
		fail "errors in the log"
	fi
	if grep -a 'OpenGL debug message.*type=ERROR' "$out/run.log"; then fail "the graphics driver refused something"; fi
	if grep -aE 'DUEL programs .* [1-9][0-9]* late' "$out/run.log"; then fail "the world had to wait for a program to be compiled"; fi
}
proof() {
	if [[ $loader = *-26 ]]; then
		# Not in the report, the game may write a line of its own into the middle of ours
		grep -aqE '[1-9][0-9]* views, .* pixels differ' "$out/run.log" || fail "nothing was compared"
		if grep -aE '[1-9][0-9]* depths differ|DUEL .*FAILED' "$out/run.log"; then fail "something is missing"; fi
		if grep -aE ' views, .*drawn by Minecraft' "$out/run.log"; then fail "Damascium did not draw at all"; fi
		return
	fi
	grep -aqE '[1-9][0-9]* frames.* missing 0, extra 0' "$out/report.txt" || fail "pixels are missing, or Damascium did not draw at all"
	if grep -aE ' frames .*(missing|extra) [1-9]' "$out/report.txt"; then fail "pixels are missing"; fi
}
start -Dduel.proof=true
proof
if [[ $loader = *-26 ]]; then
	# Once more with land beyond the render distance, which has a list and a test of its own. Until the world is there, a resource pack
	# has Minecraft draw the terrain, and the land has to come after that
	out=$all/far; mkdir -p "$out"; echo 'horizon=32' > "$game/config/damascium.properties"
	SPOTS=far start -Dduel.proof=true -Dduel.ownterrain=true
	grep -aq 'resource pack, terrain drawn by Minecraft' "$out/run.log" || fail "the resource pack changed nothing"
	proof
	grep -aq ' far away ' "$out/run.log" || fail "there was no land far away"
	echo "startup test passed"; exit
fi
# Few sections need no test for what is hidden, so ask for it
start -Dduel.proof=true -Dduel.direct=false
proof
grep -aq ' 0 without a test' "$out/report.txt" || fail "nothing was tested for being hidden"

# The same picture from a driver without anything newer than OpenGL 3.3, as every Mac and many old cards have it
out=$all/new; mkdir -p "$out"
SPOTS=land start -Dduel.upheaval=true
# Which one of two faces in the same place is on top may change when they are listed anew
for picture in resized renewed reloaded; do
	different=$(java tools/playtest/Different.java "$out/land-rd4.png" "$out/land-rd4-$picture.png")
	[ "$different" -le 50 ] || fail "$different pixels look different in land-rd4-$picture"
done
out=$all/old; mkdir -p "$out"
( . tools/playtest/old.sh; SPOTS=land start "-Dduel.jvm=$OLD_LWJGL" )
if grep -aq 'Minecraft draws the terrain' "$out/run.log"; then fail "old graphics cards do not get their terrain"; fi
different=$(java tools/playtest/Different.java "$all/new/land-rd4.png" "$out/land-rd4.png")
echo "$different pixels look different on an old graphics card"
[ "$different" -le 50 ] || fail "old graphics cards show another picture"

painted() {
	pink=$(java tools/playtest/Pink.java "$out/$1.png")
	echo "$pink % of the picture $1 are from the shader pack"
	[ "$pink" -ge "$2" ] || fail "the shader pack did not draw all of the terrain"
}
mkdir -p "$game/shaderpacks"
cp -r tools/playtest/pack "$game/shaderpacks/"
printf 'enableShaders=true\nshaderPack=pack\n' > "$game/config/iris.properties"

out=$all/pack; mkdir -p "$out"
# Its programs are there three seconds after the first chunks. Nothing of it was ever compiled, and the game starts right into the world.
start -Dduel.proof=true -Dduel.upheaval=true -Dduel.latepack=3 -Dduel.quick=true
proof
grep -aq ' 0 without a test' "$out/report.txt" || fail "the shader pack did not draw the terrain"
for picture in down-rd4 down-rd4-small down-rd4-resized down-rd4-renewed down-rd4-reloaded; do painted "$picture" 100; done

out=$all/minecraft; mkdir -p "$out"
echo renderer=false > "$game/config/damascium.properties"
start
painted start-rd4 20
painted down-rd4 100
echo "startup test passed"
