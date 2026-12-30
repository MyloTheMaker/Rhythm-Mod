"""Draws the skins of everybody in the stories: make_skins.py <folder>. With --sheet FILE also a picture of them all."""
import random, sys, zlib
from PIL import Image
PARTS = {'head': (0, 0, 8, 8, 8), 'body': (16, 16, 8, 12, 4), 'rarm': (40, 16, 4, 12, 4), 'larm': (32, 48, 4, 12, 4), 'rleg': (0, 16, 4, 12, 4), 'lleg': (16, 48, 4, 12, 4),
         'hat': (32, 0, 8, 8, 8), 'jacket': (16, 32, 8, 12, 4), 'rsleeve': (40, 32, 4, 12, 4), 'lsleeve': (48, 48, 4, 12, 4), 'rpants': (0, 32, 4, 12, 4), 'lpants': (0, 48, 4, 12, 4)}
class Skin:
    def __init__(s, name, slim=False): s.name, s.slim, s.im, s.r = name, slim, Image.new('RGBA', (64, 64), (0, 0, 0, 0)), random.Random(zlib.crc32(name.encode()))
    def rect(s, part, side):
        u, v, w, h, d = PARTS[part]
        if s.slim and part in ('rarm', 'larm', 'rsleeve', 'lsleeve'): w = 3
        return {'top': (u + d, v, w, d), 'bottom': (u + d + w, v, w, d), 'right': (u, v + d, d, h), 'front': (u + d, v + d, w, h), 'left': (u + d + w, v + d, d, h), 'back': (u + 2 * d + w, v + d, w, h)}[side]
    def px(s, part, side, x, y, c, rough=0):
        u, v, w, h = s.rect(part, side)
        if x < 0: x += w
        if y < 0: y += h
        if not (0 <= x < w and 0 <= y < h): return
        k = 1 + s.r.uniform(-rough, rough)
        s.im.putpixel((u + x, v + y), tuple(max(0, min(255, int(q * k))) for q in c) + (255,))
    def fill(s, part, c, y0=0, y1=99, sides=('top', 'bottom', 'right', 'front', 'left', 'back'), rough=.05, shade=.16):
        """cloth or skin: a bit rough, darker further down and towards the edges"""
        for side in sides:
            _, _, w, h = s.rect(part, side)
            for y in range(h):
                if side not in ('top', 'bottom') and not y0 <= y <= y1: continue
                for x in range(w):
                    k = 1.04 if side == 'top' else .8 if side == 'bottom' else 1 - shade * y / h - (.07 if x in (0, w - 1) else 0) - (.05 if side in ('back',) else 0)
                    s.px(part, side, x, y, tuple(q * k for q in c), rough)
    def art(s, part, side, x, y, rows, colors):
        """rows of letters, '.' = leave it"""
        for j, row in enumerate(rows):
            for i, ch in enumerate(row):
                if ch != '.': s.px(part, side, x + i, y + j, colors[ch], .03)
    def ring(s, part, y, c, sides=('right', 'front', 'left', 'back')):
        for side in sides:
            for x in range(s.rect(part, side)[2]): s.px(part, side, x, y, c, .04)
    def arms(s, sleeve, skin, till): 
        for p in ('rarm', 'larm'): s.fill(p, skin); s.fill(p, sleeve, 0, till, ('top', 'right', 'front', 'left', 'back'))
    def legs(s, cloth, shoe, sole=None, at=9):
        for p in ('rleg', 'lleg'):
            s.fill(p, cloth); s.fill(p, shoe, at, 11)
            if sole: s.ring(p, 11, sole)
    def save(s, to): s.im.save(f'{to}/{s.name}.png')
D = lambda c, k: tuple(max(0, min(255, int(q * k))) for q in c)
WHITE = (240, 240, 245); INK = (24, 20, 30)

