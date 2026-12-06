#!/bin/bash
# Compiles the Touch ID helper into Compose app resources.
# No-ops off macOS so other hosts still get an empty resources directory.
set -euo pipefail

OUT="${1:?usage: build-touchid.sh <app-resources-dir>}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
APP="$OUT/macos/EnzoneTouchId.app"
MACOS="$APP/Contents/MacOS"

rm -rf "$APP"
mkdir -p "$MACOS"

if [[ "$(uname -s)" != "Darwin" ]]; then
  exit 0
fi

xcrun swiftc -O \
  -framework LocalAuthentication \
  -framework Foundation \
  -o "$MACOS/EnzoneTouchId" \
  "$ROOT/native/TouchIdPrompt.swift"

cp "$ROOT/native/EnzoneTouchId-Info.plist" "$APP/Contents/Info.plist"
codesign --force --sign - "$MACOS/EnzoneTouchId"
codesign --force --sign - "$APP"
