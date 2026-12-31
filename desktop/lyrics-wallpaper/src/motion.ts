export const clamp = (x: number, lo = 0, hi = 1) => Math.min(hi, Math.max(lo, x));
export const mix = (a: number, b: number, k: number) => a + (b - a) * k;
/** 0 to 1 as `t` goes from `a` to `b`. */
export const ramp = (t: number, a: number, b: number) => (b <= a ? (t >= b ? 1 : 0) : clamp((t - a) / (b - a)));
export const outExpo = (k: number) => (k >= 1 ? 1 : 1 - 2 ** (-10 * k));
export const outBack = (k: number) => 1 + 2.4 * (k - 1) ** 3 + 1.4 * (k - 1) ** 2;
export const inCubic = (k: number) => k ** 3;
export const smooth = (k: number) => k * k * (3 - 2 * k);

export type Span = [from: number, to: number];

/** Sorts and joins overlapping spans. */
export function mergeSpans(spans: Span[]): Span[] {
  const out: Span[] = [];
  for (const [a, b] of spans.filter((s) => s[1] > s[0]).sort((p, q) => p[0] - q[0])) {
    const last = out[out.length - 1];
    if (last && a <= last[1]) last[1] = Math.max(last[1], b);
    else out.push([a, b]);
  }
  return out;
}

export interface Phase {
  moving: boolean;
  /** Changes whenever a span starts or ends, so a rest is drawn exactly once. */
  key: number;
  /** When the next span starts. Infinity if none does. */
  next: number;
}

export function phaseAt(spans: Span[], t: number): Phase {
  for (let i = 0; i < spans.length; i++) {
    if (t < spans[i][0]) return { moving: false, key: i * 2, next: spans[i][0] };
    if (t < spans[i][1]) return { moving: true, key: i * 2 + 1, next: t };
  }
  return { moving: false, key: spans.length * 2, next: Infinity };
}
