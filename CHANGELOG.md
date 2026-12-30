# Astral — Release Log

> **Two channels.** Stable releases (`v1.0.x`) install as `app.astral`. Beta releases are GitHub pre-releases (`v1.2.x-beta.N`) and install as a separate app, **Astral Beta** (`app.astral.beta`). Beta version numbers run ahead of the stable ones because the beta gets changes first; a higher beta number does not mean the stable app is outdated. The two apps can be installed side by side and do not share settings or sign-in.

## Unreleased

### Fixed

- Downloaded songs are no longer removed when part of a playlist, an album or Liked Songs fails to load. New songs are still downloaded, and songs that left the list are removed after the next full load. If Spotify returns a downloaded list as empty, its songs stay until you remove the download yourself.

## v1.2.3

Brings back two things that v1.2.1 had removed. Not tested on a phone yet.

### Fixed

- YouTube songs play in Astral's own player again, as in v1.1.13: in the background, without a pop-up, and in queues that mix Spotify and YouTube. Since v1.2.1-beta.2 they opened a dialog with a video or YouTube Music instead. A video link pasted in the playback settings still opens the visible video player.
- The next two songs in the queue are saved ahead of time again while Spotify's own stream plays, so they are on the device if the connection drops. v1.2.1 had stopped this. The song that is already streaming is not downloaded a second time. Data Saver still turns it off on mobile data.

### Good to know

- Saving songs ahead uses more data: each saved song is a download on top of Spotify's stream, also on mobile data unless Data Saver is on.

## v1.2.2 and v1.2.2-beta.1

### Fixed

- Astral no longer crashes at every start for a day after you pick another Spotify Connect device to play on.

## v1.2.1

The first stable release of the 1.2.1 betas: everything under v1.2.1-beta.4 below, and the changes from beta.2.

### Changed

- **Retired Looks**: Astral Basic, Starry Night and Glassify change to Astral Interactive, and LiquidMusic changes to Cupertino. Other settings are kept.
- Regular shuffle applies the next time you start a playlist. Turning it on or off no longer interrupts the current song. Smart Shuffle is unchanged.
- Library and mini player layouts adapt better to phones and tablets.

### Fixed

- Playlists start on the exact song you pick and keep the sorted order.
- Playback recovers better from failed starts and resumes.

## v1.2.1-beta.4

### New

- **Keep song controls on fullscreen lyrics** in the Squared Look. When the lyrics take over the screen, the seek bar, shuffle and repeat stay with play and skip. Off by default, in the lyrics settings.
- **Revera** is a new Look, ported from the open-source app of the same name. Swipe the cover to change song, read the line being sung over the title, and open the lyrics over the whole screen. Pick it in Settings → Display → Look.
- **Customize theme** gives each part of the app a style of its own: player, mini player, tab bar, icons, every main page, colors, corners and titles. For example, use the Revera player with the old Squared icons. Find it in Settings → Display, under Look. Parts you leave alone follow your Look.

### Improvements

- Playlists, albums, artists, Home and the library load without waiting for the hidden Spotify page, and long lists load several pages at a time. The hidden page is paused when nothing needs it.
- The slider in the bottom tab bar now uses the refracting glass from the Squared Look in every Look with a floating tab bar on Android 13 and later.

### Fixed

- **Squared Look**: an artist's page no longer crashes when Spotify lists the same release twice in one row, such as "Appears on".
- Music playing in the background should no longer crackle or lag when the screen turns on to the lock screen. The built-in Spotify player now keeps 500 ms to 1 s of decoded audio ready, like the player for local songs and extensions, and Soloist's audio threads run at audio priority. The Logbook records a line when playback runs out of audio.

## v1.1.13

### Improvements

- Choose Auto, Full or Reduced under **Visual performance** in Settings. Auto adjusts visual effects based on device capabilities, battery saver and temperature.
- Canvas and lyric animations pause when the screen turns off. On warm devices, progress and lyric updates slow down to limit background work.
- Spotify Connect shares device lookups across the picker and playback controls. Stale device lists can no longer overwrite a newer transfer.

