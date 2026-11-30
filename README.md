<div align="center">

# ClipVault

**A 100% on-device video & audio downloader for Android.**

No backend. No account. No telemetry. Nothing leaves your phone.

`Kotlin` · `Jetpack Compose (Material 3)` · `youtubedl-android` · `Room` · `DataStore` · `OkHttp`

Supports **X (Twitter)**, **Instagram**, **TikTok**, **LinkedIn** and **YouTube**

**Two channels, one codebase:** a GitHub build with full YouTube support, and a
Google Play build without it (Play policy forbids YouTube downloading).

</div>

<p align="center">
  <a href="../../releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/rauell1/clipvault?label=download&style=flat-square"></a>
  <img alt="minSdk 26" src="https://img.shields.io/badge/minSdk-26-6C5CFF?style=flat-square">
  <img alt="targetSdk 35" src="https://img.shields.io/badge/targetSdk-35-6C5CFF?style=flat-square">
  <img alt="License GPL-3.0" src="https://img.shields.io/badge/license-GPL--3.0--only-6C5CFF?style=flat-square">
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

### Distribution channels

| | GitHub build | Play build |
| --- | --- | --- |
| Sources | X, Instagram, TikTok, LinkedIn, **YouTube** | X, Instagram, TikTok, LinkedIn |
| Artefact | ABI-split APKs + universal | Android App Bundle |
| Updates | In-app, from GitHub Releases | Google Play |
| YouTube extraction | Yes | Compiled out (`ENABLE_YOUTUBE=false`) |

Google Play's Developer Programme Policies and the YouTube Terms of Service
prohibit downloading YouTube content, so the store build deliberately ships
without that source and without the 130 MB yt-dlp/FFmpeg/Python payload. The
gate is a build-time flag, not a hidden setting: see
[`docs/PLAY_COMPLIANCE.md`](docs/PLAY_COMPLIANCE.md).

Build the store variant with:

```bash
gradle :app:bundleRelease -Pdistribution=play -PversionName=1.0.0 -PversionCode=10000
```

### Features

- **Paste or share** — works from the system share sheet (`ACTION_SEND`) and from
  "Open with" (`ACTION_VIEW`); noisy share text like
  `Look at this 😂 https://x.com/foo/status/123?s=20 lol` is cleaned automatically.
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
- **Dark, minimal Material 3** UI (`#09090B` canvas, `#141418` cards, `#6C5CFF` accent).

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

> This repository intentionally contains **zero binary files**: no PNG icons, no
> `gradle-wrapper.jar`. The launcher icon is an Android Adaptive **Vector**
> Drawable (`res/drawable/ic_launcher_*` + `res/mipmap-anydpi-v26/*.xml`) and the
> workflows install Gradle 8.10.2 with `gradle/actions/setup-gradle@v5` before
> calling `gradle …` directly.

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

- `ClipVault-1.0.0-arm64-v8a.apk`
- `ClipVault-1.0.0-armeabi-v7a.apk`
- `ClipVault-1.0.0-universal.apk`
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

## Repository layout

