# Decision ledger

Labels: DECIDED (user or verified evidence) / PROPOSED (our design, not approved) /
PENDING (waiting on the user) / STUB (visible in app, intentionally not functional).

## Product decisions
- Android first (user, 2026-10-31 23:43). iPhone later, not now.
- Local files only; no streaming service, no ads (user, 23:37).
- Every Lark Player feature is reference scope (user, 23:49). Inclusion is not
  re-asked; account/paid/system-permission gates are still his decision.
- First version follows the Figma design faithfully (user, 2026-11-01 00:09).
- GitHub backup of source + all research, private repo (standing preference +
  user 00:09). No paid GitHub usage.
- v1 has a working local player core; download/import is a STUB - no download
  source chosen yet (PENDING: which source v1 ships with).
- Onboarding Step 3 "Read Now" reader: kept as an optional OFF toggle, no fake
  working AI. Reader behavior PENDING.
- Onboarding Step 1 language picker contains ONLY languages. (His Figma frame
  wrongly also lists Audio Sort options; observed mismatch, fixed in build,
  flagged in review.)

## Verified platform facts (official docs)
- READ_MEDIA_AUDIO (Android 13+) / READ_EXTERNAL_STORAGE (<=12) required to read
  other apps' audio: https://developer.android.com/training/data-storage/shared/media#storage-permissions
- Media-session notifications are exempt from POST_NOTIFICATIONS:
  https://developer.android.com/develop/ui/compose/notifications/notification-permission
- Background playback needs mediaPlayback foreground service type:
  https://developer.android.com/about/versions/14/changes/fgs-types-required#media-playback
- Adding app-owned audio to the shared library: MediaStore.Audio insert with
  DISPLAY_NAME + RELATIVE_PATH + IS_PENDING; no storage permission for own files:
  https://developer.android.com/training/data-storage/shared/media#add-item
- Modifying other apps' files needs per-item consent
  (RecoverableSecurityException) or createWriteRequest() batch consent (11+):
  https://developer.android.com/training/data-storage/shared/media#update-other-apps-file
- System trash supports trash AND untrash (createTrashRequest(boolean)):
  https://developer.android.com/reference/android/provider/MediaStore
- Files an app contributes to shared MediaStore collections survive uninstall;
  after reinstall the app needs the read permission again (ownership reverts).
- Floating player needs overlay special access:
  https://developer.android.com/reference/android/provider/Settings#ACTION_MANAGE_OVERLAY_PERMISSION
- Ringtone setting needs write-settings special access:
  https://developer.android.com/reference/android/provider/Settings#ACTION_MANAGE_WRITE_SETTINGS
- EncryptedSharedPreferences is deprecated:
  https://developer.android.com/reference/androidx/security/crypto/EncryptedSharedPreferences

## 2026-11-21 - AutoMix wired as opt-in beta (user: "Do it" on the mixing status)
Scope: actual audio behavior for mixing, per his 2026-11-19 "research refine and build it properly" and 2026-11-21 resume.
- AutoMix (beta) switch added under Settings > Song Transitions (default off; a PROPOSED-addition row, his Figma has only the
  Crossfade switch + slider). Acts only while Crossfade is on.
- Audible path: tempo-matched whole-bar overlap (NO beat-phase/downbeat alignment) + incoming tempo nudge (max 6%, pitch preserved) when both tempos are detected and
  close; ease back to the user's speed over ~1.5 s after the swap. Any unknown -> plain crossfade. Code: analysis/AutoMix.kt,
  Crossfader.plannedTransition, PlaybackService.analyseForAutoMix.
- Verification: unit tests (planner, transition planning, ease maths, swap/cancel with nudge) + CI compile/render. NOT heard on a
  device; ranked risks and the phone test script: docs/MIXING_QA.md. No version bump, no APK, no release.

## PENDING product questions
1. Delete semantics: remove-from-library (app-hide) vs system file trash.
   (Re-asked 2026-11-19 and 2026-11-20; unanswered. Delete stays disabled.)
