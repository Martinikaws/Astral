/**
 * Follows the player's position between its reports.
 *
 * Reports are rare (play, pause, seek, and one every few seconds), so the clock runs on by
 * itself. Small disagreements are eased out rather than jumped, because a jump of even 50 ms shows
 * as a stutter in a moving word.
 */
const SNAP_MS = 250;
const EASE_MS = 600;

export class PlaybackClock {
  #base = 0;
  #at = 0;
  #playing = false;
  #rate = 1;
  #error = 0;
  readonly #now: () => number;

  constructor(now: () => number = () => performance.now()) {
    this.#now = now;
  }

  get playing(): boolean {
    return this.#playing;
  }

  get rate(): number {
    return this.#rate;
  }

  /** `ageMs`: how long ago the player was at `positionMs`. */
  sync(positionMs: number, playing: boolean, ageMs = 0, rate = 1): void {
    const now = this.#now();
    const shown = this.position();
    const age = Math.max(0, Math.min(ageMs, 600_000));
    const base = positionMs + (playing ? age * rate : 0);
    const error = shown - base;
    // Ease only while playing on; a pause or a seek has to land exactly.
    this.#error = playing && this.#playing && Math.abs(error) < SNAP_MS ? error : 0;
    this.#base = base;
    this.#at = now;
    this.#playing = playing;
    this.#rate = rate;
  }

  position(): number {
    if (!this.#playing) return this.#base;
    const elapsed = this.#now() - this.#at;
    const left = Math.max(0, 1 - elapsed / EASE_MS);
    return this.#base + elapsed * this.#rate + this.#error * left;
  }
}
