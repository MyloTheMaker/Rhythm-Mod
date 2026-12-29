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
    def __init__(s, title, bpm, scale, root): s.d = dict(title=title, artist='Rhythm Mod', bpm=bpm, tracks=[], focus=[], lyrics=[], cues=[], special=[], mines=[], doubles=[], echo=[], pack='', order=0); s.b = 60000 / bpm; s.scale = [(root + x) % 12 for x in scale]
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
def versus(s, you, them, bs, dr, pd, at, plan, seed, lo=62, hi=81, start=69, down=12):
    """call and response, four bars each: they play it, you play it back with an ending of your own. Gives back where each round starts"""
    out = []
    for n, (ch, rh, b, d) in enumerate(plan):
        m = melody(s, seed + n, ch, rh, lo, hi, start); mine = [x for x in m if x[0] < 12] + [(q + 12, l, p) for q, l, p in melody(s, seed + 40 + n, ch[3:], rh[3:], lo + 3, hi + 3, start + 5)]
        out.append(at)
        for k, (t, notes) in enumerate(((them, [(q, l, p - down) for q, l, p in m]), (you, mine))):
            s.d['focus'].append([round(at * s.b, 1), 1 - k]); play(s, t, at, notes, 0, .85)
            drums(s, dr, at, 4, d); bass(s, bs, at, ch, b); pads(s, pd, at, ch, 55, ((0, 1.8), (2.5, 1.2)), .3); at += 16
    return out, at
def together(s, you, them, bs, dr, pd, at, chords, rh, seed, d='four', b='eight', lo=64, hi=83):
    m = melody(s, seed, chords, rh, lo, hi, 72)
    play(s, you, at, m); play(s, them, at, [(q, l, p - 12) for q, l, p in m if q % 1 == 0]); drums(s, dr, at, len(chords), d); bass(s, bs, at, chords, b); pads(s, pd, at, chords, 57, ((0, 1.8), (2.5, 1.2)), .3)
    s.d['focus'].append([round(at * s.b, 1), 0]); return at + 4 * len(chords)
def ending(s, at, notes, dr):
    for t, p in notes: s.add(t, at, 4, p)
    s.add(dr, at, 1, 49, .9); s.add(dr, at, 1, 36, .9)
def week(s, pack, order): s.d['pack'] = pack; s.d['order'] = order; return s.d
W1, W2, W3 = 'Week 1: Soundcheck', 'Week 2: System Failure', 'Week 3: Lights Out'

def warm_up():
    """gold, healing and long notes, one at a time"""
    s = Song('Warm Up', 112, MAJ, 0)
    you, them = s.track('Player', 'electric_guitar', 27), s.track('Opponent', 'piano', 4)
    bs, dr, pd = s.track('Bass', 'bass_guitar', 33), s.track('Drums', 'drum_kit', 0, True), s.track('Backing', 'keytar', 89)
    A, B, C = ['C', 'G', 'Am', 'F'], ['F', 'G', 'Em', 'Am'], ['Am', 'F', 'C', 'G']
    drums(s, dr, 0, 2, 'hat'); pads(s, pd, 0, ['C', 'G'], 55); s.cue(1, 'text', 'Listen first, then play it back', 3.4)
    o, at = versus(s, you, them, bs, dr, pd, 8, [(A, ['calm', 'calm', 'calm', 'hold'], 'root', 'rock'), (B, ['calm', 'walk', 'calm', 'hold'], 'root', 'rock'), (C, ['walk', 'calm', 'walk', 'long'], 'eight', 'four'), (A, ['walk', 'walk', 'sync', 'hold'], 'eight', 'four')], 800)
    for n, k, t in ((1, 'GOLD', 'Gold notes are worth more'), (2, 'HEAL', 'Green notes heal you'), (3, 'GOLD HEAL', 'Now both')):
        s.d['special'].append([o[n] + 16, o[n] + 32, 3, k]); s.cue(o[n] + 12, 'text', t, 3)
    s.cue(at, 'kiai', '', 1); s.cue(at, 'section', 'Together!'); s.cue(at, 'overlay', 'glow', 0, .7)
    e = together(s, you, them, bs, dr, pd, at, A + C, ['walk', 'calm', 'sync', 'hold', 'walk', 'walk', 'sync', 'hold'], 870)
    s.d['special'].append([at, e, 5, 'GOLD HEAL']); s.cue(e, 'kiai', '', 0); s.cue(e, 'overlay', 'glow', 0, 0); s.cue(e, 'pose', 'hey', who='player'); s.cue(e, 'pose', 'hey', who='opponent')
    ending(s, e, ((you, 72), (them, 60), (bs, 36)), dr); return week(s, W1, 1)
