import type { Lyrics, Settings, Status, Track } from './types.ts';
import type { LyricsWallpaper } from './wallpaper.ts';

/** Event name for whichever channel joins the two windows (Tauri events, BroadcastChannel). */
export const CHANNEL = 'astral://lyrics-wallpaper';

/** Everything the player tells the wallpaper. Plain JSON. */
export type Message =
  | { type: 'track'; track: Track | null; lyrics: Lyrics | null }
  /** `sentAt` is Date.now(): the two windows don't share performance.now(). */
  | { type: 'position'; positionMs: number; playing: boolean; sentAt: number; rate?: number }
  | { type: 'settings'; settings: Partial<Settings> }
  | { type: 'visible'; visible: boolean };

export function apply(wallpaper: LyricsWallpaper, message: Message): void {
  switch (message.type) {
    case 'track':
      return wallpaper.setTrack(message.track, message.lyrics);
    case 'position':
      return wallpaper.setPosition(message.positionMs, message.playing, Date.now() - message.sentAt, message.rate);
    case 'settings':
      return wallpaper.setSettings(message.settings);
    case 'visible':
      return wallpaper.setVisible(message.visible);
  }
}

/** The player's side. Call its methods from the player store; it keeps the message count low. */
export class WallpaperSender {
  readonly #send: (message: Message) => void;
  readonly #everyMs: number;
  #track: Message | null = null;
  #settings: Partial<Settings> = {};
  #last: { positionMs: number; playing: boolean; at: number; rate: number } | null = null;

  constructor(send: (message: Message) => void, everyMs = 5000) {
    this.#send = send;
    this.#everyMs = everyMs;
  }

  track(track: Track | null, lyrics: Lyrics | null): void {
    this.#track = { type: 'track', track, lyrics };
    this.#last = null;
    this.#send(this.#track);
  }

  settings(change: Partial<Settings>): void {
    this.#settings = { ...this.#settings, ...change };
    this.#send({ type: 'settings', settings: change });
  }

  /** Safe to call on every tick of the player: only news is sent. */
  position(positionMs: number, playing: boolean, rate = 1): void {
    const at = Date.now();
    const last = this.#last;
    if (last && last.playing === playing && last.rate === rate) {
      const expected = last.positionMs + (playing ? (at - last.at) * rate : 0);
      if (Math.abs(expected - positionMs) < 80 && (!playing || at - last.at < this.#everyMs)) return;
    }
    this.#last = { positionMs, playing, at, rate };
    this.#send({ type: 'position', positionMs, playing, sentAt: at, rate });
  }

  /** Call when the wallpaper window has just opened or reloaded: it missed everything so far. */
  replay(): void {
    this.#send({ type: 'settings', settings: this.#settings });
    if (this.#track) this.#send(this.#track);
    const last = this.#last;
    if (last) this.#send({ type: 'position', positionMs: last.positionMs, playing: last.playing, sentAt: last.at, rate: last.rate });
  }
}

/** Whether the native window should be on screen for a status. */
export const showsWindow = (status: Status) => status === 'playing' || status === 'paused' || status === 'suspended';
