import assert from 'node:assert/strict';
import { test } from 'node:test';
import { PlaybackClock } from '../src/clock.ts';
import { buildScenes, isSupported, normalize, parseLrc, sceneAt, sung } from '../src/lyrics.ts';
import { mergeSpans, phaseAt } from '../src/motion.ts';
import { contrast, hueChroma, makePalette, oklch, type Rgb } from '../src/palette.ts';
import { letters, partition } from '../src/typography.ts';
import { WallpaperSender, type Message } from '../src/bridge.ts';

test('clock runs on, eases small errors and snaps on seek and pause', () => {
  let now = 0;
  const clock = new PlaybackClock(() => now);
  clock.sync(1000, true);
  now = 500;
  assert.equal(clock.position(), 1500);
  clock.sync(1600, true); // 100 ms ahead of what is shown
  assert.equal(clock.position(), 1500);
  now = 1100;
  assert.equal(clock.position(), 2200);
  clock.sync(9000, true);
  assert.equal(clock.position(), 9000);
  clock.sync(9100, false);
  now = 5000;
  assert.equal(clock.position(), 9100);
  clock.sync(100, true, 40, 2);
  assert.equal(clock.position(), 180);
});

test('clock never runs backwards while easing', () => {
  let now = 0;
  const clock = new PlaybackClock(() => now);
  clock.sync(0, true);
  now = 1000;
  clock.sync(760, true);
  let before = clock.position();
  for (let i = 0; i < 80; i++) {
    now += 10;
    assert.ok(clock.position() >= before);
    before = clock.position();
  }
  assert.equal(before, 1560);
});

test('enhanced LRC gives words and syllables', () => {
  const { sync, lines } = parseLrc('[ti:x]\n[00:01.00]<00:01.00>Hel<00:01.20>lo <00:01.50>there <00:02.00>\n[00:03.00]<00:03.00>you');
  assert.equal(sync, 'word');
  assert.deepEqual(lines[0].words.map((w) => [w.text, w.start, w.end]), [['Hello', 1000, 1500], ['there', 1500, 2000]]);
  assert.deepEqual(lines[0].words[0].syllables?.map((s) => s.text), ['Hel', 'lo']);
  assert.equal(lines[1].words[0].end, 3900);
});

test('LRC offset and repeated lines', () => {
  const { lines } = parseLrc('[offset:500]\n[00:10.00][01:10.00]<00:10.00>one <00:11.00>two');
  assert.deepEqual(lines.map((l) => l.words.map((w) => w.start)), [[9500, 10500], [69500, 70500]]);
});

test('only word-timed songs are supported', () => {
  assert.equal(isSupported(parseLrc('[00:01.00]a whole line')), false);
  assert.equal(isSupported(parseLrc('')), false);
  assert.equal(isSupported(null), false);
  // A source that says "word" but times whole lines.
  const fake = normalize({ sync: 'word', lines: [{ start: 0, end: 9, words: [{ start: 0, end: 9, text: 'a whole line' }] }] });
  assert.equal(fake.sync, 'line');
  assert.equal(isSupported(parseLrc('[00:01.00]<00:01.00>hi')), true);
});

test('normalize repairs bad input', () => {
  const w = (text: string, start: number, end: number) => ({ text, start, end });
  const { lines } = normalize({
    sync: 'word',
    lines: [
      { start: 5000, end: 5100, words: [w('b', 5000, 4000), w(' ', 1, 2), w('c', NaN, 3)] },
      { start: 100, end: NaN, words: [w('y', 300, 400), w('x', 100, 200)] },
      { start: 0, end: 0, words: [] },
    ],
  });
  assert.deepEqual(lines.map((l) => l.words.map((x) => x.text)), [['x', 'y'], ['b']]);
  assert.equal(lines[1].words[0].end, 5001);
  assert.equal(lines[0].end, 400);
});

