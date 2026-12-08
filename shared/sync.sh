#!/bin/sh
# Copies shared content into each client. Run after editing templates.json or categories.json.
set -e
cd "$(dirname "$0")"
mkdir -p ../android/app/src/main/assets ../firebase/hosting/shared ../firebase/functions/src/shared
for f in templates.json categories.json; do
  cp "$f" ../android/app/src/main/assets/
  cp "$f" ../firebase/hosting/shared/
  cp "$f" ../firebase/functions/src/shared/
done
echo "Synced shared content."
