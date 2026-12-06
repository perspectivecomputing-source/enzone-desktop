<p align="center">
  <img src="branding/enzone-logo-readme.png" alt="Enzone Desktop" width="180" />
</p>

<h1 align="center">Enzone Desktop</h1>

<p align="center">
  <strong>macOS media player</strong> — extension-based, ad-free, Compose Desktop.
</p>

<p align="center">
  <a href="https://github.com/perspectivecomputing-source/enzone-desktop/releases/latest/download/Enzone-macOS.dmg">
    <img src="https://img.shields.io/badge/Download-for%20macOS-3d50fa?style=for-the-badge&logo=apple&logoColor=white" alt="Download for macOS" />
  </a>
  &nbsp;
  <a href="https://github.com/perspectivecomputing-source/enzone-desktop/releases">
    <img src="https://img.shields.io/badge/Releases-all%20versions-111111?style=for-the-badge&logo=github&logoColor=white" alt="Releases" />
  </a>
  &nbsp;
  <a href="https://github.com/perspectivecomputing-source/enzone">
    <img src="https://img.shields.io/badge/Sibling-Enzone%20Android-3d50fa?style=for-the-badge&logo=android&logoColor=white" alt="Enzone Android" />
  </a>
  &nbsp;
  <a href="https://perspectivecomputing-source.github.io/enzonedocs/">
    <img src="https://img.shields.io/badge/Docs-Enzone%20Docs-F53B66?style=for-the-badge&logo=readthedocs&logoColor=white" alt="Enzone Docs" />
  </a>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Platform-macOS-000000?style=flat-square&logo=apple&logoColor=white" alt="macOS" />
  <img src="https://img.shields.io/badge/UI-Compose%20Desktop-4285F4?style=flat-square&logo=kotlin&logoColor=white" alt="Compose Desktop" />
  <img src="https://img.shields.io/badge/Ads-None-111111?style=flat-square" alt="Ad-free" />
  <img src="https://img.shields.io/badge/Analytics-None-111111?style=flat-square" alt="No analytics" />
  <img src="https://img.shields.io/badge/Extensions-cs3-1C1C20?style=flat-square" alt="cs3 extensions" />
</p>

---

## About