test('sung holds still between syllables', () => {
  const word = { start: 0, end: 400, text: 'abcd', syllables: [{ start: 0, end: 100, text: 'ab' }, { start: 300, end: 400, text: 'cd' }] };
  assert.deepEqual([-1, 50, 200, 350, 500].map((t) => sung(word, t)), [0, 0.25, 0.5, 0.75, 1]);
});

test('scenes never overlap, even when lines do', () => {
  const line = (start: number, end: number) => ({ start, end, words: [{ start, end, text: 'x' }] });
  const scenes = buildScenes([line(1000, 3000), line(2000, 2500), line(2050, 2600), line(20000, 21000)]);
  for (let i = 0; i < scenes.length; i++) {
    assert.ok(scenes[i].from <= scenes[i].leave && scenes[i].leave < scenes[i].to);
    if (i) assert.ok(scenes[i].from >= scenes[i - 1].to);
  }
  assert.equal(sceneAt(scenes, 0)?.active, false);
  assert.equal(sceneAt(scenes, 1500)?.scene.index, 0);
  assert.equal(sceneAt(scenes, 10000)?.active, false);
  assert.equal(sceneAt(scenes, 99999), null);
});

test('phases say when nothing moves', () => {
  const spans = mergeSpans([[50, 60], [0, 10], [5, 20], [30, 30]]);
  assert.deepEqual(spans, [[0, 20], [50, 60]]);
  assert.deepEqual(phaseAt(spans, 30), { moving: false, key: 2, next: 50 });
  assert.equal(phaseAt(spans, 55).moving, true);
  assert.equal(phaseAt(spans, 60).next, Infinity);
});

test('words stay readable on every cover colour', () => {
  const rgb = (text: string) => text.match(/\d+/g)!.map((v) => Number(v) / 255) as Rgb;
  const covers = ['#000000', '#ffffff', '#808080', '#ff0000', '#ffff00', '#00ff00', '#00ffff', '#0000ff', '#ff00ff'];
  for (const a of covers)
    for (const b of covers) {
      const p = makePalette('song', [a, b]);
      for (const back of p.backdrop) {
        assert.ok(contrast(rgb(p.ink), back) >= 4.5, `ink ${a} ${b}`);
        assert.ok(contrast(rgb(p.accent), back) >= 3, `accent ${a} ${b}`);
      }
      for (const tile of p.tiles) assert.ok(contrast(rgb(tile.ink), rgb(tile.fill)) >= 4.5, `tile ${a} ${b}`);
    }
});

test('oklch round trip keeps the hue', () => {
  const hex = '#' + oklch(0.6, 0.1, 200).map((v) => Math.round(v * 255).toString(16).padStart(2, '0')).join('');
  assert.ok(Math.abs(hueChroma(hex)!.hue - 200) < 2);
  assert.equal(hueChroma('red'), null);
});

test('partition balances rows and loses nothing', () => {
  assert.deepEqual(partition([3, 1, 1, 1, 3], 0, 3), [[0], [1, 2, 3], [4]]);
  assert.deepEqual(partition([1], 0.2, 1), [[0]]);
});

test('joined scripts stay whole', () => {
  assert.equal(letters('سماء').length, 1);
  assert.equal(letters('é👩‍🚀').length, 2);
});

test('sender passes on news only', () => {
  const real = Date.now;
  let now = 1000;
  Date.now = () => now;
  try {
    const sent: Message[] = [];
    const sender = new WallpaperSender((m) => sent.push(m));
    const tick = (ms: number, position: number, playing = true) => {
      now += ms;
      sender.position(position, playing);
    };
    tick(0, 0);
    tick(100, 100);
    tick(100, 210);
    assert.equal(sent.length, 1);
    tick(100, 5000); // seek
    tick(100, 5100, false); // pause
    tick(9000, 5100, false);
    assert.equal(sent.length, 3);
    tick(0, 5100);
    tick(5000, 10100); // regular report
    assert.equal(sent.length, 5);
    sender.replay();
    assert.deepEqual(sent.at(-1), sent[4]);
  } finally {
    Date.now = real;
  }
});