```text
clipvault/
├── .github/workflows/
│   ├── ci.yml                     # Debug build on every push / PR
│   └── release.yml                # Signed APKs + SHA256SUMS + GitHub Release
├── gradle/libs.versions.toml      # Single source of dependency versions
├── scripts/setup-signing.sh       # One-time keystore + secrets helper
├── docs/
│   ├── PRIVACY.md                 # Privacy policy (served by GitHub Pages)
│   ├── PLAY_COMPLIANCE.md         # Play policy position, console answers, checklist
│   └── PLAY_STORE_LISTING.md      # Paste-ready store metadata
├── store/                         # Play listing graphics (icon, feature graphic)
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

## Google Play readiness

The store build is generated from this same codebase with YouTube compiled out.
Everything a reviewer asks for is written down, so the submission is copy-paste:

| Document | Purpose |
| --- | --- |
| [`docs/PLAY_COMPLIANCE.md`](docs/PLAY_COMPLIANCE.md) | Why the store build differs, build commands, Data safety answers, permission declarations, content-rating answers, pre-upload checklist |
| [`docs/PLAY_STORE_LISTING.md`](docs/PLAY_STORE_LISTING.md) | Paste-ready app name, descriptions, release notes, graphics specs, publishing order |
| [`docs/PRIVACY.md`](docs/PRIVACY.md) | The privacy policy Play requires for every app; doubles as the Data safety answer key |
| [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) | GPL-3.0 / Apache-2.0 attribution for bundled components |

### Facts that decide the submission

- **YouTube must be absent from the Play build.** Play policy forbids it, so
  `-Pdistribution=play` sets `ENABLE_YOUTUBE=false`: the chip disappears and
  YouTube links are refused by `UrlParser`.
- **`targetSdk` must reach 36** for new apps and updates submitted after
  31 August 2026. The project currently targets 35; bump `compileSdk`/`targetSdk`
  before submitting a *new* listing (existing listings need 35+).
- **16 KB page sizes** are required for native code targeting Android 15+. AGP 8.7
  already aligns uncompressed `.so` files, and `useLegacyPackaging = true` means the
  payload is extracted rather than mapped, so the GitHub build is unaffected either
  way. The Play build ships no native payload at all.
- **No data is collected**, which is what the Data safety form must say. The app
  has no analytics, no ads and no account.
- **Package visibility** uses explicit `<queries>`; `QUERY_ALL_PACKAGES` is not
  requested, avoiding Play's high-risk permission declaration.

> **Not store-ready yet.** The store build compiles — CI builds and measures the
> AAB on every push (143 MB compressed, under Play's 200 MB base limit) — but the
> yt-dlp/FFmpeg/aria2c payload is still linked in for both channels, so the bundle
> contains engine binaries the store build claims not to have. Extracting
> `VideoEngine` behind an interface into `src/full` / `src/play` source sets is the
> remaining task; step-by-step guidance is in
> [`docs/PLAY_COMPLIANCE.md`](docs/PLAY_COMPLIANCE.md#the-blocker-precisely).
> GitHub Releases distribution is unaffected and fully working.

## Troubleshooting

| Symptom | Fix |
| --- | --- |
| "This post needs a logged-in session" | Import a Netscape `cookies.txt` under **Settings → Cookie import**. |
| "The platform refused the request" | **Settings → Media engine → Update** (nightly channel is fastest to fix). |
| Download starts but no file appears | Check `Movies/ClipVault`; on Android 9 and below a media-scan can lag a few seconds. |
| Build fails resolving `youtubedl-android` | Ensure `mavenCentral()` **and** `maven("https://jitpack.io")` are present in `settings.gradle.kts`. |
| `startForeground` crash on Android 14+ | The `FOREGROUND_SERVICE_DATA_SYNC` permission and `foregroundServiceType="dataSync"` must both stay in the manifest. |
| Update won't install over the old app | The new APK was signed with a different key. Rebuild with the same `KEYSTORE_*` secrets. |
| "YouTube isn't available in this build" | You are running the Play build. Install the GitHub APK for YouTube support. |
| Pasting a YouTube link does nothing | Same reason: `ENABLE_YOUTUBE=false`. The app refuses instead of failing mid-download. |
| `bundleRelease` produces no AAB | Pass `-Pdistribution=play`; the GitHub channel ships APKs, not bundles. |

---

## Legal

ClipVault is a personal tool. **Only download content you own or are licensed to
download**, and respect each platform's terms of service and local copyright law.

The GitHub build can read YouTube links; the Play build cannot, because Google
Play's Developer Programme Policies and the YouTube Terms of Service prohibit
downloading YouTube content. The app never circumvents DRM, paywalls or private
posts, and it does not run in the background waiting for links.

This project is licensed under the **GNU General Public License v3.0** (see
[`LICENSE`](LICENSE)) because it links against
[youtubedl-android](https://github.com/yausername/youtubedl-android), which is
GPL-3.0. The bundled binaries are GPL-3.0: yt-dlp, FFmpeg and aria2c.
Corresponding sources are available at their upstream repositories.
