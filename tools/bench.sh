#!/usr/bin/env bash
# Runs the benchmark client of the companion invisibly on the NVIDIA GPU: tools/bench.sh <name> -Ddamascium.runDir=<game folder> [-Ddamascium.bench.x=y ...]
set -euo pipefail
cd "$(dirname "$0")/.."
name=$1; shift
out=$PWD/run/out/$name
mkdir -p "$out"
cd "${BENCH_PROJECT:-$PWD}"
unset WAYLAND_DISPLAY
export __NV_PRIME_RENDER_OFFLOAD=1 __GLX_VENDOR_LIBRARY_NAME=nvidia __VK_LAYER_NV_optimus=NVIDIA_only
export __EGL_VENDOR_LIBRARY_FILENAMES=/usr/share/glvnd/egl_vendor.d/10_nvidia.json VK_LOADER_DRIVERS_SELECT=nvidia_icd.json
export ALSOFT_DRIVERS=null SDL_AUDIODRIVER=dummy PULSE_SERVER=none
# On the development laptop only one game at a time gets the GPU. Waiting must not use up the time limit
exec $(command -v gpu-slot) timeout -k 10 "${LIMIT:-1500}" gamescope --backend headless -W 1920 -H 1080 -r 1000 -- \
	./gradlew -p companion runBench --no-daemon -Ddamascium.bench.out="$out" "$@" > "$out/run.log" 2>&1