def backstage():
    """notes that move: boomerangs, lane changes, ghosts, and two at once"""
    s = Song('Backstage', 134, MIN, 9)
    you, them = s.track('Player', 'saxophone', 65), s.track('Opponent', 'double_bass', 32)
    bs, dr, pd = s.track('Bass', 'bass_guitar', 36), s.track('Drums', 'drum_kit', 0, True), s.track('Backing', 'organ', 16)
    A, B, C = ['Am7', 'Dm7', 'G', 'C'], ['F', 'G', 'Em7', 'Am'], ['Dm7', 'Am7', 'F', 'E7']
    drums(s, dr, 0, 2, 'break'); bass(s, bs, 0, ['Am', 'Am'], 'funk')
    o, at = versus(s, you, them, bs, dr, pd, 8, [(A, ['walk', 'calm', 'walk', 'hold'], 'funk', 'break'), (B, ['sync', 'walk', 'sync', 'hold'], 'funk', 'break'), (C, ['walk', 'sync', 'walk', 'calm'], 'eight', 'four'), (A, ['run', 'sync', 'run', 'hold'], 'funk', 'four')], 900, down=24)
    for n, k, t in ((0, 'BACK', 'Boomerangs turn round and come again'), (1, 'SWAP', 'These change lanes on the way'), (2, 'GHOST', 'Ghosts disappear. Remember them!'), (3, 'BACK SWAP GHOST', 'All of them')):
        s.d['special'].append([o[n] + 16, o[n] + 32, 3, k]); s.cue(o[n] + 11, 'text', t, 3)
    s.cue(o[2] + 16, 'overlay', 'snow', 7, .5)
    for q in range(at, at + 32, 4): s.cue(q, 'zoom', '', .12)
    s.cue(at, 'section', 'Two at once'); s.cue(at - 3, 'text', 'Two at once! One key can be enough: Settings, Double notes', 4)
    e = together(s, you, them, bs, dr, pd, at, B + A, ['calm', 'walk', 'calm', 'hold', 'walk', 'sync', 'walk', 'hold'], 970, 'break', 'funk')
    s.d['doubles'].append([at, e, 2])
    ending(s, e, ((you, 69), (them, 45), (bs, 33)), dr); return week(s, W1, 2)
