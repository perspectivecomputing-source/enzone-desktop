#!/usr/bin/env bash
# Build the Enzone drag-to-install DMG.
#
#   scripts/release-dmg.sh            test, build Enzone.app, create and verify the DMG
#   scripts/release-dmg.sh --skip-tests
#
# Output: dist/Enzone-<version>.dmg and dist/Enzone-macOS.dmg (the release asset name).
#
# The DMG is not Developer ID signed or notarized. The app keeps the ad-hoc
# signature jpackage applies, which Apple Silicon needs to launch it at all.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

RUN_TESTS=1
for arg in "$@"; do
  case "$arg" in
    --skip-tests) RUN_TESTS=0 ;;
    *) echo "Unknown option: $arg" >&2; exit 2 ;;
  esac
done

# GitHub Actions sets JAVA_HOME. Local machines use a vendored or Homebrew JDK.
if [[ -n "${JAVA_HOME:-}" && -x "$JAVA_HOME/bin/jlink" ]]; then
  :
elif [[ -x "$ROOT/.jdks/temurin-21.jdk/Contents/Home/bin/java" ]]; then
  export JAVA_HOME="$ROOT/.jdks/temurin-21.jdk/Contents/Home"
elif [[ -x /opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home/bin/java ]]; then
  export JAVA_HOME="/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home"
else
  echo "Need JDK 21 with jlink (Temurin preferred). See desktopApp/README.md" >&2
  exit 1
fi
export PATH="$JAVA_HOME/bin:/opt/homebrew/bin:$PATH"

VERSION="$(sed -n 's/.*packageVersion = "\(.*\)".*/\1/p' desktopApp/build.gradle.kts | head -1)"
[[ -n "$VERSION" ]] || { echo "Could not read packageVersion from desktopApp/build.gradle.kts" >&2; exit 1; }

APP="$ROOT/desktopApp/build/compose/binaries/main/app/Enzone.app"
BACKGROUND="$ROOT/branding/dmg/background.tiff"
VOLUME_ICON="$ROOT/desktopApp/src/desktop-icons/icon-mac.icns"
SETTINGS="$ROOT/scripts/dmg/settings.py"
VENV="$ROOT/build/dmg-tools/venv"
DIST="$ROOT/dist"
DMG="$DIST/Enzone-$VERSION.dmg"
RELEASE_DMG="$DIST/Enzone-macOS.dmg"
VOLUME_NAME="Enzone"

step() { printf '\n==> %s\n' "$*"; }
fail() { echo "FAIL: $*" >&2; exit 1; }

step "Building Enzone $VERSION"
TASKS=(:desktopApp:createDistributable)
[[ "$RUN_TESTS" == 1 ]] && TASKS=(:desktopApp:jvmTest "${TASKS[@]}")
./gradlew "${TASKS[@]}" --no-configuration-cache --console=plain -q
[[ -d "$APP" ]] || fail "Gradle did not produce $APP"
APP_VERSION="$(/usr/libexec/PlistBuddy -c 'Print :CFBundleShortVersionString' "$APP/Contents/Info.plist")"
[[ "$APP_VERSION" == "$VERSION" ]] || fail "Enzone.app reports $APP_VERSION, expected $VERSION"

[[ -f "$BACKGROUND" ]] || fail "Missing $BACKGROUND (run scripts/dmg/make_background.py)"

step "Preparing dmgbuild"
if [[ ! -x "$VENV/bin/dmgbuild" ]]; then
  python3 -m venv "$VENV"
  "$VENV/bin/pip" install -q --upgrade pip
  "$VENV/bin/pip" install -q 'dmgbuild==1.6.7'
fi

step "Creating $DMG"
mkdir -p "$DIST"
rm -f "$DMG" "$RELEASE_DMG"
"$VENV/bin/dmgbuild" -s "$SETTINGS" \
  -D app="$APP" -D background="$BACKGROUND" -D icon="$VOLUME_ICON" \
  "$VOLUME_NAME" "$DMG"

step "Verifying"
hdiutil verify -quiet "$DMG" || fail "hdiutil verify failed"

WORK="$(mktemp -d -t enzone-dmg)"
MOUNT="$WORK/mnt"
mkdir -p "$MOUNT" "$WORK/Applications"
cleanup() {
  hdiutil detach -quiet "$MOUNT" 2>/dev/null || true
  rm -rf "$WORK"
}
trap cleanup EXIT

hdiutil attach -readonly -nobrowse -noautoopen -mountpoint "$MOUNT" "$DMG" >/dev/null
[[ -d "$MOUNT/Enzone.app" ]] || fail "Enzone.app missing from the DMG"
[[ -L "$MOUNT/Applications" && "$(readlink "$MOUNT/Applications")" == "/Applications" ]] \
  || fail "Applications link missing or not pointing to /Applications"
[[ -f "$MOUNT/.background.tiff" ]] || fail "Background image missing"
[[ -f "$MOUNT/.DS_Store" ]] || fail "Finder layout (.DS_Store) missing"
[[ -f "$MOUNT/.VolumeIcon.icns" ]] || fail "Volume icon missing"
DMG_VERSION="$(/usr/libexec/PlistBuddy -c 'Print :CFBundleShortVersionString' "$MOUNT/Enzone.app/Contents/Info.plist")"
[[ "$DMG_VERSION" == "$VERSION" ]] || fail "DMG app reports $DMG_VERSION, expected $VERSION"

# Simulates the drag into Applications.
ditto "$MOUNT/Enzone.app" "$WORK/Applications/Enzone.app"
diff -rq "$APP" "$WORK/Applications/Enzone.app" >/dev/null || fail "Copied app differs from the build"
codesign --verify --deep --strict "$WORK/Applications/Enzone.app" 2>/dev/null \
  || fail "Copied app's ad-hoc signature does not verify"
hdiutil detach -quiet "$MOUNT"

cp "$DMG" "$RELEASE_DMG"

step "Done"
echo "  $DMG"
echo "  $RELEASE_DMG"
echo "  size:   $(du -h "$DMG" | cut -f1)"
echo "  sha256: $(shasum -a 256 "$DMG" | cut -d' ' -f1)"
echo
echo "Not Developer ID signed or notarized: first launch needs right-click > Open"
echo "or: xattr -dr com.apple.quarantine /Applications/Enzone.app"
