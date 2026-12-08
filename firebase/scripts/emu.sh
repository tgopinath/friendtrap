#!/bin/sh
# Runs the local firebase-tools against the demo-friendtrap emulator project.
# The Firestore emulator needs Java 11+; fall back to Android Studio's bundled JBR when the system java is older.
set -e
cd "$(dirname "$0")/.."
JBR="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
needs_java() {
  v=$(java -version 2>&1 | head -1 | sed -E 's/.*version "([0-9]+)(\.([0-9]+))?.*/\1 \3/')
  major=$(echo "$v" | cut -d' ' -f1)
  [ "$major" = "1" ] && return 0
  [ -z "$major" ] && return 0
  [ "$major" -lt 11 ] 2>/dev/null && return 0
  return 1
}
if command -v java >/dev/null 2>&1 && ! needs_java; then :; elif [ -d "$JBR" ]; then
  export JAVA_HOME="$JBR"
  export PATH="$JAVA_HOME/bin:$PATH"
fi
exec npx --no-install firebase --project demo-friendtrap "$@"
