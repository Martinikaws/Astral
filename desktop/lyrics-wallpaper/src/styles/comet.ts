import { sung } from '../lyrics.ts';
import { clamp, inCubic, mix, outExpo, ramp, smooth, type Span } from '../motion.ts';
import { font, isRtl } from '../typography.ts';
import type { Style } from './style.ts';

const TRAVEL_MS = 340;
const EARLY_MS = 90;
const TAIL_MS = 700;
/** Size of a word by how many words ago it was sung. */
const FADE = [1, 0.4, 0.26, 0.18, 0.12];
const size = (ago: number) => (ago < 0 ? 0.3 : (FADE[ago] ?? 0.08));
const strength = (ago: number) => (ago < 0 ? 0 : ago === 0 ? 1 : ago < 4 ? 0.72 - ago * 0.16 : 0);

/** Words fly along a wide arc. The one being sung is the head, the last few trail behind it. */
export const comet: Style = (scene, { box, palette, shaper }) => {
  const { words } = scene.line;
  const shapes = words.map((w) => shaper.shape(w.text, 'display'));
  const full = shapes.map((s) => Math.min((box.w * 0.6) / s.w, box.h * 0.55));
  const dir = isRtl(words) ? -1 : 1;
  const radius = box.w * 1.15;
  const cx = box.x + box.w * 0.5;
  const apex = box.y + box.h * 0.56;

  /** Middle of word `j` along the arc while word `head` is being sung. */
  const place = (j: number, head: number) => {
    const w = (k: number) => shapes[k].w * full[k] * size(head - k);
    const step = j < head ? 1 : -1;
    let x = 0;
    for (let k = j; k !== head; k += step) x += (w(k) + w(k + step)) / 2 + box.w * 0.022;
    return j < head ? -x : x + (j > head ? box.w * 0.25 : 0);
  };

  const travel = words.map((w): Span => [w.start - EARLY_MS, w.start - EARLY_MS + TRAVEL_MS]);
  const motion: Span[] = [
    ...travel,
    ...words.map((w): Span => [w.start, w.end]),
    ...words.map((w): Span => [w.start, w.start + TAIL_MS]),
    [scene.leave, scene.to],
  ];

  return {
    motion,
    draw(ctx, t) {
      let head = 0;
      while (head + 1 < words.length && t >= travel[head + 1][0]) head++;
      const k = outExpo(ramp(t, ...travel[head]));
      const out = inCubic(ramp(t, scene.leave, scene.to));
      const drift = -out * box.w * 0.25;

      const headPx = full[head];
      const tail = (1 - ramp(t, words[head].start, words[head].start + TAIL_MS)) * k * (1 - out);
      if (tail > 0.01) {
        // A tapered streak on the same arc, ending behind the head.
        const from = -box.w * 0.75;
        const to = (-shapes[head].w * headPx) / 2;
        const lift = headPx * 0.3;
        const edge = (side: number, a: number) => {
          const x = mix(from, to, a);
          const r = radius + lift + side * a * headPx * 0.16;
          return [cx + dir * r * Math.sin(x / radius), apex + radius - r * Math.cos(x / radius)] as const;
        };
        const glow = ctx.createLinearGradient(...edge(0, 0), ...edge(0, 1));
        glow.addColorStop(0, 'transparent');
        glow.addColorStop(0.8, palette.accent);
        glow.addColorStop(1, 'transparent');
        ctx.fillStyle = glow;
        ctx.globalAlpha = tail * 0.5;
        ctx.beginPath();
        for (let i = 0; i <= 12; i++) ctx.lineTo(...edge(1, i / 12));
        for (let i = 12; i >= 0; i--) ctx.lineTo(...edge(-1, i / 12));
        ctx.fill();
      }

      for (let j = Math.max(0, head - 5); j <= head; j++) {
        const was = Math.max(head - 1, 0);
        const first = head === 0;
        const scale = first ? mix(0.3, 1, k) : mix(size(was - j), size(head - j), k);
        const alpha = (first ? k : mix(strength(was - j), strength(head - j), k)) * (1 - out);
        if (alpha <= 0.01) continue;
        const middle = (first ? (1 - k) * box.w * 0.3 : mix(place(j, was), place(j, head), k)) + drift;
        const px = full[j] * scale;
        const shape = shapes[j];
        const done = sung(words[j], t) * shape.w;
        ctx.font = font('display', px);
        for (const g of shape.glyphs) {
          const mid = g.x + g.w / 2;
          const angle = (dir * (middle + dir * (mid - shape.w / 2) * px)) / radius;
          const heat = j === head ? 1 - clamp(Math.abs(done - mid) / 0.7) : 0;
          const r = radius + smooth(heat) * px * 0.07;
          ctx.save();
          ctx.translate(cx + r * Math.sin(angle), apex + radius - r * Math.cos(angle));
          ctx.rotate(angle);
          ctx.globalAlpha = alpha * (j === head && mid > done ? 0.55 : 1);
          ctx.fillStyle = palette.ink;
          ctx.fillText(g.text, (-g.w / 2) * px, 0);
          if (heat > 0 && t < words[j].end) {
            ctx.globalAlpha = alpha * smooth(heat);
            ctx.fillStyle = palette.accent;
            ctx.fillText(g.text, (-g.w / 2) * px, 0);
          }
          ctx.restore();
        }
      }
    },
  };
};
