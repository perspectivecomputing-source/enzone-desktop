# Enzone Desktop — `desktopApp`

Compose Multiplatform module that produces the macOS **Enzone** app.

## Features

- Community `.cs3` extensions (DEX → JVM at load)
- Home / Search / Details / Library / Extensions / Settings
- In-app LibVLC player (soft capsule scrubber, hover-expand volume, OptionsBar)
- Native macOS traffic lights + Spaces fullscreen
- Local-only storage under `~/Library/Application Support/Enzone/`

## Requirements

- JDK 21+ (recommended for packaging)
- macOS
- VLC 3.0.x installed at `/Applications/VLC.app` (or via Homebrew). Provides the LibVLC engine for in-app playback. The packaged app does not bundle it.

## Run

```bash
./gradlew :desktopApp:run
```

## Package

```bash
./gradlew :desktopApp:createDistributable
# desktopApp/build/compose/binaries/main/app/Enzone.app

./gradlew :desktopApp:packageDmg
```

## First use

1. Open **Extensions**
2. Paste a repository URL (repo.json) or shortcode
3. Install plugins
4. Pick a provider on **Home**
