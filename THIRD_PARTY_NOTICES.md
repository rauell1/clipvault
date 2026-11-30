# Third-Party Notices

ClipVault is licensed under **GPL-3.0-only** (see `LICENSE`). It bundles or links
the following components. Each remains under its own licence; nothing here
overrides those terms.

## Bundled at runtime (shipped inside the APK, GitHub build only)

| Component | Version | Licence | Role | Source |
| --- | --- | --- | --- | --- |
| youtubedl-android | 0.17.4 | GPL-3.0 | Android packaging for yt-dlp, FFmpeg and aria2c | <https://github.com/yausername/youtubedl-android> |
| yt-dlp | bundled | Unlicense | Media extraction | <https://github.com/yt-dlp/yt-dlp> |
| FFmpeg | bundled | LGPL-3.0 / GPL-2.0 (build-dependent) | Muxing, audio extraction | <https://ffmpeg.org/legal.html> |
| aria2 | bundled | GPL-2.0 | Multi-connection downloader | <https://aria2.github.io/> |
| Python (via Chaquopy-style embedding) | bundled | PSF-2.0 | Runtime for yt-dlp | <https://www.python.org/psf/license/> |

Because youtubedl-android is GPL-3.0 and is distributed in the same APK as
ClipVault, the combined work is distributed under **GPL-3.0-only**. The complete
corresponding source is this repository. If you redistribute a modified APK you
must also make your modified source available under the same terms.

The Play build (`-Pdistribution=play`) removes the native engine, so it contains
no yt-dlp, FFmpeg, aria2c or Python payload — but the project as a whole is still
GPL-3.0-only.

## Android and Kotlin libraries (linked)

| Library | Licence |
| --- | --- |
| AndroidX Core, Activity, Lifecycle, Navigation, Room, DataStore | Apache-2.0 |
| Jetpack Compose, Material 3, Material Icons | Apache-2.0 |
| Kotlin standard library, kotlinx.coroutines, kotlinx.serialization | Apache-2.0 |
| OkHttp | Apache-2.0 |
| Coil | Apache-2.0 |

Apache-2.0 requires attribution; the notices above satisfy that requirement. No
modifications were made to these libraries.

## Development-only

| Tool | Licence |
| --- | --- |
| Android Gradle Plugin | Apache-2.0 |
| Gradle | Apache-2.0 |
| KSP | Apache-2.0 |

## Trademarks

X, Instagram, TikTok, LinkedIn and YouTube are trademarks of their respective
owners. ClipVault is not affiliated with, endorsed by, or sponsored by any of
them. Their names appear only to describe which links the app can read.
