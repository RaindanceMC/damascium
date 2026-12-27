#!/usr/bin/env bash
# One launch of one fighter in the shared duel world: tools/duel.sh <name> <damascium|vanilla|lean|sodium|sodiumextra|iris|stack|stackiris|nvidium|vulkanmod> [-Dduel.x=y ...]
# All but the first two come from tools/rivals.py, lean is ModernFix and FerriteCore only. PACK=<zip or folder> turns that shader pack on, OPTIONS=<file> sets its options.
# LANGUAGE_CODE, GUI_SCALE, WIDTH and HEIGHT change the window for looking at the screens. DRIVER=mesa draws with the card that has Mesa's driver, the report says which one it was.
# LANE=look plays next to whoever is being measured, for runs that only compare pictures.
# LOADER=neoforge plays the build for NeoForge (damascium or vanilla), MODS="create distanthorizons" adds those from run/playtest/mods.
# LOADER=fabric-26 plays 26.4.1, or an older one with -Pminecraft_version=26.3: damascium, vanilla, sodium, sodiumextra, stack, nvidium, honeydusk or honeyduskplain.
# LOADER=neoforge-26 does the same on NeoForge: damascium or vanilla.
# LODS=<DistantHorizons.sqlite> gives everyone the same finished far terrain and keeps Distant Horizons from building more of it meanwhile.
# TILES=<folder> does the same for the far terrain of Damascium, it is what a world has in its folder damascium.
# RESOURCES=<zip> turns that resource pack on.
# -Dduel.prepare=true generates the world instead of measuring. WORLD=<name> starts with another one from run/duel, without one there it is new.
# -Pminecraft_version=1.21 -Pfabric_api_version=0.102.0+1.21 plays another version, and NeoForge -Pminecraft_version=1.21 -Pneoforge_version=21.0.167.
# Ends a game that is done but hangs, and writes down where
ending() {
	until tail -c 9000 "$1/run.log" | grep -aq 'DUEL done'; do sleep 5; done
	sleep 40
	local game; game=$(pgrep -f "^[^ ]*java .*([-]Dduel.out=$1 |@$2/)" | while read -r id; do grep -aq appname=gradlew "/proc/$id/cmdline" || echo "$id"; done)
	[ -n "$game" ] || return 0
	timeout 20 eu-stack -p "$game" > "$1/hang.txt" 2>&1 || true
	echo "The game $game did not end by itself, see $1/hang.txt"
	kill -9 "$game"
}