### Fixed

- Fixed a playback crash that could occur when a network connection closed while Astral was reporting player state. The native player continues processing later events, including seeks, without retrying the failed report.

## v1.1.2

### New

- Search shows YouTube Music songs and YouTube uploads alongside Spotify results. Matching recordings appear once, and YouTube results are labelled. Play them without a YouTube account and queue them with Spotify tracks. The **YouTube in search** setting is on by default.

### Fixed

- Squared’s wide tablet dock gives 40% of the row to Home, Search and Library and 60% to the mini player. The tabs stay centered when nothing is playing. Narrow windows keep the stacked layout.
- Starting a Jam no longer stops at “Spotify isn’t allowing this account” for accounts that are not known to be free. If the Web Player refuses, Astral asks Spotify directly, and Spotify’s answer decides.

## v1.0.12 — Jam and tablet layout (2026-12-02)

### Fixed

- A generic disabled Spotify Web Player state no longer blocks verified Premium accounts from requesting a Jam. Spotify's explicit restrictions still apply.
- On tablets, Squared puts Home, Search and Library beside the mini player in a single row. The tabs take 40% of the dock and stay centered when there's no track. Narrow windows keep the stacked layout.

## v1.0.11 — Playback recovery, ad blocking and shuffle fixes (2026-12-02)

### New
- **Block playback ads.** On by default, including on this phone's own Spotify web player (before, only Connect devices were covered). It also filters YouTube Music's web session and mutes ads on Connect devices picked in Astral. Blocking ads breaks Spotify's terms and could put your account at risk; turn it off in Settings, Playback.
- **Shuffle and repeat beside the lyrics** on wide screens in the Squared Look.
- Hold Shuffle for Smart Shuffle on Spotify playlists and Liked Songs.
- YouTube Music songs can be added to playlists you own there.
- Word-by-word highlighting for enhanced local LRC files, your last ten Live Radio stations, and play counts in Listening Recap.

### Fixed
- Next recovers from stalled skips and ad breaks, and rapid Next taps can jump straight to the destination.
- Pause reaches whichever player is playing.
- The built-in engine can resume after a reconnect, and slow downloads fall back to another route.
- Add to Playlist now confirms saves, reports failures and offers to reconnect.
- Shuffling the playlist that is already playing keeps the current song going.
- The wide Immersive player and its lyrics pane share one background.

### Known issues
- The playback fixes for free accounts have not yet been tested on a free account.
- Lyrics can take several seconds to appear.
- Holding Shuffle does nothing while a song plays from an audio-source extension or a local file.

---

## v1.0.10 — Faster playback and automatic Soloist (2026-11-25)

### New
- **Soloist starts by itself.** Once paired, it resumes when Astral opens, restarts after a crash, and shows up as "Astral Soloist" on your other devices, including after a Wi-Fi change.
- **Mix button in the Squared Look.** Playlists that Spotify has mixed get a Mix chip and a Mix play button.

### Changed
- **Songs start faster.** Tracks are prepared before you tap, and the built-in engine restarts itself after a connection drop. Tapping a song now starts audio in about half a second.
- Opening a page only prepares songs on an unmetered network with Data Saver off.
- The Logbook is quieter on long sessions: Soloist and engine messages are throttled, with errors always kept.

### Fixed
- Playing from the desktop Spotify app to Astral is answered correctly by the engine.
- Squared Library chips (Songs, Podcasts), the "View profile" tap, screen-reader labels, Equalizer and Glass header spacing, About wording, and the Basic mini-player padding.

---

## v1.0.8

- Fix Squared artist, album, and playlist song-row contrast, and add a Squared user profile layout.
- Improve Canvas and animated covers during track changes, sheet transitions, and app backgrounding.
- Add lyric source diagnostics, local LRC/TTML files, per-song timing and tap-to-resync, picture-in-picture, and offline romanization.
- Add opt-in foreground music haptics, per-playlist Mix, 30-day snooze, and Squared sleep timer and lyric sharing.
- Add built-in FLAC source setup and Spotify Soloist setup for a paired Connect receiver.
- Add the new Jam controls and opt-in Bluetooth invitations for nearby listeners.

