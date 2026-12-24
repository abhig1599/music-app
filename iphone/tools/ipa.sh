#!/bin/bash
# ipa.sh <JustMusic.app> <file.ipa>
# Packs the app for a real iPhone. It is not signed: the program that installs it signs it with the owner's Apple ID.
set -euo pipefail
app="$1"; ipa="$2"; plist="$app/Info.plist"
read_plist() { /usr/libexec/PlistBuddy -c "Print :$1" "$plist"; }
program="$app/$(read_plist CFBundleExecutable)"
[ "$(lipo -archs "$program")" = arm64 ] || { echo "error: not built for an iPhone's chip"; exit 1; }
vtool -show-build "$program" | grep -q "platform IOS$" || { echo "error: built for the simulator, not for an iPhone"; exit 1; }
for name in hi_play.xml night_drive.m4a; do
  [ -n "$(find "$app" -name "$name" | head -1)" ] || { echo "error: $name is not in the app"; exit 1; }
done
mkdir -p "$(dirname "$ipa")"; rm -f "$ipa"
box=$(mktemp -d); mkdir "$box/Payload"; ditto "$app" "$box/Payload/$(basename "$app")"
(cd "$box" && zip -qry - Payload) > "$ipa"; rm -rf "$box"
unzip -tq "$ipa"
echo "::notice title=iPhone app::$(read_plist CFBundleIdentifier) $(read_plist CFBundleShortVersionString) ($(read_plist CFBundleVersion)), iOS $(read_plist MinimumOSVersion) and up, $(du -h "$ipa" | cut -f1 | tr -d ' ')"