def spotlight():
    """the show: singers take turns on one track, overlays, speed, tilt"""
    s = Song('Spotlight', 126, MAJ, 7)
    you, them = s.track('Player', 'microphone', 80), s.track('Opponent', 'trumpet', 56)
    bs, dr, pd = s.track('Bass', 'bass_guitar', 38), s.track('Drums', 'drum_kit', 0, True), s.track('Backing', 'keytar', 62)
    A, B, C = ['G', 'D', 'Em', 'C'], ['C', 'D', 'Bm', 'Em'], ['Em', 'C', 'G', 'D']
    s.cue(0, 'overlay', 'spotlight', 0, .85); s.cue(0, 'overlay', 'bars', 0, 1); s.cue(2, 'text', 'Tonight, live on stage...', 2.8)
    drums(s, dr, 0, 2, 'hat'); pads(s, pd, 0, ['G', 'D'], 55)
    o, at = versus(s, you, them, bs, dr, pd, 8, [(A, ['calm', 'walk', 'sync', 'hold'], 'root', 'hat'), (B, ['sync', 'walk', 'sync', 'hold'], 'eight', 'four'), (C, ['run', 'walk', 'run', 'hold'], 'eight', 'four'), (B, ['gallop', 'run', 'gallop', 'hold'], 'eight', 'break')], 1000)
    s.cue(o[1], 'overlay', 'spotlight', 0, 0); s.cue(o[1], 'overlay', 'bars', 0, 0); s.cue(o[1], 'flash', 'FFF0C0', .6)
    for n, names in ((1, ('Nova', 'You')), (2, ('Echo', 'Nova')), (3, ('Nova', 'Echo'))): # several singers on one track
        s.cue(o[n], 'singer', names[0], who='opponent')
        s.cue(o[n] + 8, 'singer', names[1] if names[1] != 'You' else 'Echo', who='opponent')
    s.cue(o[2], 'overlay', 'hearts', 0, .8); s.cue(o[2] + 16, 'tilt', '', -9, 1); s.cue(o[2] + 24, 'tilt', '', 9, 1); s.cue(o[2] + 31, 'tilt', '', 0, .6)
    s.cue(o[3], 'overlay', 'hearts', 0, 0); s.cue(o[3] + 15, 'text', 'Faster!', 1.4); s.cue(o[3] + 16, 'speed', '', 1.4, .5); s.cue(at, 'speed', '', 1, .5)
    s.cue(at, 'singer', 'Superstar', who='player'); s.cue(at, 'flash', 'FFFFFF', .6); s.cue(at, 'kiai', '', 1); s.cue(at, 'overlay', 'stars', 0, .9); s.cue(at, 'section', 'Finale')
    e = together(s, you, them, bs, dr, pd, at, A + B, ['run', 'sync', 'run', 'walk', 'gallop', 'sync', 'run', 'hold'], 1070)
    s.d['special'].append([at, e, 5, 'GOLD']); s.cue(at + 16, 'spin', '', 1, 1.4)
    s.cue(e, 'kiai', '', 0); s.cue(e, 'overlay', 'stars', 0, 0); s.cue(e, 'pose', 'hey', who='player'); s.cue(e, 'text', 'Thank you, good night!', 2.5)
    ending(s, e, ((you, 79), (them, 67), (bs, 31)), dr); return week(s, W1, 3)
def loose_wires():
    """mines and warnings"""
    s = Song('Loose Wires', 148, MIN, 4)
    you, them = s.track('Player', 'keytar', 81), s.track('Opponent', 'theremin', 80)
    bs, dr, pd = s.track('Bass', 'bass_guitar', 39), s.track('Drums', 'drum_kit', 0, True), s.track('Backing', 'keytar', 90)
    A, B, C = ['Em', 'C', 'Am', 'B7'], ['C', 'D', 'Em', 'Em'], ['Am', 'Em', 'C', 'B7']
    s.cue(0, 'overlay', 'vignette', 0, .7); s.cue(3, 'overlay', 'static', .6, .8); drums(s, dr, 0, 2, 'break'); bass(s, bs, 0, ['Em', 'Em'], 'eight')
    o, at = versus(s, you, them, bs, dr, pd, 8, [(A, ['calm', 'walk', 'calm', 'hold'], 'eight', 'four'), (B, ['walk', 'sync', 'walk', 'hold'], 'eight', 'four'), (C, ['sync', 'run', 'sync', 'calm'], 'funk', 'break'), (A, ['run', 'gallop', 'run', 'hold'], 'eight', 'break')], 1100)
    s.cue(8, 'singer', 'Sparks', who='opponent')
    s.cue(o[0] + 11, 'text', "Round ones with spikes are mines. Don't press them!", 3.4); s.d['mines'].append([o[0] + 16, o[0] + 32, .6])
    s.cue(o[1] + 12, 'text', "Yellow means: don't miss this one", 3); s.d['special'].append([o[1] + 16, o[1] + 32, 4, 'MUST'])
    for n in (2, 3): s.d['mines'].append([o[n] + 16, o[n] + 32, .5]); s.d['special'].append([o[n] + 16, o[n] + 32, 6, 'MUST HEAL'])
    for n in range(4):
        for q in (0, 8): s.cue(o[n] + q, 'shake', '', .3, .5)
        s.cue(o[n] + 15.5, 'overlay', 'static', .35, .7)
    s.cue(o[2], 'overlay', 'vhs', 0, .8); s.cue(o[3], 'fade', '000000', 1, .55); s.cue(o[3] + 16, 'fade', '000000', .5, 0); s.cue(o[3] + 16, 'flash', 'FFE23A', .5)
    s.cue(at, 'section', 'Short circuit'); s.cue(at, 'kiai', '', 1); s.cue(at, 'wobble', '', 1)
    e = together(s, you, them, bs, dr, pd, at, B + A, ['run', 'gallop', 'run', 'sync', 'gallop', 'run', 'gallop', 'hold'], 1170, 'break')
    s.d['mines'].append([at, e, .3]); s.cue(e, 'kiai', '', 0); s.cue(e, 'wobble', '', 0); s.cue(e, 'overlay', 'vhs', 0, 0); s.cue(e, 'overlay', 'vignette', 0, 0); s.cue(e, 'flash', 'FFFFFF', .8)
    ending(s, e, ((you, 76), (them, 64), (bs, 28)), dr); return week(s, W2, 1)
