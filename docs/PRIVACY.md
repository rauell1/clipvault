# ClipVault Privacy Policy

**Last updated: 30 November 2026**

ClipVault is an offline-first Android application. It has no backend, no user
accounts, no advertising, and no analytics. This policy explains exactly what
happens to data when you use the app, and it doubles as the answer key for the
Google Play **Data safety** form.

## The short version

- ClipVault does **not** collect personal data.
- ClipVault does **not** transmit data to the developer.
- Everything you download is processed and stored **on your device**.
- There is no account to create and therefore no account deletion flow.

## What is stored on your device

ClipVault only keeps data locally, in storage that belongs to the app or in the
public media collections you asked it to write to.

| Data | Where it lives | Why | Leaves the device? |
| --- | --- | --- | --- |
| Downloaded video / audio files | `Movies/ClipVault` and `Music/ClipVault` (public media collections) | This is the download | No |
| Download history (title, URL, platform, quality, status, size, timestamp) | Local Room database | Shows the History tab; lets you retry | No |
| Settings (default quality, audio format, Wi-Fi only, post-save behaviour, engine channel, optional GitHub repository override) | Local DataStore | Remembers your preferences | No |
| Cookie text, only if you paste it in Settings | Local DataStore | Lets extraction succeed on sites that require a session | No |
| Cached thumbnails and partial download files | App cache directory | Previews and resumable work | No |

Uninstalling ClipVault removes all of the above. Files already exported to
`Movies/ClipVault` and `Music/ClipVault` are ordinary media files and stay until
you delete them.

## Network connections

ClipVault contacts a host **only** when a feature you invoked requires it. There
is no telemetry endpoint and no identifier is attached to any request.

| Destination | When | What is sent |
| --- | --- | --- |
| The site whose link you pasted (X, Instagram, TikTok, LinkedIn, YouTube, or any other site yt-dlp supports) | When you inspect or download a link | An ordinary HTTPS request for that page/media |
| `api.github.com` and `github.com` | Only if you open **Settings → Check for updates**, or if you enable **Check on launch** | A request for the public release list of the repository you configured |
| `api.github.com/repos/yt-dlp/yt-dlp` | Only if you tap **Update engine** | A request for the public yt-dlp release list |

The Android download/packaging stack (yt-dlp, FFmpeg, aria2c) runs entirely on
your device. ClipVault does not proxy, log, or relay your traffic.

## Permissions and why they exist

| Permission | Reason |
| --- | --- |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Fetch the media you asked for; check whether Wi-Fi only is satisfied |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC` | Keep a download alive while you use other apps |
| `POST_NOTIFICATIONS` | Show download progress and the Cancel action |
| `WAKE_LOCK` | Prevent the CPU sleeping mid-download |
| `REQUEST_INSTALL_PACKAGES` | Self-update from GitHub Releases (GitHub builds only; the app asks first) |
| `WRITE_EXTERNAL_STORAGE` (max API 28) | Save media on Android 8–9, which predates scoped storage |

ClipVault does **not** request location, contacts, calendar, camera, microphone,
SMS, call logs, or advertising ID access, and it does not request broad access to
your photo library. Files are written through MediaStore, which does not require
read access to your existing media.

## Children

ClipVault is not directed at children and collects no data from anyone,
including children.

## Third-party components

ClipVault bundles open-source components that run locally:

- **yt-dlp** (Unlicense) — media extraction, executed on-device
- **FFmpeg** (LGPL/GPL) — muxing and audio conversion, on-device
- **aria2c** (GPL-2.0) — parallel downloader, on-device
- **youtubedl-android** (GPL-3.0) — packaging for the three components above

None of these components sends data to their upstream authors. Full licence
texts are in `THIRD_PARTY_NOTICES.md`.

## Your choices

- **Delete history**: History tab → clear history.
- **Delete files**: remove them from your gallery or file manager, or use the
  delete action on any history entry.
- **Stop all network activity**: turn off Wi-Fi only and simply do not start a
  download; ClipVault is inert until you give it a link.
- **Disable update checks**: Settings → Check on launch off.

## Changes

If a future version changes any of the above, this document will be updated and
the "Last updated" date will change. Because ClipVault has no server, a policy
change can never take effect silently through a remote configuration switch.

## Contact

Open an issue at <https://github.com/rauell1/clipvault/issues>. This is the
privacy point of contact for the app.