def vee():
    s = Skin('vee', True); skin, hair, hood, teal = (206, 150, 112), (38, 132, 130), (222, 164, 52), (60, 210, 200)
    s.fill('head', skin, shade=.08); s.fill('head', hair, 0, 7, ('top',)); s.fill('head', hair, 0, 5, ('back',)); s.fill('head', D(hair, .7), 6, 7, ('back',))
    for side in ('left', 'right'): s.fill('head', hair, 0, 2, (side,)); s.fill('head', D(hair, .65), 3, 4, (side,))
    s.art('head', 'front', 0, 0, ['hhhhhhhh', 'hhhhhhH.', 'hhH.....', 'h..b..b.', '.we..ew.', '..f..f..', '...mm...', '........'], dict(h=hair, H=D(hair, 1.25), b=(70, 44, 34), w=WHITE, e=(58, 38, 30), f=(178, 112, 84), m=(150, 82, 74)))
    # headphones round the head
    for x in range(8):
        for y in (3, 4): s.px('hat', 'top', x, y, (44, 42, 54), .05)
    for side in ('left', 'right'):
        s.art('hat', side, 2, 0, ['.kk.', '.kk.', 'kkkk', 'kttk', 'kttk', 'kkkk'], dict(k=(44, 42, 54), t=teal))
    s.fill('body', hood); s.fill('jacket', hood, 0, 1, ('back', 'left', 'right', 'front')); s.fill('jacket', D(hood, .9), 2, 3, ('back',)); s.fill('jacket', D(hood, .85), 10, 11, ('front', 'back', 'left', 'right'))
    s.art('body', 'front', 1, 0, ['.ssss.', '..ss..', 'l....l', '.l..l.', '..ll..', '..pp..', '..pq..'], dict(s=skin, l=(40, 46, 70), p=WHITE, q=(230, 80, 100)))
    s.art('jacket', 'front', 1, 7, ['.kkkk.', 'k....k'], dict(k=D(hood, .72)))
    s.arms(hood, skin, 7); 
    for p in ('rarm', 'larm'): s.ring(p, 7, D(hood, .72))
    s.ring('larm', 10, (60, 60, 70)); s.legs((46, 46, 60), (206, 60, 62), WHITE); s.px('rleg', 'front', 1, 5, skin); s.px('rleg', 'front', 2, 5, D(skin, .9))
    return s
def nova():
    s = Skin('nova', True); skin, hair, gold = (112, 70, 50), (226, 222, 236), (244, 190, 66)
    s.fill('head', skin, shade=.08); s.fill('head', hair, 0, 7, ('top', 'back')); 
    for side in ('left', 'right'): s.fill('head', hair, 0, 4, (side,)); s.px('head', side, 3 if side == 'right' else 4, 5, gold)
    s.art('head', 'front', 0, 0, ['hhhhhhhh', 'hh.hh.hh', 'h......h', '.b....b.', '.ew..we.', '.g....g.', '...rr...', '........'], dict(h=hair, b=(60, 36, 30), e=(40, 24, 20), w=WHITE, g=gold, r=(170, 60, 90)))
    for side in ('front', 'left', 'right', 'back'): # a cloud of curls
        for x in range(8):
            for y in range(5 if side == 'back' else 3 if side != 'front' else 1):
                if s.r.random() < .8: s.px('hat', side, x, y, D(hair, s.r.uniform(.88, 1.06)))
    s.fill('hat', hair, 0, 7, ('top',))
    s.fill('body', (92, 46, 140)); s.arms(gold, skin, 9); s.legs((58, 34, 96), WHITE, gold)
    for p in ('jacket',):
        for side in ('front', 'back', 'left', 'right'):
            w = s.rect(p, side)[2]
            for x in range(w):
                for y in range(9):
                    if side == 'front' and x in (2, 3, 4, 5): continue
                    s.px(p, side, x, y, D(gold, s.r.choice((.8, .95, 1, 1.18))))
    s.art('body', 'front', 2, 2, ['.yy.', 'yyyy', '.yy.', 'y..y'], dict(y=(250, 226, 140))); s.art('jacket', 'back', 1, 2, ['..ww..', '..ww..', 'wwwwww', '.wwww.', '.w..w.'], dict(w=WHITE))
    for p in ('rarm', 'larm'):
        for side in ('front', 'back', 'left', 'right'):
            for _ in range(9): s.px(p, side, s.r.randrange(4), s.r.randrange(9), D(gold, 1.25))
    return s