def channel_surfing():
    """a different kind of rhythm game every few bars"""
    s = Song('Channel Surfing', 128, MIN, 0)
    you, them = s.track('Player', 'launchpad', 81), s.track('Opponent', 'dj_deck', 62)
    bs, dr, pd = s.track('Bass', 'bass_guitar', 38), s.track('Drums', 'drum_kit', 0, True), s.track('Backing', 'keytar', 89)
    A, B, C = ['Cm', 'Ab', 'Eb', 'Bb'], ['Fm', 'Cm', 'Ab', 'G7'], ['Ab', 'Bb', 'Cm', 'Cm']
    drums(s, dr, 0, 2, 'four'); s.cue(0, 'overlay', 'static', 1.4, .9); s.cue(2, 'text', 'Who has the remote?', 2.6)
    o, at = versus(s, you, them, bs, dr, pd, 8, [(A, ['walk', 'calm', 'walk', 'hold'], 'eight', 'four'), (B, ['sync', 'walk', 'sync', 'hold'], 'funk', 'break'), (C, ['walk', 'sync', 'walk', 'hold'], 'eight', 'four'), (A, ['run', 'walk', 'run', 'hold'], 'eight', 'break'), (B, ['walk', 'run', 'walk', 'hold'], 'funk', 'four')], 1200)
    tv = [('stage', 'Main Stage'), ('rock', 'Rock Neck'), ('tiles', 'Piano Tiles'), ('drum', 'Festival Drum'), ('blocks', 'Block Slicer')]
    for k, (n, (id, name)) in enumerate(zip(o, tv)):
        s.cue(n, 'overlay', 'static', .5, .9); s.cue(n, 'style', id); s.cue(n + .5, 'text', 'Channel %d: %s' % (k + 2, name), 2.4)
    s.cue(at, 'overlay', 'static', .5, .9); s.cue(at, 'style', 'orbit'); s.cue(at + .5, 'text', 'Channel 7: Orbit', 2.4)
    e = together(s, you, them, bs, dr, pd, at, A + C, ['walk', 'sync', 'walk', 'calm', 'walk', 'run', 'sync', 'hold'], 1270)
    s.cue(e, 'style', ''); s.cue(e, 'overlay', 'static', .5, .9); s.cue(e, 'text', 'Off', 2)
    ending(s, e, ((you, 72), (them, 60), (bs, 36)), dr); return week(s, W2, 2)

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
    return week(s, W2, 3)
