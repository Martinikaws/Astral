import type { Scene } from '../lyrics.ts';
import type { Palette } from '../palette.ts';
import type { Span } from '../motion.ts';
import type { Shaper } from '../typography.ts';

export interface Box {
  x: number;
  y: number;
  w: number;
  h: number;
}

export interface Env {
  /** The part of the screen that words may use. */
  box: Box;
  palette: Palette;
  shaper: Shaper;
  /** Stable per song, for choices that should not change on a replay. */
  seed: number;
  reducedMotion: boolean;
}

/**
 * A line laid out for one screen. `draw` depends on `t` alone, so seeking, pausing and looping
 * need no special handling, and `motion` lists every moment at which its result changes.
 */
export interface Layout {
  motion: Span[];
  draw(ctx: CanvasRenderingContext2D, t: number): void;
}

export type Style = (scene: Scene, env: Env) => Layout;
