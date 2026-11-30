# Google Play Store Listing — Copy Deck

Paste-ready metadata for the Play Console listing. Character limits are Play's
own; every string below is inside them.

> **Build this listing from the `play` distribution only.** The store build has
> YouTube support compiled out (see `docs/PLAY_COMPLIANCE.md`). Do not add the
> word "YouTube" to any Play-facing text.

## Identity

| Field | Value |
| --- | --- |
| App name | `ClipVault — Offline Saver` |
| Package name | `com.clipvault.app` |
| Default language | English (United Kingdom) |
| App or game | App |
| Free or paid | Free |
| Category | Video Players & Editors |
| Tags | Video downloader, Offline media, Media saver, Video player |
| Contact email | *(your support address)* |
| Website | `https://github.com/rauell1/clipvault` |
| Privacy policy | `https://rauell1.github.io/clipvault/privacy` (see below) |

## Short description (max 80 characters)

```
Save video and audio from links. On-device, no account, no cloud, no tracking.
```

## Full description (max 4000 characters)

```
ClipVault turns a link into a file on your phone.

Paste a link — or share one straight from another app — and ClipVault saves the
video or audio to your gallery. That is the whole app. No sign-up, no subscription,
no upload queue on somebody else's server.

EVERYTHING HAPPENS ON YOUR DEVICE
ClipVault has no backend. The media you save is fetched and written by your phone,
and it never passes through a ClipVault server, because there isn't one. There is
no analytics, no advertising SDK, and no account to create.

WORKS WITH THE LINKS YOU USE
• X (Twitter)
• Instagram
• TikTok
• LinkedIn

Noisy share text is cleaned automatically. "Look at this 😂 https://x.com/…/status/123?s=20"
becomes a clean link the moment you paste it, so you do not have to trim tracking
parameters by hand.

PICK YOUR QUALITY
ClipVault reads the post first and shows you what it actually offers: title,
creator, duration, thumbnail and the real available resolutions. Choose the one you
want. Or switch to audio-only and keep just the sound, as M4A or MP3.

BUILT TO FINISH THE JOB
• Downloads run in a foreground service with live progress in the notification
• Cancel any download with one tap, at any point
• Wi-Fi only mode, so a big file never eats your data plan
• Files land in Movies/ClipVault and Music/ClipVault, where your gallery expects them
• Choose what happens when a download finishes: open it, share it, or stay quiet

YOUR HISTORY, YOUR DATA
Every download is listed with its title, size and date. Retry a failed one, open it,
share it, or delete it — including the file itself. Clearing history is one tap, and
uninstalling removes everything ClipVault ever stored.

A NOTE ON RIGHTS
ClipVault is a tool, not a source of content. Only save material you own, that you
created, or that you have permission to keep. Respect the terms of the platforms you
use and the wishes of the people who made what you are saving.

WHAT CLIPVAULT DOES NOT DO
• No account, no login, no cloud sync
• No ads, no trackers, no crash telemetry
• No background scraping — the app does nothing until you give it a link
```

## Graphics required by Play

| Asset | Spec | File | Status |
| --- | --- | --- | --- |
| App icon | 512 × 512 PNG, 32-bit | `store/icon-512.png` | **Ready** |
| Feature graphic | 1024 × 500 PNG/JPEG | `store/feature-graphic-1024x500.png` | **Ready** |
| Phone screenshots | 2–8 images, 16:9 or 9:16, min 1080 px on the short side | — | **To capture** |
| 7" tablet screenshots | optional but recommended | — | Optional |
| 10" tablet screenshots | optional | — | Optional |

Both ready-made assets use the app's own palette (`#09090B` canvas, `#6C5CFF`
accent) so the listing matches the product. Upload them from `store/`; they are
already at Play's exact pixel dimensions.

### Screenshot shot list

Capture these from the **store build installed via internal testing**, not the
GitHub APK — they must not show a YouTube chip or a YouTube link.

1. Download tab, empty state with the supported-source chips visible.
2. Download tab with a fetched post: thumbnail, title, creator, duration.
3. Quality picker expanded, showing the real available resolutions.
4. Download in progress (banner + progress, Cancel visible).
5. History tab with several completed downloads.
6. Settings tab, top half (quality, audio format, Wi-Fi only).
7. Settings tab, bottom half (post-save action, updates, legal).

Minimum 1080 px on the short side; 1080 × 1920 or 1080 × 2340 both pass review.

Screenshots must be of the **store build**, so they must not show a YouTube chip or
a YouTube link. Capture after installing the AAB from the internal testing track,
not the GitHub APK.

## Publishing the privacy policy

`docs/PRIVACY.md` is written to be served as-is. The simplest route:

1. Repository → **Settings → Pages → Source: Deploy from a branch**.
2. Branch `main`, folder `/docs`.
3. Play Console privacy policy URL becomes
   `https://<owner>.github.io/clipvault/PRIVACY` once Pages finishes deploying.

Play requires the policy to be publicly reachable, not a PDF, and not
geographically restricted. GitHub Pages satisfies all three.

## Release notes for the first Play release (max 500 characters)

```
First release.

• Save video and audio from X, Instagram, TikTok and LinkedIn
• Quality picker shows the resolutions a post actually offers
• Foreground downloads with live progress and one-tap cancel
• Wi-Fi only mode and audio-only extraction
• Everything on-device: no account, no cloud, no tracking
```

## Console setup order

1. Create the app, fill **Store listing** from this file.
2. **App content**: privacy policy URL, Data safety (answers in
   `docs/PLAY_COMPLIANCE.md`), content rating, target audience, ads = No,
   news app = No, COVID = No.
3. **Testing → Internal testing**: upload the AAB, add yourself, install from the
   Play link. Confirm no YouTube chip is visible.
4. **Closed testing** (only if this is a new personal developer account): 12+
   testers for 14 consecutive days.
5. **Production**: roll out.