def power_cut():
    """the light runs on your playing"""
    s = Song('Power Cut', 118, MIN, 2)
    you, them = s.track('Player', 'electric_guitar', 27), s.track('Opponent', 'trombone', 57)
    bs, dr, pd = s.track('Bass', 'bass_guitar', 33), s.track('Drums', 'drum_kit', 0, True), s.track('Backing', 'organ', 17)
    A, B, C = ['Dm', 'C', 'Bb', 'A7'], ['Gm', 'Dm', 'Bb', 'A7'], ['Bb', 'C', 'Dm', 'Dm']
    s.cue(0, 'npc', 'Juno', who='opponent'); s.cue(0, 'fade', '03050C', .1, .45); s.cue(1, 'text', 'Okay, the generator is on. Sort of', 3)
    drums(s, dr, 0, 2, 'hat'); bass(s, bs, 0, ['Dm', 'Dm'], 'root')
    o, at = versus(s, you, them, bs, dr, pd, 8, [(A, ['calm', 'walk', 'calm', 'hold'], 'root', 'rock'), (B, ['walk', 'calm', 'walk', 'hold'], 'eight', 'rock'), (C, ['walk', 'sync', 'walk', 'hold'], 'eight', 'rock'), (A, ['sync', 'walk', 'run', 'hold'], 'funk', 'break')], 1600, down=17)
    s.cue(o[1] - 1, 'flash', 'FFF6D0', .4); s.cue(o[1] - 1, 'lights', '', 1, 1.2); s.cue(o[1] + 1, 'text', 'Keep playing and it stays on', 3.4)
    s.cue(o[1] + 16, 'section', 'You are the power company'); s.d['special'].append([o[2] + 16, o[2] + 32, 5, 'HEAL GOLD'])
    s.cue(o[3] + 13, 'text', 'Do not stop now', 2); s.cue(at, 'section', 'Louder')
    e = together(s, you, them, bs, dr, pd, at, B + A, ['walk', 'run', 'walk', 'sync', 'run', 'walk', 'run', 'hold'], 1670, 'four')
    s.d['special'].append([at, e, 6, 'GOLD']); s.cue(e, 'lights', '', 0, 1); s.cue(e, 'fade', '03050C', 1, .3); s.cue(e, 'pose', 'hey', who='opponent')
    ending(s, e, ((you, 74), (them, 57), (bs, 38)), dr); return week(s, W3, 1)

def follow_me():
    """hear it, then play it back without seeing it"""
    s = Song('Follow Me', 100, MIN, 4)
    you, them = s.track('Player', 'flute', 73), s.track('Opponent', 'ocarina', 79)
    bs, dr, pd = s.track('Bass', 'double_bass', 32), s.track('Drums', 'bongos', 0, True), s.track('Backing', 'harp', 89)
    P = [['Em', 'Em'], ['C', 'D'], ['Em', 'Bm'], ['C', 'D']]
    R = [['hold', 'calm'], ['calm', 'hold'], ['calm', 'walk'], ['walk', 'hold'], ['walk', 'calm'], ['calm', 'sync'], ['walk', 'walk'], ['sync', 'hold'], ['walk', 'sync'], ['calm', 'hold']]
    s.cue(0, 'npc', 'Moth', who='opponent'); s.cue(0, 'fade', '05030F', .1, .5); s.cue(0, 'overlay', 'snow', 0, .35); s.cue(1, 'text', "I'll go first", 2.6)
    pads(s, pd, 0, ['Em', 'Em'], 55); at = 8
    veil = {2: .5, 4: .8, 6: 1}; says = {2: 'They get harder to see. You know how it goes though', 4: 'Listen first', 6: 'You do not need to see it'}
    for n, rh in enumerate(R):
        ch = P[n % 4]; m = melody(s, 1700 + n, ch, rh, 64, 81, 71)
        if n in veil: s.cue(at, 'veil', '', veil[n], 1.5); s.cue(at + .5, 'text', says[n], 3.2)
        for k, (t, down) in enumerate(((them, 0), (you, 0))):
            s.d['focus'].append([round(at * s.b, 1), 1 - k]); play(s, t, at, m, 0, .85)
            if n: drums(s, dr, at, 2, 'rock' if n > 3 else 'hat', False)
            bass(s, bs, at, ch, 'root'); pads(s, pd, at, ch, 55, ((0, 1.9), (2, 1.9)), .32); at += 8
        s.d['echo'].append([at - 16, 8])
    s.cue(at, 'veil', '', 0, .8); s.cue(at, 'section', 'Both of us'); s.cue(at, 'overlay', 'stars', 0, .8)
    e = together(s, you, them, bs, dr, pd, at, ['Em', 'C', 'D', 'Bm', 'C', 'D', 'Em', 'Em'], ['walk', 'calm', 'walk', 'sync', 'walk', 'calm', 'walk', 'hold'], 1770, 'rock', 'root')
    s.cue(e, 'overlay', 'stars', 0, 0); s.cue(e, 'pose', 'hey', who='opponent'); s.cue(e, 'text', 'You heard all of it', 2.4)
    ending(s, e, ((you, 76), (them, 71), (bs, 28)), dr); return week(s, W3, 2)

