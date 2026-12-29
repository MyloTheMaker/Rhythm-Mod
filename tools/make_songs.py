#!/usr/bin/env python3
"""Writes the songs that come with the mod (made up for it, free to use). Output goes through the mod's own chart maker:
see DemoSongs.java. Usage: python3 tools/make_songs.py > demos.json"""
import json, random, sys
N = {'C': 0, 'Db': 1, 'D': 2, 'Eb': 3, 'E': 4, 'F': 5, 'Gb': 6, 'G': 7, 'Ab': 8, 'A': 9, 'Bb': 10, 'B': 11}
CH = {'': (0, 4, 7), 'm': (0, 3, 7), '7': (0, 4, 7, 10), 'm7': (0, 3, 7, 10), 'M7': (0, 4, 7, 11)}
def chord(s):
    r = s[:2] if len(s) > 1 and s[1] == 'b' else s[:1]
    return N[r], CH[s[len(r):]]
class Song:
    def __init__(s, title, bpm, scale, root): s.d = dict(title=title, artist='Rhythm Mod', bpm=bpm, tracks=[], focus=[], lyrics=[], cues=[], special=[], mines=[]); s.b = 60000 / bpm; s.scale = [(root + x) % 12 for x in scale]
    def track(s, name, inst, program, drums=False): t = dict(name=name, instrument=inst, program=program, drums=drums, notes=[]); s.d['tracks'].append(t); return t
    def add(s, t, beat, length, pitch, vel=.8): t['notes'].append([round(beat * s.b, 1), round(length * s.b * .94, 1), pitch, vel])
    def cue(s, beat, type, text='', a=0, b=0, who=''): s.d['cues'].append([round(beat * s.b, 1), type, who, text, a, b])
    def near(s, p):
        while p % 12 not in s.scale: p -= 1
        return p
MAJ, MIN = (0, 2, 4, 5, 7, 9, 11), (0, 2, 3, 5, 7, 8, 10)
RH = {'calm': [(0, 1), (1, 1), (2, 1), (3, 1)], 'walk': [(0, .5), (.5, .5), (1, 1), (2, .5), (2.5, .5), (3, 1)], 'sync': [(0, .75), (.75, .75), (1.5, .5), (2, .75), (2.75, .75), (3.5, .5)],
      'run': [(i * .5, .5) for i in range(8)], 'fast': [(0, .25), (.25, .25), (.5, .5), (1, .25), (1.25, .25), (1.5, .5), (2, .25), (2.25, .25), (2.5, .25), (2.75, .25), (3, .5), (3.5, .5)], 'hold': [(0, 2), (2, 1), (3, 1)], 'long': [(0, 3), (3, .5), (3.5, .5)], 'gallop': [(0, .5), (.5, .25), (.75, .25), (1, .5), (1.5, .25), (1.75, .25), (2, .5), (2.5, .25), (2.75, .25), (3, 1)]}
def melody(s, seed, chords, rhythms, lo, hi, start):
    """a tune: chord notes on the beat, steps along the scale in between"""
    r = random.Random(seed); p = start; out = []
    for bar, (c, rh) in enumerate(zip(chords, rhythms)):
        root, q = chord(c); tones = [(root + x) % 12 for x in q]
        for t, l in RH[rh]:
            if t % 1 == 0:
                near = [x for x in range(lo, hi + 1) if x % 12 in tones and abs(x - p) <= 7]
                p = min(near, key=lambda x: abs(x - p - r.choice((-4, -2, 0, 2, 4))) + (x == p) * 1.5)
            else:
                d = r.choice((-1, -1, 1, 1, 1)); q2 = p + d
                while q2 % 12 not in s.scale: q2 += d
                p = q2 if lo <= q2 <= hi else p
            out.append((bar * 4 + t, l, p))
    return out
def play(s, t, at, notes, up=0, vel=.8):
    for b, l, p in notes: s.add(t, at + b, l, p + up, vel)
