<div align="center">

<img src="store/icon-512.png" width="112" height="112" alt="ClipVault icon">

# ClipVault

**A 100% on-device video & audio downloader for Android.**

No backend. No account. No telemetry. Nothing leaves your phone.

`Kotlin` · `Jetpack Compose (Material 3)` · `youtubedl-android` · `Room` · `DataStore` · `OkHttp`

Supports **X (Twitter)**, **Instagram**, **TikTok**, **LinkedIn** and **YouTube**

**Distributed outside Google Play**, because Play policy forbids apps that
download from YouTube. ClipVault ships from GitHub Releases and nothing else.

</div>

<p align="center">
  <a href="../../releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/rauell1/clipvault?label=download&style=flat-square"></a>
  <img alt="minSdk 26" src="https://img.shields.io/badge/minSdk-26-6C5CFF?style=flat-square">
  <img alt="targetSdk 35" src="https://img.shields.io/badge/targetSdk-35-6C5CFF?style=flat-square">
  <img alt="License GPL-3.0" src="https://img.shields.io/badge/license-GPL--3.0--only-6C5CFF?style=flat-square">
</p>

<p align="center">
  <a href="https://rauell1.github.io/clipvault/"><strong>Visit the live website</strong></a>
  · <a href="https://github.com/rauell1/clipvault/releases">Browse all APK versions</a>
</p>

---

## What it is