def daybreak():
    """everything from this week, everybody from the street, and then the sun"""
    s = Song('Daybreak', 138, MAJ, 2)
    you, them = s.track('Player', 'keytar', 81), s.track('Opponent', 'violin', 48)
    bs, dr, pd = s.track('Bass', 'bass_guitar', 38), s.track('Drums', 'drum_kit', 0, True), s.track('Backing', 'piano', 88)
    A, B, C = ['D', 'A', 'Bm', 'G'], ['G', 'A', 'Gbm', 'Bm'], ['Bm', 'G', 'D', 'A']
    s.cue(0, 'npc', 'Moth', who='opponent'); s.cue(0, 'fade', '04040E', .1, .55); s.cue(0, 'overlay', 'stars', 0, .6); s.cue(1, 'text', '5:12 in the morning', 2.8)
    pads(s, pd, 0, ['D', 'D'], 57); drums(s, dr, 4, 1, 'hat')
    o, at = versus(s, you, them, bs, dr, pd, 8, [(C, ['calm', 'walk', 'calm', 'hold'], 'root', 'hat'), (A, ['walk', 'sync', 'walk', 'hold'], 'eight', 'rock'), (B, ['run', 'walk', 'sync', 'hold'], 'eight', 'four'), (C, ['gallop', 'walk', 'gallop', 'hold'], 'eight', 'break')], 1800, down=7)
    s.cue(o[0], 'lights', '', 1, 1); s.cue(o[0] + 14, 'veil', '', .6, 1); s.cue(o[1], 'veil', '', 0, 1)
    s.cue(o[1], 'singer', 'Juno', who='opponent'); s.cue(o[2], 'singer', 'Virus', who='opponent'); s.cue(o[2] + 8, 'singer', 'Vee', who='opponent'); s.cue(o[3], 'singer', 'Moth', who='opponent')
    s.cue(o[3], 'text', "Okay. I'm letting it go", 2.6); s.cue(o[3] + 16, 'dawn', '', .35, 7); s.d['special'].append([o[2] + 16, o[2] + 32, 5, 'GOLD HEAL'])
    s.cue(at, 'lights', '', 0, 1.5); s.cue(at, 'dawn', '', 1, 16); s.cue(at, 'fade', '04040E', 5, 0); s.cue(at, 'overlay', 'stars', 0, 0); s.cue(at, 'kiai', '', 1); s.cue(at, 'section', 'Morning'); s.cue(at, 'flash', 'FFE0A0', .7)
    e = together(s, you, them, bs, dr, pd, at, A + B + A, ['run', 'walk', 'sync', 'walk', 'gallop', 'walk', 'run', 'sync', 'run', 'gallop', 'run', 'hold'], 1870)
    s.d['special'].append([at, e, 5, 'GOLD']); s.d['doubles'].append([at + 32, e, 4])
    for n, w in enumerate(('Vee', 'Juno', 'Virus', 'Moth')): s.cue(at + 16 + n * 8, 'singer', w, who='opponent')
    s.cue(e, 'kiai', '', 0); s.cue(e, 'pose', 'hey', who='player'); s.cue(e, 'pose', 'hey', who='opponent'); s.cue(e, 'text', 'Good morning', 2.8)
    ending(s, e, ((you, 74), (them, 69), (bs, 38)), dr); return week(s, W3, 3)

