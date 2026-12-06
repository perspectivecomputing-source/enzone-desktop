#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
if [[ -x "$ROOT/.jdks/temurin-21.jdk/Contents/Home/bin/java" ]]; then
  export JAVA_HOME="$ROOT/.jdks/temurin-21.jdk/Contents/Home"
elif [[ -x /opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home/bin/java ]]; then
  export JAVA_HOME="/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home"
fi
export PATH="${JAVA_HOME:+$JAVA_HOME/bin:}/opt/homebrew/bin:$PATH"
cd "$ROOT"
exec ./gradlew :desktopApp:run --no-configuration-cache "$@"