def drums(s, t, at, bars, style, fill=True):
    for bar in range(bars):
        o = at + bar * 4
        if style == 'four': K, S, H = (0, 1, 2, 3), (1, 3), [i * .5 + .5 for i in range(0, 8, 2)]
        elif style == 'rock': K, S, H = (0, 1.5, 2) if bar % 2 else (0, 2, 2.5), (1, 3), [i * .5 for i in range(8)]
        elif style == 'break': K, S, H = (0, .75, 2.5), (1, 3), [i * .5 for i in range(8)]
        else: K, S, H = (0,), (), (0, 1, 2, 3)
        last = fill and bar % 4 == 3 and style != 'hat'
        for k in K: s.add(t, o + k, .2, 36, .95)
        for k in S: s.add(t, o + k, .2, 38, .9)
        for h in H:
            if not (last and h >= 3): s.add(t, o + h, .1, 42, .55 if h % 1 else .7)
        if last:
            for i, k in enumerate((38, 48, 45, 41)): s.add(t, o + 3 + i * .25, .2, k, .8)
        if bar == 0: s.add(t, o, 1, 49, .7)
def bass(s, t, at, chords, style):
    for i, c in enumerate(chords):
        r = 36 + (chord(c)[0] + 8) % 12 - 8 + (12 if (chord(c)[0] + 8) % 12 - 8 < -5 else 0); o = at + i * 4
        for b, l, p in {'root': [(0, 1.5, 0), (1.5, .5, 0), (2, 1, 0), (3, 1, 7)], 'eight': [(k * .5, .5, 12 if k in (3, 6) else 0) for k in range(8)], 'funk': [(0, .75, 0), (.75, .5, 0), (1.5, .5, 12), (2.5, .5, 7), (3, .5, 10), (3.5, .5, 12)], 'long': [(0, 3.5, 0)]}[style]: s.add(t, o + b, l, r + p, .9)
def pads(s, t, at, chords, base=55, beats=((0, 3.8),), vel=.45):
    for i, c in enumerate(chords):
        r, q = chord(c)
        for b, l in beats:
            for x in q[:3]: s.add(t, at + i * 4 + b, l, base + (r + x - base) % 12, vel)

def first_steps():
    s = Song('First Steps', 112, MAJ, 0)
    lead, gtr, bs, dr, st = s.track('Piano', 'piano', 0), s.track('Guitar', 'acoustic_guitar', 25), s.track('Bass', 'bass_guitar', 33), s.track('Drums', 'drum_kit', 0, True), s.track('Strings', 'violin', 48)
    A, B, C = ['C', 'G', 'Am', 'F'] * 2, ['F', 'G', 'Em', 'Am', 'F', 'G', 'C', 'C'], ['Am', 'F', 'C', 'G'] * 2
    ma, mb, mc = melody(s, 5, A, ['calm', 'walk', 'calm', 'hold'] * 2, 67, 84, 72), melody(s, 8, B, ['walk', 'walk', 'sync', 'hold'] * 2, 67, 86, 76), melody(s, 13, C, ['hold', 'calm', 'hold', 'walk'] * 2, 64, 81, 69)
    at = 4
    drums(s, dr, 0, 1, 'hat')
    for sec, (ch, m, d, b) in enumerate([(A, ma, 'rock', 'root'), (A, ma, 'rock', 'root'), (B, mb, 'four', 'eight'), (C, mc, 'hat', 'long'), (A, ma, 'rock', 'root'), (B, mb, 'four', 'eight')]):
        play(s, lead, at, m); bass(s, bs, at, ch, b); drums(s, dr, at, 8, d)
        pads(s, gtr, at, ch, 52, ((0, .9), (1, .4), (1.5, .4), (2, .9), (3, .9)) if d != 'hat' else ((0, 1.9), (2, 1.9)), .5)
        if sec: play(s, st, at, melody(s, 40 + sec, ch, ['long'] * 8, 60, 76, 67), 0, .5)
        at += 32
    for t, p in ((lead, (72, 76, 79, 84)), (gtr, (52, 55, 60)), (bs, (36,)), (st, (64, 67))): [s.add(t, at, 4, x, .8) for x in p]
    s.add(dr, at, 1, 49, .9); s.add(dr, at, 1, 36, .9)
    return s.d