2. Moon button in the player right rail: proposed sleep-timer action, not
   assumed (re-asked with #1; unanswered. Moon stays visual only.)
3. Download v1 sources (candidates: direct URLs, Jamendo, Internet Archive,
   Openverse discovery; SoundCloud requires paid Artist Pro - excluded unless he
   accepts cost; Spotify/YouTube: metadata-match only, no content download).
4. Telegram playlist-download bot/channel: exact link never supplied.
5. Backup scope: audio files vs playlists/settings metadata.
6. "Read Now" reader behavior.
7. Focus mode meaning + third bottom-right glyph on his player screen.
8. "Play last one to end" timer semantics + whether it counts while paused.
9. Hidden-folder songs appearing in playlists: play or skip.
10. Whether he already has T&C / privacy documents (none seen; needed for store).
11. Go-ahead for any APK build/download beyond cand-0.1.6 (never given).

## 2026-11-19/20 - Combined batch (main 5d10844, code 718a383)
Scope: queue sizing, centred clay blob, output picker, right-rail buttons,
overflow menu, Settings crossfade, AutoMix research. Batched per his
"push all the changes in one go". Rendered and unit-tested in CI only;
NOTHING ran on a phone and nothing here may be claimed as device-verified.

- Queue rows: 64dp rows, 20dp inner padding, 3dp gap. Render-verified only.
- Clay blob (centre visual): resting plain circle (no idle lobes); sensitivity
  gate 0.15 and gain 0.34 are agent tuning guesses, not measured; varied lobe
  directions; ClaySmoother attack ~90 ms / release ~450 ms; pointed tips only
  at strong peaks (threshold 0.33); scattered tiny droplets at high levels,
  capped at 9, travel capped inside the disc. The pointed star peak from his
  reference strip is NOT reached and was deliberately not forced. Outer scan
  ring unchanged (grey strokes still, orange highlight travels).
- ACCEPTED visual direction (user, 2026-11-19 17:52 IST, "Ya close enough"):
  small resting circle that deforms with the music with varied shapes and
  droplets, much lower sensitivity, smooth return to the circle. Shape
  iteration frozen pending his feedback (main, 18:05). An optional beat
  reference recording (Pinterest pin 886716614161218214) never arrived; it
  would only refine tuning and does not block the accepted direction.
- Right rail (mute / moon / close X) and output picker (phone vs headphones):
  coded and rendered in production composables with injected state. Moon is
  visual only pending question 2 above.
- Overflow menu: Sleep Time, Add to playlist, Share, Speed, Delete,
  Equaliser, Lyrics. Lark Player and Apple Music were behaviour references
  only, not copies. Delete is intentionally DISABLED pending question 1.
- Crossfade (Settings): switch + 1-12 s slider, real overlapping two-player
  crossfade, default Off. Hardening: the fade is abandoned if the incoming
  player errors or is not ready within 4 s; the fade is capped at one third
  of the incoming song's duration and skipped when that is under 500 ms;
  unknown/invalid duration keeps the plan. Never heard on a device. Detail:
  docs/CROSSFADE_HANDOVER.md.
- AutoMix: docs/AUTOMIX_RESEARCH.md. Planner unit-tested on synthetic tempos
  and UNUSED by playback/UI; tempo prefetch behind a default-off pref with no
  UI. No beat alignment, no audible mixing, no Apple parity claim.
- Preview images/montages were labelled render-only with synthetic levels;
  every preview carried the "no hardware verification" caveat.

## NOT verified / do not claim
- Queue screen: not found in the Figma file (searched twice) - reported as
  "not found", not "nonexistent".
- image 22 hidden layer contents unknown (file left untouched).
- No prototype wiring exists in the Figma file; every transition in the app is
  PROPOSED, matching standard Android navigation.
- Media3 download queue persistence across process death/reboot: primitives
  exist, real behavior must be tested on device.
- SoundCloud "downloadable" flag mechanics: current docs fetch failed once;
  only rate-limit page verified.

## 2026-11-01 01:15 IST - User steering: "Replicate the UI 100%"

- The Figma file is the VISUAL SOURCE OF TRUTH for every screen it contains: layout, spacing, type scale, colors (sampled tokens), icons, and the tick-dial. No reinterpretation of his authored screens.
- Lark and other references inform BEHAVIOR only, never replacement design.
- Features/screens the Figma does not contain (dark variant, themes picker, ringtone maker, backup, etc.) stay visibly labeled as PROPOSED additions; they must not silently blend into his authored screens.
- Verification bar: compare app renders at 390x844 against exact Figma node captures; measure spacing from the captures, don't eyeball from memory.
- Font: the exact typeface and its licensing for Android bundling must be identified from the file and flagged if it can't ship free. Until then renders use the closest system fallback and "100%" claims stay withheld.
- Android system constraints (status/nav bars, OEM font scaling, screen sizes) mean cross-device pixel-identity can't be promised; "100%" applies to the 390x844 reference canvas and must be pixel-inspected before any such claim.

## 2026-11-01 01:20 - Corrections after Main review
- Removed false claim "Nothing runs in the background without these" (notifications optional; media access exempt via manual file picking).
- Reader step: no invented function and no "nothing uploaded" promise; his Gemini/custom API fields kept as disabled/pending placeholders. Reader semantics still the user's open decision.
- T&C line no longer asserts consent; documents unpublished.
- Player: header "Playlist" + 3-dot, monospaced time, removed placeholder artist line, smaller play circle. Still NOT exact: tick geometry, control circles with light backgrounds, per-layer font weight (Helvetica Neue identified in Figma; embedding licence unchecked - not bundled).
- Fixtures prove render state only, not MediaController runtime integration.

## 2026-11-01 01:45 - Fidelity batch 3
- Player re-laid from measured Figma frame (68% zoom capture / 0.678): dial 296dp thin ticks, orange pointer cluster at top (behaviour vs progress UNVERIFIED), light 58dp control circles, 72dp bottom circles.
- Chip counts raised/small; mini-player has time under title plus large orange time. Reader setup fields shown as two disabled labelled inputs (Step 3 Figma frame not yet located in captures; structure approximate).
- Developer wording removed from reader subtitle.

## 2026-11-01 02:00 - Original onboarding frames recovered (Figma nodes 59-2742 Step 1, 59-2872 Step 2, 59-2916 Step3)
Earlier onboarding was a full-screen redesign; his is a rounded bottom sheet on grey Bg, bold title, monospaced body, orange Next button. Rebuilt to match (positions estimated from 68%-zoom captures).
Deviations kept deliberately: his language list contains placeholder sort labels (only English/Hindi kept); his "Permission1/2" are placeholders (real permission names in his toggle-card layout); Step 3 Gemini fields kept but disabled; his T&C consent sentence replaced because no documents exist; link "Create Google Gemini API" is unlinked text. Monospace font family unidentified (system Monospace used).
- 02:05: Hindi shown but disabled ('not available yet') until real localization exists; Step3 copy no longer repeats the 'free' API claim (pricing unverified).
- 02:05: onboarding vertical offsets (+11dp), bold mono button/permission titles after overlay vs Figma.

## 2026-11-01 02:20 - Home/player rebuilt from 1:1 overlay (crop of Figma frame rescaled to 390x844)
Home: header y~65 with mono "Up to date" pill; grey block with four white circle buttons; BARE scan dial (12 thick rays, orange fading cluster upper-left - exact cluster/alphas estimated) with folder icon; Read Doc. grey card + grey card with two circle buttons (his are brand-style Spotify/YouTube marks - NOT bundled, generic icons stand in); grey inactive chips with mono labels; rows with photo thumbs (not shipped; neutral tiles); mini-player with mono big time and orange colon.
Player: thicker/longer ticks (48 ticks, 6dp), longer centre tick, lighter 62dp control circles, bigger mono time, medium-weight 28sp title. Sleep-timer variants ("App exit in 0:10 S", "Time-up") remain UNBUILT requirements.

## 2026-11-01 02:40 - EXACT Figma Design-panel reads (read-only, no Dev Mode)
Player (390x844, Bg): header x26,y46 344x37 hug; dial group x48,y135 301x301; rays Rectangle 5x42 radius 6 Gray-light (inner r~108.5, outer 150.5), orange ticks at top; time Frame 7 x147,y252 104x68 gap1, "1:01" Geist Mono Regular 35.68, "M" Helvetica Neue 20, 1px Gray-light line 104w, "03:12" Geist Mono 15.51; title Frame 18 x23.5,y489 344x71 gap12: label HN Medium 16, title HN Medium 32 centred; controls x89,y659 205x63 gap 8, three 63 circles (White, r31.5, pad 20/19; centre orange pause); bottom circles 72x72 at x19,y726 and x298,y726, r36, fill Bg 2, pad 24; Queue row x154.5,y757 79x24 gap 6.
Home (36-12141, 390x844): header Frame x26,y46 344x37 hug (title + mono "Up to date" pill); circle block Frame 68 x26,y109 162x162 vertical, pad 12 gap 12, radius 24, fill Gray-light; dial Group 9 x223,y116 147x147; Read Doc. card Frame 70 x26,y287 162x162 radius 24 clip, fill D9D9D9; second card Frame 65 x208,y287 162x162 radius 24 Gray-light pad 12 gap 12; chip row Group 5 x20,y465 475x46 (overflows the 390 frame, scrolls horizontally), chips fill White, radius 10, stroke D3D3D1 1px inside; list Frame 41 x20,y527 351x306 vertical gap 24 field; rows have 1px borders and chevrons, playing variant rows show thumbs; mini-player Frame 70 (song-playing frame) x18,y757 355x78 hug horizontal pad 14/18 radius 14 fill Black.
Fonts: Geist Mono (OFL; licence check before bundling), Helvetica Neue (not bundled, licence unchecked).
Onboarding Step1 sheet Frame 43 x0,y339 390x569 radius 24 pad 20/20/20/142; Next Frame 44 x21,y770 351x48.
Sleep pill Frame 45: 344x272 hug vertical gap 24, three timeline strips + "App exit in 0:10 S x" pill (still unbuilt).
Caveat: chip text/inner paddings and row height not individually read; row pitch approximated from frame (306 hug for 4 rows).
- 02:52: home geometry moved to exact reads (header y46/37, blocks 162 r24 Gray-light, gap 12, dial 147, cards y287, white circles). player fixture now same state as Figma (Malcolm Todd - Earrings, 1:01/03:12 playing). Bot render at 0000c08 showed fixtures differing from Figma state ("Nothing playing", 0:00) - fixed.

## 2026-11-01 03:05 - More exact reads (Design panel, read-only)
- Chip row = Frame 4: white 475x46, r10, 1px D3D3D1 inside stroke, auto-layout horizontal gap 12, pad 6; ONE container, it overflows the 390 frame (Artists clipped in Figma; kept).
- Chips: "All" 65.56x36.95 hug, pad 6.97, r8.72, fill Orangs; "Folders" 108.56x36.95, fill Bg 2 (inactive chips are Bg 2, not white).
- List: Frame 41 x20,y527 351x306; Frame 32 rows vertical gap 6; row Frame 42 = 351x72 hug, pad 10, r10, fill White, stroke D3D3D1 1px inside; thumb+text group 156x50 gap 13 (thumb 50); chevron 24x24 frame rotated 90.
- Mini-player (song-playing frame): title + small "01:01" under it AND big mono "01:01" with orange colon; x18,y757 355x78 pad 14/18 r14 Black.
- NOT resolved: exact Bg 2 hex (panel shows style name only; pixel-sampling of the screenshot was unreliable). #F0F0F0 kept from earlier token record and stays UNVERIFIED.
- Home fixture now the same state as Figma mini-player (01:01 / 03:12).
- 03:06 Geist Mono bundled: OFL 1.1 verified at github.com/vercel/geist-font LICENSE.txt and google/fonts ofl/geistmono/OFL.txt; licence copy in licenses/GeistMono-OFL.txt. Helvetica Neue still NOT bundled (proprietary, unchecked).

## 2026-11-01 03:30 - Bg 2 and sleep pill reads
- Bg 2 colour style definition (Edit color style dialog, opened read-only, not edited): **#E3E3E1**, 100%. Earlier F0F0F0 was wrong. Theme.kt updated. Other styles unchanged.
- Frame 45 (22-10030): 344.13x271.79 hug, vertical, gap 24. Strips 344x45.95 r10 white, stroke D3D3D1 1px inside; strip with overlapping orange "1:01 M" chip is 344.13x61.95 (gap -8). Strip 3 has orange "Time-up" pill on right, no centre cluster. "App exit in 0:10 S x" pill 239.51x45.95 r10 white, stroke D3D3D1.
- ESTIMATES (not read): chip padding/size, tick pitch/height/count, orange cluster position/alpha, font sizes in pills. SleepPill.kt is render-only, no timer behaviour.
- Mini-player small time now zero-padded "01:01" to match the design.
- Inset fixtures (home/player) paint 24dp/48dp translucent bars: inset fixture, not device validation.
- Typography: Helvetica Neue is proprietary and not bundled; Roboto substitutes (title tracking -0.8sp). Not an exact match.

## 2026-11-01 03:46 - Player responsive layout
Per Main: nav-bar overlap in the inset fixture is a layout bug. Player now uses BoxWithConstraints: identical to Figma at 844dp; below that the title/controls/bottom group anchors to the bottom, header stays at top, dial group scales (min 0.5) only to avoid collision. Horizontal axis still assumes 390dp width (not yet responsive). Verified only by inset fixture render, not device.

## 2026-11-01 04:12 - Sleep strip inner reads (Frame 45, strip 2)
- Strip: horizontal auto-layout, pad 6, gap 12, r10, White, 344.13x45.95 hug.
- Time chip (Frame 1): 65.56x33.95 hug, pad 6.97, gap 2.62, r8.72, fill Bg 2. "1:01" Geist Mono Regular 15.51 (38x20); "M" Inter Regular 12.21 (11x15). Note: Inter, not Helvetica.
- Tick frame (Frame 3): 168x23 hug, gap 7; Lines rotated, length 23, stroke D3D3D1 2px center => 25 ticks (168/7+1); layout width of a line is 0, so drawn pitch is 7 (2dp stroke + 5). Orange cluster still estimated.

## 2026-11-01 04:36 - Settings frame (node 47-14503, 390x1508, fill Bg)
Reads (Design panel): content column Frame 81 x22 y41, 351 wide, vertical gap 24: Frame 11 = 44x44 back circle (white, pad ~14/13), Frame 6 = title row 351x37, Frame 80 = cards, gap 6. Cards: white, r16, pad L14 T16 R14 B10, gap 13 inside. Heights: play time 82 (horizontal, gap 13, pad 14/10), Permission 166, Check for updates 221, Visibility collapsed 58, Visibility expanded 441, Read Now 58, Recycle Bin 58.
Content in the design: "07H 27M / Play Time", Permission1/2 with toggles (on/off), Current Version 00.00.100v, grey "Up To Date" + black "Update Availabe" buttons (two states shown), Visibility folder list (Recording, Download, Tunes, Call Recording, Y-music) with Save buttons.
My earlier 7-category Settings was my own proposal, not Figma. Replaced; old Equaliser/Theme/etc. entries kept under a labelled "More (proposed, not in the design)" section so those screens stay reachable. Inner font sizes are estimates. Play-time stat, toggles and update buttons are render-only (no listening tracker, permission wiring or updater exist). Sample text "Permission1/2" replaced with real permission names; "Up To Date" not asserted (no updater).

## 2026-11-01 05:35 - Settings: proposed block removed from the matched screen
Per Main 5:29: no labelled-proposed UI inside the faithful Figma screen. Equaliser/Theme/Download-location/Terms rows removed from SettingsScreen; their routes still exist in AppNav but have no entry point until a non-Figma home for them is decided (open decision). Fixture visuals now follow Figma (black "Update available", second Save enabled-looking); the buttons remain non-interactive (no updater/save logic) - appearance and behaviour are separate.

## 2026-11-01 05:45 - Recycle bin (47-14803) and Read Now (59-2982), both 390x844 fill Bg
Recycle bin reads: same header as Settings (Frame 81 x22 y41 gap 24; back 44 circle). Title row Frame 82 351 Fill x 37 Hug, horizontal, gap 24, "Recycle Bin" bold + "Empty Bin" mono pill right. List Frame 80 y129, 351 x 228 Hug, vertical gap 6. Row 351 x 72, horizontal, pad 10, radius 10, fill White. Left group 292x50, gap 13 (photo thumb ~50 + text "[songs name ]" sans, "2 days left" mono), undo icon 24x24 right.
Read Now (visual read at 68% zoom only, NOT Design-panel exact): two white r16 cards: "API Collection" with Gemini API row (name, "...hello", trash icon) and grey "Add API" button (~166 high); second card empty state "No API added yet" with black "Add API" (~265 high); explanatory note in mono under the cards (reproduced as drawn). Sizes/fonts estimated.
Implementation: BinReadScreens.kt. Real app: Recycle bin has no rows (delete semantics undecided) and Empty Bin is dimmed; Read Now shows only the empty-state card with a disabled Add API (Reader undefined, no key accepted or stored, no AI). Gemini sample row + bottom-sheet variants appear only as fixtures/not built (sheet "Add API Key" and "Custom API" variants not built; their API Name/Key fields would have to stay disabled). Photo thumbs replaced by neutral tiles. Settings Read Now / Recycle Bin rows now navigate to these screens.

Fix 05:57: Settings content width was 346 (22dp both sides); Figma content is 351 wide at x22, so end padding is 17 (390 reference). Horizontal axis still assumes 390dp.

## 2026-11-01 06:10 - Read Now exact reads (Design panel, node 59-2982)
Frame 81: 351 x 692.52 Hug, vertical gap 24, children: Frame 11 (back), Frame 82 (title row), Frame 42 (API card), Frame 47 (empty card), and a TEXT layer (the note) - all children of the same auto-layout, so the note and both cards are in-frame content, not annotation layers. (Whether the note is a designer's to-self remains unknown; runtime shows the real state: empty card only, Add API disabled. The note text is the designer's wording "Now I want to add a line..." and is carried in the fixture/screen as drawn, flagged here.)
Frame 42: 351x168 Hug, White, r16, pad L14 T16 R14 B10, gap 13; Frame 77 title row 105x20 (gap 6); Frame 78 API row 321 Fill x 46 Hug (bottom pad 4); Frame 32 button area 321 x 48 (vertical, gap 6). Frame 47: 351 x 267.52 Hug, same pad/radius. Note: Geist Mono Medium 12, 351 Fill x 80 Hug, line height Auto.
Correction: earlier estimates (cards 166/265, note 9sp, buttons 40) replaced with these. Estimated sizes elsewhere (Settings text, Recycle pill) probably under-read too: re-read next.
Open (tracked): Equaliser/Theme/Ringtone/Backup/Download-location screens have no entry point from the Figma Settings; routes kept, entry point undecided - do not drop, do not invent navigation.

## Sort sheet (node 47-14214) read 6:19
- Sheet Frame 43: 390x569 pad 20/20/20/142 gap 10 radius 24, fill White. Content column 351 gap 6; row frames 351x72 White r10 pad10 (same as Recycle rows) - hierarchy overlaps visually, only partly read.
- Visible: title "Audio Sort" bold ~22, options Newest(orange, sort icon right)/Most Played/A to Z/Artist/Long Duration/Sort Duration in Geist Mono ~12, pitch ~39 (estimate). Previous labels/Done button were NOT from Figma; replaced.
- Underlying screen is "Playlist" Home with orange "Update available" pill (Mono) - separate Home variant, not yet built.
- Selection visual only, not wired to list order.

## Download playlist flow (Figma 59-888/59-1056/59-1147/Download Detail 59-1730 neighbour) read 6:32
- Existing Downloads screen (All/Pending/Downloaded tabs + link stub) was MY proposal and did not match. Replaced.
- Figma "Download playlist page": Frame 81 x22 y41 351 gap 24; back 44x44 (White r22); title row 351x37; chips row 351x63 gap 12 (black "Spotify" pill with mono label, round YouTube chip); input row 344x48 gap 8 (field "Add playlist link..." + download button).
- Other frames: add-link (link typed, "www.youtube/playlist"), loading ("Loading Playlist / found 10 songs"), show all songs ("+ add all Songs" bar + song rows), downloading ("Downloading started" toast, X per row), "Download add in the home page" (Home with orange ring on download tile).
- Figma title typo "Downlaod Playlist": built as "Download Playlist" - flagged to Main.
- Spotify/YouTube as sources implies a download source decision (still open; legal/ToS). Real app: no network, button disabled. Chips are not functional selectors.
- "Downloads" list screen (All 20 / Pending 02 / Downloaded, Pause, rows with "Playlist Name") seen in frame 59-1730 neighbour: NOT yet built or measured.

- Main 6:44: fixtures keep source typo "Downlaod Playlist" (recorded as source typo), runtime says "Download Playlist". YouTube chip asset missing = not matched (blank circle). Sort/download controls render-only; source/ToS question stays open.

## Search frames (47-13151 Search, 47-13667 past records, 47-13936 recommendations) read 6:55
- Old Search was my proposal (back arrow, leading icon). Figma: no back button; header "Search..." + "Up to date" pill; field + orange search button; rows with photo thumb/title/mono subtitle; past records = X per row + "Remove all"; recommendations (query "Hello") = chevrons. Android keyboard drawn in the frames (system UI, not built).
- Rebuilt from 68% estimates (not Design-panel reads). Past records fixture-only (no history stored). Photo thumbs neutral tiles.
## Downloads list ("Download Detail", 59-2079)
- "Downloads" + "Pause all" mono pill; chips All 20 (orange)/Pending 02/Downloaded 06/...; rows with per-state icon (error !, progress ring, check, X). Seen, estimated row 72 gap 6 - not yet built.
- Download Detail built 7:17 as DownloadListFixture (fixture only, no route: no download engine, source/ToS open). Estimated geometry; state icons approximated (Material check/close, indicator ring); photos not shipped.
- Plain Search frame 47-13151 read 7:38 (fresh lease): empty body (field + orange button + keyboard). Real Search now shows no rows until typing. Past-records thumbs in Figma are photos (not shipped).
- 7:38 Equaliser/Themes frames: not located. Layers list visible top-level frames contain none; Settings frame (47-14503) has no EQ/Theme entries. Treated as NOT in Figma until a full layer survey proves otherwise; EQ/Theme screens in the app remain my proposals, unreachable from matched screens. Lease released.
- 7:50 Full canvas frame inventory done (no Equaliser/Themes labels found; labels read at 15%, some truncated; not absolute proof). Extra Figma frames to compare: Add to playlist x3, Speed sheet, Delete confirm, Lyrics x2, Queue. Home update-available pill built as render-only fixture (home_update_fixture); sync/downloading toasts and download progress ring NOT built (geometry unread).
## Player sub-frames (read 8:11, 50% canvas view; NOT Design-panel reads)
- Figma has Add to playlist (+ New playlist dialog), Speed (0.5/0.75x/1.0 (Default) checked orange/1.25x/1.5x/2.0x), Delete song confirm ("thi song will be move to "Recently delete" and will be deleted after 30 days." + "Deleat" red outline), Lyrics (empty: "No lyrics" + search/+ buttons; with lines, one orange), Queue (drag handle, photo, title, state glyph: check / playing / chevron). None existed in the app.
- Built as FIXTURES ONLY (PlayerSheetFixtures.kt), no wiring: no playlist store, speed control, delete/recycle semantics (open), lyrics source, queue editing. Source typos kept in fixture. Third-party sample lyrics NOT reproduced (placeholder lines). Delete dialog mark, lyrics leaf and photos are not shipped. The three-dots menu frame ("Song Pa...") not yet read.
## Player menu + focus/device frames (read 8:36, 50-103% canvas view)
- "Song Page - menu": items Sleep Time / Add to playlist / Share / Speed / Delete / Equaliser (drawn GREYED OUT = disabled in the design) / Lyrics. So Equaliser DOES have a (disabled) entry point in Figma; no Themes entry here. Built as fixture `Menu` (glyphs not matched, neutral squares).
- "Song focus mode": bottom-right button becomes a black X with a pill above it holding volume-off and moon buttons (fixture FocusOpen). "Song Focus connected device": headset button turns black, pill above with bluetooth / phone / speaker buttons (fixture DeviceOpen). Icon choices approximated with Material icons.
- Figma focus-mode closed glyph is a circular face-like icon, not Material SelfImprovement: still unmatched.
## Home "Download add in the home page" (59-1730, read 9:05 at 68-176%)
- Differences from our Home: Download button has an orange arc (~12 o'clock clockwise ~100deg, ~3dp) = fixture `downloadRingFixture`; sync ring centre icon is a folder-with-sync-arrows (ours: plain folder); source tile shows Spotify + YouTube outline marks (brand marks not shipped, placeholders kept); Read Doc button glyph is a captions+sparkle icon (ours: videocam stand-in). "Downloading started" black-outlined toast sits BELOW the frame edge in the canvas (outside the 390x844 frame), so not built into Home. "240 New Songs added" toast not yet located.
## Player overlays wired (9:20)
- Three-dots opens the Figma menu; Equaliser disabled (no EQ exists); other entries currently only close the menu (their sheets exist as fixtures, not wired: Speed/Add-to-playlist/Delete/Lyrics need real behaviour first). Focus button and headset button open the Figma popups; X/headset closes; scrim tap closes. Popup buttons (volume-off, moon, bluetooth, phone, speaker) are VISUAL ONLY: no device list, audio-route or focus capability implemented. Implemented = compiled + CI render; not executed on a device.
## Search exact Design-panel reads (10:17-10:19, read-only, layers panel selection)
- Header Frame 6: X26 Y46 W344 H37. Input row: X26 Y109 W344 H48 gap 8. Field: W288 fill, H48, pad L12/T14/R56/B14, radius 10, fill EAEAE8 (= Bg), placeholder Helvetica Neue Regular 18 / line 20 at (12,14). Button: 48x48, radius 10, Orangs.
- Past-records list Frame 71: X26 Y173 W344 H279, vertical gap 4. Row (Frame 43..): W344 H72 hug, pad 10, radius 10, fill White; content Frame 51 292x50 gap 13. "Remove all" frame: 344x51, vertical pad 16.
- Applied to SearchScreen: row 48/radius 10/18sp placeholder, rows 72 white pad 10 gap 4, list start 173, Remove-all 51. NOT read: field stroke (1dp D3D3D1 inferred from render, not a read), row title/subtitle font sizes (still 14/10 estimates), thumb radius, X icon size.
- Thumb-to-text gap 10 (Frame 51), action icon frame 24x24 (applied). Text font sizes of rows still unread.

## Download Detail exact Design-panel reads (59-2079)
Frame 81 at (22,41), 351 wide, hug, vertical gap 24. Back button 44x44 (padding 13.97/13.27, white fill). Header 344x37 hug. Chip group 475x46 (scrolls past frame edge; "more" chip still unread). Row list 351x306 hug, gap 6 => four 72px rows. Figma shows exactly 4 rows: error, progress, check, X (we had 6; fixed to 4). Section gap 24 applied (was 12).
Still unread: chip radius/padding/fonts, row text sizes, state-icon glyph sizes, Pause all pill metrics, back button radius. Photos not shipped.

## Download Detail exact reads, part 2 (59-2079)
Title "Downloads": Helvetica Neue Bold 30 (shared FigmaPage default stays 28 for other screens; Download Detail overrides to 30). "Pause all" pill: 111.95x36.95 hug, padding 6.97, radius 8.72, fill Bg 2 (#E3E3E1), auto-layout. Chip row Frame 4: 475x46, gap 12, padding 6, radius 10 (its white fill is not visible in the render, not applied). Chip: 65.56x36.95 hug, padding 6.97, radius 8.72, inner gap 2.62 (label to superscript), selected fill Orangs. Unselected chips assumed Bg 2 like the pill (not individually read).
Still unread: chip/pill text sizes, "more" chip, row text sizes, state-icon sizes, back button radius.

## Download Detail exact reads, part 3 (59-2079)
Row: 351x72, padding 10, radius 10, white. Left group 292x50: thumb 50, gap 10, text frame 153x43 vertical gap 4. Title Helvetica Neue Regular 18 (h21). Subtitle Geist Mono Medium 14 (h18, 110 wide). Status icon slot 32x32 (clip), glyph group 26.67 with 2px black round stroke (error "!" row read; check/progress/X glyph sizes not read individually). Applied: title 18 Regular, subtitle 14 Medium mono, gap 10/4, slot 32, error ring 26.67/2.
Still unread: chip label and superscript sizes, back chevron glyph, check/progress/X glyph sizes, Search row text sizes. Back icon is a chevron in Figma (ours arrow).

## Search row text (47-13667) - partly measured
Measured from hug boxes in the Design panel overlay: row title text box 93-113 x 21 hug (Helvetica Neue 18, same as Download Detail), placeholder 239x20, "Remove all" 344 fill x 19 hug.
INFERRED, not read from the font field: "Remove all" 16 (19px hug), subtitle mono 12 (visible width ~57px for "10 songs" = 7.2/char), header title 30 (header hug height 37 equals Download Detail's 30pt title). Applied these; font fields not individually opened.
Figma Search frames also contain an Android keyboard instance and "File or folder name" subtitle on row 1 (we render no keyboard; system IME at runtime).

## Download Detail part 4 (Design-panel reads, 59-2079, 11:50-11:52 IST)
- Back: vector chevron, 12x6 rotated -90 (6 wide x 12 tall), stroke 2, color token "Gray" (hex NOT read; 0xFF6B6B6B is an INFERENCE). Applied in FigmaPage for all screens (only read on this frame).
- Chip: auto-layout H, padding 6.97, radius 8.72, gap 2.62, Bg 2. Label Geist Mono Regular 18 (76x23 hug for "Pending"). Superscript Inter Regular 12.21 (16x15), top-aligned. Chip 94.62 wide. Superscript color not read (we reuse label color).
- Check: 24x24 Black filled vector in the 32 slot (inner check size not read).
- X: frame 24x24, vector 12x12 at (6,6), stroke Black 2 round, drawn with Canvas.
- Progress glyph size still unread. Roboto stands in for Helvetica Neue and Inter.

- Correction (Main, 12:24): chevron back is applied ONLY on Download Detail (chevronBack=true), where read. Other screens keep the earlier arrow, unverified against their Figma frames. Chip-row horizontalScroll is a fixture/runtime adaptation of Figma overflow (source shows clipping only; scrolling is not source-grounded).

## Download Detail part 5 (reads 12:41-12:43 IST)
- "Pause all": Geist Mono 18, hug 98x23 (read). Applied (was 13). Chip label and superscript line heights set to 23 / 15 to match read hug heights (chip 36.95).
- Row: Fill "White" (opacity not read), stroke D9D9D9 width 1 Inside (read). Composite fill SAMPLED from the 68% reference capture at F0F0F0 over Bg EAEAE8: that hex is a sample, not a panel read. Back circle also samples F0F0F0 (applied on Download Detail only).
- Not read yet: progress glyph (faint dotted track + two-bar pause in Figma), chip-row backdrop band, cause of the ~3-4dp vertical offset (line heights are the first suspect).

## Download Detail part 6 (reads 13:00 IST)
- Group 5 (chip row band): 475x46 at x0, corner radius 10, fill White (opacity unread; same F0F0F0 sample used). Chips centered vertically (36.95 in 46). Band runs past the frame edge and is clipped; ours is clipped at content width 351 (small difference). Left inset ~5 is from the capture, not read.
- Progress slot: 32x32 frame, inner Group 26.67x26.67 at (2.67,2.67), stroke 2 round, pause vector in the middle. Pause bar size/gap (2x8, gap 3) INFERRED. Figma track looks faint/dotted; ours is a plain faint ring.

## Search screen reads (13:28 IST, node 47-13151)
- Title "Search...": Helvetica Neue Bold 30, 126x37 hug, line height auto (was inferred, now READ).
- Search field: 288 wide (Fill) x 48 hug, auto layout, padding L12 T14 R56 B14, radius 10, fill EAEAE8, stroke token "Bg 2" (E3E3E1) 1px Outside. Placeholder text: Helvetica Neue Regular 18, line height 20, 239 hug, color token text/text-tertiary (hex NOT read). Applied: fill and stroke E3E3E1 (previous D3D3D1 was wrong). Stroke drawn inside, not outside (small adaptation).
- Search screen frame is 390x798 content above a 390x244 Android keyboard component (Figma library). Ours uses the system IME, not matched.
- Still unread: "Up to date" chip numbers on Search, thumb radius, Remove all font.

## Search chip (read 13:57 IST)
- "Up to date" on Search: Frame 2 auto layout, 121x36.95 hug, padding 6.97, gap 2.62, radius 8.72, fill token Bg 2 (E3E3E1). Text Geist Mono Regular 18, 108x23. Applied (was inferred 14sp/GrayLight).
- Search past-records frame (thumb radius, Remove all font) still unread.

## Search content width (14:23 IST)
- Figma shows the title/field rows as 344 wide (selection badge 344x48). In the capture the content spans x=26.5..370dp, so right inset is about 20, not 26. Ours was symmetric 26 (338 wide), which caused the chip to sit ~6dp left. Changed Search to start 26 / end 20. Left/right insets are DERIVED from the capture, not exact reads. Other screens untouched, unverified.
- Chip width (121) is consistent with Geist Mono 18 x 10 chars + 2x6.97 padding, so the chip itself was not the cause.

## Mono text width check (14:49 IST) - UNRESOLVED
- Bundled geist_mono.ttf is a variable font (fvar present), unitsPerEm 1000, advance 600 (=10.8dp at 18sp). Expected chip widths: "Up to date" 121.4, "Pause all" 111.
- Measured in CI renders (pixel scan of docs/screenshots): Search chip about 130, Download "Pause all" chip about 119. About 7-8dp wider than expected in both. Cause unknown (candidates: Robolectric text metrics, variable-font instance, rounding). Not fixed. Mono text widths are unverified vs Figma.

## Search past-records reads (14:50 IST, node 47-13667)
- Rows (Frame 43/44/45): 344 Fill x 72 hug, auto layout padding 10, radius 10, fill White (opacity unread). Content 322x50; text column 292 Fill x 50. Matches our row geometry (72, pad 10, radius 10).
- "Remove all" (Frame 72): 344 Fill x 51 hug, padding V16 H0, gap 10, NO fill, NO stroke. Matches our 51dp plain text. Font size (16 in ours) still not read.
- Row X: Vector with 2px Black stroke (same as Download Detail X). Ours uses Material Close icon: NOT yet replaced (non-match).
- Thumb radius: not read (panel selection got confused). Still inferred 8.
- Row stack gap between rows not read.
- 15:02 Applied: past-records X now 2px round Black Canvas stroke (12dp glyph in 24dp box; glyph size ASSUMED from Download Detail).
- 15:17 Hypothesis test (Main): theme-level ProvideTextStyle letterSpacing 0.sp to test whether M3 default letterSpacing (0.5sp) explains mono width delta (+0.5*chars ~ 5dp for 10 chars). Font sizes unchanged. Result pending CI.
- 15:47 RESULT (CI green 626dc64): letterSpacing 0 reduced mono chip widths: Search chip ~130->124 (Figma 121), Pause-all ~119->113 (Figma 111). M3 default letterSpacing explained most of the delta; residual ~2-3dp unexplained (pixel-scan of fill, anti-aliasing/padding not isolated). Still not exact.

## Past-records row interior reads (15:58 IST, node 47-13667)
- Thumb Frame 50: 50x50, radius 10, Image fill (photo asset not shipped: non-match), padding 16/16 in its own frame (unapplied, inner).
- Row gap thumb->text 10 (Frame 51 gap 10). Text column: hug 160x43, vertical, gap 4, padding 0. Applied: thumb radius 10 (was 8 inferred), column gap 4.
- Still unread: title/sub font sizes (ours 18 / Geist Mono 12, inferred), Remove-all font size, search magnifier glyph, row stack gap (ours 4, inferred).

## Past-records row reads, part 2 (16:27 IST, node 47-13667)
- Row Frame 43: fill White, stroke D9D9D9 100% 1px Inside, radius 10, no effects. Applied (1dp border; our border sits inside via padding after border = Inside).
- Row title: Helvetica Neue Regular 18, letter spacing 0%, line height Auto, 113x21 hug, fill Black. Confirms size 18 and letterSpacing 0 (for this text).
- X: Frame 24x24, clip content, Vector inside (vector size still not read directly; 12 assumed).
- Subtitle font/size NOT read (panel read failed; mono 12 still inferred). Remove-all font and magnifier glyph unread.
- Why rows looked greyer in the capture: stroke D9D9D9 plus canvas scaling; not a different fill.

## Past-records subtitle (16:43 IST) - DERIVED, not a panel read
- Figma text column hug width = 160 and "File or folder name" (19 chars) is the widest line; Geist Mono advance 0.6em => 160/(19*0.6) = 14.0. So subtitle size 14 (was inferred 12). Applied, marked derived.
- Overlay (CI e.g. a44c260): row fill still looks greyer in Figma than our White (fill opacity unread, stroke D9D9D9 applied but faint); title/subtitle spacing in ours is looser (line-height Auto vs Roboto metrics). Not changed.

## Row fill sampled (16:58 IST)
- Figma panel says row fill = style "White", but the rendered Figma capture samples F0F0F0 in row interiors (same value as the Download Detail chip band F0F0F0). So the "White" style likely is not FFFFFF (hex not read from the styles panel). SAMPLED, not read. Applied F0F0F0 to the Search past-records rows only. NOT applied globally: other screens that use "White" (PureWhite in code) need their own check.

## "White" style hex READ (17:09 IST)
- Figma Edit color style "White" (view only, closed without edits): F0F0F0, 100%. Reconciles the 16:58 sampled row fill: Search past-records row F0F0F0 is now source-grounded (row fill = style White).
- Theme.kt has `PureWhite = FFFFFF // "White"`: token mismatch with Figma. NOT changed globally yet. PureWhite is used in ~14 files; each use must be checked as (a) Figma style "White" -> F0F0F0 or (b) literal white (e.g. glyph on orange, keyboard) -> keep. Inventory: Common 6, SleepPill 4, Settings 4, BinRead 5, Downloads 3, DownloadList 2, Player 3, PlayerSheetFixtures 2, Themes 2, Backup/Eq/Onboarding/Ringtone/Search 1 each, Theme.kt 3.

## FigmaWhite token applied (17:21 IST) - per-use, source-grounded
- Added FigmaWhite = F0F0F0 (style read). PureWhite stays literal FFFFFF.
- Switched ONLY: Recycle bin rows (BinReadScreens:82, Figma "row ... White"), Read Now cards (109, 124; Frame 42/47 "White"), Home list row (Common:112; Home row "fill White"). 
- Not switched (no per-use Figma evidence yet): IconTile (Common:67), Settings, Sheets, Themes, Player, etc. Literal white uses (glyph on dark/orange) stay PureWhite.
- Row-only Search change is now grounded. Compiled change, CI pending; no overlay yet for Recycle/Read Now/Home.
- Recycle bin (47-14803) READ 17:49: title 'Recycle Bin' Helvetica Neue Bold 30, 169x37 hug, ls 0%, Black style; row title Helvetica Neue Regular 18, 113x21 hug; Frame 81 x22 y41 w351 gap24. Subtitle font still unread.
- APPLIED 17:50: Recycle title 30 Bold, chevron back (Figma shows chevron; glyph hex inferred as in Download Detail), row title 18, subtitle 14 (derived). Read Now sizes still unread, unchanged.
- APPLIED 18:06: Recycle rows get 1px D9D9D9 stroke (read earlier on other frames; Recycle-frame stroke itself visible in ref, hex assumed same, not panel-read on this frame). 6% width diff is an estimate, not measured.
- Read Now (59-2982) READ 18:13 (view-only): "API Collection" Helvetica Neue Medium 16 Black (105x20 hug); "...hello" Helvetica Neue Regular 14 Gray (42x17); "Gemini API" Geist Mono Medium Black (size not confirmed); "No API added yet" Helvetica Neue Regular 14 centered Black (275x17); note Geist Mono Medium 12 Gray 351x80 hug; Add API button 321x48 r10 pad 12/12 gap10 fill Black, text White style. Top card (has API) button is GREY, bottom card (empty) button is DARK: dark = the enabled-looking one. Figma also has frames 'Read Now - Add Geminu API' (typo) and 'Read Now - Add Custom API' (sheets), not implemented.
- APPLIED 18:15: those type values. Dark Add API now drawn at full opacity (Figma look) but remains NON-FUNCTIONAL (Reader undefined, no key stored). Visual says enabled, behaviour is inert: flagged to Main as a decision.
- 18:17 (Main direction): shipped Read Now must not show an inert enabled-looking action. ReadNowScreen(designComparison=false) default: Add API at 50% alpha, label "Add API (unavailable)", disabled. designComparison=true (screenshot fixture read_now_fixture only) draws the Figma dark button at full opacity for measuring. Added read_now_fixture_shipped. Prototype wiring of Figma not verified.
- 18:24 CORRECTION (Main): the "design fixture" (fixtureApiName=Gemini API, '...hello', troubleshooting note) is DESIGN-COMPARISON ONLY. Shipped state = read_now_empty: no saved API, Add API unavailable, note replaced by an honest 'not available yet' line. The Figma note text (delete and re-add API to fix the feature) renders only with designComparison=true. Removed read_now_fixture_shipped.
- PROVENANCE CORRECTION: row stroke D9D9D9 1px Inside was panel-read on Download Detail / Search rows, NOT on the Recycle frame. On Recycle it is ASSUMED from those frames (border visible in the reference image); batch10 wording 'known read' was too strong for this frame.
- Read Now READ 18:22: title Helvetica Neue Bold 30 (148x37 hug); 'Gemini API' Geist Mono Medium 16 Black (96x21); Add API label Geist Mono Medium 16, line height 24 (68x24 hug), Gray when disabled; trash is an outlined vector 18x20, stroke Gray 1.5 Round, no fill. APPLIED 18:25: title 30, mono name 16, button label 16 Medium, outlined trash (Material Outlined.Delete = approximation), chevron back (hex inferred). Unavailable copy shortened per Main: 'Read Now is not available yet. No API key is stored for this feature.' (earlier 'nothing sent anywhere' removed: not established).
- 18:33 Core: Search (shipped path) now filters real MediaStore songs by title/artist and tap plays via PlayerManager; Folders screen groups MediaStore RELATIVE_PATH (API 29+ only; empty state otherwise). Compiled by CI only, NOT runtime-tested. Home Folders/Playlist chips still DemoData (to fix). Seek is not wired to any UI control (Figma player shows time only; no seek control read). No file deletion/bin mutation added.
- Emulator CI allowance: cannot be checked without billing API access. BLOCKER stated, no minutes invented.
- 18:34 Folder-row tap = immediate play of the folder is MY ASSUMPTION, not grounded in Figma (no folder-detail frame found in my reads; DECISIONS lists none) or the brief. Marked ungrounded/provisional; replace if a folder-open flow is found. RELATIVE_PATH is guarded by SDK_INT>=29 (hasRel); below that the projection omits it, folders list is empty with a message (query does not fail). minSdk=26, so API 26-28 devices get no folder grouping (fallback would need the deprecated DATA column; not implemented).
- 18:40 Home READ (36-12141, view-only): left block Frame 68 = 162x162 hug, vertical autolayout pad 12 gap 12, radius 24, fill Gray-light. Search circle (Frame 12) = 63x63, radius 31.5, fill style "White" (=F0F0F0 per earlier style read), NOT literal FFFFFF. APPLIED to circleBg (all Home circles). Sort/Settings/Download/Lyrics/Video circles NOT individually read: ASSUMED same style. Base frame has no mini-player (song-playing is separate frame "Home page - song playing"). Line ~215 white background and tile glyphs still unread.
- 18:52 Shipped Home previously always drew the mini-player with a placeholder title "Song name in a line..." even with no track (departure from Figma base frame). Now drawn only when a track is loaded. New fixture home_base_fixture.png = base state; home.png = song-playing state (fixture title from Figma sample).
- 19:00 Shipped Home previously showed Figma sample rows (Love songs/Recording...) with a hard-coded "playing" equaliser on row 1 when the library was empty. Fixed: sample rows only when fixture != null (design render); shipped shows real songs/folders or empty-state text; equaliser only when the row title equals the playing track. Figma base frame (screenshot read 18:23) shows chevrons on all rows; the equaliser indicator in the playing frame is NOT verified, so fixtures no longer draw it.
- 19:05 Home "Up to date" pill: no update check exists, so shipped Home shows "Not checked" at 50% alpha; design fixtures keep Figma's "Up to date"/"Update available". Intended meaning in Figma (app version vs latest) is not confirmed. Added HomeStateTest (Robolectric semantic assertions: shipped empty/denied-permission state, base fixture has no equaliser/mini-player, loaded-track fixture shows mini-player). Not a device test.
- 19:10 Permission denial recovery (code-written, compiled by CI only, NOT run on a device): Settings Permission switches (shipped) now display the REAL OS grant state (audio, notifications) and refresh on ON_RESUME; they are display-only and tapping the row opens this app's system settings page (ACTION_APPLICATION_DETAILS_SETTINGS). They do not change OS permissions. Fixtures keep Figma sample values. Home and Folders now distinguish "permission off" (tap opens system settings) from "granted but no songs/folders". Home reloads the library on ON_RESUME. Settings row labels got an added 'Tap to open system settings' hint = departure from Figma copy, shipped only. Notification denial has no in-app copy beyond the Settings row. Settings Figma permission-row semantics (actual toggle behavior) were never read in prototype.
- 19:15 PlaylistStore added (app-private JSON file, song ids only, create/add/remove/delete entry; never deletes audio files) + Robolectric round-trip test. NOT yet wired to any UI (Home Playlist chip says 'No playlists yet', player 'add to playlist' sheet is still a fixture). Room not used: avoids KSP/kapt changes that cannot be validated without local gradle.
- 19:55 WIRED (code + Robolectric test, not run on device): Player menu 'Add to playlist' (shipped path only; fixtures unaffected) opens AddToPlaylistSheet (list playlists / New playlist / Create) backed by PlaylistStore with the current MediaStore id (PlayerUiState.mediaId). Home Playlist chip lists stored playlists -> PlaylistDetail resolves ids against MediaStore and plays. Layout of this sheet is an ADAPTATION (colours borrowed from Figma sheet, geometry not measured). Known limit: playlist name is used as a nav route arg, names containing '/' break the route (to fix with encoding). Settings Visibility in shipped lists real MediaStore folders (read-only); both Save buttons disabled (no hide/show logic). Notification hint reworded to 'Notification permission. Tap to open system settings' (no claim that session controls need it; whether Media3 notification needs it on 33+ was not verified here).
- 20:20 More shipped-state fixture leaks removed: Home chip counts (were Figma samples 20/02/06) now real (songs / folders / stored playlists, zero-padded; fixture keeps samples). Read Doc. tile, Lyrics and Video tiles are 50% alpha + disabled semantics + '(unavailable)' content descriptions in shipped, plain no-op click removed from Read Doc. block; fixtures unchanged. Settings Visibility: shipped draws no Save buttons (no logic), copy distinguishes permission-off vs no folders. Read Doc. glyph is still a video icon (Figma asset not matched); Lyrics/Video tiles stand in for Figma's Spotify/YouTube marks (assets absent). Tests added: chip counts, unavailable tiles, playlist detail empty state. Playlist chip -> detail NAVIGATION and player-menu entry are still not covered by tests.
- 20:32 READ (view-only, node 27-10600 'Add to playlist - done', 390x844): dimmed player behind a centred light card: orange badge graphic (asset not shipped), text 'Add to the [playlist name]', grey 'Back' button. APPLIED to shipped sheet after add/create (name filled in; Figma wording kept; card geometry/fonts NOT measured). Whether Figma wording means 'Added to' is unknown. 'Home page - song playing swipe to pause' still UNREAD: mini-player swipe not built. Playlist rename/delete/remove-song: no frame seen in a partial layers scan; left unbuilt and UNRESOLVED (not rejected).
- 20:47 READ (view-only, node 47-14368 'Home page - song playing swipe to pause', also visible in 'song playing' neighbours): rows 1-4 have photos (not shipped); row 1 'Love songs' has an ORANGE indicator glyph (equaliser-like) in the playing frames, chevrons elsewhere; base frame has chevrons only. Mini-player is shown mid-swipe: dark bar shifted left, with an orange panel labelled 'Pause' (large mono text) entering from the right edge beside 'Song name in a lin... 01:01'. Only a still frame: swipe direction, threshold, animation, and whether release pauses are NOT known. NOT BUILT (no behaviour invented). Fixture row-1 indicator restored for playing-state fixtures only.
- 20:55 Added NavigationEntryTest (Robolectric): Home Playlist chip row click calls onOpenPlaylist(name); Player menu -> Add to playlist opens the shipped sheet (no-track message) and fixture path does not. These test callbacks/overlays, NOT NavHost routing or a device. AppNav route wiring for playlist detail remains verified by code read only.
- 21:25 Emulator smoke (workflow_dispatch only, one-shot, 25 min cap, standard ubuntu-latest 2-core = $0.006/min per docs.github.com/en/billing/reference/actions-minute-multipliers; KVM on 2 vCPU per github.blog changelog 2024-04-02). Allowance read 21:17 via signed-in GitHub billing page: Actions billable $0, compute $2.83/$12.00 included (account-wide), Actions budget $0 'usage blocked'. Script .github/ci/smoke.sh drives onboarding via uiautomator, taps the in-app permission toggle and system Allow (falls back to pm grant and SAYS SO), plays a synthetic tone via Home list, checks media_session state and crashes. Report-only; it can be wrong on UI coordinates. Not a user-data run; screenshots/logs are CI artifacts only, not committed.

## Emulator smoke finding (run 41325531018, API 34 emulator, CI only; not a physical device)
- logcat: FATAL EXCEPTION main, com.abhi.musicapp, IllegalArgumentException "Service not registered: ...MediaControllerImplBase$SessionServiceConnection" via ContextImpl.unbindService from MediaControllerImplBase.release.
- Code-read cause (HYPOTHESIS until a re-run confirms): PlayerManager (process-wide object) built the MediaController with the Activity context from AppNav (LocalContext). The service connection is then tied to that Activity; Android force-unbinds it on Activity destroy and Media3's later release unbinds again. Same trace family as androidx/media issue 239 (reported with Activity-bound controllers). Fix: bind with applicationContext. Regression test only guards the context choice, not Media3 binding.
- Not established: crash time relative to the first Next tap. Harness now timestamps steps and prints pid/focus after taps plus 50 logcat lines before the FATAL.

## Onboarding Reader step (shipped vs fixture)
- Shipped: title "Reader (unavailable)", copy says Reader is not available and nothing can be set up, fields "API Name" / "API Key" disabled, no link, no Figma sample hint. Fixture (figmaFixture=true, screenshot onboarding_reader) keeps the Figma original incl. "API Key (....hmwg)". No real key is stored, requested or exposed anywhere.
- Media-key pause/resume in the smoke is service validation only, not UI proof.

## 2026-11-02 17:06 IST - Smoke runs 5-7 (emulator API 34, synthetic tone, standard Linux)
- Run 5 (ec363e9, run 41434916226): green job; tapping a song opens the player screen directly. First in-app "Pause" tap was made and the UI then showed "Play", but the session state after the UI tap was not captured (script mis-sequenced). UI pause is therefore NOT yet proven by session state.
- Run 6 (27d15fc, 41436333255) and run 7 (65e47cc, 41437262136): INCOMPLETE. Home said "No songs found on this device"; smoke_tone not listed, so no playback. Run 7 also tapped in-app "Scan device" after an adb re-scan: still no songs. FATAL count 0 in both.
- Unknown cause: either the adb scan_file did not index the tone on those emulators (harness) or the app's library load/Scan device does not pick it up (app). Not distinguished; needs a MediaStore query dump in the next smoke. Runs 4 and 5 listed the tone with the same app code.
- Stopped dispatching after 7 runs. Nothing here proves UI pause, device, background or real-music behaviour.

## 2026-11-02 17:15 IST - Diagnostic smoke run 8 (2f4fc76, run 41438406283): cause of "No songs found" grounded
- At 11:41:14 the harness `adb push` of the tone FAILED: "remote couldn't create file: Operation not permitted". The emulator's external storage was only mounted at 11:41:58 (MediaProvider "Scanned external_primary due to REASON_MOUNTED"). So the file never existed.
- MediaStore content query returned exit 0 with 0 audio rows at pre-install, post-allow, home-loaded and after-relaunch. Query succeeded, so true absence, not a query failure. App permission was granted via the real dialog before post-allow. The app's empty list was correct for an empty MediaStore.
- Conclusion: runs 6, 7, 8 were harness-invalid (storage not writable at push time), not an app library bug. Runs 6/7 also logged a push failure that the old script only printed, never gated on. The in-app "Scan device" no-op is a separate, confirmed functional gap.
- Fix (harness only): retry the push up to 30 times (4 s apart) until storage is writable. Not yet re-run.

## 2026-11-02 17:31 IST - Smoke run 9 (a92865a, run 41440369031): UI pause/play + rescan, emulator API 34, synthetic tone
- Guards worked: tone push ok on attempt 1; indexed in MediaStore before install (row: smoke_tone.wav, Music/, volume external_primary; is_music/duration NULL until scanned, 1 / 90000 by Home load). Permission granted through the real dialog.
- Own-session state (dumpsys media_session, owner com.abhi.musicapp): PLAYING pos0 -> PLAYING pos6240 -> after IN-APP Pause tap PAUSED pos16295 (UI then shows "Play") -> after IN-APP Play tap PLAYING pos19384. Media keys also PAUSED/PLAYING. FATAL 0. This is the UI pause/resume proof (emulator only).
- Rescan: Home showed "All 01" with smoke_tone; a second file (rescan_tone.wav) was pushed and indexed while the app stayed on Home (MediaStore rows=2); after tapping Scan device Home showed "All 02". My smoke's text check for the title "rescan_tone" printed FAIL because the lazy list's off-screen row is not in the UI dump, so the check itself is flawed; the count change 01 -> 02 is the evidence. Not a pixel/screenshot proof.
- Notifications: the app posted 2 notifications (count only; content not inspected).
- Not proven: physical device, background playback, real music files, notification content, seek, swipe, playlist rename/delete. Artifact smoke-out (808 KB, screenshots) is not retrievable through the browser download route.

## 2026-11-02 21:00 IST - Narrow phones (real-device feedback)
Device screenshots (719px wide, 2.0 density = about 360dp) showed the Player title and menu icon clipped on the right and Home widgets overlapping. Cause: screens use absolute positions on the 390dp Figma frame, wider than his phone. Fix: FitDesignWidth shrinks the whole design uniformly (dp and sp) when the window is narrower than 390dp; wider windows unchanged. No layout or design change. Added narrow360 fixture renders. Not yet verified on the phone; font-scale above 1.0 and very small windows untested. Audio playback on the phone is confirmed by his screenshot (0:09 elapsed, pause button shown), but not background playback or notification.

## 2026-11-02 21:10 IST - Batched repair after real-phone feedback
- Player title: ellipsis instead of hard clip. Source label: shipped state shows "Local music" (true for the library list) instead of the Figma placeholder "[Playlist/Source]"; fixtures keep the design text.
- Mini-player: 8dp gap between title and big time. Not shown to him yet.
- Settings > About card (his explicit addition): three link rows, all open https://abhicreative.world (his portfolio) until he supplies real pages. Labels say "portfolio page for now". No policy text was written; no compliance claim; Play Store / App Store required pages not yet verified.
- Not built: Sleep timer behaviour (semantics unanswered), in-app update check (needs a public version file or credential decision), bottom navigation (his meaning unconfirmed).
- Added narrow360 renders for Settings and Player at font scale 1.3.
- 21:30 Signing: cand-0.1.0 debug APK was signed with a per-run throwaway key, so a later APK will NOT install over it ("App not installed"); he must uninstall once. From 0.1.1 a fixed debug keystore (app/debug.keystore, standard android/android debug credentials, private repo, debug builds only) is used so future builds update in place. versionName 0.1.1, versionCode 2; Settings shows the real installed version.

## 2026-11-03 03:00 IST - Separate test app (his "do it as you see fit")
cand-0.1.0 cannot be updated (different signing key; original key not recoverable). Instead debug builds now install as a separate app: applicationId com.abhi.musicapp.test, label "Music App Test", version 0.1.2 (code 3). The installed cand-0.1.0 app and its data are not touched; no uninstall. Manifest has no providers/custom permissions, so no known install clash; coexistence is verified by a unit test of ID/label and by reading the manifest, NOT yet by installing both on a device. The test app starts with no permissions or playlists (new data). smoke.sh targets the new package. Dev-only fixed debug key, not a production signing setup.
- 03:05 App icon (his request, "in our theme"): original adaptive icon, orange (#FF6603 "Orangs") music note on Bg (#EAEAE8), inside the adaptive safe zone, plus a monochrome layer for themed icons. Shapes are my own paths, not copied from his reference image. Rendered by LauncherIconRenderTest with the default system mask. Not checked on a physical launcher.
- 03:05 Motion polish (his: smooth, fluid, "Apple liquid glass"-like interaction only; decision: native Compose, no GSAP/Three.js, no blur/glass restyle, grey/orange unchanged): soft spring press feedback on Player controls, Home circle buttons and mini-player (Motion.kt, does not consume touches); mini-player slides/fades in; the Player dial glides between 500ms position ticks. Everything is springs (interruptible) and turns off when the system animator scale is 0. Not measured for frame rate on a device; the feel is unverified until he tries it.

## 2026-11-03 03:25 App icon: user-supplied image replaces my drawn note
User sent a reference image (grey circle, folded corner, orange note) and asked for it as the main icon. The circle artwork is cropped from that image (docs/assets/user_icon_reference.jpg), scaled to the 66dp adaptive safe zone on a white background (the image's own background). Monochrome layer = the orange note only. Colours, note and fold are unchanged; only adaptation for launcher masks. Not checked on a physical launcher.

## 2026-11-03 04:05 Scan dial + category bar (user requests)
- Tapping the folder in the dial runs the existing rescan (MediaScanner over Music/Downloads/Podcasts/Audiobooks/Documents to depth 4, plus whatever MediaStore already indexed), animates the rays (rotation, off when system animations are off), then shows a small black in-app notice. Counts are real: before/after MediaStore song ids ("N songs added", "N no longer found", "No new songs found", permission-off message). Scope is the phone's audio under the granted music permission, not Google Drive and not all-files access. Files outside those folders or hidden by scoped storage can be missed; this is not proof a missing song is absent. 20s safety timeout if the scanner callback never fires.
- Category bar (All/Folders/Playlist/Artists) now scrolls sideways (user confirmed). Artists has no view behind it.

## 2026-11-03 04:05 Typography (user: text too small, keep fonts, use Apple sizing as reference)
Source read: Apple HIG Typography, https://developer.apple.com/design/human-interface-guidelines/typography (iOS default 17 pt, minimum 11 pt; Large default: Footnote 13, Caption 1 12, Caption 2 11). Not a pt=sp conversion; used as a reference scale. Font families unchanged. Sizes: anything below 11sp raised to 11sp; 11 to 16sp raised by 1sp; 17sp and up unchanged (117 declarations). Narrow-phone fit no longer shrinks text: FitDesignWidth scales dp layout only (font scale divided by layout scale), so type stays at its normal size. Layout reflow risks (fixed-height cards and chips, mono font width) are checked by CI renders only, not a device. System font scale (sp) still applies on top.

## 2026-11-23 Transition fixes after his 0.1.7 listening test ("cuts the old song, plays the next")
- **Boundary-aligned fade (the audible bug).** 0.1.7 started the fade the moment the incoming deck decoded, up to ~1.5 s early, so the old song was released before its natural end. Now the incoming deck is prepared PAUSED ahead of time and started so the equal-power ramp ENDS exactly at the natural end; a late decode shortens the fade instead of chopping or overrunning (Crossfader.fadeWindow). The old song now plays to its own last sample.
- **AutoMix implies Crossfade.** 0.1.7 let AutoMix sit ON while Crossfade was OFF, in which case literally nothing mixed (documented, but a trap). Turning AutoMix on now turns Crossfade on; turning Crossfade off drops AutoMix; and the engine gate (transitionsAllowed) honours a saved AutoMix-on/Crossfade-off state from 0.1.7. His actual 0.1.7 switch states are unconfirmed - this removes the trap regardless.
- **"Mixing" indicator (his request, Apple Music reference).** While a transition is live - from the moment it is armed (the incoming deck is preparing; up to ~1.5 s before any audible overlap, matching the early indicator he referenced from Apple Music) until the swap or an abort, per the service-side Crossfader state, not a guess - the Player's source slot shows gradient "Mixing" with dots cycling 1..2..3 like a loading animation (static three dots under reduced motion and in fixtures). Audible overlap happens only during the ramp itself, never during preparation; the label covers the whole live window. Replaces "Local music"/source text only for that window; nothing else in the layout changed.
- **XFADE diagnostics + debug PCM tap.** Logcat lines at arm/ramp/swap/abort with reasons, plus a TeeAudioProcessor gated by a -PpcmTap=true build property (PcmTap) that dumps each deck's PCM only when a pref is armed by the emulator smoke; built only with -PpcmTap=true (the transition smoke); candidate APKs never contain it in the audio chain. Logs of two decks are not by themselves proof of audible output - the PCM taps plus logged gains are the emulator-ceiling evidence, and the final audible verdict stays his phone test.
- Not done now (his brief's later stages, researched, not promised): beat-phase alignment, phrase/structure-aware transition points, silence trimming, compatibility scoring. See docs/AUTOMIX_RESEARCH.md and the 2026-11-23 section of docs/MIXING_QA.md.

## 2026-12-11 Ink theme, tactile dial and in-place Queue (user notes + Figma Queue frame)
- DECIDED (user, 2026-12-11): the app opens in Ink (dark) by default; the exact Figma palette stays as Light in
  Settings > Theme, and the choice is saved. Ink: ground 0E0E0D, panels 1B1B19, raised 242422, sheet 161615,
  hairline 2D2C29, text EEE9E0 / 8E887E. Orange FF6603 only marks what is active. A fixed-seed grain sits on the
  dial and sheets. All screens read colour roles from `MusicPalette` (Theme.kt) instead of fixed greys.
- Timing rule (user): tap feedback 100 ms, sheet 260 ms in / 220 ms out, first five rows 20 ms apart
  (`MotionSpec`). Starting points, to be tuned against the Blockit recording, which is not in the repo or Figma.
- Dial: the ticks follow the finger with no easing; a soft haptic on grab, at each 15-degree anchor and at either
  end; on release a short carry (capped at 2%) settles with a spring, and the dial holds the new spot until
  playback reports it (no snap back to the old time).
- Play/pause morphs bars into the triangle (critically damped spring, no bounce) and fades orange to the
  contrast fill when paused.
- Queue rebuilt to Figma 36:11945: sheet top at y 436, 24 radius, grabber 52x6, 26sp title, 72dp rows with
  handle | divider | 50dp artwork | 14sp title | played check / orange playing mark / chevron. It opens over the
  player (the player eases back 3.5%), rows follow the sheet, and the header drags down to close.
- Artwork: device album art via MediaStore thumbnails (embedded picture below Android 10). Its tone lights the
  dial from behind; across an AutoMix or crossfade handoff the tone blends over 2.4 s, a manual skip over 0.45 s.
