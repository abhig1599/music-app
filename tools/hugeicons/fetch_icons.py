#!/usr/bin/env python3
"""
Pull the Hugeicons the app uses (https://icones.js.org/collection/hugeicons, MIT) from the Iconify API and write each
one as an Android vector drawable: app/src/main/res/drawable/hi_<name>.xml.

Run from the repository root:  python3 tools/hugeicons/fetch_icons.py
Add an icon: put its Hugeicons name in ICONS below and run again. Existing files are overwritten.
Icons are stroke drawings on a 24x24 grid; the app tints them, so the colour written here does not matter.
"""
from __future__ import annotations
import json
import os
import re
import sys
import urllib.request
import xml.etree.ElementTree as ET

# resource suffix -> Hugeicons name
ICONS = {
    # player menu
    "sleep": "moon-02",
    "playlist_add": "playlist-03",
    "share": "share-08",
    "speed": "dashboard-speed-02",
    "delete": "delete-02",
    "equaliser": "sliders-horizontal",
    "lyrics": "quote-down",
    # home
    "search": "search-01",
    "sort": "sorting-05",
    "settings": "settings-01",
    "download": "download-04",
    "folder_sync": "folder-sync",
    "folder": "folder-01",
    "playlist": "playlist-01",
    "group": "user-group",
    "party": "soundcloud",
    "read_doc": "ai-voice",
    "spotify": "spotify",
    "youtube": "youtube",
    "apple": "apple-music",
    "video": "video-01",
    "video_off": "video-off",
    # player
    "more": "more-vertical",
    "previous": "previous",
    "next": "next",
    "queue": "queue-02",
    "drag": "menu-01",
    "chevron_right": "arrow-right-01",
    "check_circle": "checkmark-circle-02",
    "tick": "tick-02",
    "close": "cancel-01",
    "back": "arrow-left-01",
    "music_note": "music-note-01",
    # audio outputs
    "out_speaker": "speaker",
    "out_phone": "smart-phone-01",
    "out_headphones": "headphones",
    "out_bluetooth": "bluetooth",
    "out_usb": "usb",
    "out_unknown": "volume-high",
    # sound modes
    "mode_ring": "bell",
    "mode_vibrate": "vibrate",
    "mode_silent": "bell-off",
    "mode_dnd": "remove-circle",
    # theme + update
    "theme_light": "sun-03",
    "theme_dark": "moon-02",
    "theme_system": "smart-phone-01",
    "update": "download-04",
    # queue modes and song actions
    "shuffle": "shuffle",
    "repeat": "repeat",
    "repeat_one": "repeat-one-01",
    "play_next": "play-list-add",
    "add_queue": "queue-01",
    "user": "user",
    "alert": "alert-circle",
    "pause": "pause",
    "link": "link-01",
    # discover, listening, sound, backup
    "discover": "discover-circle",
    "podcast": "podcast",
    "server": "server-stack-01",
    "heart": "favourite",
    "chart": "chart-histogram",
    "backup": "database-restore",
    "edit": "edit-02",
    "sound": "voice",
    "album": "cd",
    "play": "play",
}

API = "https://api.iconify.design/hugeicons.json?icons="
ANDROID = "http://schemas.android.com/apk/res/android"
INHERITED = ("fill", "stroke", "stroke-width", "stroke-linecap", "stroke-linejoin")


def fmt(v: float) -> str:
    return ("%.3f" % v).rstrip("0").rstrip(".")


