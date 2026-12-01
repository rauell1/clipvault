#!/usr/bin/env bash
# ============================================================================
# ClipVault repository metadata setup.
#
#   ./scripts/setup-repo.sh
#
# Fills in the section that appears on the repository home page ("About"):
# description, website, and topics. The GitHub App used by the build agent has
# no permission to change repository settings, so this must run once from an
# account that does — you, or `gh auth login` on your machine.
#
# Requirements: GitHub CLI (`gh`) authenticated as someone with admin on the repo.
# ============================================================================
set -euo pipefail

REPO="${REPO:-$(gh repo view --json nameWithOwner -q .nameWithOwner 2>/dev/null || echo rauell1/clipvault)}"
OWNER="${REPO%%/*}"
NAME="${REPO##*/}"
HOMEPAGE="https://${OWNER}.github.io/${NAME}/"

DESCRIPTION="100% on-device video & audio downloader for Android — X, Instagram, TikTok, LinkedIn, YouTube. No backend, no account, no telemetry."

TOPICS=(
  android
  kotlin
  jetpack-compose
  material-design
  video-downloader
  audio-downloader
  yt-dlp
  ffmpeg
  offline-first
  no-tracking
  privacy
  sideload
)

if ! command -v gh >/dev/null 2>&1; then
  echo "gh (GitHub CLI) is required: https://cli.github.com" >&2
  exit 1
fi

echo "Repository : $REPO"
echo "Homepage   : $HOMEPAGE"
echo "Description: $DESCRIPTION"
echo

gh repo edit "$REPO" \
  --description "$DESCRIPTION" \
  --homepage "$HOMEPAGE" \
  --add-topic "$(IFS=,; echo "${TOPICS[*]}")" \
  --enable-issues \
  --enable-discussions=false \
  --enable-wiki=false \
  --enable-projects=false \
  --enable-squash-merge=true \
  --enable-merge-commit=true \
  --enable-rebase-merge=false \
  --delete-branch-on-merge=true

echo
echo "About section updated. Verify at https://github.com/$REPO"
echo
echo "Still manual (30 seconds each, needs admin):"
echo "  1. Settings -> Pages -> Build and deployment -> Source: GitHub Actions"
echo "     (publishes $HOMEPAGE)"
echo "  2. Settings -> Secrets and variables -> Actions -> add the four KEYSTORE_*"
echo "     secrets (run ./scripts/setup-signing.sh to generate and upload them)"