main() {
	set -euo pipefail
	cd "$(dirname "$0")/.."
	local name=$1 mod=$2 lane=${LANE:+-$LANE} loader=${LOADER:-fabric}; shift 2
	local copy=run/lab/copy$lane
	# Plays the sources as they are now, even if it has to wait for its turn and somebody goes on programming
	local waiting; waiting=$(mktemp -d -p "$PWD/run/lab" waiting.XXXX)
	trap "rm -rf '$waiting'" EXIT
	rsync -a --exclude '.env' --exclude build --exclude .gradle --exclude '/*/logs' ./fabric ./neoforge ./fabric-26 ./neoforge-26 ./gradle ./gradlew ./tools "$waiting/"
	exec 9> "run/lab/lock$lane"; flock 9
	mkdir -p "$copy"
	rsync -a --checksum --delete --exclude '.env' --exclude build --exclude .gradle --exclude /run "$waiting/" "$copy/"
	ln -sfn ../.. "$copy/run"
	local out=$PWD/run/out/$name/$mod game=$PWD/run/duel/game$lane
	[ "$loader${MODS:-}" = fabric ] || game=$PWD/run/duel/$loader$lane
	local master=master
	if [[ $loader = *-26 ]]; then
		# No version opens the world of a newer one
		local version; version=$(printf '%s\n' "$@" | sed -n 's/^-Pminecraft_version=//p')
		master=master-${version:-$(sed -n 's/^minecraft_version=//p' fabric-26/gradle.properties)}
	fi
	mkdir -p "$out" "$game"
	# Same options, same world, default settings for everyone
	rm -rf "${game:?}"/{saves,config,options.txt}
	cp run/duel/options.txt "$game/"
	[ -z "${LANGUAGE_CODE:-}" ] || echo "lang:$LANGUAGE_CODE" >> "$game/options.txt"
	[ -z "${GUI_SCALE:-}" ] || echo "guiScale:$GUI_SCALE" >> "$game/options.txt"
	# SETTINGS="titleScreen=true worldScreens=true"
	mkdir -p "$game/config"; tr ' ' '\n' <<< "${SETTINGS:-}" > "$game/config/damascium.properties"
	[ ! -d "tools/duel/config/$mod" ] || cp -r "tools/duel/config/$mod/." "$game/config/"
	[ ! -d "run/duel/${WORLD:=$master}/saves" ] || cp -r --reflink=auto "run/duel/$WORLD/saves" "$game/"
	[ -z "${TILES:-}" ] || cp -r --reflink=auto "$TILES" "$game/saves/duel/damascium"
	rm -rf "$game/resourcepacks"
	if [ -n "${RESOURCES:-}" ]; then
		mkdir "$game/resourcepacks"; cp "$RESOURCES" "$game/resourcepacks/pack.zip"
		echo 'resourcePacks:["vanilla","file/pack.zip"]' >> "$game/options.txt"
	fi
	rm -rf "$game/shaderpacks"
	if [ -n "${PACK:-}" ]; then
		local pack=pack.zip; mkdir "$game/shaderpacks"
		if [ -d "$PACK" ]; then
			pack=pack; mkdir "$game/shaderpacks/pack"; ln -s "$(realpath "$PACK")/shaders" "$game/shaderpacks/pack/shaders"
		else
			cp "$PACK" "$game/shaderpacks/pack.zip"
		fi
		[ -z "${OPTIONS:-}" ] || cp "$OPTIONS" "$game/shaderpacks/$pack.txt"
		printf 'enableShaders=true\nshaderPack=%s\n' "$pack" > "$game/config/iris.properties"
	fi
	if [ "$loader${MODS:-}" != fabric ] && [ "$loader" != fabric-26 ]; then
		rm -rf "${game:?}/mods"; mkdir "$game/mods"
		for extra in ${MODS:-}; do cp run/playtest/mods/"$extra"-*.jar "$game/mods/"; done
		[ -z "${MODS_FROM:-}" ] || cp -r "$MODS_FROM"/. "$game/"
		cp tools/duel/DistantHorizons.toml "$game/config/"
		if [ -n "${LODS:-}" ]; then
			cp --reflink=auto "$LODS" "$game/saves/duel/data/DistantHorizons.sqlite"
			printf '[common.worldGenerator]\n\tgeneratorPlan = "DISABLED"\n' >> "$game/config/DistantHorizons.toml"
		fi
	fi
	unset WAYLAND_DISPLAY
	export JAVA_HOME=${JAVA_HOME:-/usr/lib/jvm/java-25-temurin}
	case ${DRIVER:-nvidia} in
	nvidia)
		export __NV_PRIME_RENDER_OFFLOAD=1 __GLX_VENDOR_LIBRARY_NAME=nvidia __VK_LAYER_NV_optimus=NVIDIA_only
		export __EGL_VENDOR_LIBRARY_FILENAMES=/usr/share/glvnd/egl_vendor.d/10_nvidia.json VK_LOADER_DRIVERS_SELECT=nvidia_icd.json
		# The usual one is full after 1 GB. Then it takes in nothing new, and whoever has changed a shader waits for it in every start
		export __GL_SHADER_DISK_CACHE_PATH=$PWD/run/lab/glcache __GL_SHADER_DISK_CACHE_SIZE=20000000000 __GL_SHADER_DISK_CACHE_SKIP_CLEANUP=1
		mkdir -p "$__GL_SHADER_DISK_CACHE_PATH" ;;
	mesa)
		unset __NV_PRIME_RENDER_OFFLOAD __VK_LAYER_NV_optimus
		export __GLX_VENDOR_LIBRARY_NAME=mesa __EGL_VENDOR_LIBRARY_FILENAMES=/usr/share/glvnd/egl_vendor.d/50_mesa.json VK_LOADER_DRIVERS_SELECT='intel_icd*,radeon_icd*' ;;
	*) echo "no driver called $DRIVER"; return 1 ;;
	esac
	export ALSOFT_DRIVERS=null SDL_AUDIODRIVER=dummy PULSE_SERVER=none
	: > "$out/run.log"; ending "$out" "$PWD/$copy/$loader/build" 9>&- & local ending=$!
	# On the development laptop only one game at a time gets the GPU. Waiting must not use up the time limit
	$(command -v gpu-slot) timeout -k 10 "${LIMIT:-1800}" gamescope --backend headless -W "${WIDTH:-1920}" -H "${HEIGHT:-1080}" -r 1000 -- \
		"$copy/gradlew" -p "$copy/$loader" duel --no-daemon --console=plain "-Dduel.mod=$mod" "-Dduel.dir=$game" "-Dduel.out=$out" \
		"-Dduel.spots=$PWD/tools/duel/scenes.spots" "-Dduel.steam=$PWD/tools/duel/steam.commands" "$@" 9>&- > "$out/run.log" 2>&1 || echo "exit $?"
	kill $ending 2>/dev/null || true
	{
		grep -a '^DUEL\|\]: DUEL' "$out/run.log" | sed 's/.*DUEL/DUEL/'
		# Whatever goes wrong while measuring makes the numbers worthless. The narrator has no voice in here
		grep -aE '^\[[0-9:]+\] \[[^]]*/(ERROR|FATAL)\]|OpenGL debug message.*type=ERROR' "$out/run.log" | grep -v 'narrator' | sed 's/^/FAILED /' | head -20 || true
	} | tee "$out/report.txt"
}
main "$@"; exit