def shape_to_path(tag: str, a: dict) -> str | None:
    f = lambda k, d=0.0: float(a.get(k, d))
    if tag == "path":
        return a.get("d")
    if tag == "circle":
        cx, cy, r = f("cx"), f("cy"), f("r")
        return f"M{fmt(cx - r)} {fmt(cy)}a{fmt(r)} {fmt(r)} 0 1 0 {fmt(2 * r)} 0a{fmt(r)} {fmt(r)} 0 1 0 {fmt(-2 * r)} 0Z"
    if tag == "ellipse":
        cx, cy, rx, ry = f("cx"), f("cy"), f("rx"), f("ry")
        return f"M{fmt(cx - rx)} {fmt(cy)}a{fmt(rx)} {fmt(ry)} 0 1 0 {fmt(2 * rx)} 0a{fmt(rx)} {fmt(ry)} 0 1 0 {fmt(-2 * rx)} 0Z"
    if tag == "line":
        return f"M{fmt(f('x1'))} {fmt(f('y1'))}L{fmt(f('x2'))} {fmt(f('y2'))}"
    if tag in ("polyline", "polygon"):
        pts = re.findall(r"-?[\d.]+", a.get("points", ""))
        pairs = [f"{pts[i]} {pts[i + 1]}" for i in range(0, len(pts) - 1, 2)]
        return "M" + "L".join(pairs) + ("Z" if tag == "polygon" else "")
    if tag == "rect":
        x, y, w, h = f("x"), f("y"), f("width"), f("height")
        rx = float(a.get("rx", a.get("ry", 0)))
        ry = float(a.get("ry", rx))
        if rx == 0:
            return f"M{fmt(x)} {fmt(y)}h{fmt(w)}v{fmt(h)}h{fmt(-w)}Z"
        return (f"M{fmt(x + rx)} {fmt(y)}h{fmt(w - 2 * rx)}a{fmt(rx)} {fmt(ry)} 0 0 1 {fmt(rx)} {fmt(ry)}"
                f"v{fmt(h - 2 * ry)}a{fmt(rx)} {fmt(ry)} 0 0 1 {fmt(-rx)} {fmt(ry)}h{fmt(-(w - 2 * rx))}"
                f"a{fmt(rx)} {fmt(ry)} 0 0 1 {fmt(-rx)} {fmt(-ry)}v{fmt(-(h - 2 * ry))}a{fmt(rx)} {fmt(ry)} 0 0 1 {fmt(rx)} {fmt(-ry)}Z")
    return None


def walk(el, inherited, out):
    tag = el.tag.split("}")[-1]
    attrs = dict(inherited)
    attrs.update({k: v for k, v in el.attrib.items()})
    if tag in ("g", "svg"):
        nxt = {k: attrs[k] for k in INHERITED if k in attrs}
        for c in el:
            walk(c, nxt, out)
        return
    d = shape_to_path(tag, attrs)
    if d:
        out.append((d, attrs))


def to_vector(body: str, w: int, h: int) -> str:
    root = ET.fromstring(f'<svg xmlns="http://www.w3.org/2000/svg">{body}</svg>')
    shapes = []
    walk(root, {}, shapes)
    lines = [
        '<?xml version="1.0" encoding="utf-8"?>',
        "<!-- Hugeicons (MIT), generated by tools/hugeicons/fetch_icons.py. Do not edit by hand. -->",
        f'<vector xmlns:android="{ANDROID}" android:width="24dp" android:height="24dp" '
        f'android:viewportWidth="{w}" android:viewportHeight="{h}">',
    ]
    for d, a in shapes:
        p = [f'android:pathData="{d}"']
        fill = a.get("fill", "black")
        if fill not in ("none", "transparent"):
            p.append('android:fillColor="#FF000000"')
        stroke = a.get("stroke", "none")
        if stroke not in ("none", "transparent"):
            p.append('android:strokeColor="#FF000000"')
            p.append(f'android:strokeWidth="{a.get("stroke-width", "1")}"')
            cap = a.get("stroke-linecap")
            if cap in ("round", "square", "butt"):
                p.append(f'android:strokeLineCap="{cap}"')
            join = a.get("stroke-linejoin")
            if join in ("round", "bevel", "miter"):
                p.append(f'android:strokeLineJoin="{join}"')
        if a.get("fill-rule") == "evenodd" or a.get("clip-rule") == "evenodd":
            p.append('android:fillType="evenOdd"')
        lines.append("    <path " + " ".join(p) + " />")
    lines.append("</vector>")
    return "\n".join(lines) + "\n"


def main():
    out_dir = os.path.join("app", "src", "main", "res", "drawable")
    if not os.path.isdir(os.path.join("app", "src", "main", "res")):
        sys.exit("Run from the repository root (app/src/main/res not found).")
    os.makedirs(out_dir, exist_ok=True)
    names = sorted(set(ICONS.values()))
    req = urllib.request.Request(API + ",".join(names), headers={"User-Agent": "Mozilla/5.0 (icon fetch script)"})
    with urllib.request.urlopen(req, timeout=30) as r:
        data = json.load(r)
    missing = data.get("not_found") or []
    if missing:
        sys.exit("Not in Hugeicons: " + ", ".join(missing))
    w, h = data.get("width", 24), data.get("height", 24)
    for res, name in ICONS.items():
        icon = data["icons"][name]
        xml = to_vector(icon["body"], icon.get("width", w), icon.get("height", h))
        with open(os.path.join(out_dir, f"hi_{res}.xml"), "w") as f:
            f.write(xml)
    print(f"Wrote {len(ICONS)} icons to {out_dir}")


if __name__ == "__main__":
    main()
