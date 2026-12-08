#!/bin/sh
# Regenerates PNG icons from the SVGs using headless Chrome (macOS path). Run from this folder.
CHROME="/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"
TMP=$(mktemp -d)
render() { # svg size out
  printf '<html><body style="margin:0;background:transparent"><img src="file://%s" width="%s" height="%s"></body></html>' "$PWD/$1" "$2" "$2" > "$TMP/i.html"
  "$CHROME" --headless=new --disable-gpu --hide-scrollbars --default-background-color=00000000 --user-data-dir="$TMP/prof" --no-first-run \
    --window-size="$2,$2" --screenshot="$PWD/$3" "file://$TMP/i.html" >/dev/null 2>&1
}
render icon.svg 192 icon-192.png
render icon.svg 512 icon-512.png
render maskable.svg 512 maskable-512.png
render maskable.svg 180 apple-touch-icon.png
rm -rf "$TMP"
echo done
