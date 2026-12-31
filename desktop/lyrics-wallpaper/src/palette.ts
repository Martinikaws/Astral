export type Rgb = [number, number, number];

export interface Tile {
  fill: string;
  ink: string;
}

export interface Palette {
  /** Background colours, all dark enough for `ink`. */
  backdrop: [Rgb, Rgb, Rgb, Rgb];
  ink: string;
  accent: string;
  tiles: Tile[];
}

const clamp01 = (x: number) => Math.min(1, Math.max(0, x));
const toLinear = (c: number) => (c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4);
const toGamma = (c: number) => (c <= 0.0031308 ? c * 12.92 : 1.055 * c ** (1 / 2.4) - 0.055);

export function hash(text: string): number {
  let h = 2166136261;
  for (let i = 0; i < text.length; i++) h = Math.imul(h ^ text.charCodeAt(i), 16777619);
  return h >>> 0;
}

/** OKLCH to sRGB (0..1), lowering chroma until the colour exists on a screen. */
export function oklch(l: number, c: number, hue: number): Rgb {
  for (let chroma = c; ; chroma -= 0.01) {
    const k = Math.max(0, chroma);
    const a = k * Math.cos((hue * Math.PI) / 180);
    const b = k * Math.sin((hue * Math.PI) / 180);
    const x = (l + 0.3963377774 * a + 0.2158037573 * b) ** 3;
    const y = (l - 0.1055613458 * a - 0.0638541728 * b) ** 3;
    const z = (l - 0.0894841775 * a - 1.291485548 * b) ** 3;
    const rgb: Rgb = [
      4.0767416621 * x - 3.3077115913 * y + 0.2309699292 * z,
      -1.2684380046 * x + 2.6097574011 * y - 0.3413193965 * z,
      -0.0041960863 * x - 0.7034186147 * y + 1.707614701 * z,
    ];
    if (k === 0 || rgb.every((v) => v >= -0.001 && v <= 1.001)) return rgb.map((v) => clamp01(toGamma(clamp01(v)))) as Rgb;
  }
}

export function hueChroma(hex: string): { hue: number; chroma: number } | null {
  const m = /^#?([0-9a-f]{6})$/i.exec(hex.trim());
  if (!m) return null;
  const n = parseInt(m[1], 16);
  const [r, g, b] = [n >> 16, (n >> 8) & 255, n & 255].map((v) => toLinear(v / 255));
  const x = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b);
  const y = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b);
  const z = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b);
  const a = 1.9779984951 * x - 2.428592205 * y + 0.4505937099 * z;
  const bb = 0.0259040371 * x + 0.7827717662 * y - 0.808675766 * z;
  return { hue: ((Math.atan2(bb, a) * 180) / Math.PI + 360) % 360, chroma: Math.hypot(a, bb) };
}

export const css = (c: Rgb) => `rgb(${c.map((v) => Math.round(v * 255)).join(' ')})`;

export function contrast(a: Rgb, b: Rgb): number {
  const lum = (c: Rgb) => 0.2126 * toLinear(c[0]) + 0.7152 * toLinear(c[1]) + 0.0722 * toLinear(c[2]);
  const [hi, lo] = [lum(a), lum(b)].sort((p, q) => q - p);
  return (hi + 0.05) / (lo + 0.05);
}

/** Takes hues from the cover and sets lightness itself, so words stay readable on any cover. */
export function makePalette(seed: string, colors: string[] = []): Palette {
  const parsed = colors.map(hueChroma).filter((c) => c !== null);
  const vivid = parsed.filter((c) => c.chroma > 0.03);
  const grey = parsed.length > 0 && vivid.length === 0;
  const h1 = vivid[0]?.hue ?? hash(seed) % 360;
  const far = vivid.find((c) => Math.abs(((c.hue - h1 + 540) % 360) - 180) > 35);
  const h2 = far?.hue ?? (h1 + 55 + (hash(seed + '2') % 50)) % 360;
  const k = grey ? 0.12 : 1;
  const pop = (h1 + 180 + (hash(seed + '3') % 60) - 30 + 360) % 360;
  const tile = (l: number, c: number, h: number): Tile => ({
    fill: css(oklch(l, c * k, h)),
    ink: css(l > 0.6 ? oklch(0.2, 0.06 * k, h) : oklch(0.97, 0.03 * k, h)),
  });
  return {
    backdrop: [
      oklch(0.2, 0.08 * k, h1),
      oklch(0.42, 0.17 * k, h1),
      oklch(0.45, 0.17 * k, h2),
      oklch(0.27, 0.11 * k, h2),
    ],
    ink: css(oklch(0.97, 0.02 * k, h1)),
    accent: css(oklch(0.84, 0.16 * k, pop)),
    tiles: [
      tile(0.83, 0.15, h2),
      tile(0.3, 0.12, h1),
      tile(0.93, 0.04, h1),
      tile(0.76, 0.16, pop),
      tile(0.42, 0.17, h2),
    ],
  };
}