**Enzone Desktop** is the macOS client for Enzone. It loads the same community `.cs3` extensions as [Enzone Android](https://github.com/perspectivecomputing-source/enzone) — an empty player until you add repositories and providers.

| | |
| :--- | :--- |
| Ad-free | No ads, ever |
| Private | No analytics tracking · local data only |
| Player | In-app LibVLC playback · soft capsule scrubber · hover volume |
| Library | Bookmarks + continue watching |
| Extensions | Community `.cs3` plugins (DEX → JVM at load) |
| Chrome | Native macOS traffic lights · Spaces fullscreen |

> **Note:** By default this app does not ship any video sources. Add repositories in **Extensions** after install.

---

## Branding

| | |
| :--- | :--- |
| **Display name** | Enzone |
| **Bundle ID** | `com.arish.enzone.desktop` |
| **Logo** | [`branding/enzone-logo-transparent.png`](branding/enzone-logo-transparent.png) |
| **README mark** | [`branding/enzone-logo-readme.png`](branding/enzone-logo-readme.png) |
| **Accent** | `#3d50fa` · `#3b65f5` · `#F53B66` |

Internal packages remain `com.lagradost.cloudstream3` so existing CloudStream-format extensions stay compatible.

---

## Installation

Enzone needs two things besides the app itself: **Homebrew** (a package manager for macOS) and **VLC** (provides the video engine for in-app playback). Follow the steps in order.

### Step 1: Install Homebrew

Paste these two lines into Terminal:

```bash
curl -fsSL https://raw.githubusercontent.com/Homebrew/install/HEAD/install.sh -o install.sh
/bin/bash install.sh
```

Enter your Mac password when asked. If Terminal offers to install Apple's Command Line Tools, accept. This can take several minutes.

### Step 2: Install VLC

Paste this line into Terminal:

```bash
eval "$(/opt/homebrew/bin/brew shellenv 2>/dev/null || /usr/local/bin/brew shellenv)" && brew install --cask vlc
```

This installs VLC 3.0.x into `/Applications/VLC.app`. Enzone does not include the video engine, so without VLC playback shows "LibVLC not found."

### Step 3: Download and install Enzone

1. **[Download Enzone-macOS.dmg](https://github.com/perspectivecomputing-source/enzone-desktop/releases/latest/download/Enzone-macOS.dmg)** (about 360 MB).
2. Open the DMG and drag **Enzone** into **Applications**.
3. Open Enzone from Applications.

**First launch:** this build is not notarized by Apple, so macOS may say it cannot verify the app. Either right-click **Enzone** and choose **Open**, or run:

```bash
xattr -dr com.apple.quarantine /Applications/Enzone.app
```

Older versions are listed under [Releases](https://github.com/perspectivecomputing-source/enzone-desktop/releases).

## Permissions

Enzone asks macOS for no privacy permissions. It does not read Desktop, Documents, Downloads, Pictures (Photos), or any other personal folder.

- **App data:** stored in `~/Library/Application Support/Enzone` (bookmarks, history, settings, installed extensions). macOS does not gate this folder.
- **Backup:** Export and Import use the standard macOS save and open panels. Enzone only receives the file you pick.
- **Network:** needed to load streams and extension repositories. No permission prompt is involved.

Community `.cs3` extensions run inside Enzone with the same access as the app, so only install extensions you trust.

---

## Build from source

**Requirements:** JDK 21+ (recommended), macOS.

```bash
./gradlew :desktopApp:run
```

**Package**

```bash
./gradlew :desktopApp:createDistributable
# → desktopApp/build/compose/binaries/main/app/Enzone.app

./gradlew :desktopApp:packageDmg
# → desktopApp/build/compose/binaries/main/dmg/
```

Data lives in `~/Library/Application Support/Enzone/`.

### Debug

While running, the in-app debug server listens on `http://127.0.0.1:8765`.

---

## Extensions

Same model as Enzone / upstream CloudStream:

1. Open **Extensions → Add repository**
2. Paste a repository URL or shortcode
3. Install the plugins you want
4. Pick a provider from **Home**

| Resource | Link |
| :--- | :--- |
| User docs | [Enzone Docs](https://perspectivecomputing-source.github.io/enzonedocs/) |
| Extension lists | [CloudStream wiki](https://cloudstream.miraheze.org/wiki/List_of_extensions) |
| Android sibling | [enzone](https://github.com/perspectivecomputing-source/enzone) |

---

## Layout

| Path | What it is |
| :--- | :--- |
| `desktopApp/` | Compose Multiplatform macOS app |
| `library/`, `shared/` | Extension / provider runtime |
| `branding/` | Logos and marks |
| `concepts/` | Throwaway UI concept comps |
| `dist/` | Local packaged `.app` (gitignored) |

There is no SwiftUI target. The Mac UI is **Compose Desktop** (Kotlin).

---

## Disclaimer

Enzone Desktop is a hobby project, built for fun and learning. It is not a commercial product and comes with no warranty or support.

- It does not include any video sources, and it does not host or distribute any content. Extensions and repositories are third-party and are not controlled or reviewed by the author.
- Use it only for lawful purposes, and only with content you have the right to access, in line with the laws where you live.
- Do not use it for illegal activity, to access content you are not entitled to, or to harm anyone.
- You use the app, and any extensions you install, entirely at your own risk. The author is not responsible for how it is used, for any content you access, or for any damage, loss, or legal consequence that results.

If you are not comfortable with these terms, please do not use the software.

---

## License

See [LICENSE](LICENSE). This project shares Enzone’s lineage and retains the original license terms.
