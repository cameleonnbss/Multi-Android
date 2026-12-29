#!/bin/sh
# secrets.sh: gives GitHub Actions the key that releases are signed with (docs/releasing.md). Reads the key and the passphrase's file that local.env names; both go to GitHub encrypted and cannot be read there again
set -e; cd "$(dirname "$0")/.."; . tools/env.sh; need "the key" "$MULTIANDROID_KEY"; need "the passphrase's file" "$MULTIANDROID_KEY_PASS_FILE"
base64 < "$MULTIANDROID_KEY" | tr -d '\n' | gh secret set MULTIANDROID_KEY; tr -d '\n' < "$MULTIANDROID_KEY_PASS_FILE" | gh secret set MULTIANDROID_KEY_PASS; gh secret list