def block_battle():
    s = Song('Block Battle', 150, MIN, 9)
    you, them = s.track('Player', 'microphone', 80), s.track('Opponent', 'microphone', 81)
    bs, dr, pd = s.track('Bass', 'bass_guitar', 38), s.track('Drums', 'drum_kit', 0, True), s.track('Backing', 'keytar', 62)
    A, B = ['Am', 'F', 'Dm', 'E7'], ['F', 'G', 'Am', 'C']
    at = 8
    drums(s, dr, 0, 2, 'hat'); bass(s, bs, 0, ['Am', 'Am'], 'root')
    plan = [(A, ['calm', 'walk', 'calm', 'hold'], 1), (A, ['walk', 'sync', 'walk', 'hold'], 2), (B, ['sync', 'run', 'sync', 'calm'], 3), (A, ['run', 'gallop', 'run', 'hold'], 4), (B, ['gallop', 'run', 'gallop', 'fast'], 5), (A, ['fast', 'run', 'fast', 'hold'], 6)]
    for n, (ch, rh, seed) in enumerate(plan):
        m = melody(s, 70 + seed, ch, rh, 62, 81, 69)
        # they sing it, you sing it back a little higher, with an ending of your own
        mine = [x for x in m if x[0] < 12] + [(b + 12, l, p) for b, l, p in melody(s, 90 + seed, ch[3:], rh[3:], 65, 84, 74)]
        for k, (t, notes) in enumerate(((them, [(b, l, p - 12) for b, l, p in m]), (you, mine))):
            s.d['focus'].append([round(at * s.b, 1), 1 - k]); play(s, t, at, notes, 0, .85)
            drums(s, dr, at, 4, 'four' if n < 2 else 'break'); bass(s, bs, at, ch, 'root' if n < 1 else 'eight'); pads(s, pd, at, ch, 57, ((0, 1.8), (2.5, 1.2)), .3)
            at += 16
    m = melody(s, 99, B + A, ['run', 'sync', 'gallop', 'run'] * 2, 64, 83, 72)
    play(s, you, at, m); play(s, them, at, [(b, l, p - 12) for b, l, p in m if b % 1 == 0 or b > 16]); drums(s, dr, at, 8, 'four'); bass(s, bs, at, B + A, 'eight'); pads(s, pd, at, B + A, 57, ((0, 1.8), (2.5, 1.2)), .3)
    s.d['focus'].append([round(at * s.b, 1), 0]); at += 32
    s.add(you, at, 4, 69); s.add(them, at, 4, 57); s.add(bs, at, 4, 33); s.add(dr, at, 1, 49, .9); s.add(dr, at, 1, 36, .9)
    return s.d
def overtime():
    s = Song('Overtime Groove', 126, MIN, 4)
    ld, sx, pn, vl, bs, dr = s.track('Synth', 'keytar', 81), s.track('Sax', 'saxophone', 65), s.track('Keys', 'piano', 4), s.track('Strings', 'violin', 48), s.track('Bass', 'bass_guitar', 36), s.track('Drums', 'drum_kit', 0, True)
    A, B, C = ['Em7', 'Am7', 'D', 'G'] * 2, ['C', 'D', 'Bm', 'Em', 'C', 'D', 'Em', 'Em'], ['Am7', 'Bm7', 'C', 'D'] * 2
    at = 0
    drums(s, dr, 0, 4, 'four'); bass(s, bs, 0, A[:4], 'funk'); at = 16
    comp = ((0, .4), (.75, .4), (1.5, .9), (3, .4), (3.5, .4))
    secs = [(A, ld, 'sync'), (A, sx, 'walk'), (B, ld, 'run'), (C, vl, 'hold'), (C, sx, 'gallop'), (B, ld, 'fast'), (A, sx, 'sync')]
    for n, (ch, who, rh) in enumerate(secs):
        m = melody(s, 200 + n, ch, [rh, 'walk', rh, 'hold'] * 2, 64, 83, 71)
        play(s, who, at, m, 0, .85)
        for o in (ld, sx, vl):
            if o is not who: play(s, o, at, melody(s, 300 + n * 7 + secs.index(secs[n]) + (o is sx), ch, (['long'] if o is vl else ['calm', 'hold']) * 8, 59, 76, 64), 0, .5)
        bass(s, bs, at, ch, 'funk' if n != 3 else 'long'); drums(s, dr, at, 8, ('four', 'break')[n % 2] if n != 3 else 'hat'); pads(s, pn, at, ch, 55, comp, .55); at += 32
    for t, p in ((ld, 76), (sx, 71), (pn, 64), (vl, 67), (bs, 28)): s.add(t, at, 4, p)
    s.add(dr, at, 1, 49, .9); s.add(dr, at, 1, 36, .9)
    return s.d
