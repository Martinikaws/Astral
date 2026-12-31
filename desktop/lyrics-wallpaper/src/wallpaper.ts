import { Backdrop } from './backdrop.ts';
import { PlaybackClock } from './clock.ts';
import { buildScenes, isSupported, normalize, sceneAt, type Scene } from './lyrics.ts';
import { mergeSpans, phaseAt, type Span } from './motion.ts';
import { hash, makePalette, type Palette } from './palette.ts';
import { STYLE_IDS, STYLES } from './styles/index.ts';
import type { Layout } from './styles/style.ts';
import type { Lyrics, Settings, Status, StyleId, Track } from './types.ts';
import { FACES, Shaper, font } from './typography.ts';

export const DEFAULT_SETTINGS: Settings = {
  style: 'auto',
  maxFps: 60,
  backdropFps: 20,
  maxPixels: 2560 * 1440,
  reducedMotion: false,
  offsetMs: 0,
  insets: { top: 0, right: 0, bottom: 48, left: 0 },
};

export interface WallpaperOptions {
  settings?: Partial<Settings>;
  onStatus?: (status: Status) => void;
}

/** Loops of the background after which its sines are far enough along to lose precision. */
const BACKDROP_WRAP_S = 3600;

export class LyricsWallpaper {
  /** Frames drawn so far, for tests and for a debug readout. */
  readonly frames = { text: 0, backdrop: 0 };

  readonly #root: HTMLElement;
  readonly #text: HTMLCanvasElement;
  readonly #ctx: CanvasRenderingContext2D;
  readonly #backdrop: Backdrop;
  readonly #shaper: Shaper;
  readonly #clock = new PlaybackClock();
  readonly #observer: ResizeObserver;
  readonly #onStatus?: (status: Status) => void;

  #settings: Settings;
  #track: Track | null = null;
  #scenes: Scene[] = [];
  #supported = false;
  #visible = true;
  #status: Status | null = null;
  #palette: Palette = makePalette('');
  #layout: { scene: Scene; layout: Layout; spans: Span[] } | null = null;
  #drawn = '';
  #flow = 0;
  #lastText = -Infinity;
  #lastBackdrop = -Infinity;
  #backdropDirty = true;
  #timer = 0;
  #raf = 0;
  #destroyed = false;