def echo():
    s = Skin('echo'); skin, hair, blue, coat = (238, 204, 184), (34, 32, 50), (70, 150, 255), (54, 92, 190)
    s.fill('head', skin, shade=.08); s.fill('head', hair, 0, 7, ('top', 'back')); s.fill('head', blue, 6, 7, ('back',))
    for side in ('left', 'right'): s.fill('head', hair, 0, 7, (side,)); s.fill('head', blue, 6, 7, (side,)); s.fill('head', skin, 3, 6, (side,)) if False else None
    s.art('head', 'front', 0, 0, ['hhhhhhhh', 'hhhhhhhh', 'hhhhH..h', 'hh.b..bh', 'h.we.ewh', 'h......h', 'b..mm..b', 'B......B'], dict(h=hair, H=D(hair, 1.7), b=blue, B=D(blue, .8), w=WHITE, e=(50, 80, 140), m=(200, 120, 120)))
    s.art('head', 'front', 2, 3, ['i..i'], dict(i=(60, 50, 66)))
    s.fill('body', (232, 234, 240)); s.fill('jacket', coat); s.arms(coat, skin, 10); s.legs((40, 42, 56), (228, 230, 240), blue)
    for x in (3, 4):
        for y in range(12): u, v, *_ = s.rect('jacket', 'front'); s.im.putpixel((u + x, v + y), (0, 0, 0, 0))
    for y in (2, 5, 8, 11): # quilting
        s.ring('jacket', y, D(coat, .72), ('right', 'left', 'back')); 
        for x in (0, 1, 2, 5, 6, 7): s.px('jacket', 'front', x, y, D(coat, .72))
        for p in ('rarm', 'larm'): s.ring(p, min(y, 10), D(coat, .72))
    s.art('jacket', 'back', 1, 3, ['w.ww.w', 'ww..ww', 'w.ww.w'], dict(w=D(blue, 1.3)))
    return s
def juno():
    s = Skin('juno', True); skin, hair, vest, hat, tape = (244, 206, 176), (196, 88, 40), (255, 122, 34), (250, 204, 50), (226, 232, 226)
    s.fill('head', skin, shade=.08); s.fill('head', hair, 0, 7, ('top', 'back')); 
    for side in ('left', 'right'): s.fill('head', hair, 0, 5, (side,))
    s.art('head', 'front', 0, 0, ['hhhhhhhh', 'hhhhhhhh', 'hh.hh..h', 'h.b...b.', '.ew..we.', '.f.ff.f.', '...mm...', '........'], dict(h=hair, b=D(hair, .7), e=(56, 120, 80), w=WHITE, f=(222, 158, 122), m=(190, 100, 90)))
    s.fill('hat', hat, 0, 7, ('top',)); s.fill('hat', hat, 0, 2, ('front', 'left', 'right', 'back'), shade=.3); s.ring('hat', 2, D(hat, .78))
    s.art('hat', 'front', 3, 0, ['ww', 'ww'], dict(w=WHITE))
    for z in range(8): s.px('hat', 'top', 3, z, D(hat, 1.12)); s.px('hat', 'top', 4, z, D(hat, 1.12))
    for side, x in (('left', 1), ('right', 6)): # braids
        for y in range(5, 8): s.px('hat', side, x, y, hair if y % 2 else D(hair, .75))
    s.fill('body', (76, 98, 132)); s.arms((76, 98, 132), skin, 8); s.fill('jacket', vest, 0, 9, ('front', 'back', 'left', 'right'))
    for y in (4, 8): s.ring('jacket', y, tape)
    for y in range(10):
        for x in (3, 4): u, v, *_ = s.rect('jacket', 'front'); s.im.putpixel((u + x, v + y), (0, 0, 0, 0)) if y < 9 else None
    for y in range(4): s.px('jacket', 'front', 1, y, tape); s.px('jacket', 'front', 6, y, tape); s.px('jacket', 'back', 1, y, tape); s.px('jacket', 'back', 6, y, tape)
    s.ring('body', 11, (96, 60, 36)); s.ring('body', 10, (120, 76, 44)); s.px('body', 'front', 3, 10, (220, 190, 90)); s.px('body', 'front', 4, 10, (220, 190, 90)); s.art('rpants', 'right', 1, 0, ['kk', 'kr', 'k.', 'g.'], dict(k=(96, 60, 36), r=(210, 50, 50), g=(190, 196, 204)))
    s.legs((64, 62, 74), (152, 106, 58), (60, 42, 30), 8)
    for p in ('rarm', 'larm'): s.ring(p, 8, (54, 72, 100)); s.fill(p, (236, 214, 150), 10, 11, ('front', 'left', 'right', 'back', 'bottom'))
    return s
