import type { Line, Lyrics, Sync, Word } from './types.ts';

/** Share of lines that must have word timings; a few plain ad-libs don't disqualify a song. */
const WORD_SYNC_SHARE = 0.6;

export function isSupported(lyrics: Lyrics | null | undefined): lyrics is Lyrics {
  return !!lyrics && lyrics.sync === 'word' && lyrics.lines.length > 0;
}

/**
 * Makes lyrics from any source safe to draw: sorted, no empty words, no negative lengths, and
 * `sync` corrected when the source claims word timing but gives one timing per line.
 */
export function normalize(input: Lyrics): Lyrics {
  const lines: Line[] = [];
  for (const line of input.lines) {
    const words = line.words
      .filter((w) => w.text.trim() !== '' && Number.isFinite(w.start) && Number.isFinite(w.end))
      .map((w): Word => ({ ...w, text: w.text.trim(), end: Math.max(w.end, w.start + 1) }))
      .sort((a, b) => a.start - b.start);
    if (words.length === 0) continue;
    const last = words.reduce((m, w) => Math.max(m, w.end), 0);
    lines.push({ start: words[0].start, end: Math.max(last, Number.isFinite(line.end) ? line.end : 0), words });
  }
  lines.sort((a, b) => a.start - b.start);

  let sync: Sync = input.sync;
  if (sync === 'word') {
    const timed = lines.filter((l) => l.words.length > 1 || !/\s/.test(l.words[0].text)).length;
    if (lines.length === 0 || timed / lines.length < WORD_SYNC_SHARE) sync = lines.length ? 'line' : 'none';
  }
  return { sync, lines };
}

/** How much of a word has been sung, 0 to 1. Rests between syllables hold still. */
export function sung(word: Word, t: number): number {
  if (t <= word.start) return 0;
  if (t >= word.end) return 1;
  const parts = word.syllables;
  if (!parts || parts.length === 0) return (t - word.start) / (word.end - word.start);
  const total = parts.reduce((n, s) => n + s.text.length, 0) || 1;
  let before = 0;
  for (const s of parts) {
    if (t < s.start) return before / total;
    if (t < s.end) return (before + (s.text.length * (t - s.start)) / (s.end - s.start)) / total;
    before += s.text.length;
  }
  return 1;
}

/** A line with the stretch of the song in which it is on screen. */
export interface Scene {
  line: Line;
  index: number;
  from: number;
  /** When it starts to leave. */
  leave: number;
  to: number;
}

const LEAD_MS = 140;
const HOLD_MS = 1400;
const LEAVE_MS = 260;
const MIN_LEAVE_MS = 80;

/** Lines never share the screen: each one is gone when the next arrives. */
export function buildScenes(lines: Line[]): Scene[] {
  const scenes: Scene[] = [];
  for (let i = 0; i < lines.length; i++) {
    const line = lines[i];
    const from = Math.max(line.start - LEAD_MS, scenes[i - 1]?.to ?? 0);
    const next = lines[i + 1];
    const to = Math.max(from + 1, Math.min(line.end + HOLD_MS, next ? next.start - LEAD_MS : Infinity));
    const spare = to - line.words[line.words.length - 1].end;
    const leave = to - Math.min(to - from, Math.max(MIN_LEAVE_MS, Math.min(LEAVE_MS, spare)));
    scenes.push({ line, index: i, from, leave, to });
  }
  return scenes;
}

/** The scene at `t`, or the next one, with `active` telling which. Null after the last. */
export function sceneAt(scenes: Scene[], t: number): { scene: Scene; active: boolean } | null {
  let lo = 0;
  let hi = scenes.length;
  while (lo < hi) {
    const mid = (lo + hi) >> 1;
    if (scenes[mid].to <= t) lo = mid + 1;
    else hi = mid;
  }
  const scene = scenes[lo];
  return scene ? { scene, active: t >= scene.from } : null;
}

const LINE_TAG = /^\s*\[(\d+):(\d{1,2}(?:[.:]\d{1,3})?)\]/;
const WORD_TAG = /<(\d+):(\d{1,2}(?:[.:]\d{1,3})?)>/g;
const toMs = (m: string, s: string) => Math.round((Number(m) * 60 + Number(s.replace(':', '.'))) * 1000);

/** Reads LRC, and enhanced LRC with `<mm:ss.xx>` before each word. */
export function parseLrc(text: string): Lyrics {
  const rows: { start: number; body: string }[] = [];
  let shift = 0;
  for (const raw of text.split(/\r?\n/)) {
    const offset = /^\s*\[offset:\s*([+-]?\d+)\s*\]/i.exec(raw);
    if (offset) shift = Number(offset[1]);
    let body = raw;
    const starts: number[] = [];
    for (let m = LINE_TAG.exec(body); m; m = LINE_TAG.exec(body)) {
      starts.push(toMs(m[1], m[2]));
      body = body.slice(m[0].length);
    }
    // A repeated chorus lists several times on one row; word tags are only right for the first.
    for (const start of starts) rows.push({ start, body });
  }
  rows.sort((a, b) => a.start - b.start);

  let timed = false;
  const lines: Line[] = [];
  rows.forEach((row, i) => {
    const next = rows[i + 1]?.start ?? row.start + 4000;
    const tags = [...row.body.matchAll(WORD_TAG)];
    if (tags.length === 0) {
      const words = row.body.trim();
      if (words) lines.push({ start: row.start, end: next, words: [{ start: row.start, end: next, text: words }] });
      return;
    }
    timed = true;
    const delta = row.start - toMs(tags[0][1], tags[0][2]);
    // Repeats carry the first pass's word tags; move them to this pass.
    const move = Math.abs(delta) > 2000 ? delta : 0;
    const words: Word[] = [];
    // A tag that follows letters directly splits a word into syllables.
    let glued = false;
    tags.forEach((tag, k) => {
      const from = tag.index + tag[0].length;
      const piece = row.body.slice(from, tags[k + 1]?.index ?? row.body.length);
      const start = toMs(tag[1], tag[2]) + move;
      const following = tags[k + 1];
      const end = following ? toMs(following[1], following[2]) + move : Math.max(start + 1, Math.min(next, start + 900));
      const clean = piece.trim();
      const previous = words[words.length - 1];
      if (clean && glued && previous && !/^\s/.test(piece) && !/\s/.test(clean)) {
        previous.syllables ??= [{ start: previous.start, end: previous.end, text: previous.text }];
        previous.syllables.push({ start, end, text: clean });
        previous.text += clean;
        previous.end = end;
      } else if (clean) {
        const parts = clean.split(/\s+/);
        const step = (end - start) / parts.length;
        parts.forEach((p, n) => words.push({ start: start + n * step, end: start + (n + 1) * step, text: p }));
      }
      glued = clean !== '' && !/\s$/.test(piece);
    });
    if (words.length) lines.push({ start: words[0].start, end: words[words.length - 1].end, words });
  });

  // LRC's offset: positive makes lyrics appear sooner.
  const at = <T extends { start: number; end: number }>(x: T): T => ({ ...x, start: x.start - shift, end: x.end - shift });
  const moved = lines.map((l) => ({
    ...at(l),
    words: l.words.map((w) => ({ ...at(w), ...(w.syllables ? { syllables: w.syllables.map(at) } : {}) })),
  }));
  return normalize({ sync: timed ? 'word' : moved.length ? 'line' : 'none', lines: moved });
}
