#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
if [[ -x "$ROOT/.jdks/temurin-21.jdk/Contents/Home/bin/java" ]]; then
  export JAVA_HOME="$ROOT/.jdks/temurin-21.jdk/Contents/Home"
elif [[ -x /opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home/bin/java ]]; then
  export JAVA_HOME="/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home"
else
  echo "Need JDK 21 with jlink (Temurin preferred). See desktopApp/README.md" >&2
  exit 1
fi
export PATH="$JAVA_HOME/bin:/opt/homebrew/bin:$PATH"
cd "$ROOT"
./gradlew :desktopApp:packageDmg --no-configuration-cache "$@"
echo "DMG: $ROOT/desktopApp/build/compose/binaries/main/dmg/"
