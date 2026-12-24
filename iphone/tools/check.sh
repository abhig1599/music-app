#!/bin/bash
# check.sh <JustMusic.app> <folder for the results>
# Starts the app in the iPhone simulator, lets it play, opens another app over it, and reads from the app's own notes
# whether the song went on in the background, and whether the next one came by itself.
set -euo pipefail
app="$1"; out="$2"; id=com.abhi.justmusic; mkdir -p "$out"
phone=$(xcrun simctl list devices available -j | python3 -c 'import json,sys; d=json.load(sys.stdin)["devices"]; print([x["udid"] for k in sorted(d) if "iOS" in k for x in d[k] if x["name"].startswith("iPhone")][-1])')
xcrun simctl bootstatus "$phone" -b
xcrun simctl ui "$phone" appearance dark
xcrun simctl install "$phone" "$app"
xcrun simctl launch "$phone" $id; sleep 12
xcrun simctl io "$phone" screenshot "$out/1-home.png"
xcrun simctl terminate "$phone" $id
SIMCTL_CHILD_JM_CHECK=1 xcrun simctl launch "$phone" $id; sleep 12
xcrun simctl io "$phone" screenshot "$out/2-playing.png"
# Another app in front: from here on Just Music is in the background, as with the screen off.
xcrun simctl launch "$phone" com.apple.Preferences; sleep 50
xcrun simctl io "$phone" screenshot "$out/3-left.png"
notes="$(xcrun simctl get_app_container "$phone" $id data)/Documents/check.txt"; cp "$notes" "$out/check.txt"; cat "$out/check.txt"
# The user's own files: one that is broken and one that is fine.
xcrun simctl terminate "$phone" $id
python3 - "$(dirname "$notes")" <<'P'
import math, struct, sys, wave
open(sys.argv[1] + "/A - Broken.mp3", "w").write("this is not music")
w = wave.open(sys.argv[1] + "/Mori - Own File.wav", "wb"); w.setnchannels(1); w.setsampwidth(2); w.setframerate(22050)
w.writeframes(b"".join(struct.pack("<h", int(6000 * math.sin(i * 0.125))) for i in range(22050 * 60))); w.close()
P
SIMCTL_CHILD_JM_CHECK=own xcrun simctl launch "$phone" $id; sleep 24
xcrun simctl io "$phone" screenshot "$out/4-own.png"; cp "$notes" "$out/own.txt"; cat "$out/own.txt"
python3 - "$out/check.txt" <<'P'
import sys
rows = [l.split() for l in open(sys.argv[1]) if l.strip()]
back = [(int(r[1]), int(r[-2]), "playing" in r) for r in rows if r[0] == "background" and len(r) > 5]
assert len(back) >= 40, f"the app was put to sleep: only {len(back)} notes from the background"
assert all(p for _, _, p in back), "the music stopped in the background"
assert back[-1][0] == back[0][0] + 1, "the next song did not come by itself"
gone = sum(max(0, b[1] - a[1]) for a, b in zip(back, back[1:]) if a[0] == b[0])
assert gone > 35_000, f"only {gone} ms were played"
print(f"::notice title=Background::In the background for {len(back)} s: {gone/1000:.0f} s of music, and the next song started by itself.")
P
python3 - "$out/own.txt" <<'P'
import sys
rows = [l.rstrip("\n") for l in open(sys.argv[1]) if "Own File" in l]
at = [(int(r.split()[-2]), " playing " in r) for r in rows]
assert at, "the broken file was not skipped"
still = [p for p, on in at if not on]
assert len(still) >= 2 and len(set(still)) == 1, f"pause did not stand still: {still}"
assert at[-1][1] and at[-1][0] > 25_000, f"it did not go on, or did not jump: {at[-3:]}"
print(f"::notice title=Own files::The broken file was skipped; pause, play and jump work (paused at {still[0]} ms, now at {at[-1][0]} ms).")
P