def moth():
    s = Skin('moth'); fluff, brown, dark, wing = (240, 228, 200), (170, 122, 82), (92, 60, 44), (214, 176, 124)
    for p in ('head', 'body', 'rarm', 'larm', 'rleg', 'lleg'): s.fill(p, fluff, rough=.09)
    s.fill('head', D(fluff, 1.02), 0, 7, ('top',), .1)
    s.art('head', 'front', 0, 0, ['........', '........', 'kkk..kkk', 'kWk..kWk', 'kkk..kkk', 'kkk..kkk', '.p.nn.p.', '........'], dict(k=(30, 22, 34), W=WHITE, p=(244, 170, 160), n=(150, 100, 90)))
    for side, x in (('left', 0), ('right', 6)): s.art('head', side, x, 2, ['kk', 'kk', 'kk', 'kk'], dict(k=(30, 22, 34)))
    # feelers, laid back over the head, and a ruff
    for z in range(8): 
        for x in (1, 6): s.px('hat', 'top', x, z, brown, .1)
        if z % 2 == 0: s.px('hat', 'top', 0, z, dark); s.px('hat', 'top', 7, z, dark); s.px('hat', 'top', 2, z, dark); s.px('hat', 'top', 5, z, dark)
    s.art('hat', 'front', 0, 0, ['db....bd', '.b....b.'], dict(b=brown, d=dark))
    for side in ('front', 'left', 'right', 'back'):
        for x in range(s.rect('hat', side)[2]):
            for y in (6, 7) if x % 2 and side != 'front' else (7,): s.px('hat', side, x, y, D(fluff, 1.05), .05)
        w = s.rect('jacket', side)[2]
        for x in range(w):
            for y in range(3 if x % 2 else 2): s.px('jacket', side, x, y, D(fluff, 1.05), .06)
    for y in (5, 7, 9): s.ring('body', y, (214, 190, 150))
    # folded wings
    s.fill('jacket', wing, 2, 11, ('back',), .08)
    s.art('jacket', 'back', 0, 2, ['bwwddwwb', 'wwwddwww', 'woowwoow', 'wokwwkow', 'woowwoow', 'wwwwwwww', 'bwwwwwwb', 'wbbwwbbw', 'wwwbbwww', 'bbbbbbbb'], dict(b=brown, w=wing, d=dark, o=(250, 236, 200), k=(206, 84, 70)))
    for side, x in (('left', 0), ('right', 2)): s.art('jacket', side, x, 2, ['wb'] * 10, dict(w=wing, b=brown))
    for p in ('rarm', 'larm', 'rleg', 'lleg'): s.fill(p, dark, 9, 11, ('front', 'left', 'right', 'back', 'bottom')); s.ring(p, 5, (222, 202, 164))
    return s
