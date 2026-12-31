/** All times are milliseconds from the start of the song. */
export interface Syllable {
  start: number;
  end: number;
  text: string;
}

export interface Word {
  start: number;
  end: number;
  text: string;
  /** Only when the source splits the word. Their texts joined give `text`. */
  syllables?: Syllable[];
}

export interface Line {
  start: number;
  end: number;
  words: Word[];
}

/** How finely the lyrics are timed. Only `word` gets the animated typography. */
export type Sync = 'word' | 'line' | 'none';

export interface Lyrics {
  sync: Sync;
  lines: Line[];
}

export interface Track {
  id: string;
  title: string;
  artist: string;
  durationMs?: number;
  /** Colours from the cover as #rrggbb, strongest first. Without them a palette is made from the id. */
  colors?: string[];
}

export type StyleId = 'tide' | 'comet' | 'mosaic' | 'accordion';

export interface Settings {
  /** `auto` gives each song one of the styles, always the same one. */
  style: StyleId | 'auto';
  /** Highest frame rate while words move. Nothing is redrawn while they rest. */
  maxFps: number;
  /** Frame rate of the coloured background. 0 keeps it still. */
  backdropFps: number;
  /** Cap on drawn text pixels, so a 4K screen costs no more than a 1440p one. */
  maxPixels: number;
  /** Fades instead of movement, and a still background. */
  reducedMotion: boolean;
  /** Shift in ms for people whose audio arrives late, such as over Bluetooth. Positive shows words later. */
  offsetMs: number;
  /** Space kept free of words, in CSS pixels: taskbar, icon column. */
  insets: { top: number; right: number; bottom: number; left: number };
}

/**
 * What the wallpaper is doing, so the host can react:
 * - `idle`: no song. Hide the native window.
 * - `unsupported`: this song has no word timings. Hide the native window; the user's own wallpaper shows.
 * - `playing`, `paused`: show it. `paused` draws nothing new.
 * - `suspended`: the host said that nobody can see it. Draws nothing.
 */
export type Status = 'idle' | 'unsupported' | 'playing' | 'paused' | 'suspended';
