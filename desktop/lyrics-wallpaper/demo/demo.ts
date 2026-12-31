import { apply, LyricsWallpaper, showsWindow, STYLE_IDS, WallpaperSender, type Message, type Status, type StyleId } from '../src/index.ts';
import { SAMPLES } from './samples.ts';

declare global {
  interface Window {
    /** Set by the Windows demo, which shows this page twice: as wallpaper and as control panel. */
    ipc?: { postMessage(text: string): void };
    astralRole?: string;
    demo: Record<string, unknown>;
  }
}

const $ = <T extends HTMLElement>(id: string) => document.getElementById(id) as T;
const query = new URLSearchParams(location.search);
const hash = window.astralRole ?? location.hash.slice(1);
const role = hash === 'wallpaper' || hash === 'panel' ? hash : 'both';
document.body.classList.add(role);

let wallpaper: LyricsWallpaper | null = null;
if (role !== 'panel') {
  wallpaper = new LyricsWallpaper($('wallpaper'), {
    onStatus(status: Status) {
      const show = showsWindow(status);
      $('wallpaper').classList.toggle('off', !show);
      $('own').hidden = show || role === 'wallpaper';
      window.ipc?.postMessage(JSON.stringify({ type: 'status', status, show }));
    },
  });
}

const send = (message: Message) => {
  if (role === 'panel') window.ipc?.postMessage(JSON.stringify(message));
  else if (wallpaper) apply(wallpaper, message);
};

// A stand-in for the player: a clock that loops the song.
const sender = new WallpaperSender(send);
let sample = SAMPLES[0];
let style: StyleId | 'auto' = (query.get('style') as StyleId) ?? 'tide';
let position = 0;
let playing = true;
let last = performance.now();
const length = () => sample.lyrics.lines[sample.lyrics.lines.length - 1].end + 2500;

function choose(index: number): void {
  sample = SAMPLES[index];
  position = 0;
  $<HTMLInputElement>('seek').max = String(length());
  sender.track(sample.track, sample.lyrics);
  sender.position(position, playing);
}

function setStyle(next: StyleId | 'auto'): void {
  style = next;
  for (const b of $('styles').querySelectorAll('button')) b.setAttribute('aria-pressed', String(b.value === next));
  sender.settings({ style: next });
}

function setPlaying(next: boolean): void {
  playing = next;
  $('play').textContent = next ? 'Pause' : 'Play';
  sender.position(position, playing);
}

if (role !== 'wallpaper') {
  SAMPLES.forEach((s, i) => $('song').append(new Option(s.label, String(i))));
  for (const id of [...STYLE_IDS, 'auto'] as const) {
    const b = document.createElement('button');
    b.type = 'button';
    b.value = id;
    b.textContent = id[0].toUpperCase() + id.slice(1);
    b.onclick = () => setStyle(id);
    $('styles').append(b);
  }
  $('song').onchange = () => choose(Number($<HTMLSelectElement>('song').value));
  $('play').onclick = () => setPlaying(!playing);
  $('seek').oninput = () => {
    position = Number($<HTMLInputElement>('seek').value);
    sender.position(position, playing);
  };
  $('calm').onchange = () => sender.settings({ reducedMotion: $<HTMLInputElement>('calm').checked });
  const toggle = () => ($('panel').hidden = !$('panel').hidden);
  $('hide').onclick = toggle;
  $('panel').onsubmit = (e) => e.preventDefault();
  addEventListener('keydown', (e) => {
    if (e.key.toLowerCase() === 'h' && role === 'both' && !(e.target instanceof HTMLSelectElement)) toggle();
  });
  if (matchMedia('(prefers-reduced-motion: reduce)').matches) {
    $<HTMLInputElement>('calm').checked = true;
    sender.settings({ reducedMotion: true });
  }
  setStyle(style);
  choose(Number(query.get('song') ?? 0));

  let frames = { text: 0, backdrop: 0 };
  let shownAt = last;
  setInterval(() => {
    const now = performance.now();
    if (playing) position += now - last;
    last = now;
    if (position > length()) position = 0;
    sender.position(position, playing);
    $<HTMLInputElement>('seek').value = String(position);
    if (wallpaper && now - shownAt > 1000) {
      const rate = (a: number, b: number) => Math.round(((a - b) * 1000) / (now - shownAt));
      $('info').textContent = `Drawn per second: ${rate(wallpaper.frames.text, frames.text)} text, ${rate(wallpaper.frames.backdrop, frames.backdrop)} background`;
      frames = { ...wallpaper.frames };
      shownAt = now;
    }
  }, 100);
}

/** Entry points for the Windows demo and for the browser test. */
window.demo = {
  wallpaper,
  receive: (message: Message) => wallpaper && apply(wallpaper, message),
  note: (text: string) => ($('info').textContent = text),
  replay: () => sender.replay(),
  samples: SAMPLES,
  pause: () => setPlaying(false),
};
window.ipc?.postMessage(JSON.stringify({ type: 'ready', role }));