def pixel_rush():
    s = Song('Pixel Rush', 170, MIN, 2)
    ld, ec, bs, dr = s.track('Lead', 'launchpad', 80), s.track('Echo', 'keytar', 81), s.track('Bass', 'synth_stack', 38), s.track('Drums', 'drum_kit', 0, True)
    A, B, C = ['Dm', 'Bb', 'C', 'Am'] * 2, ['Gm', 'Dm', 'Bb', 'C'] * 2, ['Bb', 'C', 'Dm', 'Dm'] * 2
    drums(s, dr, 0, 2, 'hat'); bass(s, bs, 0, ['Dm', 'Dm'], 'eight'); at = 8
    for n, (ch, rh, st) in enumerate([(A, 'run', 'four'), (A, 'gallop', 'break'), (B, 'sync', 'four'), (C, 'fast', 'break'), (B, 'gallop', 'hat'), (A, 'fast', 'four'), (C, 'run', 'break')]):
        m = melody(s, 400 + n, ch, [rh, rh, 'sync', 'walk'] * 2, 66, 88, 74)
        play(s, ld, at, m, 0, .8); play(s, ec, at, [(b + .5, l, p - 12) for b, l, p in m if b % 2 == 0 and b < 31], 0, .5)
        bass(s, bs, at, ch, 'eight'); drums(s, dr, at, 8, st); at += 32
    for t, p in ((ld, 86), (ec, 74), (bs, 26)): s.add(t, at, 4, p)
    s.add(dr, at, 1, 49, .9); s.add(dr, at, 1, 36, .9)
    return s.d
