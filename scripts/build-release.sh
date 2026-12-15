#!/usr/bin/env bash
# Builds a signed release APK into releases/ and bumps versionCode.
#   scripts/build-release.sh <phase-label> [versionName]
#   e.g. scripts/build-release.sh phase0 0.0.1
set -euo pipefail
cd "$(dirname "$0")/.."

PHASE="${1:?usage: build-release.sh <phase-label> [versionName]}"
NEW_NAME="${2:-}"

if [[ -z "${JAVA_HOME:-}" ]]; then
  for c in "$HOME"/Library/Java/JavaVirtualMachines/jdk-21*/Contents/Home; do [[ -x "$c/bin/java" ]] && export JAVA_HOME="$c"; done
fi
grep -q '^liferpg.keystore.path=' local.properties 2>/dev/null || { echo "local.properties has no signing config — refusing to build an unsigned/differently-signed release." >&2; exit 1; }

# bump versionCode (monotonic, never reused)
code=$(grep '^versionCode=' version.properties | cut -d= -f2)
code=$((code + 1))
sed -i.bak "s/^versionCode=.*/versionCode=$code/" version.properties
[[ -n "$NEW_NAME" ]] && sed -i.bak "s/^versionName=.*/versionName=$NEW_NAME/" version.properties
rm -f version.properties.bak
name=$(grep '^versionName=' version.properties | cut -d= -f2)
echo "Building versionName=$name versionCode=$code ($PHASE)"

./gradlew --no-configuration-cache :game-engine:test testDebugUnitTest lintRelease assembleRelease

apk=app/build/outputs/apk/release/app-release.apk
sdk=$(grep '^sdk.dir=' local.properties | cut -d= -f2)
bt=$(ls -d "$sdk"/build-tools/* | sort -V | tail -1)
"$bt/apksigner" verify --print-certs "$apk" | grep -E "SHA-256" | head -1

mkdir -p releases
out="releases/life-rpg-neon-$name-$PHASE.apk"  # "neon" = the second app (app.liferpg.neon)
cp "$apk" "$out"
echo "APK: $out"