---


## v1.0.7.1 — v1.0.7 patched (2026-11-21)

### Fixed
- **Squared Look**: Astral crashed as soon as it opened with the Squared Look chosen. Its pages now open, and if the glass ever has nothing to show through it falls back to a plain tint instead of crashing.
- **Squared lyrics**: a line whose word timings didn't match its text could crash the player; such a line now shows without the per-word animation.

---

## v1.0.7 — Squared Look, Audio Effects, Canvas Behind Lyrics, Immersive Android Auto (2026-11-21)

### New
- **Squared Look**: a new Look ported from the open-source app [Square](https://github.com/Lelonio/Square) (GPL-3.0), running on Astral's own sign-in, data and player. Clear refractive glass with a floating tab bar (Home, Search, Library), a mini player that drags up into the full player, Square's lyrics, queue and effects panel, its own Home, Search, Library, album, artist, playlist and podcast pages, and monthly listening. Square's settings come with it (Playback, Equalizer, Glass, Downloads, App), plus an **Astral Settings** section for everything else. Animated covers and artist artwork can be turned off in its settings.
- **Audio effects** in every Look (a song's options → Effects): speed, pitch, reverb and a karaoke dial that takes the vocals out, with presets (Original, Slowed + Reverb, Sped Up) and your own. They work on songs Astral plays itself (extension streams, downloads, phone files), not on Spotify's own audio, Cast or Spotify Connect.
- **Per-output equalizer**: each output (phone speaker, wired, every Bluetooth device, USB) keeps its own curve. Your current curve is the starting point for all of them.
- **Canvas behind lyrics** (on by default): when a song has a Canvas, it plays full screen behind Spicy Lyrics, in the Immersive and Classic Looks.
- **Immersive Android Auto screen** (experimental): the cover, credits and synced lyrics on the car screen, also in split screen. Astral shows up in Android Auto as a navigation app for this; it needs **Unknown sources** on in Android Auto's developer settings, and the normal music controls in the car stay as before.

### Changed
- In full-bleed Looks the song title and buttons now sit right above the progress bar.
- "Support Astral" is no longer in the profile menu (it is still in About).

---

## v1.0.6 — Tablet Layouts, Cupertino Look, Android Auto Rework (2026-11-20)

### New
- **Tablet and large-screen layouts**: on tablets, foldables and big windows the glass Looks use a sidebar instead of the bottom tab bar, sheets are sized to the window, and the queue, lyrics, hero cards and onboarding no longer stretch edge to edge. Split-screen and free-form windows adapt too.
- **Cupertino Look** (Apple Music-style): a new Look with its own Library, Home, Search and sidebar. The player and Spicy Lyrics stay the same as in the other Looks.
- **Android Auto rework**: tabs for Home, Library and Search, shuffle / repeat / like / add-to-playlist buttons beside the player, grouped search results, voice search ("play … on Astral"), smoother artwork and loading, and a clear message in the car when you are signed out.

### Fixed
- With **Volume Bar in the Player** turned off (Settings → Display and language), the song title and controls now move down to fill the gap instead of staying at the top.

### Notes
- Android Auto only lists apps installed outside Google Play when **Unknown sources** is on in Android Auto's developer settings.

---

## v1.0.5 — Public Release: Licences Screen, Privacy & Security Hardening, Experimental DJ Transition Editor (2026-11-20)

First release since the repository went public.

### New
- **Open-source licences screen**: Settings and About now list every licence and notice Astral ships with (GPL-3.0, AGPL-3.0 for the Spicy Lyrics renderer, MIT, Apache-2.0, LGPL-3.0, font licences). The texts are packed into the app, so they work offline.
- **Experimental: DJ transition editor** (Settings → Experimental, off by default): shape the AutoMix transition between the current song and the next one. Two waveforms on one timeline with BPM and key, the overlap length in bars, Auto / Fade / Rise / Custom curves, bass swap and a live preview. Saved transitions are used when that pair plays again. It works only with Astral's own player (lossless/extension streams, downloads, phone files), not with songs streamed by Spotify's web player. With the switch off nothing changes.

### Fixed
- **Full-screen Spicy Lyrics background** in the player (no longer a rectangle under the header).
- **"Update to the beta" prompt** on test builds installed as Astral Beta with a stable version number: those builds no longer check for updates.

### Privacy & security
- Your Spotify sign-in and app data are no longer copied to a new phone by Android's backup or device transfer.
- Moving your settings to another phone (Pass) no longer sends the SpotiFLAC session.
- The updater only downloads from GitHub's own servers and refuses a damaged APK with a clear message.
- Release builds refuse to be signed with anything but the release key, for betas too.

### Docs
- README: install steps, a disclaimer, and a privacy section listing every service that receives data (no analytics or tracking). Security policy, contributing guide and issue forms added.

---

## v1.0.4 — Wear OS Battery & Performance, Faster Playback Startup, App-Wide Performance & Full-Screen Spicy Lyrics Background (2026-11-19)

### Wear OS Battery Life & Performance Overhaul
- **Zero Idle Bluetooth & CPU Drain**: Gated phone-to-watch Data Layer publishing on reachable watch presence (`CapabilityClient` / `NodeClient`) and active watch UI state (`watch_open` / `watch_close` on `LifecycleStartEffect`), eliminating background `.setUrgent()` radio wakeups, redundant Spotify `audio-analysis` downloads, and main-thread 1 Hz tickers when the watch screen is off.
- **Stable Artwork Caching & Split DataItems**: Cached `MediaMetadataCompat` with stable artwork keys (avoiding Binder bitmap unparceling and 100% cache misses), moved to a single-scale `64×64` Q68 artwork pipeline, split `/remote/state`, `/remote/art`, and `/remote/viz` DataItems with semantic deduplication, and moved watch JSON + `RGB_565` bitmap decoding off the main thread.
- **Watch Visualizer & AMOLED Efficiency**: Optimized `NcsVisualizer` (`24×24` grid, 2-octave hoisted Perlin noise, 2 draw passes, zero per-frame allocations, 30 fps normal / 15 fps Battery Saver pacing, `RESUMED` lifecycle gating), debounced rotary volume events, added `TransformingLazyColumn` content types, and switched watch player surfaces to true `#000000` AMOLED black.

### Faster Playback Startup (Native Engine, Audio Extensions & LocalPlayer)
- **Native Audio Engine Startup & Switch Speedups**: Parallelized `storage-resolve` and `seektables` requests, overlapped `ackCommand`/`finalize` reporting with `resolver.resolve()` and `player.load()`, pre-warmed the engine and Widevine certificate/licence URL at startup, parallelized CDN `init` + `segment 0` prefetching, and reduced initial playback buffer threshold to `500 ms`.
- **Faster Audio-Source Extensions & DASH FLAC**: Reduced `LocalPlayer` startup buffer from `2,500 ms` to `500 ms`, increased `SafeNet` per-host HTTP concurrency (`32` per host / `128` max), pre-fetched DASH `segment 0` during `DashLive.open()`, parallelized audio-source extension initialization, and deferred upcoming-queue preloading by `3 s` so active track startup gets full bandwidth.

### App-Wide UI Performance & CoverGlow Fixes
- **Pre-Blurred Off-Main-Thread Artwork Halos (`SoftBlurBitmap` & `CoverGlow`)**: Replaced per-frame full-resolution `Modifier.blur` RenderEffects in `CoverGlow`, `GlassifyAmbientBackdrop`, `PlayerCoverArt`, `ModulesScreen`, and `ImmersiveSheet` with one-shot off-main-thread premultiplied-alpha 3-pass box-blurred bitmaps, fixed `CoverGlow` load failure and Glide bitmap ownership handling, and added top cover spacing in classic `ContextScreen`.
- **Single-Layer Liquid Glass & Frame-Paced Backdrops**: Eliminated double `hazeSource` + `layerBackdrop` recording, made `LayerBackdropModifier` and `ImmersivePlayerOverlay` event-driven with zero idle timers, fixed `ShapeProvider` equality to stop AGSL shader rebuilds, frame-paced `StarryNightBackdrop`, `MeshGradient`, `ModulesScreen`, and `ShimmerClock` with lifecycle and Battery Saver gating, and made `TrackAudioSync.sample()` lock-free and allocation-free.

### Full-Screen Spicy Lyrics Background
- **Full-Screen Lyrics Backdrop in Interactive Player**: The Interactive lyrics panel now publishes its active **Spicy Lyrics** background into a full-screen player backdrop slot (`SpicyBackdropSlot`), filling the entire player edge-to-edge in both portrait and landscape and crossfading smoothly when switching between lyrics, cover, and queue.

---

## v1.0.3 — First Signed Stable Release, Spicy Lyrics Renderer & Backgrounds, More Lyrics Sources (2026-11-19)

> **Reinstall once.** Every earlier stable release (v1.0.0–v1.0.2) shipped a debug build ("Astral dev", `app.astral.dev`) that never checks for updates. v1.0.3 is the first signed release (`app.astral`). Install it once from this page, and from then on Astral updates itself in the app. The old "Astral dev" app can be uninstalled afterwards. Its settings and downloads don't carry over.

### Everything from v1.2.1-beta.1
- Starry Night as its own Look, a distinct visual identity for each of the 6 Looks across the whole app, the full-bleed faded player cover, the colour glow around playlist and album covers, and the full-screen Spotify Canvas background with blur.

### Spicy Lyrics renderer & background presets
- Lyrics are drawn with a port of the **Spicy Lyrics Mobile** renderer (word and syllable animation, bloom, spring scrolling) in both the Interactive lyrics panel and the classic lyrics screen.
- **7 background presets** in the lyrics view: Default (moving warp), Legacy, Auto, Artist Header, Cover Art, Color and Custom Color, with blur, a still option and an optional beat-reactive option (it fetches the song's beat data once). Pick them with the new palette button. A switch brings back the old lyrics view.

### More lyrics sources
- **On by default:** Unison and LRCMux.
- **Opt-in** (they ask first and say what is sent): QQ Music, Kuwo and RMM Revival.
- Switching a source on or off no longer clears saved lyrics.

### Licences
- Spicy Lyrics Mobile (AGPL-3.0) and the projects it builds on are credited in `THIRD_PARTY_NOTICES.md` Part 5, and the AGPL-3.0 text ships in `base/licenses/`.

---

## v1.2.1-beta.1 — Signed Beta Release, Starry Night Look, Full-Bleed Player & Canvas Backdrop (2026-11-18)

### Signed Beta Release & Auto-Updater (`app.astral.beta`)
- **Signed Release Pipeline**: Switched release builds to sign with the Astral release key (`base/keystore/keystore.properties`, phone + Wear OS matching signature) so `app.astral.beta` checks GitHub pre-releases (`UPDATE_REPO = Martinikaws/Astral`) and auto-updates in-app (`UpdateChecker` / `AppUpdater`).

### Looks, Contrast & Starry Night Identity
- **Starry Night as a Dedicated Look (`Look.STARRY_NIGHT`)**: Promoted Starry Night to a first-class 6th Look while keeping `StarryNightPref` as an optional "stars behind any Look" overlay (plus migration from v1.0.1/v1.0.2 settings).
- **Per-Look Visual Identity (`LookTokens`)**: Distinct surface fills, borders (specular Glassify rim, gold Starry Night hairline, flat Spotifusion cards, iOS inset-grouped LiquidMusic lists), radii, typography, default accents (`Look default` swatch with `FlowRow` wrapping), bright-cover accent clamping (`adjustForDarkGlass`), and luminance-aware switch thumbs.

### Player Cover Fade, Cover Glow & Full-Screen Canvas Background
- **Full-Bleed Faded Player Cover & Header Cover Glow**: Enlarged player artwork blending seamlessly into the backdrop (`PlayerCoverArt`), plus color-matched ambient glow around playlist and album header covers (`CoverGlow`).
- **Full-Screen Spotify Canvas Backdrop (`CanvasPref`)**: Edge-to-edge looping Canvas background across both Interactive and Classic/Spotifusion players with Android 12+ blur slider (`0–100%`) and on/off toggle in player options.

---

## v1.0.2 — Unified 5-Look Overhaul, Starry Night Transparency, Beat-Synced Modules & Spicy Lyrics Display (2026-11-18)

### Unified 5-Look System & Starry Night Visibility
- **5 App-Wide Looks**: Unified **Spotifusion 1:1**, **Glassify** (`sanoojes/spicetify-glassify`), and **LiquidMusic** (`fraustiz/LiquidMusic`, with **Liquid Glass Refraction vs Frosted Glass** toggle) directly into **Look** (`LookPref`) alongside **Astral Basic** and **Astral Interactive**, overhauling menus, navigation bars, previews (`LookStep` / `LookPreview`), and screens across the entire app.
- **Starry Night Transparency Fix**: Made root and screen containers transparent/translucent (`Color.Transparent` + single `0xB80A1422` transition veil in `MyNavHost`) when **Starry Night** is toggled ON so the twinkling stars and shooting stars visibly shine behind Home, Search, Library, Artist, Playlist, Album, Settings, Radio, and Modules across all 5 Looks.
- **Legible Contrast & Backdrop Masks**: Added luminance-checked button/chip/badge inks across Classic and Immersive screens (`ImmersiveButtons`, `SettingsScreen`, `ExtensionsScreen`, `LocalFilesScreen`, `LibraryExtras`), opaque swipe-reveal fills, and seamless `BlendMode.DstIn` backdrop fades (`ImmersiveArtistScreenParts`, `ArtistScreen`).

### Real Beat-Synced Modules & Spicy Lyrics Display Overhaul
- **Real Audio Beat & Spectrum Sync (`TrackAudioSync`)**: Added Spotify `audio-analysis` (`beats[]`, `bars[]`, `segments[]`, `pitches[12]`) + `:automix` `TrackAnalysis` playback-clock interpolation driving both **BackMusic** (`rolandyangg/backmusic_extension`) and **Visualizer** (`Konsl/spicetify-visualizer`, including NCS particle ring & 64-band Spectrum) on real song beats.
- **Spicy Lyrics Display Overhaul**: Refined kinetic word-by-word & held-word letter bloom, staggered spring scroll, opposite-aligned duet lines, italic backing vocals, pill-shaped instrumental interlude dots, and `SpicyThemes` (`7xeh/SpicyThemes`) presets while keeping Astral's existing lyrics sources.

### Branding Cleanup
- Replaced remaining user-facing `Orpheon` / `Myspoti` strings across 82 XML resource files (12 locales) and Kotlin diagnostic/extension/User-Agent strings with **Astral** (`Astral dev` for debug).

---

## v1.0.1 — Themes, Liquid Glass Refraction & Full-Screen Modules (2026-11-17)

### Themes & Lyrics Styling
- **SpicyThemes (`7xeh/SpicyThemes`)**: Added selectable Spicy Lyrics theme presets (`Astral Default`, `Starry Gold`, `Neon Rose`, `Midnight Cyan`, `Sunset Amber`, `Monochrome Frost`) in Settings, styling kinetic word highlights, glow, and mesh backdrops.
- **Glassify (`spicetify-glassify.sanooj.uk`)**: Added **Glassify** translucent glassmorphism theme option across Basic and Interactive UI.
- **LiquidMusic (`fraustiz/LiquidMusic`) + Refraction / Frosted Toggle**: Added **LiquidMusic** dynamic album-art-driven theme with a dedicated **Liquid Glass (Refraction) vs Frosted Glass** toggle in Settings (`LayerBackdrop` + `Lens` refraction vs frosted blur).

### Full-Screen Modules Tab
- **Settings-Activated Modules Tab**: Added a **Modules Tab** toggle in Settings (`ModulesPref`) that adds a full-screen **Modules** tab to navigation.
- **BackMusic (`rolandyangg/backmusic_extension`)**: Living audio-reactive backdrop with concentric sound-wave rings, 64 radial spectrum bars, floating album art centerpiece, selectable particles (**Stars**, **Snow**, **Fireflies**), track-matched palette, and quick playback controls.
- **Visualizer (`Konsl/spicetify-visualizer`)**: Dedicated full-screen real-time visualizer with **Spectrum Bars**, **NCS Pulse**, and **Waveform** modes.

---

## v1.0.0 — Initial Astral Release (2026-11-17)

### Branding & Visual Identity
- **App ID & Branding**: Rebranded full app & Wear OS companion to **Astral** (`app.astral` / `app.astral.beta`, `.dev` suffix for debug pairing).
- **Astral Logo #3**: Added downward-pointing curved comet adaptive launcher icons across `:app` and `:wear`.
- **Falling Star Boot Splash**: Added cold-start animated falling star & starlight reveal (`AstralBootSplash`).
- **Starry Night Main Theme**: Adopted Spicetify's `StarryNight` `[Base]` palette (`#000000` → `#142B44` sky, `#152238` cards, `#FFF3C4` accent, `#4687D6` secondary) with a live twinkling stars & shooting stars backdrop (`StarryNightBackdrop`), toggleable across all 3 UI styles (**Astral Basic**, **Astral Interactive Glass**, **Spotifusion 1:1**).

### Login, Playback & Audio Engine
- **WebView Login Fix + Multi-Account**: Ported Spotifusion's `WebPlayerHost` auth/SSO popup fix (`useProfile(this)`, native mobile UA on auth pages, `?allow_password=1` fallback, AdBlock bypass during login) alongside Orpheon's multi-account profile switcher.
- **Fast-Start Playback & Lossless HiFi**: Ported Spotifusion's `LosslessSource` / `SpotiFLAC`, `PlaybackCacheManager`, and `QueuePreloader`, and updated `SongPlayer` & `LocalPlayer` for instant optimistic UI updates, zero-wait local/cached starts, and corrupt cache fallback.
- **AutoMix, AdBlock & Connect**: Retained Orpheon's `:automix` DSP and Spotifusion's AdBlock/Connect handling.

### UI, Lyrics, Queue, Search, Video & Stats
- **First-Run Page Style Picker**: Choose between **Astral Basic**, **Astral Interactive (Glass)**, and **Spotifusion 1:1** for Playlist/Album/Artist pages on first launch or in Settings.
- **Better Lyrics**: Added word-synced sweep/glow, blurred mesh backdrop, spring auto-scroll, and interlude dots.
- **Search & Queue**: Added cloud-synced + decorated recent searches, drag-to-reorder queue, and swipe/drag-to-add-to-queue.
- **Music Videos**: Spotify native Canvas/video primary with automatic YouTube + `AudioAlign` + `SponsorBlock` fallback.
- **Listening Stats & Monthly Recap**: Added daily listening chart, total time listened on Astral, and Monthly Recap cards.
- **Widget, Notification & Auto-Updater**: Updated `NowPlayingWidget`, `PlaybackService` media notification, and wired `UpdateChecker` to `Martinikaws/Astral`.

### Extensions & Wear OS
- **Extensions Themes Tab & AI Guide**: Added a **Themes** tab in Extensions (`ExtensionsScreen` / `ImmersiveExtensionsScreen`) for custom JSON/ZIP themes, plus `FEED-EXTENSIONS.md` for AI-assisted Spicetify extension porting.
- **Wear OS Phone Remote**: Configured `:wear` (`WatchActivity`) and `WearLinkService` strictly as a Phone Remote (`Watch plays music without the phone: NO`).