def paper_boats():
    s = Song('Paper Boats', 76, MAJ, 7)
    hp, fl, vc, bl = s.track('Harp', 'harp', 46), s.track('Flute', 'flute', 73), s.track('Cello', 'cello', 42), s.track('Bells', 'hand_bells', 14)
    A, B = ['G', 'D', 'Em', 'C'], ['C', 'D', 'Bm', 'Em', 'C', 'D', 'G', 'G']
    def ripple(at, ch, vel=.55):
        for i, c in enumerate(ch):
            r, q = chord(c); t = [48 + (r + x - 48) % 12 for x in q[:3]]; t = sorted(t); u = [t[0], t[1], t[2], t[0] + 12, t[2], t[1]]
            for k in range(8): s.add(hp, at + i * 4 + k * .5, .8, u[k % 6] + (12 if k >= 4 else 0), vel)
    ripple(0, A); at = 16
    for n, (ch, rh) in enumerate([(A, ['calm', 'hold', 'walk', 'hold']), (A, ['walk', 'hold', 'calm', 'long']), (B, ['hold', 'walk', 'hold', 'calm'] * 2), (A, ['walk', 'calm', 'walk', 'hold']), (B, ['walk', 'sync', 'walk', 'hold'] * 2)]):
        ripple(at, ch); m = melody(s, 500 + n, ch, rh, 67, 86, 74); play(s, fl, at, m, 0, .8)
        play(s, vc, at, melody(s, 520 + n, ch, ['long', 'hold'] * (len(ch) // 2), 45, 62, 52), 0, .6)
        if n > 1: play(s, bl, at, [(b, 1, p + 12) for b, l, p in m if b % 4 == 0], 0, .4)
        at += len(ch) * 4
    for t, p in ((hp, (43, 55, 59, 62)), (fl, (79,)), (vc, (43,)), (bl, (91,))): [s.add(t, at, 5, x, .6) for x in p]
    return s.d
def street_lights():
    s = Song('Street Lights', 92, MIN, 0)
    sx, ky, gt, bs, dr = s.track('Sax', 'saxophone', 65), s.track('Keys', 'organ', 17), s.track('Guitar', 'electric_guitar', 27), s.track('Bass', 'double_bass', 32), s.track('Drums', 'cajon', 0, True)
    A, B = ['Cm7', 'Fm7', 'Bb7', 'Eb'] * 2, ['Ab', 'G7', 'Cm7', 'Cm7', 'Fm7', 'G7', 'Cm7', 'Cm7']
    def beat(at, bars):
        for i in range(bars):
            o = at + i * 4
            for k in (0, 1.75, 2.5): s.add(dr, o + k, .2, 36, .9)
            for k in (1, 3): s.add(dr, o + k, .2, 38, .85)
            for k in range(8): s.add(dr, o + k * .5 + (.08 if k % 2 else 0), .1, 42, .5 if k % 2 else .7)
            if i % 4 == 3: s.add(dr, o + 3.5, .2, 45, .7); s.add(dr, o + 3.75, .2, 41, .7)
    beat(0, 2); bass(s, bs, 0, ['Cm7', 'Cm7'], 'funk'); at = 8
    for n, (ch, who, rh) in enumerate([(A, sx, 'walk'), (B, sx, 'sync'), (A, gt, 'gallop'), (B, sx, 'run'), (A, gt, 'sync')]):
        play(s, who, at, melody(s, 600 + n, ch, [rh, 'walk', 'sync', 'hold'] * 2, 62, 81, 70), 0, .85)
        o = gt if who is sx else sx
        play(s, o, at, [(b + 2, 1, p) for b, l, p in melody(s, 640 + n, ch, ['long'] * 8, 58, 72, 63) if l == 3], 0, .5)
        bass(s, bs, at, ch, 'funk'); beat(at, 8); pads(s, ky, at, ch, 55, ((.5, .4), (1.5, .9), (3.25, .6)), .5); at += 32
    for t, p in ((sx, 72), (gt, 67), (ky, 63), (bs, 36)): s.add(t, at, 4, p)
    s.add(dr, at, 1, 36, .9)
    return s.d
def glitch():
    """shows off what songs can do to the game: other singers, special notes, overlays, flips"""
    s = Song('Glitch in the System', 144, MIN, 2)
    you, them = s.track('Player', 'microphone', 80), s.track('Opponent', 'microphone', 87)
    bs, dr, pd = s.track('Bass', 'bass_guitar', 38), s.track('Drums', 'drum_kit', 0, True), s.track('Backing', 'keytar', 90)
    A, B, C = ['Dm', 'Bb', 'Gm', 'A7'], ['Bb', 'C', 'Dm', 'F'], ['Dm', 'Dm', 'Eb', 'A7']
    s.cue(0, 'overlay', 'vignette', 0, .7); s.cue(0, 'hud', '', .15, 0); s.cue(4, 'text', 'something is wrong with the signal', 2.6)
    drums(s, dr, 0, 2, 'hat'); pads(s, pd, 0, ['Dm', 'Dm'], 50); at = 8
    s.cue(6.5, 'hud', '', 1, .6)
    plan = [(A, ['calm', 'walk', 'calm', 'hold'], 'root', 'four'), (B, ['sync', 'walk', 'sync', 'hold'], 'eight', 'four'), (C, ['run', 'sync', 'run', 'calm'], 'funk', 'break'), (A, ['gallop', 'run', 'gallop', 'hold'], 'eight', 'break'), (B, ['run', 'fast', 'run', 'fast'], 'eight', 'four')]
    names = [None, 'Virus', 'Mirror You', 'Virus', 'Glitch King']
    for n, (ch, rh, b, d) in enumerate(plan):
        m = melody(s, 700 + n, ch, rh, 62, 81, 69); mine = [x for x in m if x[0] < 12] + [(q + 12, l, p) for q, l, p in melody(s, 720 + n, ch[3:], rh[3:], 65, 84, 74)]
        o = at
        for k, (t, notes) in enumerate(((them, [(q, l, p - 12) for q, l, p in m]), (you, mine))):
            s.d['focus'].append([round(at * s.b, 1), 1 - k]); play(s, t, at, notes, 0, .85)
            drums(s, dr, at, 4, d); bass(s, bs, at, ch, b); pads(s, pd, at, ch, 55, ((0, 1.8), (2.5, 1.2)), .28); at += 16
        if names[n]: s.cue(o - .5, 'flash', 'FFFFFF', .5); s.cue(o - .5, 'singer', names[n], who='opponent'); s.cue(o - .5, 'shake', '', .5, .7)
        if n == 0: s.cue(o, 'overlay', 'vignette', 0, 0); s.d['special'].append([o + 16, o + 32, 5])
        if n == 1:
            s.cue(o, 'overlay', 'vhs', 0, .8); s.cue(o + 16, 'section', 'Watch out for mines'); s.d['mines'].append([o + 16, o + 32, .75])
            for q in (o + 4, o + 12, o + 20, o + 28): s.cue(q, 'zoom', '', .12)
        if n == 2:
            s.cue(o, 'overlay', 'vhs', 0, 0); s.cue(o, 'overlay', 'rain', 0, .9); s.cue(o, 'flip', '', 1); s.cue(o + 16, 'section', 'Upside down'); s.d['special'].append([o + 16, o + 32, 4])
            s.cue(o + 32, 'flip', '', 0); s.cue(o + 32, 'overlay', 'rain', 0, 0)
        if n == 3:
            s.cue(o, 'overlay', 'glitch', 0, .8); s.cue(o + 15, 'swap', '', 1); s.cue(o + 16, 'section', 'Wrong side'); s.cue(o + 31, 'swap', '', 0); s.cue(o + 16, 'tilt', '', -8, 1); s.cue(o + 24, 'tilt', '', 8, 1); s.cue(o + 31, 'tilt', '', 0, .6); s.d['mines'].append([o + 16, o + 32, .4])
        if n == 4:
            s.cue(o, 'overlay', 'glitch', 0, 0); s.cue(o, 'overlay', 'fire', 0, .9); s.cue(o, 'zoomto', '', 1.15, 1); s.cue(o + 16, 'singer', 'Antivirus', who='player'); s.cue(o + 16, 'flash', '35D6FF', .5); s.d['special'].append([o + 16, o + 32, 3])
            for q in range(4): s.cue(o + 4 + q * 8, 'shake', '', .3, .6)
    # both together
    s.cue(at - .3, 'flash', 'FFFFFF', .7); s.cue(at, 'overlay', 'fire', 0, 0); s.cue(at, 'kiai', '', 1); s.cue(at, 'overlay', 'stars', 0, .9); s.cue(at, 'speed', '', 1.2, 1); s.cue(at, 'section', 'Clean up')
    m = melody(s, 760, B + A, ['run', 'sync', 'gallop', 'run', 'fast', 'sync', 'fast', 'run'], 64, 83, 72)
    play(s, you, at, m); play(s, them, at, [(q, l, p - 12) for q, l, p in m if q % 1 == 0]); drums(s, dr, at, 8, 'four'); bass(s, bs, at, B + A, 'eight'); pads(s, pd, at, B + A, 57, ((0, 1.8), (2.5, 1.2)), .3)
    s.d['special'].append([at, at + 32, 6]); s.d['focus'].append([round(at * s.b, 1), 0])
    s.cue(at + 16, 'spin', '', 1, 1.2); s.cue(at + 28, 'spin', '', -1, 1.2); s.cue(at + 24, 'wobble', '', 1); s.cue(at + 31, 'wobble', '', 0); at += 32
    s.cue(at, 'singer', '', who='opponent'); s.cue(at, 'singer', '', who='player'); s.cue(at, 'overlay', 'stars', 0, 0); s.cue(at, 'kiai', '', 0); s.cue(at, 'text', 'signal restored', 2.5); s.cue(at, 'pose', 'hey', who='player'); s.cue(at, 'pose', 'hey', who='opponent')
    s.add(you, at, 4, 74); s.add(them, at, 4, 62); s.add(bs, at, 4, 26); s.add(dr, at, 1, 49, .9); s.add(dr, at, 1, 36, .9)
    return s.d
json.dump([first_steps(), block_battle(), overtime(), pixel_rush(), paper_boats(), street_lights(), glitch()], sys.stdout)
