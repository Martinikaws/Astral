# Lyrics wallpaper

Animated lyrics on a moving background, behind the desktop icons, in time with the song. Made for Astral Desktop but not connected to it yet: the app's current source isn't in this repository.

Only songs with **word timings** get it. For any other song the wallpaper window hides, and the user's own wallpaper shows.

## Parts

| Folder | What it is |
| --- | --- |
| `src/` | The drawing: TypeScript, no dependencies, two canvases (colour below, words on top) |
| `native/` | Rust crate that puts a window behind the icons on Windows and tells when a game or maximised window covers it |
| `demo/` | A page with sample lyrics and controls |
| `demo-app/` | The same demo as a Windows program, really behind the icons |

Styles: **Tide** (words fill up like a glass), **Comet** (words fly along an arc), **Mosaic** (each word opens a tile), **Accordion** (the sung word pushes the others together). `auto` picks one per song. All are original, and so are the sample lyrics.

## Try it

```sh
npm install
npm run build          # writes dist/demo.html, open it in a browser
npm run check && npm test
npm run test:browser   # needs Playwright
(cd native && cargo test)
```

The Windows program needs `dist/demo.html` first, then `cargo build --release` in `demo-app/`. Built with the GNU toolchain it also needs the `WebView2Loader.dll` from its build folder next to it.

## Connecting it to Astral Desktop

1. Add a second window, `wallpaper`: no frame, hidden, not in the taskbar, the size of the screen. Its page does:

   ```ts
   import '@astral/lyrics-wallpaper/src/fonts.css';
   import { apply, CHANNEL, LyricsWallpaper, showsWindow, type Message } from '@astral/lyrics-wallpaper';

   const wallpaper = new LyricsWallpaper(document.getElementById('root')!, {
     onStatus: (status) => {/* show or hide this window: showsWindow(status) */},
   });
   // For every Message that arrives on CHANNEL: apply(wallpaper, message)
   ```

2. In the main window make one `WallpaperSender` with a function that sends a `Message` on `CHANNEL`. Then call:
   - `track(track, lyrics)` when the song changes, with `null` lyrics until they have loaded
   - `position(ms, playing)` from the player's clock, as often as it ticks. Only news is passed on.
   - `replay()` when the wallpaper window has just opened
3. Convert the app's lyrics to `Lyrics` in `src/types.ts`. `parseLrc` reads LRC and enhanced LRC. Set `sync: 'word'` only for real word timings.
4. In Rust, on the thread that owns the window: `Underlay::attach(hwnd, monitor.area)`, then once a second `keep()` and `is_covered()`, and send `{ type: 'visible', visible: !covered }`. On `Error::WindowGone` (Explorer restarted) make the window again. `demo-app/src/main.rs` does all of this.
5. Start the wallpaper's WebView2 with `CalculateNativeWinOcclusion` added to the disabled features, or the browser may decide it is hidden and stop drawing. Windows that share a WebView2 data folder must all use the same browser arguments.
6. Send `insets` so words stay clear of the taskbar, and offer a switch, a style choice and "reduced motion" in Settings.

## Keeping it light

- The background is drawn 120 pixels tall at 20 frames a second and stretched.
- Words are redrawn only while they move, at most 60 times a second and never above 1440p.
- Nothing is drawn while paused, covered, locked, or on a song without word timings.

## State

Works, by test: timing, seeking, pausing, all four styles in Chromium, Latin, Japanese, Arabic and Hindi text, contrast on any cover colour. The Windows code compiles and its layout decisions are tested.

**Not yet run on Windows.** To check there:

- [ ] Sits behind the icons on Windows 11 24H2 or later, and on an older version
- [ ] Icons stay clickable, and closing the demo brings the wallpaper back
- [ ] Stops under a game or maximised window, and starts again
- [ ] Survives an Explorer restart, a wallpaper change, scaling and a resolution change
- [ ] GPU and memory use in Task Manager

Later: more than one screen (the main one only for now), and connecting it to the app.

## Notes

- Windows has no official way to do this. The method (message `0x052C` to `Progman`) is undocumented, and Microsoft changed the desktop in 24H2, so an update may break it. How the 24H2 desktop is arranged was learned from the write-ups in [Intonaco](https://github.com/77worldd/Intonaco/pull/5) and [rexpaper](https://github.com/rexxpaper/rexpaper/pull/2); no code was taken from them.
- Fonts: Bricolage Grotesque and Big Shoulders, both SIL Open Font License 1.1.
