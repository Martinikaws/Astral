"""Generates demo-track.mp3: an original 40 s, 120 BPM synth track made from scratch (no samples, no third-party material).
A short lead note plays on every lyric word onset, so lyric sync can be checked by ear. Run: python3 tools/make_demo_track.py"""
import numpy as np, subprocess, wave, sys
SR, BPM, DUR = 44100, 120, 40.0
beat = 60 / BPM
n = int(SR * DUR); t = np.arange(n) / SR
out = np.zeros(n)
def add(start, sig, gain=1.0):
    i = int(start * SR); j = min(n, i + len(sig))
    if i < n: out[i:j] += sig[:j - i] * gain
def env(L, a=.005, r=.12):
    e = np.ones(L); A = int(a * SR); R = int(r * SR)
    e[:A] = np.linspace(0, 1, A); e[-R:] *= np.linspace(1, 0, R); return e
def tone(f, d, wave_='saw', harm=6):
    L = int(d * SR); x = np.arange(L) / SR
    s = sum(np.sin(2 * np.pi * f * k * x) / k for k in range(1, harm)) if wave_ == 'saw' else np.sin(2 * np.pi * f * x)
    return s * env(L)
# kick every beat, hat on offbeats, bass roots per bar, pad chords
rng = np.random.default_rng(7)
for b in range(int(DUR / beat)):
    T = b * beat
    L = int(.28 * SR); x = np.arange(L) / SR
    add(T, np.sin(2 * np.pi * (50 + 90 * np.exp(-x * 28)) * x) * np.exp(-x * 11), .9)
    h = rng.standard_normal(int(.05 * SR)) * np.exp(-np.arange(int(.05 * SR)) / SR * 90)
    add(T + beat / 2, h, .12)
    if b % 4 in (1, 3):
        sn = rng.standard_normal(int(.14 * SR)) * np.exp(-np.arange(int(.14 * SR)) / SR * 28); add(T, sn, .22)
chords = [(55.0, [220.0, 261.63, 329.63]), (43.65, [174.61, 220.0, 261.63]), (49.0, [196.0, 246.94, 293.66]), (65.41, [196.0, 261.63, 329.63])]
for bar in range(int(DUR / (4 * beat))):
    root, ch = chords[bar % 4]; T = bar * 4 * beat
    for k in range(8): add(T + k * beat / 2, tone(root, beat / 2 * .9, 'saw', 4), .22)
    for f in ch: add(T, tone(f, 4 * beat, 'sine') * 0.5, .09)
# lead: one note per lyric word onset (same grid as the site's demo timings)
starts = [4 + 4 * i for i in range(8)]
scale = [440.0, 493.88, 523.25, 587.33, 659.25, 587.33, 523.25, 493.88]
counts = [7, 6, 8, 7, 7, 6, 8, 6]
for li, s in enumerate(starts):
    for k in range(counts[li]):
        f = scale[(li * 3 + k) % len(scale)] * (1 if (li % 2 == 0) else .75)
        add(s + k * .5, tone(f, .42, 'saw', 5), .2)
out = out / np.max(np.abs(out)) * .85
fade = int(1.5 * SR); out[-fade:] *= np.linspace(1, 0, fade)
pcm = (out * 32767).astype(np.int16)
with wave.open('/tmp/demo.wav', 'wb') as w: w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes(pcm.tobytes())
subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', '/tmp/demo.wav', '-codec:a', 'libmp3lame', '-b:a', '64k', 'demo-track.mp3'], check=True)
print('ok')
