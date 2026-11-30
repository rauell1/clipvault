#!/usr/bin/env bash
# ============================================================================
# ClipVault one-time release signing setup.
#
#   ./scripts/setup-signing.sh
#
# Creates clipvault.jks (never commit it — it is in .gitignore), base64-encodes
# it, and prints the exact `gh secret set` commands for this repository.
#
# Requirements: keytool (JDK 17), base64, optionally the GitHub CLI (`gh`).
# ============================================================================
set -euo pipefail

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
echo "Add these four repository secrets (Settings -> Secrets -> Actions):"
echo "--------------------------------------------------------------------"
if command -v gh >/dev/null 2>&1; then
  echo "Run:"
  echo "  printf '%s' \"\$BASE64_VALUE\" | gh secret set KEYSTORE_BASE64"
  echo "  gh secret set KEYSTORE_PASSWORD --body \"<password>\""
  echo "  gh secret set KEY_ALIAS --body \"$ALIAS\""
  echo "  gh secret set KEY_PASSWORD --body \"<key password>\""
else
  echo "  KEYSTORE_BASE64   = <the base64 below>"
  echo "  KEYSTORE_PASSWORD = <the password you just chose>"
  echo "  KEY_ALIAS         = $ALIAS"
  echo "  KEY_PASSWORD      = <the key password you just chose>"
fi
echo
echo "--- BEGIN KEYSTORE_BASE64 ---"
echo "$BASE64_VALUE"
echo "--- END KEYSTORE_BASE64 ---"
