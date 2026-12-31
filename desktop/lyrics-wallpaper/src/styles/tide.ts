import { sung } from '../lyrics.ts';
import { clamp, inCubic, mix, outExpo, ramp, type Span } from '../motion.ts';
import { font, isRtl, partition } from '../typography.ts';
import type { Style } from './style.ts';

const ENTER_MS = 420;
const GAP = 0.24;
const ROW = 0.98;

/** The whole line stands as a faint poster, and each word fills up like a glass while it is sung. */
export const tide: Style = (scene, { box, palette, shaper, reducedMotion }) => {
  const { words } = scene.line;
  const shapes = words.map((w) => shaper.shape(w.text, 'display'));
  const widths = shapes.map((s) => s.w);
  const rtl = isRtl(words);

  // Try each number of rows and keep the one that fills most of the box.
  let rows: { items: number[]; px: number }[] = [];
  let scale = 1;
  let area = -1;
  for (let n = 1; n <= Math.min(5, words.length); n++) {
    const tried = partition(widths, GAP, n).map((items) => {
      const w = items.reduce((sum, i) => sum + widths[i], 0) + GAP * (items.length - 1);
      return { items, px: Math.min(box.w / w, box.h * 0.5) };
    });
    const height = tried.reduce((sum, r) => sum + r.px * ROW, 0);
    const fit = Math.min(1, box.h / height);
    const covered = tried.reduce((sum, r) => sum + r.px * r.px * r.items.reduce((q, i) => q + widths[i], 0), 0) * fit * fit;
    if (covered > area) [rows, scale, area] = [tried, fit, covered];
  }

  const placed: { i: number; x: number; y: number; px: number; row: number }[] = [];
  const total = rows.reduce((sum, r) => sum + r.px * ROW * scale, 0);
  let y = box.y + (box.h - total) / 2;
  rows.forEach((r, row) => {
    const px = r.px * scale;
    const w = (r.items.reduce((sum, i) => sum + widths[i], 0) + GAP * (r.items.length - 1)) * px;
    let x = box.x + (box.w - w) / 2;
    for (const i of rtl ? [...r.items].reverse() : r.items) {
      placed.push({ i, x, y: y + px * 0.76, px, row });
      x += (widths[i] + GAP) * px;
    }
    y += px * ROW;
  });

  const motion: Span[] = [
    [scene.from, scene.from + ENTER_MS + rows.length * 50],
    ...words.map((w): Span => [w.start, w.end]),
    [scene.leave, scene.to],
  ];

  return {
    motion,
    draw(ctx, t) {
      const out = inCubic(ramp(t, scene.leave, scene.to));
      for (const { i, x, y, px, row } of placed) {
        const word = words[i];
        const shape = shapes[i];
        const enter = outExpo(ramp(t, scene.from + row * 50, scene.from + row * 50 + ENTER_MS));
        const level = sung(word, t);
        const dx = reducedMotion ? 0 : (row % 2 ? 1 : -1) * ((1 - enter) * px * 0.5 - out * px * 0.35);
        ctx.font = font('display', px);
        ctx.fillStyle = palette.ink;
        ctx.globalAlpha = 0.2 * clamp(enter) * (1 - out);
        if (level < 1) ctx.fillText(word.text, x + dx, y);
        if (level <= 0) continue;
        ctx.globalAlpha = 1 - out;
        if (level >= 1 || reducedMotion) {
          ctx.globalAlpha *= level;
          ctx.fillText(word.text, x + dx, y);
          continue;
        }
        const top = y - (shape.asc + 0.03) * px;
        const bottom = y + (shape.desc + 0.03) * px;
        const surface = mix(bottom, top, level);
        const swell = 0.05 * px * Math.sin(Math.PI * level);
        const left = x + dx - 0.05 * px;
        const right = x + dx + (shape.w + 0.05) * px;
        ctx.save();
        ctx.beginPath();
        ctx.moveTo(left, bottom);
        const steps = 14;
        for (let k = 0; k <= steps; k++) {
          const wx = mix(left, right, k / steps);
          ctx.lineTo(wx, surface + swell * Math.sin(wx / (px * 0.16) + t / 130));
        }
        ctx.lineTo(right, bottom);
        ctx.closePath();
        ctx.clip();
        ctx.fillStyle = palette.accent;
        ctx.fillText(word.text, x + dx, y);
        // Colour settles from accent to ink over the last part of the word.
        ctx.globalAlpha *= ramp(level, 0.55, 1);
        ctx.fillStyle = palette.ink;
        ctx.fillText(word.text, x + dx, y);
        ctx.restore();
      }
    },
  };
};
