import { sung } from '../lyrics.ts';
import { clamp, inCubic, mix, outBack, outExpo, ramp, type Span } from '../motion.ts';
import { font, isRtl } from '../typography.ts';
import type { Box, Style } from './style.ts';

const GROW_MS = 300;
const EARLY_MS = 60;
const TURN_MS = 220;
const PER_PAGE = 7;

/** Every word opens its own tile, sized by how long it is sung, until the line has built a wall. */
export const mosaic: Style = (scene, { box, palette, shaper, seed }) => {
  const { words } = scene.line;
  const rtl = isRtl(words);
  const gap = Math.max(6, box.w * 0.008);
  const texts = words.map((w) => w.text.toLocaleUpperCase());
  const weight = words.map((w, i) => (0.6 + Math.min(w.end - w.start, 1200) / 1200) * Math.sqrt(1 + texts[i].length));
  const boxes: Box[] = [];

  const split = (from: number, to: number, area: Box, depth: number): void => {
    if (to - from === 1) {
      boxes[from] = area;
      return;
    }
    const total = weight.slice(from, to).reduce((a, b) => a + b, 0);
    let at = from + 1;
    let first = weight[from];
    while (at < to - 1 && Math.abs(first + weight[at] - total / 2) < Math.abs(first - total / 2)) first += weight[at++];
    // Keep small tiles usable next to a long held word.
    const share = clamp(first / total, 0.26, 0.74);
    if (area.w > area.h * 1.7) {
      const w = (area.w - gap) * share;
      const near = { ...area, w };
      const far = { ...area, x: area.x + w + gap, w: area.w - gap - w };
      const flip = rtl ? { near: { ...near, x: area.x + area.w - w }, far: { ...far, x: area.x } } : { near, far };
      split(from, at, flip.near, depth + 1);
      split(at, to, flip.far, depth + 1);
    } else {
      const h = (area.h - gap) * share;
      split(from, at, { ...area, h }, depth + 1);
      split(at, to, { ...area, y: area.y + h + gap, h: area.h - gap - h }, depth + 1);
    }
  };

  // Long lines turn the page instead of shrinking the tiles.
  const count = Math.ceil(words.length / PER_PAGE);
  const pages = Array.from({ length: count }, (_, p) => {
    const from = Math.round((p * words.length) / count);
    const to = Math.round(((p + 1) * words.length) / count);
    split(from, to, box, 0);
    return { from, to, leave: Infinity, gone: Infinity };
  });
  pages.forEach((page, p) => {
    const next = pages[p + 1];
    page.gone = next ? words[next.from].start - EARLY_MS + TURN_MS / 2 : scene.to;
    page.leave = next ? page.gone - TURN_MS : scene.leave;
  });

  const tiles = words.map((_, i) => {
    const area = boxes[i];
    const shape = shaper.shape(texts[i], 'condensed');
    const pad = Math.min(area.w, area.h) * 0.1;
    const high = shape.asc + shape.desc;
    // Letters may stretch to fill their tile, within limits that still look like letters.
    const px = Math.min((area.h - pad * 2) / high, ((area.w - pad * 2) / shape.w) * 1.7);
    const stretch = Math.min((area.w - pad * 2) / (shape.w * px), 2.1);
    return { area, shape, px, stretch, color: palette.tiles[(i * 2 + seed + scene.index) % palette.tiles.length], side: (seed + i * 7) % 4 };
  });

  const motion: Span[] = [
    ...words.map((w): Span => [w.start - EARLY_MS, Math.max(w.end, w.start - EARLY_MS + GROW_MS)]),
    ...pages.map((p): Span => [p.leave, p.gone]),
  ];

  return {
    motion,
    draw(ctx, t) {
      for (const page of pages) {
        if (t >= page.gone) continue;
        const out = inCubic(ramp(t, page.leave, page.gone));
        for (let i = page.from; i < page.to; i++) {
          const born = words[i].start - EARLY_MS;
          if (t < born) break;
          const { area, shape, px, stretch, color, side } = tiles[i];
          const open = outExpo(ramp(t, born, born + GROW_MS));
          const land = outBack(ramp(t, born, born + GROW_MS));
          const w = side < 2 ? area.w * open : area.w;
          const h = side < 2 ? area.h : area.h * open;
          const x = side === 1 ? area.x + area.w - w : area.x;
          const y = (side === 3 ? area.y + area.h - h : area.y) - out * box.h * 0.12;
          ctx.save();
          ctx.globalAlpha = 1 - out;
          ctx.beginPath();
          ctx.roundRect(x, y, w, h, gap * 1.4);
          ctx.fillStyle = color.fill;
          ctx.fill();
          ctx.clip();
          ctx.translate(area.x + area.w / 2, area.y + area.h / 2 - out * box.h * 0.12);
          ctx.scale(stretch * mix(0.8, 1, land), mix(0.8, 1, land));
          ctx.font = font('condensed', px);
          ctx.fillStyle = color.ink;
          const base = ((shape.asc - shape.desc) / 2) * px;
          const done = sung(words[i], t) * shape.w;
          for (const g of shape.glyphs) {
            ctx.globalAlpha = (1 - out) * mix(0.4, 1, ramp(done, g.x, g.x + g.w));
            ctx.fillText(g.text, (g.x - shape.w / 2) * px, base);
          }
          ctx.restore();
        }
      }
    },
  };
};
