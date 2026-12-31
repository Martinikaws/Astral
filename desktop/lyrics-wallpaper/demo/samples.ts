import type { Lyrics, Track } from '../src/types.ts';
import { parseLrc } from '../src/lyrics.ts';

export interface Sample {
  label: string;
  track: Track;
  lyrics: Lyrics;
}

/** `word:beats` pairs on a tempo. `_:2` is a rest and `a-b:1` splits a word into syllables. */
function rhythm(bpm: number, startBeat: number, rows: string[]): Lyrics {
  const beat = 60000 / bpm;
  let at = startBeat * beat;
  const lines = rows.flatMap((row) => {
    const words = [];
    for (const item of row.split(' ')) {
      const [text, length = '1'] = item.split(':');
      const span = Number(length) * beat;
      if (text !== '_') {
        const parts = text.split('~');
        const sound = span * 0.92;
        words.push({
          start: at,
          end: at + sound,
          text: parts.join(''),
          ...(parts.length > 1
            ? { syllables: parts.map((p, i) => ({ text: p, start: at + (sound * i) / parts.length, end: at + (sound * (i + 1)) / parts.length })) }
            : {}),
        });
      }
      at += span;
    }
    return words.length ? [{ start: words[0].start, end: words[words.length - 1].end, words }] : [];
  });
  return { sync: 'word', lines };
}

// All lyrics here were written for this demo.
export const SAMPLES: Sample[] = [
  {
    label: 'Night Signal (word-timed)',
    track: { id: 'demo:night-signal', title: 'Night Signal', artist: 'Astral demo', colors: ['#e0325c', '#5a2bd6', '#ff9a3c'] },
    lyrics: rhythm(104, 2, [
      'Turn:0.5 the:0.5 city:1 down:1 _:1',
      'I:0.5 can:0.5 hear:1 the:0.5 sta~tic:1 glow:2 _:0.5',
      'Every:0.75 win~dow:0.75 is:0.5 a:0.5 ra~di~o:2 _:1.5',
      'And:0.5 you:0.5 said:1 "stay":3 _:1',
      'So:0.5 I:0.5 stayed:1 up:0.5 with:0.5 the:0.5 sa~tel~lites:1.5 _:1',
      'Count:0.5 the:0.5 co~mets:1 one:0.5 by:0.5 one:2 _:4',
      'We:0.5 burn:1 slow:1 we:0.5 burn:1 bright:3 _:1',
    ]),
  },
  {
    label: 'Fast Lane Letters (quick, long lines)',
    track: { id: 'demo:fast-lane', title: 'Fast Lane Letters', artist: 'Astral demo', colors: ['#13a88f', '#1e4fd8'] },
    lyrics: rhythm(150, 2, [
      'Got:0.5 a:0.25 poc~ket:0.75 full:0.5 of:0.25 mid~night:0.75 and:0.25 a:0.25 map:0.5 with:0.5 no:0.5 names:1 _:0.5',
      'Run~ning:0.75 red:0.5 lights:0.5 in:0.25 my:0.25 head:0.5 till:0.25 the:0.25 morn~ing:0.75 train:1 _:0.5',
      'Write:0.5 it:0.5 down:1 _:0.5',
      'Write:0.5 it:0.5 loud:1.5 _:1',
      'Ink:0.5 on:0.25 the:0.25 side~walk:1 thun~der:1 in:0.25 the:0.25 crowd:2 _:2',
    ]),
  },
  {
    label: 'Other scripts',
    track: { id: 'demo:scripts', title: 'Other scripts', artist: 'Astral demo' },
    lyrics: rhythm(90, 1, ['星:1 が:0.5 歌う:1.5 夜:2 _:1', 'سماء:1 مليئة:1 بالنجوم:2 _:1', 'Größe:1 ça:0.5 été:1 señor:1.5 _:1', 'रात:1 की:0.5 रोशनी:2 _:1']),
  },
  {
    label: 'Line-timed only (not supported)',
    track: { id: 'demo:line-only', title: 'Line-timed only', artist: 'Astral demo' },
    lyrics: parseLrc('[00:01.00]This song only knows when a line begins\n[00:05.00]so the wallpaper stays out of the way'),
  },
];
