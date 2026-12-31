// Checks the drawing itself in Chromium: `npm run build && npm run test:browser`. Needs Playwright on the machine.
import assert from 'node:assert/strict';
import { createRequire } from 'node:module';
import { fileURLToPath } from 'node:url';

const { chromium } = createRequire(import.meta.url)('playwright');
const browser = await chromium.launch();
const page = await browser.newPage({ viewport: { width: 1280, height: 720 } });
const errors = [];
page.on('pageerror', (e) => errors.push(String(e)));
await page.goto(new URL('../dist/demo.html', import.meta.url).href);
await page.evaluate(() => document.fonts.ready);

const result = await page.evaluate(async () => {
  const { wallpaper, samples, pause } = window.demo;
  pause();
  const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
  const [, text] = document.querySelectorAll('#wallpaper canvas');
  const ink = () => {
    const { data } = text.getContext('2d').getImageData(0, 0, text.width, text.height);
    let n = 0;
    let edge = 0;
    for (let i = 3; i < data.length; i += 4) {
      if (data[i] === 0) continue;
      n++;
      const x = ((i - 3) / 4) % text.width;
      if (x === 0 || x === text.width - 1) edge++;
    }
    return { n, edge };
  };
  const count = async (ms) => {
    const before = { ...wallpaper.frames };
    await sleep(ms);
    return { text: wallpaper.frames.text - before.text, backdrop: wallpaper.frames.backdrop - before.backdrop };
  };
  const out = { drawn: [], status: {} };
  const song = samples[0];
  for (const style of ['tide', 'comet', 'mosaic', 'accordion']) {
    wallpaper.setTrack(song.track, song.lyrics);
    wallpaper.setSettings({ style });
    for (const [s, sample] of samples.slice(0, 3).entries()) {
      wallpaper.setTrack(sample.track, sample.lyrics);
      for (const line of sample.lyrics.lines) {
        wallpaper.setPosition(line.words.at(-1).start + 60, false);
        await sleep(40);
        out.drawn.push({ style, s, line: line.words.map((w) => w.text).join(' '), ...ink() });
      }
    }
    // A pause draws once and then nothing.
    await sleep(60);
    out[style] = await count(400);
  }
  // Seeking away and back gives the same picture.
  wallpaper.setTrack(song.track, song.lyrics);
  const shot = async (t) => (wallpaper.setPosition(t, false), await sleep(60), text.toDataURL());
  const a = await shot(3300);
  await shot(9000);
  out.sameAfterSeek = a === (await shot(3300));

  // The long rest after the sixth line: words done and gone, only the background moves.
  const rest = song.lyrics.lines[5].end + 1500;
  wallpaper.setPosition(rest, true);
  await sleep(100);
  out.rest = await count(600);
  wallpaper.setSettings({ style: 'tide' });
  wallpaper.setPosition(song.lyrics.lines[4].start, true);
  await sleep(100);
  out.moving = await count(1000);
  wallpaper.setVisible(false);
  out.status.hidden = wallpaper.status;
  await sleep(50);
  out.hidden = await count(400);
  wallpaper.setVisible(true);
  wallpaper.setTrack(samples[3].track, samples[3].lyrics);
  out.status.lineOnly = wallpaper.status;
  out.unsupported = await count(400);
  wallpaper.setTrack(null, null);
  out.status.none = wallpaper.status;
  return out;
});
await browser.close();

console.log(JSON.stringify({ ...result, drawn: `${result.drawn.length} pictures` }, null, 1));
assert.deepEqual(errors, []);
for (const d of result.drawn) {
  assert.ok(d.n > 2000, `nothing drawn: ${JSON.stringify(d)}`);
  // Comet's old words may leave the screen; the other styles must fit.
  if (d.style !== 'comet') assert.equal(d.edge, 0, `cut off: ${JSON.stringify(d)}`);
}
const none = { text: 0, backdrop: 0 };
for (const style of ['tide', 'comet', 'mosaic', 'accordion']) assert.deepEqual(result[style], none, `${style} draws while paused`);
assert.ok(result.sameAfterSeek);
assert.equal(result.rest.text, 0);
assert.ok(result.rest.backdrop > 0 && result.rest.backdrop <= 14);
assert.ok(result.moving.text > 5 && result.moving.text <= 62 && result.moving.backdrop <= 22);
assert.deepEqual(result.hidden, none);
assert.deepEqual(result.unsupported, none);
assert.deepEqual(result.status, { hidden: 'suspended', lineOnly: 'unsupported', none: 'idle' });
console.log('ok', fileURLToPath(import.meta.url));
