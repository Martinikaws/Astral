import { sung } from '../lyrics.ts';
import { inCubic, mix, outExpo, ramp, smooth, type Span } from '../motion.ts';
import { font, isRtl, partition } from '../typography.ts';
import type { Style } from './style.ts';

const OPEN_MS = 200;
const EARLY_MS = 90;
const CLOSE_MS = 300;
const ENTER_MS = 380;

/** The line fills the screen edge to edge. The word being sung pushes the others together. */
export const accordion: Style = (scene, { box, palette, shaper }) => {
  const { words } = scene.line;
  const texts = words.map((w) => w.text.toLocaleUpperCase());
  const shapes = texts.map((x) => shaper.shape(x, 'condensed'));
  const rtl = isRtl(words);
  const gapAt = (px: number) => px * 0.14;

  // As many rows as keep the letters near their natural width.
  const natural = shapes.reduce((sum, s) => sum + s.w + 0.14, 0);
  const ideal = Math.sqrt((natural * box.h) / 0.8 / (box.w * 1.15));
  const rows = partition(shapes.map((s) => s.w), 0.14, Math.max(1, Math.min(4, words.length, Math.round(ideal))));

  // Room for the tallest letters of each row: accents and other scripts rise above Latin capitals.
  const deep = rows.map((r) => Math.max(0.02, ...r.map((i) => shapes[i].desc)));
  const high = rows.map((r, n) => Math.max(0.8, Math.max(...r.map((i) => shapes[i].asc)) + deep[n]));

  const opening = (i: number, t: number) => {
    const { start, end } = words[i];
    return smooth(ramp(t, start - EARLY_MS, start - EARLY_MS + OPEN_MS)) * (1 - smooth(ramp(t, end, end + CLOSE_MS)));
  };

  const motion: Span[] = [
    [scene.from, scene.from + ENTER_MS + rows.length * 40],
    ...words.map((w): Span => [w.start - EARLY_MS, Math.max(w.end + CLOSE_MS, w.start - EARLY_MS + OPEN_MS)]),
    [scene.leave, scene.to],
  ];

  return {
    motion,
    draw(ctx, t) {
      const open = words.map((_, i) => opening(i, t));
      const out = inCubic(ramp(t, scene.leave, scene.to));
      const lead = box.h * 0.03;
      const heights = rows.map((r) => 1 + 0.9 * Math.max(...r.map((i) => open[i])));
      // Short lines would make letters far too tall, so they use less of the height.
      const room = Math.min(box.h, rows.length * box.h * 0.46) - lead * (rows.length - 1);
      const unit = room / heights.reduce((a, b) => a + b, 0);
      let y = box.y + (box.h - room - lead * (rows.length - 1)) / 2;

      rows.forEach((row, r) => {
        const h = heights[r] * unit;
        const px = h / high[r];
        const gap = gapAt(px);
        const enter = outExpo(ramp(t, scene.from + r * 40, scene.from + r * 40 + ENTER_MS));
        const loose = row.reduce((sum, i) => sum + shapes[i].w * px, 0) + gap * (row.length - 1);
        const width = Math.min(box.w, loose * 1.9) * mix(0.7, 1, enter) * (1 - out * 0.3);
        const parts = row.map((i) => shapes[i].w * (0.7 + 1.5 * open[i]));
        const total = parts.reduce((a, b) => a + b, 0);
        const free = width - gap * (row.length - 1);
        let x = box.x + (box.w - width) / 2;
        const order = rtl ? row.map((_, n) => row.length - 1 - n) : row.map((_, n) => n);
        ctx.font = font('condensed', px);
        for (const n of order) {
          const i = row[n];
          const shape = shapes[i];
          const wide = (free * parts[n]) / total;
          const done = sung(words[i], t) * shape.w;
          // Inside the word, the letter being sung opens too.
          const share = shape.glyphs.map((g) => {
            const near = 1 - Math.min(1, Math.abs(done - (g.x + g.w / 2)) / 0.6);
            return g.w * (1 + 1.3 * smooth(near) * open[i]);
          });
          const all = share.reduce((a, b) => a + b, 0) || 1;
          let gx = x;
          shape.glyphs.forEach((g, k) => {
            const gw = (wide * share[k]) / all;
            const lit = ramp(done, g.x, g.x + g.w);
            ctx.save();
            ctx.translate(gx, y + h - deep[r] * px);
            ctx.scale(g.w > 0 ? gw / (g.w * px) : 1, 1);
            ctx.globalAlpha = enter * (1 - out) * mix(0.26, 1, lit);
            ctx.fillStyle = palette.ink;
            ctx.fillText(g.text, 0, 0);
            if (open[i] > 0 && lit > 0) {
              ctx.globalAlpha = enter * (1 - out) * open[i] * lit;
              ctx.fillStyle = palette.accent;
              ctx.fillText(g.text, 0, 0);
            }
            ctx.restore();
            gx += gw;
          });
          x += wide + gap;
        }
        y += h + lead;
      });
    },
  };
};
