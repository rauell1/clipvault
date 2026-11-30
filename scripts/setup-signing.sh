#!/usr/bin/env bash
# ============================================================================
# ClipVault one-time release signing setup.
#
#   ./scripts/setup-signing.sh            # interactive, sets secrets via gh
#   ./scripts/setup-signing.sh --print    # only print the base64 value
#
# Creates clipvault.jks (never commit it — it is in .gitignore), base64-encodes
# it, and — when the GitHub CLI is installed and authenticated — uploads the
# four Actions secrets for you.
#
# Requirements: keytool (JDK 17), base64, optionally `gh`.
# ============================================================================
set -euo pipefail

PRINT_ONLY=0
[[ "${1:-}" == "--print" ]] && PRINT_ONLY=1

REPO_SLUG=""
if [[ "$PRINT_ONLY" -eq 0 ]] && command -v gh >/dev/null 2>&1; then
  REPO_SLUG="$(gh repo view --json nameWithOwner -q .nameWithOwner 2>/dev/null || true)"
fi

KEYSTORE="${KEYSTORE:-clipvault.jks}"
ALIAS="${KEY_ALIAS:-clipvault}"
VALIDITY="${VALIDITY:-10000}"
DNAME="${DNAME:-CN=ClipVault, OU=Android, O=ClipVault, L=Nairobi, C=KE}"

if [[ -f "$KEYSTORE" ]]; then
  echo "! $KEYSTORE already exists — refusing to overwrite it."
  echo "  A new key would break updates for everyone who installed a previous build."
  exit 1
fi

read -r -s -p "Choose a keystore password: " KEYSTORE_PASSWORD; echo
read -r -s -p "Repeat the keystore password: " KEYSTORE_PASSWORD_CONFIRM; echo
if [[ "$KEYSTORE_PASSWORD" != "$KEYSTORE_PASSWORD_CONFIRM" ]]; then
  echo "Passwords do not match." >&2
  exit 1
fi
read -r -s -p "Key password (press Enter to reuse the keystore password): " KEY_PASSWORD; echo
KEY_PASSWORD="${KEY_PASSWORD:-$KEYSTORE_PASSWORD}"

keytool -genkeypair -v \
  -keystore "$KEYSTORE" \
  -keyalg RSA -keysize 2048 -validity "$VALIDITY" \
  -alias "$ALIAS" \
  -dname "$DNAME" \
  -storepass "$KEYSTORE_PASSWORD" \
  -keypass "$KEY_PASSWORD"

echo
echo "Keystore: $KEYSTORE (alias: $ALIAS)"
echo "Back this file up. Store the passwords in a password manager."
echo

if command -v base64 >/dev/null 2>&1; then
  if base64 --help 2>&1 | grep -q -- '-w'; then
    BASE64_CMD=(base64 -w0)
  else
    BASE64_CMD=(base64)
  fi
  BASE64_VALUE="$("${BASE64_CMD[@]}" < "$KEYSTORE")"
else
  echo "base64 not found; encode the keystore manually." >&2
  exit 1
fi

echo "--------------------------------------------------------------------"
echo "These four repository secrets are required:"
echo "--------------------------------------------------------------------"
echo "  KEYSTORE_BASE64   = the base64 blob below"
echo "  KEYSTORE_PASSWORD = the password you just chose"
echo "  KEY_ALIAS         = $ALIAS"
echo "  KEY_PASSWORD      = the key password you just chose"
echo

if [[ "$PRINT_ONLY" -eq 1 || -z "$REPO_SLUG" ]]; then
  if [[ "$PRINT_ONLY" -eq 0 ]]; then
    echo "The GitHub CLI is missing or not authenticated, so secrets were not"
    echo "uploaded. Either run \`gh auth login\` and re-run this script, or add"
    echo "them by hand under Settings -> Secrets and variables -> Actions."
    echo
  fi
  echo "--- BEGIN KEYSTORE_BASE64 ---"
  echo "$BASE64_VALUE"
  echo "--- END KEYSTORE_BASE64 ---"
  exit 0
fi

read -r -p "Upload these secrets to $REPO_SLUG now? [Y/n] " CONFIRM
if [[ "${CONFIRM:-Y}" =~ ^[Nn] ]]; then
  echo "Skipped. Add them by hand under Settings -> Secrets and variables -> Actions:"
  echo
  echo "--- BEGIN KEYSTORE_BASE64 ---"
  echo "$BASE64_VALUE"
  echo "--- END KEYSTORE_BASE64 ---"
  exit 0
fi

printf '%s' "$BASE64_VALUE" | gh secret set KEYSTORE_BASE64 --repo "$REPO_SLUG"
gh secret set KEYSTORE_PASSWORD --repo "$REPO_SLUG" --body "$KEYSTORE_PASSWORD"
gh secret set KEY_ALIAS        --repo "$REPO_SLUG" --body "$ALIAS"
gh secret set KEY_PASSWORD     --repo "$REPO_SLUG" --body "$KEY_PASSWORD"

echo
echo "All four secrets uploaded to $REPO_SLUG."
echo
echo "Next: re-cut the release so it is signed with this key:"
echo "  gh workflow run release.yml --repo $REPO_SLUG -f version=1.0.0"
echo
echo "Keep $KEYSTORE and your passwords backed up. Losing them means future"
echo "releases can no longer update existing installs in place."
