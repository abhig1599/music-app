# Feature parity: Music App vs Lark Player vs Apple Music (2026-12-11)

Sources: larkplayer.com (vendor site, read in full; the Play listing text could not be fetched), Apple Support
"Turn AutoMix or Crossfade on or off" (support.apple.com/en-in/105067), and this repository's code. "Ours" means
what is in the code on branch `ui/dark-tactile-motion` today, not plans. Scores are my judgement, 0 to 10.

Legend: ✅ have it · 🟡 partial · ❌ missing · — not applicable to that app

## Checklist

| Area | Feature | Lark | Apple | Ours | Notes on ours |
|---|---|---|---|---|---|
| Library | Songs list | ✅ | ✅ | ✅ | Sorted 6 ways (Newest by date added, Most Played, A to Z, Artist, long/short) |
| | Folders | ✅ | — | ✅ | |
| | Artists | 🟡 | ✅ | ✅ | Added today: Artists tab + artist page |
| | Albums | ❌ | ✅ | ❌ | Album data is now read (for gapless); no album view yet |
| | Playlists (create, add, remove, reorder) | ✅ | ✅ | ✅ | Lark-style Add to playlist |
| | Liked songs / favourites | ✅ | ✅ | ❌ | **Gap** |
| | Recently played / recently added | ? | ✅ | ❌ | **Gap** |
| | Hide folders | ? | — | ✅ | Settings > Visibility |
| | Recycle bin | ? | — | ✅ | |
| | Add extra folder sources (WhatsApp etc.) | ✅ | — | 🟡 | Uses Android's media index, so WhatsApp audio already shows; no manual folder picker |
| Playback | Gapless | ✅ | ✅ | ✅ | ExoPlayer gapless; albums in order now stay gapless |
| | Crossfade 1-12 s | ✅ | ✅ | ✅ | Now one choice Off / Crossfade / AutoMix, as Apple |
| | AutoMix (beat-aware blend) | ❌ | ✅ | 🟡 | Beat/tempo-aware; falls back to crossfade on uncertain pairs. **Not yet verified by ear** |
| | Transitions in shuffle | ✅ | ✅ | ✅ | Fixed today (they were switched off in shuffle) |
| | Shuffle / repeat controls | ✅ | ✅ | ✅ | Added today in the Queue header |
| | Speed | ✅ | ❌ | ✅ | |
| | Volume booster (to 300%) | ✅ | ❌ | ❌ | Gap (needs a loudness-safe limiter) |
| | Output device switch | ? | ✅ | ✅ | Speaker / wired / Bluetooth / USB |
| | Sleep timer (incl. finish song) | ✅ | 🟡 | ✅ | Global strip on every screen |
| Queue | View / reorder / jump | ? | ✅ | ✅ | |
| | Play next / Add to queue | ? | ✅ | ✅ | Added today (long-press a song) |
| Sound | Equaliser with presets | ✅ | 🟡 | ✅ | |
| | Visualiser | ✅ | ❌ | ✅ | Ferrofluid centre |
| Lyrics | Embedded lyrics | ✅ | — | ✅ | |
| | Synced (timed) lyrics | ✅ | ✅ | 🟡 | Timed lyrics inside the file only |
| | Import .lrc files | ✅ | — | ❌ | **Gap** |
| | Full-screen / landscape lyrics | ✅ | ✅ | ❌ | Gap |
| Look | Dark / light / system | ✅ | ✅ | ✅ | Claude colours, #FF6603 accent |
| | Colours from the cover | ✅ | ✅ | ❌ | Removed with the glow at your request |
| | Landscape player | ✅ | ✅ | ✅ | |
| | Tablet two-pane | ✅ | ✅ | ❌ | Gap |
| Tools | Ringtone maker | ✅ | — | ✅ | |
| | Google Drive backup | ✅ | — | 🟡 | Screen exists; check before relying on it |
| | Wi-Fi transfer from computer | ✅ | — | ❌ | Gap |
| | Read documents aloud (Gemini) | ❌ | ❌ | ✅ | Unique to us; not yet run with a real key |
| | In-app updates | — | — | ✅ | From GitHub releases |
| Video | Music videos (MV mode) | ✅ | ✅ | ❌ | Gap (scope decision) |
| System | Notification & lock screen controls | ✅ | ✅ | ✅ | Media session |
| | Home-screen widget | ? | ✅ | ❌ | Gap |
| | Android Auto / casting | ? | ✅ | ❌ | Gap |

`?` = not stated on Lark's site, so not counted for or against them.

## Scores

| Area | Lark | Apple Music (local files) | Ours | Why ours scores that |
|---|---|---|---|---|
| Library & browsing | 8 | 8 | 7 | Songs/folders/artists/playlists/sort are solid; no albums, likes or recents |
| Playback & transitions | 7 | 9 | 7 | Apple-style settings and shuffle fixed today; AutoMix still unproven by ear |
| Queue | 6 | 9 | 8 | Shuffle/repeat, play next, reorder, in-place sheet |
| Sound & visuals | 8 | 6 | 8 | EQ, output switch, sound modes, live ferrofluid |
| Lyrics | 8 | 9 | 5 | Good presentation, but only lyrics already inside the file |
| Look & feel | 7 | 9 | 8 | Consistent palette, motion and icons; needs a full spacing pass on older screens |
| Extras | 8 | 5 | 7 | Ringtone, recycle bin, updates, document reader; no Wi-Fi transfer or video |
| **Overall** | **7.4** | **7.9** | **7.1** | Close; the gaps are clear and mostly small |

Apple Music is scored for playing your own files (no catalogue); Lark is scored from its own site's claims.

## What to build next, in order

1. **Liked songs** (heart on the player and rows, a Liked playlist): small, used every day.
2. **Recently played / recently added** shelves on Home.
3. **.lrc import** (next to the song or picked by hand) + full-screen lyrics in landscape.
4. **Albums** view (data is already read).
5. **Verify AutoMix by ear** with the transition log (`adb logcat -s XFADE TransitionAnalysis`), then tune.
6. Home-screen widget, volume booster with a limiter, Wi-Fi transfer.

## Final rating round (2026-12-11, after downloads, reader, AutoMix fix, speed fixes)

Scores are for **playing music on an Android phone**, 1 to 10, my judgement. Streaming apps are scored with
their catalogue; local players on local files.

| App | Score | Why |
|---|---|---|
| Spotify | 9.0 | Huge catalogue, best recommendations and social features, very polished. Weak for your own files. |
| Apple Music (Android) | 8.0 | Lossless, synced lyrics, AutoMix, clean design; the Android app is behind the iPhone one. |
| Lark Player | 7.0 | The most features for local files (video, booster, Wi-Fi transfer, Drive backup); busy UI. |
| OnePlus Music (stock) | 6.0 | Clean and fast, but basic: few transitions, little customisation. |
| Nothing (phones ship YouTube Music, not their own full player) | — | Not rated: no standalone Nothing music player to compare, as far as I can verify. |
| **just music (ours)** | **7.5** | Distinct design and motion, AutoMix-style transitions, YouTube playlist download, document reader, good queue and sleep timer. Missing likes, recents, albums, widget, video. |

What would take ours to 8.5+:
1. Liked songs and Recently played / added shelves (daily-use features every rival has).
2. Albums view and full-screen synced lyrics with .lrc import.
3. Home-screen widget and lock-screen polish.
4. A listening pass on AutoMix with real song pairs, then tuning.
5. Measure and trim the last 150 ms hitch when the player first opens.
