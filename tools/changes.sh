#!/usr/bin/env bash
# What CHANGELOG.md says about a version: tools/changes.sh 0.1.0. Ends with an error if that is nothing
set -euo pipefail
cd "$(dirname "$0")/.."
text=$(awk -v version="$1" '/^## / { inside = $2 == version; next } inside' CHANGELOG.md)
[ -n "${text//[[:space:]]/}" ] || { echo "CHANGELOG.md says nothing about $1" >&2; exit 1; }
printf '%s\n' "$text" | sed '/./,$!d'
