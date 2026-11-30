# Google Play Compliance Notes

This file records the policy position of each ClipVault distribution channel and
the exact Play Console answers that match the shipped code. It exists so a future
maintainer does not have to rediscover why the store build differs.

## Why there are two build configurations

Google Play prohibits applications that download content from YouTube. This is
not a grey area: Play-listed downloaders uniformly state "does not support
downloading YouTube videos due to Play Store policy", and Google's Developer
Program policies plus the YouTube Terms of Service prohibit downloading content
except through the features YouTube provides.

ClipVault therefore has two configurations, produced from one codebase:

| | GitHub build (`-Pdistribution=github`, default) | Play build (`-Pdistribution=play`) |
| --- | --- | --- |
| Package id | `com.clipvault.app` | `com.clipvault.app` (same; Play never sees the GitHub build) |
| YouTube support | Yes | **No** — the chip is hidden and links are refused |
| X / Instagram / TikTok / LinkedIn | Yes | Yes |
| Artefact | ABI-split APKs + universal APK | Android App Bundle (`.aab`) |
| Signing | Our permanent key (OTA-updatable) | Play App Signing |
| Self-update from GitHub | Yes | Disabled — Play delivers updates |

The gate is `BuildConfig.ENABLE_YOUTUBE`, set from the `distribution` Gradle
property and read by `Platform.available`, `UrlParser.isYouTubeBlocked` and
`DownloadViewModel.fetch()`. There is no runtime toggle: the store build refuses
YouTube links and never draws a YouTube chip.

## Status: what is done and what is not

| Item | State |
| --- | --- |
| `-Pdistribution=play` builds an AAB successfully | **Done** — the `play-bundle` CI job builds it on every push |
| YouTube UI + parsing gated off | **Done** — `ENABLE_YOUTUBE=false` |
| Privacy policy, Data safety answers, listing copy | **Done** — `docs/PRIVACY.md`, this file, `docs/PLAY_STORE_LISTING.md` |
| High-risk `QUERY_ALL_PACKAGES` removed | **Done** — replaced with explicit `<queries>` |
| 16 KB page-size posture documented | **Done** |
| **yt-dlp / FFmpeg / aria2c payload removed from the AAB** | **Not done — tracked blocker** |

### The blocker, precisely

`app/build.gradle.kts` still links `youtubedl-android` unconditionally, because
`engine/VideoEngine.kt` (and `ErrorMapper`, `SettingsViewModel`) reference
`YoutubeDL`, `YoutubeDLRequest`, `FFmpeg` and `Aria2c` directly. Removing the
dependency for one channel therefore requires moving the engine behind an
interface with a stub implementation:

```text
engine/MediaEngine.kt            interface: fetchMetadata / download / cancel / update
engine/ytdlp/YtDlpMediaEngine.kt real implementation (current VideoEngine)
engine/NoopMediaEngine.kt        store implementation: returns "not available in this build"
```

with the real file in `src/full/java/...` and the no-op in `src/play/java/...`.

Measured on CI (`run 46391573044`): the Play AAB is **143 MB compressed**, so it
is currently *under* Play's 200 MB base-module limit. The real problem is content,
not size: it still bundles the yt-dlp/FFmpeg/aria2c binaries that Play policy
review would object to, and that binary is ~130 MB of the download for features
the store build claims not to have. The `play-bundle` CI job prints the inventory
and a warning on every run so this cannot be forgotten. **Do not upload the AAB to
Play in its current state.**

## Build commands

```bash
# GitHub channel (what release.yml does)
gradle :app:assembleRelease -PversionName=1.0.0 -PversionCode=10000

# Play channel
gradle :app:bundleRelease -Pdistribution=play -PversionName=1.0.0 -PversionCode=10000
# -> app/build/outputs/bundle/release/app-release.aab
```

## Play Console answers that match this app

### Data safety

| Question | Answer | Why |
| --- | --- | --- |
| Does your app collect or share any required user data types? | **No** | Nothing is transmitted to the developer; media requests go to the site the user chose |
| Is all user data encrypted in transit? | **Not applicable / yes for app traffic** | Every request ClipVault makes is HTTPS |
| Do you provide a way for users to request data deletion? | **No account**, so not required | No sign-in exists |
| Is data processed ephemerally? | Not applicable | No data leaves the device |

The Play build (no YouTube, no yt-dlp runtime, no GitHub updater traffic) makes
the "no data collected" answer unambiguously true.

### Permissions declarations

- **Photos and videos** (`READ_MEDIA_*`): **not requested.** ClipVault writes
  through MediaStore and never reads the user's library. No declaration needed.
- **All files access** (`MANAGE_EXTERNAL_STORAGE`): **not requested.**
- **`QUERY_ALL_PACKAGES`**: **not requested** — replaced by explicit `<queries>`.
- **`REQUEST_INSTALL_PACKAGES`**: requested in the GitHub build only. The Play
  build should have it removed if Play review objects; see the checklist below.
- **Foreground service**: `dataSync`, with the Android 14 permission pair
  declared, and the service is only started by an explicit user action.
- **Exact alarms / background location / SMS / call log**: not used.

### Content rating questionnaire

| Section | Answer |
| --- | --- |
| Violence, sexuality, language, controlled substances | No to all |
| Gambling | No |
| User-generated content sharing | **Yes** — the app saves third-party media the user selects |
| Users can interact / share with others | No in-app social features; the app hands files to other apps |
| Contains ads | No |
| In-app purchases | No |

### Store listing copy

> ClipVault saves video and audio from the links you own or are licensed to
> download. Paste or share a link from X, Instagram, TikTok or LinkedIn and the
> file is saved to your gallery. Everything happens on your phone — no account,
> no cloud, no tracking. Respect creators and each platform's terms; only save
> content you have the right to keep.

Do **not** name YouTube in the Play listing for the store build.

## Checklist before uploading the AAB

1. `distribution=play` was used, so `ENABLE_YOUTUBE=false` is compiled in.
2. Open the app, paste a YouTube link: it must be refused with "YouTube isn't
   available in this build", and no YouTube chip is visible.
3. Confirm the bundle contains no engine payload. The CI job already prints this;
   locally: `unzip -l app-release.aab | grep -E 'lib/.*/(libpython|libffmpeg|libaria2)'`
   returns nothing. **If it returns anything, the source-set refactor above has not
   been done and the AAB must not be uploaded.**
4. Confirm `targetSdk = 35` (Play requires 35+ for existing apps; new apps and
   updates must target 36 from 31 August 2026 — bump `compileSdk`/`targetSdk`
   before submitting a new listing).
5. Privacy policy URL is live (see `docs/PRIVACY.md`, publish it via GitHub Pages).
6. Data safety form answers match the table above.
7. Content rating questionnaire completed as above.
8. Closed testing with 12+ testers for 14 days if this is a new personal
   developer account.
9. Signed App Bundle uploaded (Play App Signing enabled), not an APK.

## Licensing note

ClipVault is GPL-3.0-only because it links `youtubedl-android`, which is GPL-3.0.
Distributing the Play build does not change that; the corresponding source is
this repository. See `LICENSE` and `THIRD_PARTY_NOTICES.md`.