def tv(name, case, glow, face, king=False):
    s = Skin(name); s.fill('head', case, shade=.25); black = (18, 11, 22)
    s.art('head', 'front', 0, 0, ['........', '.kkkkkk.', '.kkkkkk.', '.kkkkkk.', '.kkkkkk.', '.kkkkkk.', '........', '.r.vvvv.'], dict(k=black, r=glow, v=D(case, .5)))
    s.art('head', 'front', 1, 1, face, dict(g=glow, d=D(glow, .32), k=black))
    s.art('head', 'back', 1, 1, ['vvvvvv', '......', 'vvvvvv', '......', 'vvvvvv', '..kk..'], dict(v=D(case, .55), k=black))
    for side in ('left', 'right'): s.art('head', side, 2, 2, ['v.v.', 'v.v.', 'v.v.', 'v.v.'], dict(v=D(case, .6)))
    for p in ('body', 'rarm', 'larm', 'rleg', 'lleg'): s.fill(p, (34, 27, 44), rough=.12)
    wires = [glow, (60, 200, 220), (236, 196, 70), (120, 84, 150)]
    for p in ('body', 'rarm', 'larm', 'rleg', 'lleg'): # cables wandering down
        for side in ('front', 'back', 'left', 'right'):
            w, h = s.rect(p, side)[2:]
            for c in range(max(1, w // 2)):
                x, col = s.r.randrange(w), s.r.choice(wires)
                for y in range(h):
                    s.px(p, side, x, y, D(col, .8 if y % 3 else 1), .05)
                    if s.r.random() < .3: x = max(0, min(w - 1, x + s.r.choice((-1, 1))))
    s.art('body', 'front', 2, 3, ['kkkk', 'kggk', 'kggk', 'kkkk'], dict(k=black, g=glow))
    for p in ('rarm', 'larm'): s.fill(p, D(case, .7), 10, 11, ('front', 'left', 'right', 'back', 'bottom'))
    for p in ('rleg', 'lleg'): s.fill(p, D(case, .7), 10, 11, ('front', 'left', 'right', 'back', 'bottom'))
    if not king:
        for z in range(4): s.px('hat', 'top', 2 - z // 2, 3 - z, (170, 170, 190)); s.px('hat', 'top', 5 + z // 2, 3 - z, (170, 170, 190))
        s.px('hat', 'top', 1, 0, glow); s.px('hat', 'top', 6, 0, glow)
    else:
        gold = (255, 206, 70)
        for side in ('front', 'left', 'right', 'back'): s.art('hat', side, 0, 0, ['g.gg.gg.' if side != 'front' else 'g.grrg.g', 'gggggggg'], dict(g=gold, r=(255, 60, 110)))
        cape = (150, 24, 60); s.fill('jacket', cape, 0, 11, ('back',)); s.fill('jacket', (244, 240, 248), 0, 1, ('back', 'left', 'right', 'front')); 
        for x in (1, 4, 6): s.px('jacket', 'back', x, 1, INK)
        for x in range(8): s.px('jacket', 'back', x, 11, gold)
        for p in ('rsleeve', 'lsleeve', 'rpants', 'jacket'): # bits of him that aren't where they should be
            for _ in range(9):
                side = s.r.choice(('front', 'left', 'right')); w, h = s.rect(p, side)[2:]; y = s.r.randrange(2, h); x = s.r.randrange(w); c = s.r.choice(((60, 230, 255), (255, 60, 160), (255, 255, 255)))
                for k in range(s.r.randrange(1, 4)):
                    if x + k < w: s.px(p, side, x + k, y, c)
    return s
def planet(name, rock, glow, hair, cloth, scarf, boots):
    """Cinder and Brook: the same kid twice, once warm and once cold"""
    s = Skin(name, True); dark = D(rock, .62)
    for p in ('head', 'body', 'rarm', 'larm', 'rleg', 'lleg'): s.fill(p, rock, rough=.09)
    s.fill('head', hair, 0, 7, ('top',), .12); s.fill('head', hair, 0, 5, ('back',), .12)
    for side in ('left', 'right'): s.fill('head', hair, 0, 3, (side,), .12)
    s.art('head', 'front', 0, 0, ['hhhhhhhh', 'hhHhhHhh', 'h.hh.h.h', '........', '.we..ew.', '........', '..mmmm..', '........'], dict(h=hair, H=D(hair, 1.25), w=WHITE, e=INK, m=dark))
    for x, y in ((0, 5), (6, 6), (7, 3)): s.px('head', 'front', x, y, glow)
    # craters, and light in the cracks
    for p in ('rarm', 'larm'):
        for side in ('front', 'right', 'left', 'back'): s.px(p, side, s.r.randrange(3), s.r.randrange(8, 12), dark); s.px(p, side, s.r.randrange(3), s.r.randrange(8, 12), glow)
    for side in ('front', 'left', 'right', 'back'): # hair that stands up
        for x in range(8):
            for y in range(2):
                if (x + y) % 2 == 0: s.px('hat', side, x, y, D(hair, s.r.uniform(.95, 1.25)))
    for x in range(8):
        for z in range(8):
            if s.r.random() < .55: s.px('hat', 'top', x, z, D(hair, s.r.uniform(.95, 1.3)))
    s.fill('body', cloth); s.arms(cloth, rock, 7)
    for p in ('rarm', 'larm'): s.ring(p, 7, D(cloth, .7)); s.ring(p, 2, scarf)
    s.art('body', 'front', 1, 4, ['.ggg..', 'g...g.', 'g.o.gg', 'g...g.', '.ggg..'], dict(g=glow, o=WHITE)); s.ring('body', 11, D(cloth, .7))
    for side in ('front', 'left', 'right', 'back'): # a scarf
        for x in range(s.rect('jacket', side)[2]):
            for y in (0, 1): s.px('jacket', side, x, y, scarf if (x + y) % 3 else D(scarf, .8))
    for y in range(2, 7): s.px('jacket', 'back', 5, y, scarf); s.px('jacket', 'back', 6, y, D(scarf, .8))
    s.legs(D(cloth, .5), boots, WHITE, 8)
    return s
def bot():
    s = Skin('bot'); plate, dark, cyan, pink = (206, 212, 226), (70, 76, 98), (80, 230, 255), (255, 90, 190)
    for p in ('head', 'body', 'rarm', 'larm', 'rleg', 'lleg'): s.fill(p, plate, rough=.02)
    s.art('head', 'front', 0, 1, ['dddddddd', 'dkkkkkkd', 'dkckkckd', 'dkckkckd', 'dkkkkkkd', '........', '..dddd..'], dict(d=dark, k=(20, 22, 36), c=cyan))
    for side in ('left', 'right'): s.art('head', side, 2, 2, ['dddd', 'dppd', 'dppd', 'dddd'], dict(d=dark, p=pink))
    s.art('head', 'top', 3, 3, ['pp', 'pp'], dict(p=pink)); s.art('head', 'back', 1, 2, ['d.dd.d'] * 3, dict(d=dark))
    s.art('body', 'front', 1, 2, ['.dddd.', 'dkkkkd', 'dkppkd', 'dkppkd', 'dkkkkd', '.dddd.', '......', 'c.p.c.'], dict(d=dark, k=(34, 36, 54), p=pink, c=cyan))
    s.art('body', 'back', 1, 2, ['dddddd', 'd....d', 'dccccd', 'd....d', 'dddddd'], dict(d=dark, c=cyan)); s.ring('body', 11, dark)
    for p in ('rarm', 'larm', 'rleg', 'lleg'): s.ring(p, 0, dark); s.ring(p, 5, dark); s.ring(p, 6, D(dark, .7)); s.fill(p, dark, 10, 11, ('front', 'left', 'right', 'back', 'bottom'))
    s.ring('rarm', 3, cyan); s.ring('larm', 3, pink); s.ring('rleg', 8, pink); s.ring('lleg', 8, cyan)
    return s
def otis():
    """drives the last train"""
    s = Skin('otis'); skin, grey, coat, brass, red = (150, 100, 72), (206, 204, 200), (38, 52, 86), (232, 188, 88), (190, 54, 52)
    s.fill('head', skin, shade=.08); s.fill('head', grey, 3, 6, ('back',)); s.fill('head', coat, 0, 7, ('top',))
    for side in ('left', 'right'): s.fill('head', grey, 3, 5, (side,)); s.px('head', side, 4 if side == 'left' else 3, 4, D(skin, .9))
    s.art('head', 'front', 0, 0, ['........', '........', '........', '.gg..gg.', '.we..ew.', '...nn...', '.gggggg.', '.g.mm.g.'], dict(g=grey, w=WHITE, e=(52, 40, 34), n=D(skin, .84), m=(120, 70, 58)))
    # the cap
    s.fill('hat', coat, 0, 7, ('top',)); s.fill('hat', coat, 0, 1, ('front', 'left', 'right', 'back'), shade=.2); s.ring('hat', 1, red); s.ring('hat', 2, INK, ('front',)); s.art('hat', 'front', 3, 0, ['bb', 'bb'], dict(b=brass))
    s.fill('body', (226, 222, 210)); s.fill('jacket', coat); s.arms(coat, skin, 9); s.legs(D(coat, .72), (40, 34, 36), (20, 18, 22))
    s.art('body', 'front', 3, 0, ['rr', 'rr', 'rr', 'rr'], dict(r=red))
    for y in range(4):
        for x in (3, 4): u, v, *_ = s.rect('jacket', 'front'); s.im.putpixel((u + x, v + y), (0, 0, 0, 0))
    for y in (5, 7, 9): s.px('jacket', 'front', 2, y, brass); s.px('jacket', 'front', 5, y, brass)
    s.art('jacket', 'front', 5, 2, ['bb'], dict(b=brass)); s.ring('jacket', 11, D(coat, .7))
    for x in range(8): s.px('jacket', 'front', x, 6, D(brass, .8) if x in (6, 7) else D(coat, .9)) # a watch chain
    for p in ('rarm', 'larm'): s.ring(p, 8, brass); s.ring(p, 9, red); s.fill(p, WHITE, 10, 11, ('front', 'left', 'right', 'back', 'bottom'))
    return s
ALL = [otis(), vee(), nova(), echo(), juno(), moth(), planet('cinder', (186, 92, 66), (255, 196, 70), (255, 120, 40), (120, 34, 44), (255, 214, 120), (70, 36, 40)), planet('brook', (128, 174, 214), (190, 250, 255), (226, 244, 255), (38, 70, 140), (150, 230, 240), (32, 44, 80)), tv('virus', (104, 80, 124), (255, 92, 120), ['kkkkkk', 'gkkkkg', 'gkkkkg', 'kkkkkk', 'kggggk']), tv('glitch_king', (196, 150, 48), (180, 92, 255), ['gkkkkg', 'ggkkgg', 'kkkkkd', 'dkkkkk', 'gkggkg'], True), bot()]
def show(s, back):
    o = Image.new('RGBA', (16, 32), (0, 0, 0, 0)); a = 3 if s.slim else 4; side = 'back' if back else 'front'
    at = {'head': (4, 0), 'body': (4, 8), 'rarm': (4 - a, 8), 'larm': (12, 8), 'rleg': (4, 20), 'lleg': (8, 20)}
    if back: at |= {'rarm': (12, 8), 'larm': (4 - a, 8), 'rleg': (8, 20), 'lleg': (4, 20)}
    for p, q in (('head', 'hat'), ('body', 'jacket'), ('rarm', 'rsleeve'), ('larm', 'lsleeve'), ('rleg', 'rpants'), ('lleg', 'lpants')):
        for x in (p, q): u, v, w, h = s.rect(x, side); f = s.im.crop((u, v, u + w, v + h)); o.alpha_composite(f, at[p])
    return o
if __name__ == '__main__':
    for s in ALL: s.save(sys.argv[1])
    if '--sheet' in sys.argv:
        o = Image.new('RGBA', (len(ALL) * 20, 70), (52, 50, 72, 255))
        for i, s in enumerate(ALL): o.alpha_composite(show(s, False), (i * 20 + 2, 1)); o.alpha_composite(show(s, True), (i * 20 + 2, 36))
        o.resize((o.width * 10, o.height * 10), 0).save(sys.argv[sys.argv.index('--sheet') + 1])