  constructor(root: HTMLElement, options: WallpaperOptions = {}) {
    this.#root = root;
    this.#settings = { ...DEFAULT_SETTINGS, ...options.settings };
    this.#onStatus = options.onStatus;
    const layer = () => {
      const canvas = document.createElement('canvas');
      canvas.style.cssText = 'position:absolute;inset:0;width:100%;height:100%;display:block';
      canvas.setAttribute('aria-hidden', 'true');
      root.append(canvas);
      return canvas;
    };
    this.#backdrop = new Backdrop(layer(), () => {
      this.#backdropDirty = true;
      this.#wake();
    });
    this.#text = layer();
    const ctx = this.#text.getContext('2d');
    if (!ctx) throw new Error('Canvas 2D is not available');
    this.#ctx = ctx;
    this.#shaper = new Shaper(ctx);
    this.#observer = new ResizeObserver(() => this.#resize());
    this.#observer.observe(root);
    document.addEventListener('visibilitychange', this.#wake);
    void this.#loadFonts();
    this.#resize();
  }

  /** The style in use, with `auto` worked out for the current song. */
  get style(): StyleId {
    const { style } = this.#settings;
    return style === 'auto' ? STYLE_IDS[hash(this.#track?.id ?? '') % STYLE_IDS.length] : style;
  }

  get status(): Status {
    if (!this.#track) return 'idle';
    if (!this.#supported) return 'unsupported';
    if (!this.#visible || document.hidden) return 'suspended';
    return this.#clock.playing ? 'playing' : 'paused';
  }

  /** Starts a song. Pass null lyrics while they load, then call again with the same track. */
  setTrack(track: Track | null, lyrics: Lyrics | null): void {
    const changed = track?.id !== this.#track?.id;
    this.#track = track;
    const clean = lyrics && normalize(lyrics);
    this.#supported = isSupported(clean);
    this.#scenes = this.#supported && clean ? buildScenes(clean.lines) : [];
    if (changed) this.#clock.sync(0, false);
    this.#palette = makePalette(track?.id ?? '', track?.colors);
    this.#backdrop.setPalette(this.#palette);
    this.#redraw();
  }

  /** Report play, pause and seek at once, and the position every few seconds. `ageMs`: how old it is. */
  setPosition(positionMs: number, playing: boolean, ageMs = 0, rate = 1): void {
    this.#clock.sync(positionMs, playing, ageMs, rate);
    this.#wake();
  }

  setSettings(change: Partial<Settings>): void {
    this.#settings = { ...this.#settings, ...change };
    this.#resize();
  }

  /** A page behind the desktop icons can't tell that a game covers it. The host can, and says so here. */
  setVisible(visible: boolean): void {
    if (visible === this.#visible) return;
    this.#visible = visible;
    this.#wake();
  }

  destroy(): void {
    this.#destroyed = true;
    clearTimeout(this.#timer);
    cancelAnimationFrame(this.#raf);
    this.#observer.disconnect();
    document.removeEventListener('visibilitychange', this.#wake);
    this.#backdrop.destroy();
    this.#backdrop.canvas.remove();
    this.#text.remove();
  }

  async #loadFonts(): Promise<void> {
    const faces = Object.keys(FACES) as (keyof typeof FACES)[];
    await Promise.allSettled(faces.map((face) => document.fonts.load(font(face, 100))));
    if (this.#destroyed) return;
    this.#shaper.clear();
    this.#redraw();
  }

  #resize(): void {
    const { clientWidth: w, clientHeight: h } = this.#root;
    if (w === 0 || h === 0) return;
    const ratio = Math.min(window.devicePixelRatio || 1, Math.sqrt(this.#settings.maxPixels / (w * h)));
    this.#text.width = Math.round(w * ratio);
    this.#text.height = Math.round(h * ratio);
    this.#backdrop.resize(w, h);
    this.#redraw();
  }

  #redraw(): void {
    this.#layout = null;
    this.#drawn = '';
    this.#backdropDirty = true;
    this.#wake();
  }

  #wake = (): void => {
    if (this.#destroyed) return;
    clearTimeout(this.#timer);
    cancelAnimationFrame(this.#raf);
    this.#timer = 0;
    // News is drawn at once, whatever the frame rate cap: while paused there is no later frame.
    this.#lastText = -Infinity;
    this.#raf = requestAnimationFrame(this.#tick);
    // A hidden page gets no animation frames, but the host must still hear about it.
    this.#report();
  };

  #report(): Status {
    const status = this.status;
    if (status !== this.#status) {
      this.#status = status;
      this.#onStatus?.(status);
    }
    return status;
  }

  #tick = (now: number): void => {
    const status = this.#report();
    if (status !== 'playing' && status !== 'paused') return;
    const playing = status === 'playing';
    // Milliseconds until something changes. Infinity: stop until the host says something.
    const wait = Math.min(this.#drawText(now), this.#drawBackdrop(now, playing));
    if (!playing || wait === Infinity) return;
    // Sleep for long rests, then let a screen refresh do the last step.
    if (wait > 24) this.#timer = window.setTimeout(() => (this.#raf = requestAnimationFrame(this.#tick)), wait - 12);
    else this.#raf = requestAnimationFrame(this.#tick);
  };

  #drawText(now: number): number {
    const t = this.#clock.position() - this.#settings.offsetMs;
    const rate = this.#clock.rate || 1;
    const found = sceneAt(this.#scenes, t);
    if (!found?.active) {
      if (this.#drawn !== 'empty') this.#clear('empty');
      return found ? (found.scene.from - t) / rate : Infinity;
    }
    const { scene } = found;
    if (this.#layout?.scene !== scene) this.#layout = this.#lay(scene);
    const { layout, spans } = this.#layout;
    const phase = phaseAt(spans, t);
    const key = `${scene.index}:${phase.key}`;
    const rest = (Math.min(phase.next, scene.to) - t) / rate;
    if (!phase.moving && key === this.#drawn) return rest;
    const frame = 1000 / this.#settings.maxFps;
    // 2 ms of slack, or a 60 fps cap on a 60 Hz screen would skip every other frame.
    const due = this.#lastText + frame - 2 - now;
    if (due > 0 && key === this.#drawn) return due;
    this.#clear(key);
    this.#lastText = now;
    this.#ctx.save();
    layout.draw(this.#ctx, t);
    this.#ctx.restore();
    this.frames.text++;
    return phase.moving ? frame - 2 : rest;
  }

  #lay(scene: Scene): { scene: Scene; layout: Layout; spans: Span[] } {
    const { clientWidth: w, clientHeight: h } = this.#root;
    const { insets, reducedMotion } = this.#settings;
    const mx = w * 0.07;
    const my = h * 0.12;
    const box = {
      x: insets.left + mx,
      y: insets.top + my,
      w: Math.max(50, w - insets.left - insets.right - mx * 2),
      h: Math.max(50, h - insets.top - insets.bottom - my * 2),
    };
    const seed = hash(this.#track?.id ?? '') >>> 4;
    const draw = STYLES[reducedMotion ? 'tide' : this.style];
    const layout = draw(scene, { box, palette: this.#palette, shaper: this.#shaper, seed, reducedMotion });
    return { scene, layout, spans: mergeSpans(layout.motion) };
  }

  #clear(key: string): void {
    const ctx = this.#ctx;
    ctx.setTransform(1, 0, 0, 1, 0, 0);
    ctx.clearRect(0, 0, this.#text.width, this.#text.height);
    ctx.setTransform(this.#text.width / this.#root.clientWidth, 0, 0, this.#text.height / this.#root.clientHeight, 0, 0);
    ctx.textAlign = 'left';
    ctx.textBaseline = 'alphabetic';
    this.#drawn = key;
  }

  #drawBackdrop(now: number, playing: boolean): number {
    const { backdropFps, reducedMotion } = this.#settings;
    const still = reducedMotion || backdropFps <= 0 || !this.#backdrop.animated;
    const frame = still ? Infinity : 1000 / backdropFps;
    const since = now - this.#lastBackdrop;
    if (!this.#backdropDirty && (!playing || still)) return Infinity;
    if (!this.#backdropDirty && since < frame - 2) return frame - since;
    // Time only runs while drawing, so the colours go on from where they stopped.
    if (playing && !still) this.#flow = (this.#flow + Math.min(since, 200) / 1000) % BACKDROP_WRAP_S;
    this.#backdrop.draw(this.#flow);
    this.#backdropDirty = false;
    this.#lastBackdrop = now;
    this.frames.backdrop++;
    return frame;
  }
}
