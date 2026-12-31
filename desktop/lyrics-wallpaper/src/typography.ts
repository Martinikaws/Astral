import type { Word } from './types.ts';

export type Face = 'display' | 'condensed';

export const FACES: Record<Face, { family: string; weight: number }> = {
  display: { family: 'Bricolage Grotesque Variable', weight: 800 },
  condensed: { family: 'Big Shoulders Variable', weight: 900 },
};

export const font = (face: Face, px: number) =>
  `${FACES[face].weight} ${px}px "${FACES[face].family}", "Segoe UI Variable Display", "Segoe UI", system-ui, sans-serif`;

export interface Glyph {
  text: string;
  /** Left edge and width at a font size of 1. */
  x: number;
  w: number;
}

export interface Shape {
  /** All at a font size of 1. */
  w: number;
  asc: number;
  desc: number;
  glyphs: Glyph[];
}

/** Scripts whose letters join or stack. Drawing their letters one by one would break the word. */
const JOINED =
  /[\p{Script=Arabic}\p{Script=Syriac}\p{Script=Devanagari}\p{Script=Bengali}\p{Script=Gurmukhi}\p{Script=Gujarati}\p{Script=Tamil}\p{Script=Telugu}\p{Script=Kannada}\p{Script=Malayalam}\p{Script=Sinhala}\p{Script=Thai}\p{Script=Khmer}\p{Script=Myanmar}\p{Script=Mongolian}]/u;
const RTL = /[\p{Script=Arabic}\p{Script=Hebrew}\p{Script=Syriac}\p{Script=Thaana}]/u;

const segmenter = new Intl.Segmenter(undefined, { granularity: 'grapheme' });

export function letters(text: string): string[] {
  return JOINED.test(text) || RTL.test(text) ? [text] : [...segmenter.segment(text)].map((s) => s.segment);
}

export const isRtl = (words: Word[]) => words.filter((w) => RTL.test(w.text)).length * 2 > words.length;

const REF = 100;

export class Shaper {
  readonly #ctx: CanvasRenderingContext2D;
  readonly #cache = new Map<string, Shape>();

  constructor(ctx: CanvasRenderingContext2D) {
    this.#ctx = ctx;
  }

  clear(): void {
    this.#cache.clear();
  }

  shape(text: string, face: Face): Shape {
    const key = face + text;
    const known = this.#cache.get(key);
    if (known) return known;
    if (this.#cache.size > 2000) this.#cache.clear();
    const ctx = this.#ctx;
    ctx.font = font(face, REF);
    ctx.textAlign = 'left';
    ctx.textBaseline = 'alphabetic';
    const all = ctx.measureText(text);
    const glyphs: Glyph[] = [];
    let before = '';
    let x = 0;
    for (const g of letters(text)) {
      before += g;
      // Measuring the text so far, rather than each letter, keeps the kerning.
      const right = ctx.measureText(before).width / REF;
      glyphs.push({ text: g, x, w: right - x });
      x = right;
    }
    const shape: Shape = {
      w: Math.max(all.width, 1) / REF,
      asc: Math.max(all.actualBoundingBoxAscent, 20) / REF,
      desc: Math.max(all.actualBoundingBoxDescent, 0) / REF,
      glyphs,
    };
    this.#cache.set(key, shape);
    return shape;
  }
}

/** Splits items into `count` consecutive groups with the widest group as narrow as possible. */
export function partition(widths: number[], gap: number, count: number): number[][] {
  const n = widths.length;
  const sum = [0];
  for (const w of widths) sum.push(sum[sum.length - 1] + w);
  const width = (a: number, b: number) => sum[b] - sum[a] + gap * (b - a - 1);
  // best[k][i]: narrowest possible widest group when the first i items make k groups.
  const best = [Array.from({ length: n + 1 }, (_, i) => (i === 0 ? 0 : Infinity))];
  const cut: number[][] = [[]];
  for (let k = 1; k <= count; k++) {
    best.push(new Array<number>(n + 1).fill(Infinity));
    cut.push(new Array<number>(n + 1).fill(0));
    for (let i = k; i <= n; i++) {
      for (let j = k - 1; j < i; j++) {
        const cost = Math.max(best[k - 1][j], width(j, i));
        if (cost < best[k][i]) {
          best[k][i] = cost;
          cut[k][i] = j;
        }
      }
    }
  }
  const groups: number[][] = [];
  for (let k = count, i = n; k > 0; k--) {
    const j = cut[k][i];
    groups.unshift(Array.from({ length: i - j }, (_, x) => j + x));
    i = j;
  }
  return groups;
}
