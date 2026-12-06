<p align="center">
  <img src="branding/enzone-logo-readme.png" alt="Enzone Desktop" width="180" />
</p>

<h1 align="center">Enzone Desktop</h1>

<p align="center">
  <strong>macOS media player</strong> — extension-based, ad-free, Compose Desktop.
</p>

<p align="center">
  <a href="https://github.com/perspectivecomputing-source/enzone-desktop/releases">
    <img src="https://img.shields.io/badge/Releases-macOS%20builds-111111?style=for-the-badge&logo=apple&logoColor=white" alt="Releases" />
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

## Run a packaged build

If you have a local `dist/Enzone.app` (produced by packaging):

```bash
open dist/Enzone.app
# or
cp -R dist/Enzone.app /Applications/
open -a Enzone
```

Prebuilt macOS builds will appear under [Releases](https://github.com/perspectivecomputing-source/enzone-desktop/releases) when published.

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

## License

See [LICENSE](LICENSE). This project shares Enzone’s lineage and retains the original license terms.