ClipVault is a small, deliberately boring Android app: paste (or share) a link and
the post's video or audio is saved to your gallery. All extraction and downloading
happens **on the device** through a bundled [yt-dlp](https://github.com/yt-dlp/yt-dlp)
+ Python + FFmpeg runtime ([youtubedl-android](https://github.com/yausername/youtubedl-android)).

There is no ClipVault server. The only network hosts the app ever contacts are:

| Host | Why |
| --- | --- |
| the source site you paste | media extraction, performed by yt-dlp |
| `api.github.com/repos/<owner>/<repo>/releases` | optional self-update check |
| `github.com` (release asset URL) | optional APK download for self-update |
| `api.github.com/repos/yt-dlp/...` | optional "update media engine" action |

### Why not Google Play?

Google Play's Developer Programme Policies and the YouTube Terms of Service
prohibit downloading YouTube content. ClipVault's whole point is saving your own
posts from YouTube and elsewhere, so the app cannot comply with that rule and
still do its job. Rather than ship a crippled variant, ClipVault is distributed
**directly from GitHub Releases**:

- full feature set, including YouTube
- the permanent signing key belongs to this repository, so in-app updates work
- no store review can remove the app from people who already installed it
- releases are cryptographically verifiable (`SHA256SUMS.txt` + signed APKs)

The trade-off is real and worth stating: Play is a safer install path for
non-technical users because it is mediated. ClipVault instead gives you
sideloading from a single, public, auditable source with checksums.

### Features

- **Paste or share anything** — the share sheet entry accepts `text/plain`,
  `text/html`, `video/*` and `audio/*`, so browsers, YouTube Music, Spotify and
  social apps all list ClipVault. Noisy share text like
  `Look at this 😂 https://x.com/foo/status/123?s=20 lol` is cleaned automatically,
  and "Open with" (`ACTION_VIEW`) works for bare links.
- **One-tap capture bubble** — flip on *Settings → Quick capture → Floating
  button* and grant "Display over other apps" once. Copy a link anywhere, tap the
  56 dp bubble, and the download starts without opening ClipVault.
- **Finishes the job for you** — choose what happens after a save: open the video,
  send it straight to another app, or stay quiet.
- **Inspect before downloading** — thumbnail, title, uploader, duration, view count,
  available resolutions.
- **Quality picker** limited to resolutions the post actually exposes
  (Best / 4K / 1440p / 1080p / 720p / 480p / 360p).
- **Video or audio-only** with M4A / MP3 / Opus / FLAC / WAV extraction.
- **Live progress** in a foreground service notification with a **Cancel** button,
  plus a matching in-app banner.
- **Scoped-storage export** to `Movies/ClipVault` and `Music/ClipVault` through
  MediaStore (no storage permission needed on Android 10+).
- **Local history** (Room) with per-platform filters, search and one-tap
  open / share / delete.
- **Cookie import** (Netscape `cookies.txt`) for private or age-gated posts.
- **Engine self-update** — fetch the newest yt-dlp binary for the stable, nightly
  or master channel without shipping a new APK.
- **App self-update** straight from GitHub Releases with a SemVer comparison and a
  signer check that explains *why* an APK cannot be installed over the current one.
- **In-app diagnostics** — crashes, engine-boot failures and download failures are
  recorded on-device; *Settings → Diagnostics → Share* hands you a report (build,
  device, last crash, recent events) through the normal share sheet. Nothing is
  ever uploaded automatically.
- **Light-first Material 3** UI with light, dark and system themes.
- **Faster downloads** with aria2c multi-connection transfers and concurrent media fragments.

---

## Build it yourself

### Requirements

| Tool | Version |
| --- | --- |
| JDK | 17 |
| Gradle | 8.10.2 (installed by CI — **no wrapper jar is committed**) |
| Android Gradle Plugin | 8.7.3 |
| Kotlin | 2.0.21 |
| compileSdk / targetSdk | 35 |
| minSdk | 26 (Android 8.0) |

```bash
# Debug build
gradle :app:assembleDebug -PgithubOwner=YOUR_GITHUB_USERNAME -PgithubRepo=clipvault

# Release build (falls back to debug signing when no keystore is configured)
gradle :app:assembleRelease \
  -PgithubOwner=YOUR_GITHUB_USERNAME -PgithubRepo=clipvault \
  -PversionName=1.0.0 -PversionCode=10000
```

> The **app itself** contains zero binary assets: no PNG icons, no
> `gradle-wrapper.jar`. The launcher icon is an Android Adaptive **Vector**
> Drawable (`res/drawable/ic_launcher_*` + `res/mipmap-anydpi-v26/*.xml`), and the
> workflows install Gradle 8.10.2 with `gradle/actions/setup-gradle@v6` before
> calling `gradle …` directly. The only PNGs in the repository are the marketing
> assets under `store/` and `docs/assets/`, which never enter the APK.

### ABI splits

`app/build.gradle.kts` enables `splits.abi`, producing two APKs plus a universal one:

| Artifact | Targets |
| --- | --- |
| `ClipVault-<version>-arm64-v8a.apk` | every modern phone (recommended) |
| `ClipVault-<version>-armeabi-v7a.apk` | old 32-bit devices |
| `ClipVault-<version>-universal.apk` | fallback when unsure |

`android:extractNativeLibs="true"` and `packaging.jniLibs.useLegacyPackaging = true`
are both set because yt-dlp's Python/FFmpeg/aria2c payloads ship as packed `.so`
files that must be extracted at runtime.

---

## Your 3-step launch checklist

### 1. Generate one permanent signing key (5 minutes, once)

Every future release must be signed with the **same** key, otherwise Android will
refuse to update the installed app and your users would have to uninstall first.

```bash
keytool -genkeypair -v \
  -keystore clipvault.jks \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -alias clipvault
```

Then base64-encode it and add **four** repository secrets under
*Settings → Secrets and variables → Actions*:

```bash
base64 -w0 clipvault.jks    # macOS: base64 -i clipvault.jks
```

| Secret | Value |
| --- | --- |
| `KEYSTORE_BASE64` | the base64 output above |
| `KEYSTORE_PASSWORD` | the store password you chose |
| `KEY_ALIAS` | `clipvault` |
| `KEY_PASSWORD` | the key password |

> `./scripts/setup-signing.sh` automates the keytool + base64 steps and prints the
> exact `gh secret set` commands.

Without these secrets the release workflow still builds, but signs with a
**throwaway debug key generated fresh on every run** — such an APK cannot update an
install created by any other run. The job summary prints exactly what to add. Add
the secrets before publishing anything you care about.

### 2. Cut your first release

```bash
git tag v1.0.0
git push origin v1.0.0
```

…or run **Actions → Release APK → Run workflow** and enter `1.0.0`.

The workflow builds, signs, and attaches to the GitHub Release:

- `ClipVault-<version>-arm64-v8a.apk`
- `ClipVault-<version>-armeabi-v7a.apk`
- `ClipVault-<version>-universal.apk`
- `SHA256SUMS.txt`

Build time is roughly 3–5 minutes on a cold cache.

> **If "Release APK" is missing from the Actions sidebar**, the workflow file is not
> on the repository's **default branch** yet. GitHub only lists and dispatches
> workflows that exist there. Merge your branch into `main` (this repo already is),
> then reload the Actions tab — no settings change is required.

### 3. Install on your phone

Open your repo's **Releases** page on the Android phone and install the
`arm64-v8a` APK. Allow "install unknown apps" for your browser when prompted.

From `v1.0.1` onward ClipVault checks GitHub Releases itself and offers an in-app
update (download → package-installer hand-off).

---

## Repository metadata

GitHub's **About** panel (description, website, topics) is set once by an account
with admin rights. The build agent's token cannot change repository settings, so
this is a one-command step you run yourself:

```bash
./scripts/setup-repo.sh
```

It sets the description, points the website at
`https://<owner>.github.io/<repo>/`, and adds topics (`android`, `kotlin`,
`jetpack-compose`, `video-downloader`, `offline-first`, `privacy`, …).

## The website

`docs/index.html` is a single self-contained page — no build step, no framework, no
external requests except the GitHub download links. It is published by
`.github/workflows/pages.yml` to [the live ClipVault website](https://rauell1.github.io/clipvault/).

**One-time setup:** repository **Settings → Pages → Build and deployment → Source: GitHub Actions**,
then push anything under `docs/`. The site lists the available APKs for every
published version and links to the complete [GitHub Releases archive](https://github.com/rauell1/clipvault/releases).

The deploy job refuses to publish if the version advertised on the page has no
matching GitHub Release, so the site cannot link to a build that does not exist.
It checks every asset (`arm64-v8a`, `armeabi-v7a`, `universal`, `SHA256SUMS.txt`)
before uploading.

### Updating the site for a new release

The page names the current version in several places. When you cut `v1.0.1`:

```bash
# replace the old tag with the new one, everywhere on the page
sed -i 's|v1\.0\.0|v1.0.1|g; s|ClipVault-1\.0\.0-|ClipVault-1.0.1-|g' docs/index.html
```

Then update the three file sizes in the download cards and the "Released" date,
and add a row to the Releases table. The Pages job verifies the links resolve
before it deploys, so a mistake fails the deploy instead of shipping dead links.

## Repository layout

```text
clipvault/
├── .github/workflows/
│   ├── ci.yml                     # Debug build on every push / PR
│   └── release.yml                # Signed APKs + SHA256SUMS + GitHub Release
├── gradle/libs.versions.toml      # Single source of dependency versions
├── scripts/
│   ├── setup-signing.sh           # One-time keystore + secrets helper
│   └── setup-repo.sh              # Fills in the GitHub "About" section + topics
├── .github/workflows/pages.yml    # Publishes docs/ as the project website
├── docs/
│   ├── index.html                 # Static site: download, features, releases, FAQ
│   ├── assets/                    # Site icon + feature graphic
│   └── PRIVACY.md                 # Privacy policy (linked from the site)
├── store/                         # Brand graphics (icon, feature graphic)
├── THIRD_PARTY_NOTICES.md         # GPL-3.0 / Apache-2.0 attribution
├── LICENSE                        # GPL-3.0 (required by youtubedl-android)
├── app/
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── res/                   # vectors + XML only, no binaries
│       └── java/com/clipvault/app/
│           ├── ClipVaultApp.kt            # engine warm-up, housekeeping
│           ├── MainActivity.kt            # Compose host + share intents
│           ├── data/
│           │   ├── db/                    # Room entity, DAO, repository
│           │   ├── prefs/                 # DataStore settings + cookie file
│           │   └── model/                 # Platform, metadata, requests, SemVer
│           ├── engine/                    # UrlParser, VideoEngine, MediaSaver, errors
│           ├── service/                   # foreground service + notifications
│           ├── updater/                   # GitHub Releases self-updater
│           ├── ui/                        # theme, nav, screens, components
│           └── viewmodel/                 # download / history / settings
├── settings.gradle.kts
├── build.gradle.kts
└── gradle.properties
```

### How a download flows

```text
share intent ──▶ UrlParser (clean URL, detect platform)
              ──▶ VideoEngine.fetchMetadata  (yt-dlp --dump-single-json)
              ──▶ user picks video/audio + quality
              ──▶ DownloadService (foreground, dataSync)
                    ├─ VideoEngine.download   (yt-dlp + FFmpeg merge)
                    ├─ MediaSaver.save        (MediaStore Movies|Music / ClipVault)
                    ├─ Room history row
                    └─ result notification
```

---

## Troubleshooting

| Symptom | Fix |
| --- | --- |
| "This post needs a logged-in session" | Import a Netscape `cookies.txt` under **Settings → Cookie import**. |
| "The platform refused the request" | **Settings → Media engine → Update** (nightly channel is fastest to fix). |
| Download starts but no file appears | Check `Movies/ClipVault`; on Android 9 and below a media-scan can lag a few seconds. |
| Build fails resolving `youtubedl-android` | Ensure `mavenCentral()` **and** `maven("https://jitpack.io")` are present in `settings.gradle.kts`. |
| `startForeground` crash on Android 14+ | The `FOREGROUND_SERVICE_DATA_SYNC` permission and `foregroundServiceType="dataSync"` must both stay in the manifest. |
| Update won't install over the old app | The new APK was signed with a different key. Rebuild with the same `KEYSTORE_*` secrets. |
| Install blocked by Play Protect | Expected for sideloaded apps. Tap **More details → Install anyway**, or verify the checksum first. |

---

## Legal

ClipVault is a personal tool. **Only download content you own or are licensed to
download**, and respect each platform's terms of service and local copyright law.

ClipVault is distributed outside Google Play because Play policy prohibits apps
that download YouTube content. The app never circumvents DRM, paywalls or private
posts, and it does not run in the background waiting for links.

This project is licensed under the **GNU General Public License v3.0** (see
[`LICENSE`](LICENSE)) because it links against
[youtubedl-android](https://github.com/yausername/youtubedl-android), which is
GPL-3.0. The bundled binaries are GPL-3.0: yt-dlp, FFmpeg and aria2c.
Corresponding sources are available at their upstream repositories.