def encore():
    """the theme of the main menu: everybody in the band has a part"""
    s = Song('Encore', 132, MAJ, 0)
    you, vio, sax, bs, keys, tb, pad8, dr, pd = (s.track(*a) for a in (('Player', 'electric_guitar', 29), ('Violin', 'violin', 48), ('Saxophone', 'saxophone', 65), ('Bass', 'bass_guitar', 33), ('Keytar', 'keytar', 81), ('Trombone', 'trombone', 57), ('Launchpad', 'launchpad', 80), ('Drums', 'drum_kit', 0, True), ('Backing', 'synth_stack', 89)))
    A, B, C = ['C', 'G', 'Am', 'F'], ['F', 'G', 'Em', 'Am'], ['Dm', 'F', 'C', 'G']
    hook = melody(s, 1900, A, ['walk', 'sync', 'walk', 'hold'], 64, 81, 72); second = melody(s, 1901, B, ['sync', 'walk', 'run', 'hold'], 67, 84, 76); third = melody(s, 1902, C, ['calm', 'walk', 'calm', 'walk'], 64, 81, 69)
    def riff(t, at, ch, lo, hi, seed, rh, vel): play(s, t, at, melody(s, seed, ch, rh, lo, hi, (lo + hi) // 2), 0, vel)
    def stabs(t, at, ch, base, beats, vel):
        for i, c in enumerate(ch):
            r, q = chord(c)
            for b, l in beats: s.add(t, at + i * 4 + b, l, base + (r + q[1] - base) % 12, vel)
    s.cue(0, 'section', 'Curtain'); pads(s, pd, 0, A, 60); bass(s, bs, 0, A, 'root'); drums(s, dr, 0, 4, 'hat'); stabs(vio, 0, A, 67, ((0, 3.6),), .5); stabs(pad8, 0, A, 76, ((0, .5), (1.5, .5), (3, .5)), .35)
    at = 16
    for n, (ch, tune, up) in enumerate(((A, hook, 0), (A, hook, 0), (B, second, 0), (C, third, 0), (A, hook, 0), (B, second, 0), (C, third, 0), (A, hook, 0))):
        if n == 1: s.cue(at, 'section', 'Everybody')
        if n == 4: s.cue(at, 'section', 'One more'); s.cue(at, 'kiai', '', 1)
        play(s, you, at, tune, up, .8); drums(s, dr, at, 4, 'four' if n in (1, 4, 5, 7) else 'rock'); bass(s, bs, at, ch, 'eight' if n else 'root'); pads(s, pd, at, ch, 60, ((0, 1.8), (2, 1.8)), .3)
        stabs(keys, at, ch, 64, ((0.5, .5), (1.5, .5), (2.5, .5), (3.5, .5)), .32)
        if n % 2: riff(sax, at, ch, 60, 74, 1910 + n, ['calm', 'hold', 'walk', 'hold'], .42)
        else: stabs(sax, at, ch, 60, ((0, 1.5), (2, 1)), .35)
        if n != 0: stabs(tb, at, ch, 52, ((0, .75), (1.5, .5), (2.5, 1)), .5)
        stabs(vio, at, ch, 72, ((0, 1.9), (2, 1.9)), .32 if n < 4 else .42)
        if n > 1: riff(pad8, at, ch, 76, 91, 1930 + n, ['walk', 'calm', 'walk', 'calm'], .3)
        at += 16
    s.cue(at, 'kiai', '', 0); s.d['special'].append([80, at, 7, 'GOLD'])
    ending(s, at, ((you, 72), (vio, 76), (sax, 67), (bs, 36), (tb, 55)), dr); return s.d

def identity_crisis():
    """the hidden one: every game style there is, first four bars each, then two, then one"""
    s = Song('Identity Crisis', 150, MIN, 9)
    you = s.track('Player', 'keytar', 81)
    bs, dr, pd = s.track('Bass', 'bass_guitar', 38), s.track('Drums', 'drum_kit', 0, True), s.track('Backing', 'synth_stack', 90)
    A, B, C = ['Am', 'F', 'C', 'G'], ['F', 'G', 'Am', 'E'], ['Dm', 'Am', 'F', 'E']
    G = [('classic', 'Arrows'), ('stage', 'Main Stage'), ('drum', 'Festival Drum'), ('circles', 'Circles'), ('rock', 'Rock Neck'), ('ring', 'Ring'), ('runner', 'Runner'), ('tiles', 'Piano Tiles'), ('blocks', 'Block Slicer'), ('sheet', 'Sheet Music'), ('targets', 'Targets'), ('keys', 'Key Machine'), ('dance', 'Dance Pad'), ('orbit', 'Orbit')]
    s.cue(0, 'overlay', 'vignette', 0, .6); s.cue(1, 'text', 'You found it.', 2); s.cue(5, 'text', 'Which game is this, again?', 2.2)
    drums(s, dr, 0, 3, 'hat'); pads(s, pd, 0, ['Am', 'Am', 'E'], 50); at = 12
    def turn(k, bars, ch, rh, b, d, seed, gap, up=0):
        """one style; the player gets a breath before the next one, and its name while the breath lasts"""
        nonlocal at
        n = bars * 4
        s.cue(at - gap * .6, 'style', G[k][0]); s.cue(at - gap * .6, 'overlay', 'static', .3, .8); s.cue(at - gap, 'text', G[k][1] + '!', 1.5 if bars > 1 else .9)
        s.cue(at, 'zoom', '', .1)
        m = [(q, min(l, n - gap - q), p) for q, l, p in melody(s, seed, ch, rh, 64, 84, 72) if q < n - gap - .01]
        play(s, you, at, m, up, .85); drums(s, dr, at, bars, d, bars > 1); bass(s, bs, at, ch, b); pads(s, pd, at, ch, 55, ((0, 1.8), (2.5, 1.2)), .3)
        at += n
    s.cue(at, 'overlay', 'vignette', 0, 0)
    R = [['calm', 'walk', 'calm', 'walk'], ['walk', 'sync', 'walk', 'calm'], ['walk', 'walk', 'run', 'walk'], ['sync', 'walk', 'sync', 'walk']]
    for k in range(14): turn(k, 4, (A, B, C)[k // 2 % 3], R[k % 4], ('eight', 'funk')[k % 2], ('four', 'break')[k // 2 % 2], 1500 + k, 1.5)
    s.cue(at, 'section', 'Faster'); s.cue(at, 'kiai', '', 1); s.cue(at, 'overlay', 'glitch', 0, .5)
    for i, k in enumerate((4, 2, 7, 1, 11, 6, 13, 0)): turn(k, 2, (A[:2], A[2:], B[:2], B[2:])[i % 4], ['walk', ('run', 'sync')[i % 2]], 'eight', 'four', 1540 + i, 1)
    s.cue(at, 'section', 'FASTER'); s.cue(at, 'overlay', 'glitch', 0, 0); s.cue(at, 'overlay', 'fire', 0, .8)
    for i, k in enumerate((1, 8, 3, 9, 4, 12, 5, 10)): turn(k, 1, [(A + B)[i]], [('walk', 'sync')[i % 2]], 'eight', 'four', 1560 + i, 1)
    s.cue(at - .6, 'style', ''); s.cue(at, 'overlay', 'fire', 0, 0); s.cue(at, 'flash', 'FFFFFF', .6); s.cue(at, 'kiai', '', 0); s.cue(at + .5, 'text', 'Oh. This one.', 2.4); s.cue(at, 'pose', 'hey', who='player')
    ending(s, at, ((you, 69), (bs, 33)), dr); return s.d
json.dump([first_steps(), block_battle(), overtime(), pixel_rush(), paper_boats(), street_lights(), warm_up(), backstage(), spotlight(), loose_wires(), channel_surfing(), glitch(), power_cut(), follow_me(), daybreak(), encore(), identity_crisis()], sys.stdout)
