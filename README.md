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
- **Backup:** Export and Import use the standard macOS save and open panels. Enzone only receives the file you pick. Automatic backups go to `~/enzone/backup`, which macOS does not gate either (see [Backup and restore](#backup-and-restore)).
- **Network:** needed to load streams and extension repositories. No permission prompt is involved.

Community `.cs3` extensions run inside Enzone with the same access as the app, so only install extensions you trust.

## Backup and restore

Enzone backs up your data automatically to `~/enzone/backup` (on macOS, `/Users/<you>/enzone/backup`). That folder is outside the app, so deleting Enzone does not remove it.

- **What is saved:** profiles, library and Plan to Watch, watch history, settings, and your repository and plugin lists.
- **When:** at launch and then every hour while Enzone is open, but only if the newest backup is at least 12 hours old and something changed. The newest 14 are kept. Each backup is checksummed, and the folder is readable only by your macOS account.
- **Reinstalling:** if Enzone starts with no data and finds a backup, it asks **Restore** or **Start fresh**. Restore never overwrites existing data. Starting fresh leaves the backup where it is.
- **PINs are not backed up.** After a restore, a PIN-protected profile asks you to set a new PIN, and kids profiles ask for a new parent PIN.
- **Plugins** are not copied. The list is, and Enzone downloads them again after a restore, so it needs a network connection for that.

Turn it off, check the last backup, or run one on demand under **Settings → Automatic backup**.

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
| `concepts/` | Local UI concept comps (gitignored) |
| `dist/` | Local packaged `.app` (gitignored) |

There is no SwiftUI target. The Mac UI is **Compose Desktop** (Kotlin).

---

## Disclaimer and legal notice

**1. Nature of the project.** Enzone Desktop is a non-commercial hobby project, written for fun and learning. It is provided free of charge by its author (the "Author"). It is not affiliated with, endorsed by, or sponsored by the CloudStream project, the Enzone Android project, or any third-party extension, repository, or content provider.

**2. No content.** The application does not include, host, store, index, cache, or distribute any audio, video, subtitles, or other copyrighted content. It ships with no video sources. Any content a user accesses comes from third-party extensions and repositories that the user chooses to add. The Author does not operate those services, does not control them, and does not review them.

**3. No warranty.** This software is provided "as is". Sections 15 and 16 of the GNU General Public License version 3 apply in full. They disclaim all warranties and limit the liability of the copyright holders and other parties to the extent permitted by applicable law.

**4. Limitation of liability.** To the maximum extent permitted by applicable law, the Author is not liable for any claim, loss, or damage arising from the use of, or inability to use, this software. This includes any loss of data, device damage, third-party claims, and any content accessed through an extension. Nothing in this notice excludes liability that cannot lawfully be excluded, such as liability for fraud, or for death or personal injury caused by negligence.

**5. User responsibility.** You are solely responsible for:

- complying with the laws that apply to you, including copyright law and any access restriction that applies in your location;
- deciding which extensions and repositories to install, and checking their source before you do;
- any content you access, store, or share using this software;
- the security of your device and data, and the consequences of running third-party extension code with the access the app has.

**6. No endorsement of unlawful use.** The Author does not endorse, support, or assist the use of this software to infringe copyright, to access content without authorization, or for any other unlawful purpose. This is a statement of the Author's position. It does not add conditions to the license, which applies on its own terms.

**7. Rights holders.** This software contains no copyrighted third-party content. If you believe this software infringes your rights, open an issue on this repository and describe the problem. Complaints about third-party extensions or content should be directed to the host of the repository or service in question.

**8. Precedence.** This notice explains the Author's position and does not modify the GNU General Public License version 3 that governs this software. If anything in this notice conflicts with that license, the license prevails.

---

## License

See [LICENSE](LICENSE). This project shares Enzone’s lineage and retains the original license terms.
