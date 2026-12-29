#!/usr/bin/env python3
"""Makes the mod's models, textures, animations and data files. Run it after changing something here:  python3 tools/make_assets.py

Models are boxes in pixels around the point where the player holds the instrument:
x = the player's right, y = up, z = behind them (so minus z is in front).
"""
import copy, json, math, os, random
from PIL import Image, ImageDraw

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources')
A, D = os.path.join(ROOT, 'assets', 'rhythmmod'), os.path.join(ROOT, 'data', 'rhythmmod')

def put(base, path, obj):
    p = os.path.join(base, path)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    if isinstance(obj, Image.Image): obj.save(p)
    else:
        with open(p, 'w') as f: json.dump(obj, f, separators=(',', ':') if len(json.dumps(obj)) > 4000 else None, indent=None if len(json.dumps(obj)) > 4000 else 2)

# ------------------------------------------------------------------ palette
COLORS = dict(wood=0xB9783F, darkwood=0x6B3F22, redwood=0x9C3B22, black=0x1C1B22, white=0xEDEBE4, grey=0x8D9099, dark=0x3A3B45, steel=0xC3C9D1,
              gold=0xF0B93A, darkgold=0xB57F1E, red=0xD8313C, pink=0xFF5FA2, purple=0x8A4DE0, blue=0x3D7BFF, cyan=0x3FD9E8, green=0x3CC76A, lime=0xA6E84A,
              yellow=0xFFE35A, orange=0xFF8A3C, cream=0xF2DFB8, skin=0xD9A877, navy=0x26305E, magenta=0xE23BC8, teal=0x1F9A94)
IDX = {k: i for i, k in enumerate(COLORS)}

def rgb(c): return (c >> 16 & 255, c >> 8 & 255, c & 255)
def shade(c, f): return tuple(max(0, min(255, int(v * f))) for v in c)

def palette():
    im = Image.new('RGBA', (64, 64), (0, 0, 0, 0))
    r = random.Random(4)
    for k, i in IDX.items():
        x0, y0, c = i % 8 * 8, i // 8 * 8, rgb(COLORS[k])
        grain = 'wood' in k
        for y in range(8):
            for x in range(8):
                f = 1.08 - y * .03
                if x in (0, 7) or y in (0, 7): f *= .86
                if x == 1 and y == 1: f *= 1.14
                if grain and (y + (x // 3)) % 3 == 0: f *= .9
                f *= 1 + r.uniform(-.025, .025)
                im.putpixel((x0 + x, y0 + y), shade(c, f) + (255,))
    return im

def box(x0, y0, z0, x1, y1, z1, color, rot=None):
    """rot = (axis, angle, (x, y, z)); the game allows -45, -22.5, 0, 22.5 and 45 degrees"""
    i = IDX[color]
    u, v = i % 8 * 2, i // 8 * 2
    e = {'from': [round(x0 + 8, 3), round(y0 + 8, 3), round(z0 + 8, 3)], 'to': [round(x1 + 8, 3), round(y1 + 8, 3), round(z1 + 8, 3)],
         'faces': {f: {'uv': [u, v, u + 2, v + 2], 'texture': '#0'} for f in ('north', 'south', 'east', 'west', 'up', 'down')}}
    for a in e['from'] + e['to']: assert -16 <= a <= 32, (x0, y0, z0, x1, y1, z1)
    if rot: e['rotation'] = {'origin': [c + 8 for c in rot[2]], 'axis': rot[0], 'angle': rot[1]}
    return e

def drum(x, z, r, y0, y1, side, top, rim='steel'):
    """a round-ish drum: two crossed boxes, a rim and a skin"""
    k = r * .7
    return [box(x - r, y0, z - k, x + r, y1, z + k, side), box(x - k, y0 + .01, z - r, x + k, y1 - .01, z + r, side),
            box(x - r - .2, y1, z - k, x + r + .2, y1 + .5, z + k, rim), box(x - k, y1 + .01, z - r - .2, x + k, y1 + .51, z + r + .2, rim),
            box(x - r + .5, y1 + .3, z - k + .3, x + r - .5, y1 + .7, z + k - .3, top), box(x - k + .3, y1 + .31, z - r + .5, x + k - .3, y1 + .71, z + r - .5, top)]

def cymbal(x, y, z, r, color='gold'): return [box(x - r, y, z - r * .7, x + r, y + .4, z + r * .7, color), box(x - r * .7, y + .01, z - r, x + r * .7, y + .41, z + r, color), box(x - .8, y + .4, z - .8, x + .8, y + .9, z + .8, 'darkgold')]

# ------------------------------------------------------------------ arms
def reach(arm, x, y, z):
    """Angles that point an arm at a spot. Measured from between the feet: x = right, y = up (shoulders 22, eyes 28), z = behind."""
    dx, dy, dz = x - (5 if arm == 'R' else -5), y - 22, z
    n = math.sqrt(dx * dx + dy * dy + dz * dz) or 1
    ex, ey, ez = -dx / n, -dy / n, dz / n
    s = math.sqrt(max(0, 1 - ey * ey))
    return [round(-math.degrees(math.acos(max(-1, min(1, ey)))), 1), round(math.degrees(math.atan2(-ex, -ez)), 1) if s > .02 else 0, 0]

ARM = {'R': 'right_arm', 'L': 'left_arm'}

def clip(length, bones, loop=False): return {'loop': loop, 'animation_length': length, 'bones': bones}
def rot(*keys): return {'rotation': {str(t): v for t, v in keys}}
def pos(*keys): return {'position': {str(t): v for t, v in keys}}
def both(r, p): return {**r, **p}

def strike(arm, up, down, back=.34):
    """a hand comes down on a spot, stays a moment and leaves"""
    return {ARM[arm]: rot((0, reach(arm, *up)), (.05, reach(arm, *down)), (.16, reach(arm, *down)), (back, reach(arm, *up)))}

def bob(inst, R, L, sway=3, dip=.6, head=6, extra=None):
    """what the body does between notes; one second here is one beat of the song"""
    b = {
        'root': pos((0, [0, 0, 0]), (.12, [0, -dip, 0]), (.6, [0, 0, 0]), (1, [0, 0, 0]), (1.12, [0, -dip, 0]), (1.6, [0, 0, 0]), (2, [0, 0, 0])),
        'body': rot((0, [2, sway, -sway * .6]), (1, [2, -sway, sway * .6]), (2, [2, sway, -sway * .6])),
        'head': rot((0, [head, -sway, 0]), (.15, [head + 5, -sway, 0]), (.7, [head - 3, 0, 0]), (1.15, [head + 5, sway, 0]), (1.7, [head - 3, 0, 0]), (2, [head, -sway, 0])),
        'right_arm': rot((0, reach('R', *R))), 'left_arm': rot((0, reach('L', *L))),
        'right_leg': rot((0, [0, 6, 3])), 'left_leg': rot((0, [0, -6, -3])),
    }
    b.update(extra or {})
    return clip(2, b, True)

def ending(R, L, keep=False):
    """the three ways a song can end, and a slip"""
    up = [reach('R', 9, 40, -3), reach('L', -9, 40, -3)]
    a = {'win': clip(2.4, {
            'root': both(pos((0, [0, 0, 0]), (.25, [0, 6, 0]), (.5, [0, 0, 0]), (.75, [0, 5, 0]), (1, [0, 0, 0])), rot((0, [0, 0, 0]), (.5, [0, 360, 0]), (2.4, [0, 360, 0]))),
            'body': rot((0, [0, 0, 0]), (.6, [-8, 0, 0]), (2.4, [-6, 0, 0])), 'head': rot((0, [0, 0, 0]), (.6, [-18, 0, 0]), (2.4, [-12, 0, 0])),
            'right_arm': rot((0, reach('R', *R)), (.6, up[0]), (1.1, reach('R', 13, 38, -4)), (1.6, up[0]), (2.4, reach('R', 11, 39, -4))),
            'left_arm': rot((0, reach('L', *L)), (.6, reach('L', *L) if keep else up[1]), (2.4, reach('L', *L) if keep else reach('L', -12, 38, -3)))}),
         'lose': clip(1.6, {'root': pos((0, [0, 0, 0]), (.5, [0, -1, 0]), (1.6, [0, -1, 0])), 'body': rot((0, [0, 0, 0]), (.6, [22, 0, 0]), (1.6, [20, 0, 0])), 'head': rot((0, [0, 0, 0]), (.6, [38, 0, 0]), (.9, [36, 9, 0]), (1.2, [36, -9, 0]), (1.6, [38, 0, 0])),
                            'right_arm': rot((0, reach('R', *R)), (.6, [-8, 0, 4])), 'left_arm': rot((0, reach('L', *L)), (.6, [-8, 0, -4]))}),
         'miss': clip(.32, {'head': rot((0, [0, 0, 0]), (.06, [16, 12, -10]), (.32, [0, 0, 0])), 'body': rot((0, [0, 0, 0]), (.06, [9, -6, 4]), (.32, [0, 0, 0]))})}
    return a

INST = {}
def instrument(id, name, boxes, attach='body', at=(0, -9, -4), turn=(0, 0, 0), scale=1, program=0, props=(), anims=None, craft=(), gui=(30, 215, 0, .5), hand=None):
    INST[id] = dict(name=name, boxes=boxes, attach=attach, at=at, turn=turn, scale=scale, program=program, props=props, anims=anims, craft=craft, gui=gui, hand=hand)

# ------------------------------------------------------------------ plucked strings
def neck(x0, x1, y, w, z, wood, frets='steel', dots=True):
    o = [box(x1, y - w / 2, z - .5, x0, y + w / 2, z + .5, wood), box(x1, y - w / 2 + .15, z - .75, x0, y + w / 2 - .15, z - .5, 'darkwood')]
    n = 6
    for i in range(1, n):
        x = x0 + (x1 - x0) * i / n
        o.append(box(x - .12, y - w / 2 + .1, z - .85, x + .12, y + w / 2 - .1, z - .7, frets))
        if dots and i % 2: o.append(box(x + .9, y - .2, z - .82, x + 1.3, y + .2, z - .74, 'white'))
    return o
def strings(x0, x1, y, z, n, gap, color='steel'): return [box(x1, y + (i - (n - 1) / 2) * gap - .05, z - .05, x0, y + (i - (n - 1) / 2) * gap + .05, z + .05, color) for i in range(n)]
def head(x, y, z, wood, pegs, n=3):
    o = [box(x - 3.2, y - 1.1, z - .5, x, y + 1.1, z + .4, wood)]
    for i in range(n): o += [box(x - 2.9 + i * 1.05, y + 1.1, z - .2, x - 2.4 + i * 1.05, y + 1.8, z + .2, pegs), box(x - 2.9 + i * 1.05, y - 1.8, z - .2, x - 2.4 + i * 1.05, y - 1.1, z + .2, pegs)]
    return o

def strum(necky, hx=(-15, -13, -11, -9), hy=(24, 23, 22, 21), hz=-7, Rx=3, Ry=13, Rz=-7, wild=1):
    """left hand on a different fret for each lane, right hand strums down and up"""
    R, L = (Rx, Ry, Rz), (hx[1], hy[1], hz)
    a = {'idle': bob(None, R, L), **ending(R, L, True)}
    lean = [(0, -7 * wild), (5 * wild, 0), (-7 * wild, 0), (0, 7 * wild)]
    for i in range(4):
        for tag, d in (('', -3.2), ('_b', 3.2)):
            a[f'lane_{i}{tag}'] = clip(.42, {
                'right_arm': rot((0, reach('R', Rx, Ry - d, Rz)), (.05, reach('R', Rx - .5, Ry + d, Rz)), (.18, reach('R', Rx, Ry + d * .8, Rz)), (.42, reach('R', *R))),
                'left_arm': rot((0, reach('L', hx[i], hy[i], hz)), (.42, reach('L', hx[i], hy[i], hz))),
                'body': rot((0, [0, 0, 0]), (.06, [2 + lean[i][0], lean[i][1], lean[i][1] * -.5]), (.42, [2, 0, 0])),
                'instrument': rot((0, [0, 0, 0]), (.06, [0, 0, -d * 1.2]), (.42, [0, 0, 0]))})
    a['win']['bones']['instrument'] = rot((0, [0, 0, 0]), (.6, [0, 0, -40]), (2.4, [0, 0, -35]))
    return a

instrument('electric_guitar', 'Electric Guitar', [
    box(.5, -3.4, -.8, 8.5, 1.6, .8, 'red'), box(5.5, -4.4, -.79, 9.5, 2.8, .79, 'red'), box(-1.5, 1, -.78, 2.5, 3.4, .78, 'red'), box(-1, -4.6, -.78, 2.5, -2, .78, 'red'),
    box(1.2, -2.8, -.95, 6.4, .8, -.75, 'white'), box(2, -1.8, -1.15, 2.8, .8, -.9, 'black'), box(4, -1.8, -1.15, 4.8, .8, -.9, 'black'), box(6.3, -1.8, -1.3, 7.1, .8, -.75, 'steel'),
    box(7.4, -3, -1.3, 8.1, -2.3, -.8, 'gold'), box(6.4, -3.6, -1.3, 7.1, -2.9, -.8, 'gold'),
    *neck(1.5, -13, -.5, 1.8, -.3, 'wood'), *head(-13, -.5, -.3, 'red', 'steel'), *strings(6.6, -13.5, -.5, -1.2, 6, .24)],
    turn=(0, 0, -20), at=(-.5, -9.5, -3.6), program=29, anims=lambda: strum(0, wild=1.4), craft=('minecraft:redstone', 'minecraft:stick', 'minecraft:red_dye'))
instrument('acoustic_guitar', 'Acoustic Guitar', [
    box(3.5, -4, -1.6, 10, 3, 1.6, 'wood'), box(4.5, -4.8, -1.59, 9, 3.8, 1.59, 'wood'), box(-1.5, -3, -1.58, 4, 2, 1.58, 'wood'), box(-.7, -3.6, -1.57, 3, 2.6, 1.57, 'wood'),
    box(3.6, -3.9, -1.75, 9.9, 2.9, -1.55, 'cream'), box(-1.4, -2.9, -1.74, 3.9, 1.9, -1.54, 'cream'), box(1.6, -2, -1.9, 4.4, 1, -1.7, 'black'), box(7.2, -2, -2.1, 7.9, 1, -1.7, 'darkwood'),
    *neck(-.5, -13, -.5, 1.8, -1.1, 'darkwood'), *head(-13, -.5, -1.1, 'darkwood', 'white'), *strings(7.4, -13.5, -.5, -2, 6, .24)],
    turn=(0, 0, -18), at=(-.8, -9.5, -4.2), program=25, anims=lambda: strum(0, wild=.7), craft=('minecraft:string', 'minecraft:oak_planks', 'minecraft:stick'))
instrument('bass_guitar', 'Bass Guitar', [
    box(1, -3.2, -.8, 9, 1.6, .8, 'navy'), box(6, -4.2, -.79, 9.6, 2.6, .79, 'navy'), box(-2.5, 1, -.78, 2, 3.2, .78, 'navy'), box(-.5, -4.3, -.78, 3, -2, .78, 'navy'),
    box(2, -2.4, -.95, 7, .6, -.75, 'cream'), box(3.4, -1.8, -1.2, 4.6, .8, -.9, 'black'), box(6.8, -1.9, -1.3, 7.8, .9, -.75, 'steel'), box(8, -3.2, -1.3, 8.7, -2.5, -.8, 'gold'),
    *neck(1.5, -16.5, -.5, 1.7, -.3, 'cream'), *head(-16.5, -.5, -.3, 'navy', 'gold', 2), *strings(7, -17, -.5, -1.2, 4, .36)],
    turn=(0, 0, -16), at=(0, -10.5, -3.6), program=33, anims=lambda: strum(0, hx=(-18, -16, -13, -10), Ry=12, wild=.8), craft=('minecraft:iron_ingot', 'minecraft:stick', 'minecraft:blue_dye'))
instrument('banjo', 'Banjo', [
    *[box(*b) for b in ((1, -4, -1, 8, 3, 1, 'wood'), (2, -5, -.99, 7, 4, .99, 'wood'), (1.3, -3.7, -1.2, 7.7, 2.7, -.9, 'white'), (2.3, -4.7, -1.19, 6.7, 3.7, -.9, 'white'), (4.2, -2, -1.5, 4.8, 1, -1.1, 'darkwood'))],
    *neck(1.2, -13, -.5, 1.5, -.3, 'darkwood'), *head(-13, -.5, -.3, 'darkwood', 'gold', 2), *strings(7, -13.5, -.5, -1.4, 5, .24)],
    turn=(0, 0, -22), at=(0, -9.2, -3.8), program=105, anims=lambda: strum(0, wild=1), craft=('minecraft:leather', 'minecraft:stick', 'minecraft:string'))
KEYS = lambda x0, n, y, z0, z1, w=.9: [box(x0 + i * w + .04, y, z0, x0 + (i + 1) * w - .04, y + .4, z1, 'white') for i in range(n)] + [box(x0 + (i + 1) * w - .28, y + .3, z0 + (z1 - z0) * .4, x0 + (i + 1) * w + .28, y + .75, z1, 'black') for i in range(n - 1) if i % 7 not in (2, 6)]
def flat(boxes):
    """tips keys that lie down up to face forward (for the keytar)"""
    for e in boxes:
        f, t = e['from'], e['to']
        e['from'], e['to'] = [f[0], f[2], 16 - t[1]], [t[0], t[2], 16 - f[1]]
    return boxes
instrument('keytar', 'Keytar', [
    box(-6, -2.6, -.8, 9, 2.4, .8, 'purple'), box(-5.5, 2.3, -.7, 8, 3, .7, 'magenta'), box(-14, -1, -.5, -6, 1, .5, 'purple'), box(-13, -.5, -.8, -7, .5, -.4, 'cyan'), box(-15.5, -1.5, -.55, -14, 1.5, .55, 'magenta'),
    *flat(KEYS(-5.4, 15, .8, -2.3, 1.6)), box(-5, 1.7, -1, -1, 2.2, -.7, 'lime'), box(0, 1.7, -1, 4, 2.2, -.7, 'yellow')],
    turn=(0, 0, -14), at=(-.5, -10, -3.8), program=81, anims=lambda: keyed_guitar(), craft=('minecraft:redstone', 'minecraft:quartz', 'minecraft:purple_dye'))
def keyed_guitar():
    a = strum(0, wild=1.4)
    for i in range(4):
        for tag in ('', '_b'):
            x = -1 + i * 2.6
            a[f'lane_{i}{tag}']['bones']['right_arm'] = strike('R', (x, 14, -9), (x, 12.5, -7))['right_arm']
            a[f'lane_{i}{tag}']['bones']['left_arm'] = rot((0, reach('L', -13, 23, -7)))
    return a
def harp_anim():
    R, L = (3, 20, -9), (-3, 20, -9)
    a = {'idle': bob(None, R, L, 4, .3, 10), **ending(R, L)}
    for i in range(4):
        arm, z = ('R', 'R', 'L', 'L')[i], (-13, -8, -8, -13)[i]
        x = -2.5 if arm == 'L' else 2.5
        a[f'lane_{i}'] = clip(.5, {**strike(arm, (x, 21, z - 1), (x * .3, 20, z), .5), 'body': rot((0, [2, 0, 0]), (.08, [4, 6 if arm == 'R' else -6, 0]), (.5, [2, 0, 0]))})
    return a
instrument('harp', 'Harp', [
    box(-1.2, -12, -1.5, 1.2, 9, .5, 'gold', ('x', -22.5, (0, -12, 0))), box(-1.3, -13, -10, 1.3, -11, 2, 'darkgold'), box(-.9, -12, -10.5, .9, 12, -9, 'gold'), box(-1, 10.6, -10.5, 1, 12.4, 2.5, 'darkgold', ('x', 0, (0, 11, -4))), box(-1.4, 11.8, -11.2, 1.4, 13.8, -8.5, 'gold'),
    *[box(-.08, -9 + i * 1.3, -8.6 + i * 1.25, .08, 10.8, -8.44 + i * 1.25, 'white' if i % 3 else 'red') for i in range(8)]],
    attach='ground', at=(0, 13, -6), program=46, anims=harp_anim, craft=('minecraft:gold_ingot', 'minecraft:string', 'minecraft:string'), gui=(20, 235, 0, .42))

# ------------------------------------------------------------------ bows
def bowed(ly, lx, lz, bow):
    """bow = right hand spots from one end of the stroke to the other"""
    p, q = bow
    R, L = tuple((p[i] + q[i]) / 2 for i in range(3)), (lx[1], ly[1], lz)
    a = {'idle': bob(None, R, L, 4, .3, 4), **ending(R, L, True)}
    for i in range(4):
        for tag, (s, e) in (('', (p, q)), ('_b', (q, p))):
            a[f'lane_{i}{tag}'] = clip(.6, {'right_arm': rot((0, reach('R', *s)), (.1, reach('R', *[s[k] + (e[k] - s[k]) * .35 for k in range(3)])), (.6, reach('R', *e))), 'left_arm': rot((0, reach('L', lx[i], ly[i], lz))),
                'body': rot((0, [0, 0, 0]), (.12, [3, (-8, -3, 3, 8)[i], (4, 2, -2, -4)[i]]), (.6, [1, 0, 0]))})
    return a
VIOLIN = lambda c, k=1: [box(-1.8 * k, -.8, -6 * k, 1.8 * k, .8, -2.4 * k, c), box(-1.3 * k, -.79, -3 * k, 1.3 * k, .79, -1 * k, c), box(-2.2 * k, -.8, -1.6 * k, 2.2 * k, .8, 2.6 * k, c), box(-1.6 * k, -.81, 2 * k, 1.6 * k, .81, 3.2 * k, c),
    box(-.5 * k, .6, -8 * k, .5 * k, 1.3, -1 * k, 'black'), box(-.45 * k, .1, -11.5 * k, .45 * k, .9, -6 * k, 'darkwood'), box(-.7 * k, -.2, -13 * k, .7 * k, 1.2, -11.4 * k, 'darkwood'), box(-1 * k, .7, .2 * k, 1 * k, 1.6, .6 * k, 'cream'), box(-.5 * k, .75, 1 * k, .5 * k, 1.2, 3 * k, 'black'),
    *[box((i - 1.5) * .24 * k - .04, 1.4, -11.5 * k, (i - 1.5) * .24 * k + .04, 1.48, 1.2 * k, 'steel') for i in range(4)]]
BOW = [box(-.25, -.25, -14, .25, .25, 3, 'darkwood'), box(-.12, -.9, -13.4, .12, -.7, 2.4, 'white'), box(-.3, -1, 1.2, .3, .3, 2.6, 'black'), box(-.25, -.9, -14, .25, .25, -13.4, 'darkwood')]
instrument('violin', 'Violin', VIOLIN('redwood'), attach='body', at=(-5.2, .8, -5.5), turn=(4, 28, 14), scale=.95, program=40, props=[('bow', 'right_hand', (0, 0, 0), (0, 70, 0))],
    anims=lambda: bowed((22, 22, 22, 22), (-11, -10, -9, -8), -13, ((10, 25, -9), (1, 20, -11))), craft=('minecraft:stick', 'minecraft:string', 'minecraft:spruce_planks'), gui=(35, 40, 0, .75))
def upright(boxes):
    """stands a violin on its end, strings to the front of the room"""
    for e in boxes:
        f, t = e['from'], e['to']
        y0, y1, z0, z1 = 16 - t[2], 16 - f[2], 16 - t[1], 16 - f[1]
        e['from'], e['to'] = [f[0], y0, z0], [t[0], y1, z1]
    return boxes
instrument('cello', 'Cello', upright(VIOLIN('wood', 1.45)) + [box(-.2, -9, -.2, .2, -4, .2, 'steel')], attach='ground', at=(-1, 10.5, -7), turn=(-12, 0, 6), scale=1.05, program=42, props=[('bow', 'right_hand', (0, 0, 0), (0, 78, 0))],
    anims=lambda: bowed((25, 23, 20, 17), (-2, -2, -2, -2), -8, ((13, 11, -8), (4, 11, -11))), craft=('minecraft:stick', 'minecraft:string', 'minecraft:dark_oak_planks'), gui=(20, 200, 0, .45))

# ------------------------------------------------------------------ keys and things you hit
def hits(spots, lift=3, lean=5, feet=False, sway=3, both_hands=None):
    """spots = four (arm, x, y, z)"""
    R = next(s for s in spots if s[0] == 'R')[1:]; L = next(s for s in spots if s[0] == 'L')[1:]
    up = lambda s, k=1: (s[0], s[1] + lift * k, s[2] + .5)
    a = {'idle': bob(None, up(R, .6), up(L, .6), sway), **ending(R, L)}
    for i, (arm, *s) in enumerate(spots):
        a[f'lane_{i}'] = clip(.36, {**strike(arm, up(s), s), 'body': rot((0, [2, 0, 0]), (.06, [6, (lean if s[0] > 0 else -lean) * min(1, abs(s[0]) / 6), 0]), (.36, [2, 0, 0])), 'head': rot((0, [10, 0, 0]), (.06, [18, (12 if s[0] > 0 else -12) * min(1, abs(s[0]) / 6), 0]), (.36, [10, 0, 0]))})
        if feet and i == 0: a['lane_0']['bones']['right_leg'] = rot((0, [-24, 6, 3]), (.05, [-4, 6, 3]), (.36, [-14, 6, 3]))
    return a
instrument('piano', 'Piano', [
    box(-14, -1, -3, 14, 1, 3, 'black'), box(-14, 1, -4, 14, 4, -2.6, 'black'), box(-14, .9, -3, -12.7, 2, 3, 'black'), box(12.7, .9, -3, 14, 2, 3, 'black'), *KEYS(-12.6, 28, 1, -2.6, 2.8),
    box(-5, 4, -3.8, 5, 8, -3.4, 'white', ('x', -22.5, (0, 4, -3.6))), box(-12.5, -14, -2, -11, -1, -1, 'dark'), box(11, -14, -2, 12.5, -1, -1, 'dark'), box(-12.5, -14.5, -3, -11, -13.5, 3, 'dark'), box(11, -14.5, -3, 12.5, -13.5, 3, 'dark'), box(-13.9, 4, -3.9, 13.9, 4.3, -2.7, 'gold')],
    attach='ground', at=(0, 14.5, -10), program=0, anims=lambda: hits([('L', -9, 17, -9), ('L', -3, 17, -9), ('R', 3, 17, -9), ('R', 9, 17, -9)][::-1], 2.5), craft=('minecraft:quartz', 'minecraft:black_dye', 'minecraft:dark_oak_planks'), gui=(25, 200, 0, .4))
instrument('launchpad', 'Launchpad', [
    box(-8, -1, -6, 8, .4, 6, 'dark'), *[box(-7 + c * 3.6, .3, -5 + r * 2.6, -7 + c * 3.6 + 3.1, 1, -5 + r * 2.6 + 2.1, ['pink', 'cyan', 'lime', 'orange', 'purple', 'yellow'][(c + r * 2) % 6]) for c in range(4) for r in range(4)],
    box(-7, -14, -.5, -6, -1, .5, 'steel'), box(6, -14, -.5, 7, -1, .5, 'steel'), box(-8, -14.5, -4, -5, -13.8, 4, 'steel'), box(5, -14.5, -4, 8, -13.8, 4, 'steel')],
    attach='ground', at=(0, 14.5, -10), program=90, anims=lambda: hits([('L', -6, 16, -9), ('L', -2, 16, -12), ('R', 2, 16, -12), ('R', 6, 16, -9)][::-1], 3, 7), craft=('minecraft:redstone_lamp', 'minecraft:redstone', 'minecraft:stone_button'), gui=(35, 215, 0, .55))
instrument('xylophone', 'Xylophone', [
    box(-14, -1.5, 2, 14, -.5, 3, 'darkwood'), box(-14, -1.5, -3, 14, -.5, -2, 'darkwood'),
    *[box(-13.5 + i * 3.4, -.5, -4.5 + i * .3, -13.5 + i * 3.4 + 2.9, .3, 4.5 - i * .3, ['red', 'orange', 'yellow', 'lime', 'cyan', 'blue', 'purple', 'pink'][i]) for i in range(8)],
    box(-13, -14, -.5, -12, -1, .5, 'steel'), box(12, -14, -.5, 13, -1, .5, 'steel'), box(-13.5, -14.5, -4, -11.5, -13.5, 4, 'dark'), box(11.5, -14.5, -4, 13.5, -13.5, 4, 'dark')],
    attach='ground', at=(0, 14.5, -11), program=13, props=[('mallet', 'right_hand', (0, 0, -1), (-68, 0, 0)), ('mallet', 'left_hand', (0, 0, -1), (-68, 0, 0))],
    anims=lambda: hits([('L', -10, 19, -9), ('L', -4, 19, -9), ('R', 4, 19, -9), ('R', 10, 19, -9)][::-1], 6), craft=('minecraft:bone_block', 'minecraft:stick', 'minecraft:oak_planks'), gui=(30, 200, 0, .4))
instrument('dj_deck', 'DJ Deck', [
    box(-15, -2, -5, 15, 1, 5, 'black'), box(-15.1, -1.9, 4.9, 15.1, -.4, 5.1, 'magenta'), box(-15.1, -1.9, -5.1, 15.1, -.4, -4.9, 'cyan'),
    *[b for s in (-9.5, 9.5) for b in (box(s - 4, 1, -2.8, s + 4, 1.5, 2.8, 'dark'), box(s - 2.8, 1.01, -4, s + 2.8, 1.51, 4, 'dark'), box(s - 1.3, 1.5, -1.3, s + 1.3, 1.7, 1.3, 'magenta' if s < 0 else 'cyan'), box(s - .2, 1.6, -.2, s + .2, 2.4, .2, 'steel'))],
    *[box(-3.5 + i * 2, 1, -3.5, -2.5 + i * 2, 1.4, 1.5, 'grey') for i in range(4)], *[box(-3.7 + i * 2, 1.3, -2 + (i * 1.3) % 3, -2.3 + i * 2, 2, -1.2 + (i * 1.3) % 3, 'lime') for i in range(4)], box(-3.5, 1, 2.5, 3.5, 1.5, 3.6, 'orange'),
    box(-13, -14, -.8, -11.5, -2, .8, 'steel'), box(11.5, -14, -.8, 13, -2, .8, 'steel'), box(-14, -14.6, -4, -10.5, -13.8, 4, 'dark'), box(10.5, -14.6, -4, 14, -13.8, 4, 'dark')],
    attach='ground', at=(0, 14.6, -11), program=122, anims=lambda: hits([('L', -10, 17, -9), ('L', -3, 17, -10), ('R', 3, 17, -10), ('R', 10, 17, -9)][::-1], 2, 9, sway=6), craft=('minecraft:jukebox', 'minecraft:redstone', 'minecraft:music_disc_cat'), gui=(35, 200, 0, .38))
instrument('drum_kit', 'Drum Kit', [
    *[box(*b) for b in ((-5, -13.5, -10, 5, -3.5, -2, 'red'), (-3.5, -14.6, -10, 3.5, -2.4, -2, 'red'), (-4.7, -13.2, -10.3, 4.7, -3.8, -9.9, 'white'), (-3.3, -14.3, -10.29, 3.3, -2.7, -9.9, 'white'), (-1.6, -10, -10.5, 1.6, -7, -10.2, 'pink'))],
    *drum(-9, -1, 4, -6, -2.5, 'steel', 'white'), box(-9.4, -14.5, -1.4, -8.6, -6, -.6, 'dark'), *drum(9.5, -1.5, 4.6, -10, -3, 'red', 'white'), *drum(-4, -7, 3, -2, 1.2, 'red', 'white'), *drum(4, -7, 3.2, -2, 1.2, 'red', 'white'),
    *cymbal(-14, 0, -4, 3.6), box(-14.2, -14.5, -4.2, -13.8, 1.2, -3.8, 'steel'), *cymbal(-14, .7, -4, 3.5), *cymbal(12.5, 5, -9, 5), box(12.3, -14.5, -9.2, 12.7, 6, -8.8, 'steel'), *cymbal(-11, 6, -11, 4.6), box(-11.2, -14.5, -11.2, -10.8, 7, -10.8, 'steel')],
    attach='ground', at=(0, 14.6, -9), program=0, props=[('drumstick', 'right_hand', (0, 0, -1), (-68, 0, 0)), ('drumstick', 'left_hand', (0, 0, -1), (-68, 0, 0))],
    anims=lambda: hits([('R', 9, 14, -9), ('L', -8, 14, -8), ('L', -12, 19, -11), ('L', -10, 23, -13)], 8, 8, True, 4), craft=('minecraft:leather', 'minecraft:stick', 'minecraft:barrel'), gui=(25, 200, 0, .38))

def squeeze():
    R, L = (6, 14, -7), (-6, 14, -7)
    a = {'idle': bob(None, R, L, 5), **ending(R, L)}
    for i in range(4):
        w = (3, 1, -1, -3)[i]
        a[f'lane_{i}'] = clip(.45, {'right_arm': rot((0, reach('R', *R)), (.08, reach('R', 6 + w, 13 + i, -7)), (.45, reach('R', *R))), 'left_arm': rot((0, reach('L', *L)), (.08, reach('L', -6 - w, 16 - i, -7)), (.45, reach('L', *L))),
            'body': rot((0, [2, 0, 0]), (.08, [2, w * 2, -w * 2.5]), (.45, [2, 0, 0])), 'instrument': rot((0, [0, 0, 0]), (.08, [0, 0, w * 2]), (.45, [0, 0, 0]))})
    return a
instrument('accordion', 'Accordion', [
    box(3.5, -5, -2.5, 6.5, 5, 2.5, 'red'), box(-6.5, -5, -2.5, -3.5, 5, 2.5, 'red'), *[box(-3.5 + i * 1.4, -4.6 + (i % 2) * .4, -2.2 + (i % 2) * .3, -2.1 + i * 1.4, 4.6 - (i % 2) * .4, 2.2 - (i % 2) * .3, 'black' if i % 2 else 'cream') for i in range(5)],
    box(6.4, -4.5, -2, 7.3, 4.5, -.3, 'white'), *[box(6.6, -4 + i * 1.6, -1.2, 7.6, -3.3 + i * 1.6, -.3, 'black') for i in range(5)], *[box(-7, -4 + r * 1.6, -1.5 + c * 1.3, -6.4, -3.3 + r * 1.6, -.8 + c * 1.3, 'white') for r in range(5) for c in range(3)], box(3.6, 4.9, -2.4, 6.4, 5.3, 2.4, 'gold'), box(-6.4, 4.9, -2.4, -3.6, 5.3, 2.4, 'gold')],
    at=(0, -7, -5), program=21, anims=squeeze, craft=('minecraft:leather', 'minecraft:quartz', 'minecraft:red_dye'), gui=(25, 210, 0, .75))

# ------------------------------------------------------------------ wind
def blow(R, L, lift=9, spots=None, sway=4):
    a = {'idle': bob(None, R, L, sway, .5, 0), **ending(R, L, True)}
    for i in range(4):
        r = spots[i] if spots else (R[0], R[1] + (.8 if i % 2 else -.8), R[2])
        turn = (-9, -3, 3, 9)[i]
        a[f'lane_{i}'] = clip(.42, {'right_arm': rot((0, reach('R', *R)), (.07, reach('R', *r)), (.2, reach('R', *r)), (.42, reach('R', *R))),
            'left_arm': rot((0, reach('L', *L)), (.07, reach('L', L[0], L[1] + (1 if i in (1, 2) else 0), L[2])), (.42, reach('L', *L))),
            'body': rot((0, [0, 0, 0]), (.08, [(2, 9, -11, 2)[i], turn, turn * -.5]), (.42, [0, 0, 0])), 'head': rot((0, [0, 0, 0]), (.08, [(0, 6, -10, 0)[i], turn * .6, 0]), (.42, [0, 0, 0])),
            'instrument': rot((0, [0, 0, 0]), (.08, [(0, -lift, lift, 0)[i], turn, 0]), (.42, [0, 0, 0]))})
    return a
BRASS = 'gold'
instrument('trumpet', 'Trumpet', [
    box(-.5, .4, -9, .5, 1.4, 3, BRASS), box(-.35, .5, 3, .35, 1.3, 4, 'steel'), box(-.5, -2, -5, .5, -1, 1, BRASS), box(-.5, -2, .4, .5, 1.2, 1.4, BRASS), box(-.5, -2, -5.6, .5, 1.2, -4.7, BRASS),
    *[box(-.4, -2.4, -3.4 + i * 1.3, .4, 2.6, -2.6 + i * 1.3, 'steel') for i in range(3)], *[box(-.5, 2.6, -3.5 + i * 1.3, .5, 2.9, -2.5 + i * 1.3, 'white') for i in range(3)],
    box(-1.1, -.2, -10.5, 1.1, 2, -9, BRASS), box(-1.9, -1, -11.5, 1.9, 2.8, -10.5, BRASS), box(-2.4, -1.5, -12, 2.4, 3.3, -11.4, 'darkgold')],
    attach='head', at=(0, 1.2, -8), program=56, anims=lambda: blow((2, 25, -12), (-2, 24, -12), 0), craft=('minecraft:gold_ingot', 'minecraft:gold_ingot', 'minecraft:gold_nugget'), gui=(25, 130, 0, .8))
instrument('trombone', 'Trombone', [
    box(-.4, .5, -12, .4, 1.3, 4, 'steel'), box(-.4, -1.7, -12, .4, -.9, 2, 'steel'), box(-.4, -1.7, -12.7, .4, 1.3, -11.9, 'steel'), box(-.45, -1.2, 1, .45, 1, 2, BRASS), box(-.3, .4, 3.8, .3, 1.4, 4.8, 'steel'),
    box(-2.6, .2, -4, -1.8, 1, 9, BRASS), box(-2.6, .2, 8.4, .4, 1, 9.2, BRASS), box(-3, -.3, -6, -1.4, 1.5, -4, BRASS), box(-3.8, -1.1, -7.2, -.6, 2.3, -6, BRASS), box(-4.4, -1.7, -7.8, 0, 2.9, -7.1, 'darkgold')],
    attach='head', at=(0, 1.2, -8.8), program=57, anims=lambda: blow((2, 24, -14), (-2, 24, -9), 0, [(1, 24, -8), (3, 23, -12), (4, 22, -16), (6, 20, -20)]), craft=('minecraft:gold_ingot', 'minecraft:iron_ingot', 'minecraft:iron_ingot'), gui=(25, 130, 0, .6))
instrument('saxophone', 'Saxophone', [
    box(-.9, -7, -.9, .9, 5, .9, BRASS), box(-.6, 5, -.6, .6, 6.4, .6, BRASS), box(-.5, 5.6, .3, .5, 6.5, 3, BRASS), box(-.4, 5.7, 3, .4, 6.4, 5, 'black'), box(-1, -8.6, -4.6, 1, -6.6, .9, BRASS), box(-1.2, -8, -5.8, 1.2, -2.4, -3.8, BRASS), box(-1.9, -3, -6.6, 1.9, -1, -3.2, BRASS), box(-2.3, -1.2, -7, 2.3, -.4, -2.8, 'darkgold'),
    *[box(-.5, -5 + i * 1.5, -1.3, .5, -4.1 + i * 1.5, -.8, 'white') for i in range(6)], box(.9, -6, -.3, 1.3, 4, .3, 'steel')],
    at=(1.2, -7.5, -7), turn=(0, 0, 12), program=65, anims=lambda: blow((3.5, 13, -8), (-1, 18, -8), 9, sway=6), craft=('minecraft:gold_ingot', 'minecraft:bamboo', 'minecraft:gold_nugget'), gui=(20, 215, 0, .7))
instrument('flute', 'Flute', [box(-2, -.5, -.5, 13, .5, .5, 'steel'), box(-2.6, -.6, -.6, -1.8, .6, .6, 'gold'), box(-.6, .4, -.6, .8, .8, .5, 'gold'), *[box(3 + i * 1.4, .4, -.35, 3.8 + i * 1.4, .8, .35, 'white') for i in range(6)], box(12.8, -.6, -.6, 13.4, .6, .6, 'gold')],
    attach='head', at=(0, 1.2, -4.8), turn=(0, 12, -6), program=73, anims=lambda: blow((10, 24, -7), (0, 24, -9), 0), craft=('minecraft:iron_ingot', 'minecraft:iron_nugget', 'minecraft:bamboo'), gui=(30, 200, 25, .8))
instrument('ocarina', 'Ocarina', [box(-3, -1.5, -1.6, 3, 1.5, 1.2, 'blue'), box(-4, -.9, -1.2, 4, .9, .8, 'blue'), box(-2, -2, -1.2, 2, 2, .8, 'blue'), box(-.6, 0, 1, .6, 1.2, 3, 'blue'), box(-3, .8, -1.62, 3, 1.2, 1.22, 'gold'), *[box(-2 + i * 1.3, -.7, -1.8, -1.3 + i * 1.3, 0, -1.5, 'black') for i in range(4)]],
    attach='head', at=(0, 1.2, -6.8), program=79, anims=lambda: blow((2.5, 24.5, -9), (-2.5, 24.5, -9), 0, sway=6), craft=('minecraft:clay_ball', 'minecraft:clay_ball', 'minecraft:lapis_lazuli'), gui=(25, 210, 0, 1.1))

# ------------------------------------------------------------------ singing, shaking, waving
def sing():
    """left, down, up, right: the classic"""
    R, L = (0, 25.5, -8), (-8, 13, -2)
    a = {'idle': bob(None, R, L, 4, .8, 0), **ending(R, L)}
    P = [dict(b=[0, -24, 16], h=[4, -26, 8], r=[2.4, 0, 0], l=(-16, 22, -3)), dict(b=[24, 0, 0], h=[14, 0, 0], r=[0, -2.4, 0], l=(-9, 8, -7)),
         dict(b=[-14, 0, 0], h=[-24, 0, 0], r=[0, 2.6, 0], l=(-8, 36, -4)), dict(b=[0, 24, -16], h=[4, 26, -8], r=[-2.4, 0, 0], l=(-3, 18, -11))]
    P[0], P[3] = P[3], P[0] # left on the arrows is left as the audience sees it
    for i, p in enumerate(P):
        half = lambda v: [x * .6 for x in v]
        a[f'lane_{i}'] = clip(.5, {'root': pos((0, [0, 0, 0]), (.05, p['r']), (.12, half(p['r'])), (.35, half(p['r'])), (.5, [0, 0, 0])), 'body': rot((0, [0, 0, 0]), (.05, p['b']), (.12, half(p['b'])), (.35, half(p['b'])), (.5, [0, 0, 0])),
            'head': rot((0, [0, 0, 0]), (.05, p['h']), (.12, half(p['h'])), (.35, half(p['h'])), (.5, [0, 0, 0])), 'left_arm': rot((0, reach('L', *L)), (.07, reach('L', *p['l'])), (.35, reach('L', *p['l'])), (.5, reach('L', *L))),
            'right_arm': rot((0, reach('R', *R))), 'right_leg': rot((0, [0, 6, 3]), (.05, [0, 6, 3 + p['r'][0] * 5]), (.5, [0, 6, 3])), 'left_leg': rot((0, [0, -6, -3]), (.05, [0, -6, -3 + p['r'][0] * 5]), (.5, [0, -6, -3]))})
    return a
instrument('microphone', 'Microphone', [box(-.7, -.7, -2, .7, .7, 4, 'dark'), box(-1.3, -1, -4.6, 1.3, 1, -2, 'steel'), box(-1, -1.3, -4.6, 1, 1.3, -2, 'steel'), box(-1, -1, -5, 1, 1, -4.5, 'grey'), box(-.85, -.85, -2.2, .85, .85, -1.7, 'pink'), box(-.3, .6, 0, .3, .9, 1, 'lime')],
    attach='right_hand', at=(0, 0, 0), turn=(-65, 0, 0), program=53, anims=sing, craft=('minecraft:iron_nugget', 'minecraft:redstone', 'minecraft:copper_ingot'), gui=(30, 215, 0, 1.2))
def shake(two):
    R, L = (6, 20, -10), (-6, 20, -10) if two else (-6, 14, -6)
    a = {'idle': bob(None, R, L, 6, 1), **ending(R, L)}
    for i in range(4):
        arm = ('R', 'R', 'L', 'L')[i] if two else 'R'
        x, y = (9, 4, -4, -9)[i] if two else (0, 4, 8, 11)[i], (24, 17, 17, 24)[i] if two else (22, 14, 30, 22)[i]
        a[f'lane_{i}'] = clip(.36, {ARM[arm]: rot((0, reach(arm, x, y + 5, -8)), (.05, reach(arm, x, y - 3, -10)), (.13, reach(arm, x, y + 2, -9)), (.2, reach(arm, x, y - 2, -10)), (.36, reach(arm, *(R if arm == 'R' else L)))),
            'body': rot((0, [0, 0, 0]), (.06, [4, (-10, -4, 4, 10)[i], (6, 2, -2, -6)[i]]), (.36, [0, 0, 0]))})
        if not two: a[f'lane_{i}']['bones']['left_arm'] = strike('L', (-7, 16, -6), (min(x, 2) - 2, y, -9), .36)['left_arm']
    return a
MARACA = lambda c: [box(-.5, -.5, -1, .5, .5, 4, 'wood'), box(-1.7, -1.4, -4.6, 1.7, 1.4, -1, c), box(-1.4, -1.7, -4.6, 1.4, 1.7, -1, c), box(-1.3, -1.3, -5.2, 1.3, 1.3, -.6, c), box(-1.72, -1.42, -3.2, 1.72, 1.42, -2.5, 'yellow'), box(-1.42, -1.72, -3.19, 1.42, 1.72, -2.51, 'yellow')]
instrument('maracas', 'Maracas', MARACA('green'), attach='right_hand', at=(0, 0, 0), turn=(-35, 0, 0), program=115, props=[('maraca', 'left_hand', (0, 0, 0), (-35, 0, 0))], anims=lambda: shake(True), craft=('minecraft:wheat_seeds', 'minecraft:stick', 'minecraft:melon_slice'), gui=(30, 215, 0, 1.1))
instrument('tambourine', 'Tambourine', [box(-3.5, -.8, -7, 3.5, .8, -6, 'wood'), box(-3.5, -.8, 0, 3.5, .8, 1, 'wood'), box(-4.5, -.8, -6, -3.5, .8, 0, 'wood'), box(3.5, -.8, -6, 4.5, .8, 0, 'wood'), box(-3.6, -.7, -6.1, 3.6, -.4, .1, 'cream'),
    *[box(*b, 'gold') for b in ((-1, -.4, -7.4, 1, .4, -6.2), (-4.8, -.4, -4, -3.7, .4, -2), (3.7, -.4, -4, 4.8, .4, -2), (-3, -.4, .2, -1.5, .4, 1.4), (1.5, -.4, .2, 3, .4, 1.4))]],
    attach='right_hand', at=(0, 0, 0), turn=(-40, 0, 90), program=115, anims=lambda: shake(False), craft=('minecraft:leather', 'minecraft:gold_nugget', 'minecraft:stick'), gui=(60, 215, 0, 1))
def wave():
    R, L = (9, 20, -11), (-9, 17, -11)
    a = {'idle': bob(None, R, L, 5, .2, 2), **ending(R, L)}
    for i in range(4):
        x = (15, 12, 8.5, 5)[i]
        a[f'lane_{i}'] = clip(.6, {'right_arm': rot((0, reach('R', *R)), (.1, reach('R', x, 21, -11)), (.17, reach('R', x + .7, 21.6, -11)), (.24, reach('R', x, 21, -11)), (.31, reach('R', x + .7, 21.6, -11)), (.6, reach('R', x, 21, -11))),
            'left_arm': rot((0, reach('L', *L)), (.1, reach('L', -9, 16 + i * 2.4, -11)), (.6, reach('L', *L))), 'body': rot((0, [0, 0, 0]), (.12, [0, (8, 3, -3, -8)[i], 0]), (.6, [0, 0, 0]))})
    return a
instrument('theremin', 'Theremin', [box(-6, -2, -2.5, 6, 2, 2.5, 'darkwood'), box(-6.2, -2.2, -2.7, 6.2, -1.6, 2.7, 'gold'), box(4.6, 2, -.3, 5.2, 14, .3, 'steel'), box(4.4, 13.6, -.5, 5.4, 14.6, .5, 'gold'), box(-12, .5, -.3, -6, 1.1, .3, 'steel'), box(-12.6, .5, -3, -12, 1.1, .3, 'steel'), box(-12, .5, -3, -7, 1.1, -2.4, 'steel'),
    box(-3, -.8, 2.4, -1.8, .4, 3, 'cyan'), box(-.6, -.8, 2.4, .6, .4, 3, 'magenta'), box(1.8, -.8, 2.4, 3, .4, 3, 'lime'), box(-.6, -14, -.6, .6, -2, .6, 'steel'), box(-4, -14.6, -.7, 4, -13.8, .7, 'dark'), box(-.7, -14.61, -4, .7, -13.79, 4, 'dark')],
    attach='ground', at=(0, 14.6, -11), program=98, anims=wave, craft=('minecraft:lightning_rod', 'minecraft:redstone', 'minecraft:dark_oak_planks'), gui=(20, 25, 0, .5))
instrument('triangle', 'Triangle', [box(-4, -5, -.4, 4, -4.2, .4, 'steel'), box(-4.4, -5, -.4, -3.6, 3.6, .4, 'steel', ('z', -22.5, (-4, -4.6, 0))), box(3.6, -5, -.4, 4.4, 3.6, .4, 'steel', ('z', 22.5, (4, -4.6, 0))), box(-.9, 2.6, -.4, .9, 3.5, .4, 'steel'), box(-.1, 3.4, -.1, .1, 7, .1, 'red')],
    attach='left_hand', at=(0, -1, 5.5), turn=(-72, 0, 0), program=9, props=[('drumstick', 'right_hand', (0, 0, 0), (-60, 30, 0))],
    anims=lambda: {'idle': bob(None, (6, 17, -8), (-3, 26, -11), 2, .2), **ending((6, 17, -8), (-3, 26, -11), True), **{f'lane_{i}': clip(.4, {'right_arm': rot((0, reach('R', 6, 17, -8)), (.05, reach('R', (-1, 1, 1, -2)[i], (15, 14, 19, 18)[i], -11)), (.12, reach('R', 5, 18, -9)), (.4, reach('R', 6, 17, -8))), 'left_arm': rot((0, reach('L', -3, 26, -11))), 'head': rot((0, [6, 0, 0]), (.06, [14, -8, 0]), (.4, [6, 0, 0])), 'instrument': rot((0, [0, 0, 0]), (.06, [0, 14, 5]), (.14, [0, -10, -4]), (.25, [0, 6, 2]), (.4, [0, 0, 0]))}) for i in range(4)}},
    craft=('minecraft:iron_ingot', 'minecraft:iron_nugget', 'minecraft:string'), gui=(15, 200, 0, .95))


# ------------------------------------------------------------------ the second set
instrument('ukulele', 'Ukulele', [
    box(1.5, -3, -1, 6, 2, 1, 'wood'), box(2, -3.5, -.99, 5.4, 2.5, .99, 'wood'), box(-1.5, -2.2, -.98, 2, 1.2, .98, 'wood'), box(1.6, -2.9, -1.15, 5.9, 1.9, -.95, 'yellow'), box(-1.4, -2.1, -1.14, 1.9, 1.1, -.94, 'yellow'), box(.8, -1.5, -1.3, 2.8, .5, -1.1, 'black'), box(4.2, -1.6, -1.4, 4.7, .6, -1.1, 'darkwood'),
    *neck(-1, -8, -.5, 1.4, -.6, 'darkwood', dots=False), *head(-8, -.5, -.6, 'wood', 'white', 2), *strings(4.4, -8.5, -.5, -1.4, 4, .28)],
    turn=(0, 0, -22), at=(-.5, -8, -3.9), program=24, anims=lambda: strum(0, hx=(-12, -11, -10, -9), hy=(22, 21.5, 21, 20.5), Ry=15, wild=1.1), craft=('minecraft:string', 'minecraft:birch_planks', 'minecraft:yellow_dye'))
instrument('mandolin', 'Mandolin', [
    box(2, -3.6, -1.2, 7.4, 2.6, 1.2, 'redwood'), box(-.6, -2.2, -1.19, 3, 1.2, 1.19, 'redwood'), box(3, -4.2, -1.18, 6.4, 3.2, 1.18, 'redwood'), box(2.2, -3.4, -1.4, 7.2, 2.4, -1.1, 'wood'), box(1, -1.8, -1.5, 3, .8, -1.3, 'black'), box(5.4, -1.8, -1.7, 5.9, .8, -1.3, 'cream'),
    *neck(-.4, -9.5, -.5, 1.4, -.8, 'darkwood'), *head(-9.5, -.5, -.8, 'redwood', 'gold', 3), *strings(5.6, -10, -.5, -1.7, 8, .15)],
    turn=(0, 0, -20), at=(-.5, -8.8, -4), program=25, anims=lambda: strum(0, hx=(-13, -12, -10.5, -9), hy=(23, 22, 21.5, 21), wild=1), craft=('minecraft:string', 'minecraft:string', 'minecraft:mangrove_planks'))
instrument('sitar', 'Sitar', [
    box(4, -3.4, -2.2, 9.6, 2.2, 2, 'orange'), box(4.8, -4, -2, 8.8, 2.8, 1.8, 'orange'), box(4.2, -3.2, -2.4, 9.4, 2, -2.1, 'cream'), box(7, -1.8, -2.8, 8, .6, -2.3, 'white'), *neck(4.2, -14.5, -.6, 2.2, -1.4, 'darkwood', 'gold'), *head(-14.5, -.6, -1.4, 'darkwood', 'cream', 3), box(-13, -2.4, .2, -9.6, .8, 3, 'orange'), *strings(7.4, -15, -.6, -2.6, 7, .24, 'gold'), box(4, -.9, -2.5, 4.6, -.3, -2.3, 'gold')],
    turn=(0, 0, -26), at=(-1.5, -10.5, -4.4), program=104, anims=lambda: strum(0, hx=(-16, -14, -12, -10), hy=(27, 25.5, 24, 22.5), Ry=12, wild=.7), craft=('minecraft:gold_nugget', 'minecraft:string', 'minecraft:carved_pumpkin'))
instrument('shamisen', 'Shamisen', [
    box(3, -3.2, -1.3, 8.6, 2.2, 1.3, 'redwood'), box(3.2, -3, -1.5, 8.4, 2, -1.2, 'white'), *neck(3.2, -14, -.5, 1, -.6, 'black', dots=False), *head(-14, -.5, -.6, 'black', 'cream', 2), box(6.6, -1.3, -1.8, 7, .3, -1.4, 'cream'), *strings(7, -14.5, -.5, -1.7, 3, .3, 'cream'), box(8.5, -1, -.4, 9.2, 0, .4, 'red')],
    turn=(0, 0, -24), at=(-1, -10, -3.8), program=106, anims=lambda: strum(0, hx=(-16, -14, -12, -10), hy=(26, 25, 23.5, 22), Ry=12.5, wild=1.2), craft=('minecraft:string', 'minecraft:leather', 'minecraft:cherry_planks'))
instrument('lyre', 'Lyre', [
    box(-4, -5, -.8, 4, -1.5, .8, 'gold'), box(-5.2, -4, -.6, -3.8, 5, .6, 'gold', ('z', 22.5, (-4.5, -4, 0))), box(3.8, -4, -.6, 5.2, 5, .6, 'gold', ('z', -22.5, (4.5, -4, 0))), box(-7, 4.2, -.5, 7, 5.3, .5, 'darkgold'), box(-3, -4.4, -1, 3, -2, -.7, 'cream'), *[box(-2.6 + i * .85, -3, -.95, -2.5 + i * .85, 4.6, -.85, 'white') for i in range(7)]],
    at=(-2, -6.5, -5.5), turn=(0, 0, 8), program=46, anims=lambda: strum(0, hx=(-5, -5, -5, -5), hy=(16, 16, 16, 16), hz=-7, Rx=1.5, Ry=17, Rz=-9, wild=.6), craft=('minecraft:gold_ingot', 'minecraft:string', 'minecraft:gold_nugget'), gui=(20, 205, 0, .8))
def pluck():
    R, L = (7, 14, -9), (-2, 24, -8)
    a = {'idle': bob(None, R, L, 4, .4, 4), **ending(R, L, True)}
    for i in range(4):
        a[f'lane_{i}'] = clip(.45, {'right_arm': rot((0, reach('R', 3, 15 - i, -10)), (.06, reach('R', 7, 14 - i, -9)), (.45, reach('R', *R))), 'left_arm': rot((0, reach('L', -2, (27, 25, 22, 19)[i], -8))), 'instrument': rot((0, [0, 0, 0]), (.08, [0, 0, (3, 1, -1, -3)[i]]), (.45, [0, 0, 0]))})
    return a
instrument('double_bass', 'Double Bass', upright(VIOLIN('redwood', 1.75)) + [box(-.25, -12, -.25, .25, -5, .25, 'steel')], attach='ground', at=(-1, 13, -8), turn=(-10, 0, 6), program=32, anims=pluck, craft=('minecraft:string', 'minecraft:spruce_log', 'minecraft:stick'), gui=(20, 200, 0, .4))
def reed_down(color, bell, keys='steel', n=6): return [box(-.55, -13, -.55, .55, -1, .55, color), box(-.4, -1, -.4, .4, 1.4, .4, 'black'), box(-1, -14.2, -1, 1, -12.6, 1, bell), box(-1.4, -15, -1.4, 1.4, -14.1, 1.4, bell), *[box(-.7, -11 + i * 1.6, -.95, .7, -10.4 + i * 1.6, -.5, keys) for i in range(n)], box(-.7, -7, -.7, .7, -6.6, .7, keys), box(-.7, -2, -.7, .7, -1.6, .7, keys)]
instrument('clarinet', 'Clarinet', reed_down('black', 'dark'), attach='head', at=(0, .8, -5.4), turn=(38, 0, 0), program=71, anims=lambda: blow((3, 14, -12), (-3, 18, -10), 0, sway=5), craft=('minecraft:bamboo', 'minecraft:iron_nugget', 'minecraft:black_dye'), gui=(25, 215, 25, .85))
instrument('pan_flute', 'Pan Flute', [box(-5 + i * 1.1, -6 + i * .55, -.5, -4 + i * 1.1, .6, .5, 'wood' if i % 2 else 'cream') for i in range(9)] + [box(-5.2, -1.6, -.7, 5, -.6, .7, 'red'), box(-5.2, -.2, -.6, 5, .1, .6, 'darkwood')], attach='head', at=(0, 1, -5.2), program=75, anims=lambda: blow((4, 24, -9), (-4, 23, -9), 4, sway=7), craft=('minecraft:bamboo', 'minecraft:bamboo', 'minecraft:red_dye'), gui=(20, 205, 0, 1))
instrument('didgeridoo', 'Didgeridoo', [box(-1, -1, -20, 1, 1, 0, 'redwood'), box(-1.4, -1.4, -23, 1.4, 1.4, -18, 'redwood'), box(-1.1, -1.1, -16, 1.1, 1.1, -15, 'yellow'), box(-1.1, -1.1, -13, 1.1, 1.1, -12, 'white'), box(-1.1, -1.1, -10, 1.1, 1.1, -9, 'orange'), box(-1.1, -1.1, -6, 1.1, 1.1, -5, 'white'), box(-1.5, -1.5, -21.5, 1.5, 1.5, -20.6, 'yellow'), box(-.8, -.8, 0, .8, .8, 1, 'cream')],
    attach='head', at=(0, 1, -4.8), turn=(-38, 0, 0), program=111, anims=lambda: blow((2, 17, -10), (-2, 13, -11), 3, sway=3), craft=('minecraft:acacia_log', 'minecraft:orange_dye', 'minecraft:honeycomb'), gui=(25, 130, 0, .6))
instrument('tuba', 'Tuba', [box(-3.6, -8, -2, 3.6, 2, 2, BRASS), box(-2.6, -9, -1.9, 2.6, 3, 1.9, BRASS), box(-1.6, -5, -2.4, 1.6, -1, 2.4, 'darkgold'), box(.6, 2, -1.4, 3.4, 9, 1.4, BRASS), box(-.6, 8, -2.4, 4.6, 10, 2.4, BRASS), box(-1.8, 10, -3.4, 5.8, 11.6, 3.4, 'darkgold'), box(-3.4, 2.6, -.4, -2.6, 6.6, .4, BRASS), box(-3.4, 5.8, -.4, -2.8, 6.6, 3, 'steel'), *[box(-3 + i * 1.5, 2.6, -2.8, -2 + i * 1.5, 4.4, -1.8, 'steel') for i in range(3)]],
    at=(0, -7.5, -6.5), turn=(0, 0, -6), program=58, anims=lambda: blow((1.5, 19, -9), (-6, 13, -8), 8, sway=4), craft=('minecraft:gold_block', 'minecraft:gold_ingot', 'minecraft:gold_nugget'), gui=(20, 215, 0, .55))
instrument('french_horn', 'French Horn', [box(-4, -4, -.7, 4, -2.8, .7, BRASS), box(-4, 2.8, -.7, 4, 4, .7, BRASS), box(-4, -4, -.7, -2.8, 4, .7, BRASS), box(2.8, -4, -.7, 4, 4, .7, BRASS), box(-1.6, -2.8, -.5, -.8, 2.8, .5, BRASS), box(.6, -2.8, -.5, 1.4, 2.8, .5, BRASS), box(3, -6, -2.4, 7.6, -1, 2.4, 'darkgold'), box(3.6, -5.4, -2.6, 7, -1.6, 2.6, BRASS), box(-3, 3.6, -.4, -2.2, 7, .4, 'steel'), *[box(-2 + i * 1.3, 4, -.6, -1 + i * 1.3, 4.7, .6, 'white') for i in range(3)]],
    at=(1, -4.5, -5.5), turn=(0, 0, 0), program=60, anims=lambda: blow((7, 13, -6), (-1, 22, -8), 6, sway=5), craft=('minecraft:gold_ingot', 'minecraft:gold_ingot', 'minecraft:iron_ingot'), gui=(15, 200, 0, .85))
instrument('harmonica', 'Harmonica', [box(-2.6, -.8, -.8, 2.6, .8, .8, 'steel'), box(-2.7, -.35, -.85, 2.7, .35, .95, 'red'), *[box(-2.3 + i * .6, -.25, .9, -1.9 + i * .6, .25, 1.05, 'black') for i in range(8)], box(-2, .75, -.5, 2, .95, .5, 'white')],
    attach='head', at=(0, 1.2, -5.1), program=22, anims=lambda: blow((2, 25.5, -8), (-2, 25.5, -8), 0, [(3.5, 25.5, -8), (1, 25, -8), (3, 27, -8), (.5, 25.5, -8)], sway=6), craft=('minecraft:iron_ingot', 'minecraft:iron_nugget', 'minecraft:red_dye'), gui=(25, 25, 0, 1.4))
instrument('bagpipes', 'Bagpipes', [box(-4.5, -3, -2.4, 4, 3, 2.4, 'green'), box(-3.5, -3.8, -2, 3, 3.8, 2, 'green'), box(-4.6, -.6, -2.5, 4.1, .4, 2.5, 'red'), box(-1, -3.1, -2.5, 0, 3.1, 2.5, 'yellow'), *[box(-3.4 + i * 2.4, 3, -.5, -2.4 + i * 2.4, (13, 10.5, 9)[i], .5, 'black') for i in range(3)], *[box(-3.6 + i * 2.4, (13, 10.5, 9)[i] - 1, -.7, -2.2 + i * 2.4, (13, 10.5, 9)[i], .7, 'cream') for i in range(3)], box(2.6, -11, -1.4, 3.4, -2.6, -.6, 'black'), box(2.3, -11.8, -1.7, 3.7, -10.8, -.3, 'cream'), box(1.4, 3, -2.2, 2, 6.8, -1.6, 'black')],
    at=(-3, -7, -5), turn=(0, 0, 0), program=109, anims=lambda: blow((1, 12, -8), (-1, 14, -8), 3, sway=8), craft=('minecraft:green_wool', 'minecraft:leather', 'minecraft:bamboo'), gui=(20, 205, 0, .6))
instrument('kazoo', 'Kazoo', [box(-1, -.7, -5, 1, .7, .6, 'magenta'), box(-.7, -.5, .5, .7, .5, 1.2, 'cyan'), box(-1.1, .6, -3.4, 1.1, 1.4, -1.2, 'yellow'), box(-.7, 1.3, -3, .7, 1.7, -1.6, 'steel'), box(-.7, -.5, -5.8, .7, .5, -4.9, 'cyan')],
    attach='head', at=(0, 1.2, -5.4), program=84, anims=lambda: blow((1.5, 24.5, -10), (-7, 14, -5), 0, sway=9), craft=('minecraft:pink_dye', 'minecraft:paper', 'minecraft:iron_nugget'), gui=(25, 130, 0, 1.3))
instrument('bongos', 'Bongos', [*drum(-3.6, 0, 3.3, -4, 1, 'wood', 'cream', 'darkgold'), *drum(3.8, 0, 3.9, -4.6, 1, 'redwood', 'cream', 'darkgold'), box(-1, -3, -1, 1, -1, 1, 'darkwood'), box(-3, -14.4, -.5, -2.2, -4, .5, 'steel'), box(2.2, -14.4, -.5, 3, -4, .5, 'steel'), box(-4, -14.6, -3, 4, -14, 3, 'dark')],
    attach='ground', at=(0, 14.6, -9), program=116, anims=lambda: hits([('R', 6, 16.5, -9), ('R', 2, 16.5, -10), ('L', -2, 16.5, -10), ('L', -5, 16.5, -9)], 7, sway=6), craft=('minecraft:leather', 'minecraft:oak_log', 'minecraft:leather'), gui=(30, 210, 0, .6))
instrument('timpani', 'Timpani', [*drum(-8.5, 0, 6, -6, 1, 'orange', 'white'), *drum(8.5, 0, 6, -6, 1, 'orange', 'white'), box(-12, -8, -2.8, -5, -6, 2.8, 'darkgold'), box(5, -8, -2.8, 12, -6, 2.8, 'darkgold'), *[box(x - .4, -14.6, z - .4, x + .4, -7, z + .4, 'dark') for x in (-12, -5, 5, 12) for z in (-2, 2)]],
    attach='ground', at=(0, 14.6, -11), program=47, props=[('mallet', 'right_hand', (0, 0, -1), (-68, 0, 0)), ('mallet', 'left_hand', (0, 0, -1), (-68, 0, 0))], anims=lambda: hits([('R', 11, 19, -9), ('R', 5, 19, -11), ('L', -5, 19, -11), ('L', -11, 19, -9)], 9, sway=3), craft=('minecraft:copper_ingot', 'minecraft:leather', 'minecraft:cauldron'), gui=(25, 200, 0, .42))
instrument('steel_drum', 'Steel Drum', [box(-8, -4, -5.6, 8, .6, 5.6, 'steel'), box(-5.6, -4.01, -8, 5.6, .59, 8, 'steel'), box(-7, .3, -4.8, 7, .8, 4.8, 'cyan'), box(-4.8, .31, -7, 4.8, .79, 7, 'cyan'), *[box(x - 1.3, .7, z - 1.1, x + 1.3, 1.1, z + 1.1, 'white') for x, z in ((-4.8, -2.6), (0, -5), (4.8, -2.6), (4.8, 2.6), (0, 4.6), (-4.8, 2.6), (0, 0))], *[box(x - .4, -14.6, -.4, x + .4, -3, .4, 'dark') for x in (-7, 7)]],
    attach='ground', at=(0, 14.6, -11), program=114, props=[('mallet', 'right_hand', (0, 0, -1), (-68, 0, 0)), ('mallet', 'left_hand', (0, 0, -1), (-68, 0, 0))], anims=lambda: hits([('R', 6, 18, -9), ('R', 2, 18, -12), ('L', -2, 18, -12), ('L', -6, 18, -9)], 6, sway=6), craft=('minecraft:iron_block', 'minecraft:light_blue_dye', 'minecraft:stick'), gui=(30, 210, 0, .5))
def gong():
    R, L = (12, 20, -7), (-8, 12, -4)
    a = {'idle': bob(None, R, L, 3, .3, 2), **ending(R, L)}
    for i in range(4):
        y = (18, 14, 25, 21)[i]
        a[f'lane_{i}'] = clip(.6, {**strike('R', (15, y + 3, -2), (6, y, -12), .6), 'instrument': rot((0, [0, 0, 0]), (.06, [-9, 0, 0]), (.18, [6, 0, 0]), (.32, [-4, 0, 0]), (.46, [2, 0, 0]), (.6, [0, 0, 0]))})
    return a
instrument('gong', 'Gong', [box(-6, -6, -.6, 6, 6, .6, 'gold'), box(-4.4, -7.4, -.59, 4.4, 7.4, .59, 'gold'), box(-7.4, -4.4, -.58, 7.4, 4.4, .58, 'gold'), box(-2.4, -2.4, -1.2, 2.4, 2.4, 1.2, 'darkgold'), box(-10, 9, -.7, 10, 10.4, .7, 'red'), box(-10, -13.6, -.7, -8.6, 10, .7, 'red'), box(8.6, -13.6, -.7, 10, 10, .7, 'red'), box(-10.6, -14.6, -3, -8, -13.6, 3, 'redwood'), box(8, -14.6, -3, 10.6, -13.6, 3, 'redwood'), box(-3, 6, -.1, -2.8, 9.2, .1, 'cream'), box(2.8, 6, -.1, 3, 9.2, .1, 'cream')],
    attach='ground', at=(0, 14.6, -13), program=14, props=[('mallet', 'right_hand', (0, 0, -1), (-68, 0, 0))], anims=gong, craft=('minecraft:gold_block', 'minecraft:red_dye', 'minecraft:stick'), gui=(20, 205, 0, .45))
instrument('cowbell', 'Cowbell', [box(-2, -5, -1.4, 2, 0, 1.4, 'steel'), box(-2.6, -6.4, -1.8, 2.6, -4.6, 1.8, 'steel'), box(-1, 0, -.4, 1, 1.4, .4, 'grey'), box(-2.3, -6.3, -1.5, 2.3, -6.2, 1.5, 'black')],
    attach='left_hand', at=(0, -1, 2.5), turn=(-72, 0, 0), program=113, props=[('drumstick', 'right_hand', (0, 0, 0), (-60, 30, 0))], anims=lambda: INST['triangle']['anims'](), craft=('minecraft:iron_ingot', 'minecraft:iron_ingot', 'minecraft:stick'), gui=(20, 210, 0, 1.1))
BELL = lambda c: [box(-.5, -.5, -1, .5, .5, 3, 'black'), box(-1.4, -1.4, -2.6, 1.4, 1.4, -1, c), box(-2, -2, -4.6, 2, 2, -2.6, c), box(-2.4, -2.4, -5.4, 2.4, 2.4, -4.5, c), box(-.5, -.5, -6, .5, .5, -5, 'dark')]
instrument('hand_bells', 'Hand Bells', BELL('gold'), attach='right_hand', at=(0, 0, 0), turn=(-60, 0, 0), program=14, props=[('hand_bell', 'left_hand', (0, 0, 0), (-60, 0, 0))], anims=lambda: shake(True), craft=('minecraft:bell', 'minecraft:gold_nugget', 'minecraft:stick'), gui=(30, 215, 0, 1.1))
instrument('cajon', 'Cajon', [box(-5, -7, -4, 5, 5, 4, 'wood'), box(-4.6, -6.6, -4.3, 4.6, 4.6, -3.9, 'cream'), box(-4.6, -6.6, 3.9, 4.6, 4.6, 4.2, 'redwood'), box(-1.4, -3, 4.1, 1.4, 0, 4.4, 'black'), *[box(x - .6, -7.8, z - .6, x + .6, -7, z + .6, 'black') for x in (-4, 4) for z in (-3, 3)]],
    attach='ground', at=(0, 7.8, -8), program=115, anims=lambda: hits([('R', 5, 11, -7), ('R', 2, 8, -9), ('L', -2, 12, -8), ('L', -5, 11, -7)], 5, sway=6), craft=('minecraft:oak_planks', 'minecraft:oak_planks', 'minecraft:oak_planks'), gui=(30, 215, 0, .75))
instrument('organ', 'Organ', [box(-13, -14.6, -5, 13, -2, 0, 'darkwood'), box(-13, -2, -5, 13, 0, 4, 'darkwood'), *KEYS(-9, 20, 0, -.4, 3.6), box(-13, 0, -5, 13, 2.4, -1.6, 'darkwood'), *[e for e in KEYS(-9, 20, 2.4, -4.8, -1.6)], box(-13, 0, -1.6, -9.4, 3.6, 4, 'darkwood'), box(9.4, 0, -1.6, 13, 3.6, 4, 'darkwood'),
    *[box(-11.4 + i * 2.6, 3.4, -7, -9.6 + i * 2.6, 6 + abs(4 - i) * 2.6, -5.2, 'gold') for i in range(9) if abs(4 - i) > 1], box(-13, 2, -7.2, 13, 4, -5, 'redwood'), *[box(10 + (i % 2) * 1.4, 3.6, -1 + i // 2 * 1.6, 11 + (i % 2) * 1.4, 4.4, i // 2 * 1.6, 'white') for i in range(4)]],
    attach='ground', at=(0, 14.6, -12), program=19, anims=lambda: hits([('L', -9, 17, -9), ('L', -3, 20, -11), ('R', 3, 20, -11), ('R', 9, 17, -9)][::-1], 2.5), craft=('minecraft:gold_ingot', 'minecraft:quartz', 'minecraft:bookshelf'), gui=(25, 200, 0, .38))
instrument('synth_stack', 'Synth Stack', [box(-13, -2, -3, 13, 0, 3, 'black'), box(-13, -.2, -3.2, 13, .6, -2.4, 'magenta'), *KEYS(-12, 26, 0, -2.2, 2.8), box(-10, 5, -7, 10, 7, -2.6, 'dark'), *KEYS(-9, 20, 7, -6, -2.8), box(-10, 6.9, -7.1, 10, 8.4, -6.4, 'cyan'), *[box(-8 + i * 2, 8.2, -7.2, -7.2 + i * 2, 9, -6.6, ['lime', 'yellow', 'pink'][i % 3]) for i in range(8)], box(-11.6, -14.6, -.6, -10.6, 6, .6, 'steel'), box(10.6, -14.6, -.6, 11.6, 6, .6, 'steel'), box(-11.6, 4.4, -6, -10, 5.2, .6, 'steel'), box(10, 4.4, -6, 11.6, 5.2, .6, 'steel'), box(-12.6, -14.6, -4, -9.6, -13.8, 4, 'dark'), box(9.6, -14.6, -4, 12.6, -13.8, 4, 'dark')],
    attach='ground', at=(0, 14.6, -10), program=62, anims=lambda: hits([('L', -9, 15.5, -9), ('L', -4, 22.5, -13), ('R', 4, 22.5, -13), ('R', 9, 15.5, -9)][::-1], 3, 9, sway=6), craft=('minecraft:redstone_block', 'minecraft:quartz', 'minecraft:magenta_dye'), gui=(25, 200, 0, .38))
instrument('laser_harp', 'Laser Harp', [box(-11, -14.6, -2.4, 11, -11, 2.4, 'black'), box(-11.2, -12.8, -2.6, 11.2, -12, 2.6, 'purple'), *[box(-9 + i * 3 - .22, -11, -.22, -9 + i * 3 + .22, 14, .22, ['red', 'orange', 'yellow', 'lime', 'cyan', 'blue', 'magenta'][i]) for i in range(7)], *[box(-9.8 + i * 3, -11, -.8, -8.2 + i * 3, -10.4, .8, 'steel') for i in range(7)]],
    attach='ground', at=(0, 14.6, -11), program=90, anims=lambda: hits([('L', -9, 20, -10), ('L', -3, 17, -11), ('R', 3, 23, -11), ('R', 9, 20, -10)][::-1], 4, 10, sway=8), craft=('minecraft:beacon', 'minecraft:redstone', 'minecraft:glass'), gui=(20, 205, 0, .45))
def conduct():
    R, L = (9, 24, -9), (-9, 22, -9)
    a = {'idle': bob(None, R, L, 4, .3, 0), **ending(R, L)}
    spots = [((17, 24, -5), (5, 20, -10)), ((7, 11, -10), (-7, 11, -10)), ((8, 37, -7), (-8, 37, -7)), ((-3, 24, -11), (-17, 24, -5))]
    for i, (r, l) in enumerate(spots):
        a[f'lane_{i}'] = clip(.55, {'right_arm': rot((0, reach('R', *R)), (.07, reach('R', *r)), (.25, reach('R', *r)), (.55, reach('R', *R))), 'left_arm': rot((0, reach('L', *L)), (.09, reach('L', *l)), (.27, reach('L', *l)), (.55, reach('L', *L)))})
    return a
instrument('baton', "Conductor's Baton", [box(-.2, -.2, -10, .2, .2, 0, 'white'), box(-.7, -.7, -.4, .7, .7, 2, 'wood')], attach='right_hand', at=(0, 0, 0), turn=(-75, 0, 0), program=48, anims=conduct, craft=('minecraft:stick', 'minecraft:quartz', 'minecraft:book'), gui=(30, 130, 0, 1))
instrument('boombox', 'Boombox', [box(-6, -3, -1.8, 6, 3, 1.8, 'dark'), *[b for x in (-3.8, 3.8) for b in (box(x - 1.9, -2.3, -2.2, x + 1.9, 1.5, -1.7, 'black'), box(x - 1.1, -1.5, -2.5, x + 1.1, .7, -2.1, 'steel'))], box(-1.6, -1.8, -2.1, 1.6, .4, -1.7, 'cyan'), box(-5.4, 1.8, -2.1, 5.4, 2.6, -1.7, 'magenta'), *[box(-2.6 + i * 1.1, 3, -.6, -1.8 + i * 1.1, 3.5, .6, ['red', 'yellow', 'lime', 'white', 'cyan'][i]) for i in range(5)], box(-5, 4.6, -.4, 5, 5.3, .4, 'steel'), box(-5, 3, -.4, -4.3, 5, .4, 'steel'), box(4.3, 3, -.4, 5, 5, .4, 'steel')],
    at=(9.5, 6.5, -4), turn=(0, 10, 0), scale=1, program=118, anims=lambda: {**(lambda R, L: {'idle': bob(None, R, L, 9, 1.2, 4), **ending(R, L), **{f'lane_{i}': clip(.45, {'right_arm': rot((0, reach('R', 9, 30, -3))), 'left_arm': rot((0, reach('L', *L)), (.07, reach('L', *((4, 20, -10), (-7, 8, -8), (-8, 38, -4), (-17, 22, -4))[i])), (.25, reach('L', *((4, 20, -10), (-7, 8, -8), (-8, 38, -4), (-17, 22, -4))[i])), (.45, reach('L', *L)))}) for i in range(4)}})((10, 28, 1), (-8, 13, -4))}, craft=('minecraft:jukebox', 'minecraft:iron_ingot', 'minecraft:redstone'), gui=(20, 205, 0, .75))


# ------------------------------------------------------------------ left, down, up, right
DIRS = ('left', 'down', 'up', 'right', 'middle')
# as the audience sees it, like the arrows. body, head, whole-body step (right, up, behind), feet apart, tilt of the instrument
POSE = {'left': ([3, 20, -17], [4, 22, -10], [2.6, -.3, 0], 9, [0, 8, -8]), 'down': ([25, 0, 0], [16, 0, 0], [0, -2.6, 0], 7, [10, 0, 0]),
        'up': ([-17, 0, 0], [-22, 0, 0], [0, 2.8, 0], 0, [-16, 0, 0]), 'right': ([3, -20, 17], [4, -22, 10], [-2.6, -.3, 0], 9, [0, -8, 8]),
        'middle': ([-6, 0, 0], [-24, 0, 0], [0, 4.6, 0], 27, [-24, 0, 14])} # the star: a star jump
def mat(r):
    x, y, z = map(math.radians, r); cx, sx, cy, sy, cz, sz = math.cos(x), math.sin(x), math.cos(y), math.sin(y), math.cos(z), math.sin(z)
    return [[cz * cy, cz * sy * sx - sz * cx, cz * sy * cx + sz * sx], [sz * cy, sz * sy * sx + cz * cx, sz * sy * cx - cz * sx], [-sy, cy * sx, cy * cx]]
def at_time(ch, t):
    k = sorted((float(a), b) for a, b in ch.items())
    if t <= k[0][0]: return k[0][1]
    for (a, va), (b, vb) in zip(k, k[1:]):
        if t <= b: f = (t - a) / (b - a); return [va[i] + (vb[i] - va[i]) * f for i in range(3)]
    return k[-1][1]
def undo(body, arm):
    """the arm angles that keep a hand where it was after the body has leaned"""
    B, M = mat(body), mat(arm)
    m = [[sum(B[k][i] * M[k][j] for k in range(3)) for j in range(3)] for i in range(3)]
    return [round(math.degrees(v), 1) for v in (math.atan2(m[2][1], m[2][2]), math.asin(max(-1, min(1, -m[2][0]))), math.atan2(m[1][0], m[0][0]))]
def pose_all(id, a):
    """every instrument strikes a pose for each arrow, on top of what its hands do"""
    ground = INST[id]['attach'] == 'ground'
    a = dict(a)
    # the star has moves of its own: the hands of "down" and "up" by turns, and for the singer an arm straight up in a star jump
    for tag, src in (('', 'lane_1'), ('_b', 'lane_2')):
        if src in a and not (tag and id == 'microphone'): a['lane_4' + tag] = copy.deepcopy(a[src])
    if id == 'microphone':
        b = a['lane_4']['bones']
        b['root'] = pos((0, [0, 0, 0]), (.06, [0, 4.6, 0]), (.14, [0, 3, 0]), (.35, [0, 2.4, 0]), (.5, [0, 0, 0]))
        b['body'] = rot((0, [0, 0, 0]), (.05, [-8, 0, -6]), (.35, [-6, 0, -4]), (.5, [0, 0, 0]))
        b['head'] = rot((0, [0, 0, 0]), (.05, [-24, 14, 0]), (.35, [-16, 10, 0]), (.5, [0, 0, 0]))
        b['left_arm'] = rot((0, reach('L', -8, 13, -2)), (.07, reach('L', -13, 35, -1)), (.35, reach('L', -13, 34, -1)), (.5, reach('L', -8, 13, -2)))
        b['right_leg'] = rot((0, [0, 6, 3]), (.05, [0, 6, 32]), (.35, [0, 6, 24]), (.5, [0, 6, 3])); b['left_leg'] = rot((0, [0, -6, -3]), (.05, [0, -6, -32]), (.35, [0, -6, -24]), (.5, [0, -6, -3]))
    out = {}
    for name, c in a.items():
        if not name.startswith('lane_'): out[name] = c; continue
        dir = DIRS[int(name[5])]
        name = dir + name[6:]
        b, end = c['bones'], c['animation_length']
        body, head_, step, feet, tilt = POSE[dir]
        if ground: step = [v * .8 for v in step]
        hit = lambda v, base=(0, 0, 0): rot((0, list(base)), (.05, v), (.12, [round(x * .72, 2) for x in v]), (round(end * .72, 3), [round(x * .72, 2) for x in v]), (end, list(base)))
        if id != 'microphone':
            b['body'], b['head'] = hit(body), hit(head_)
            b['root'] = {'position': hit(step)['rotation']}
            b['left_leg'], b['right_leg'] = hit([0, -6, -3 - feet], (0, -6, -3)), hit([0, 6, 3 + feet], (0, 6, 3))
            if id == 'drum_kit' and dir == 'left': b['right_leg'] = rot((0, [-24, 6, 3]), (.05, [-4, 6, 3]), (end, [-14, 6, 3]))
            if not ground and INST[id]['attach'] == 'body':
                old = b.get('instrument', rot((0, [0, 0, 0])))['rotation']
                ts = sorted({float(t) for t in old} | {0, .05, .12, end})
                lift = hit(tilt)['rotation']
                b['instrument'] = {'rotation': {str(t): [round(x + y, 1) for x, y in zip(at_time(old, t), at_time(lift, t))] for t in ts}}
            if ground:
                for arm in ('right_arm', 'left_arm'):
                    ch = b[arm]['rotation'] if arm in b else {'0': at_time(a['idle']['bones'][arm]['rotation'], 0)}
                    ts = sorted({float(t) for t in ch} | {0, .05, .12, round(end * .72, 3), end})
                    b[arm] = {'rotation': {str(t): undo(at_time(b['body']['rotation'], t), at_time(ch, t)) for t in ts}}
        out[name] = c
    return out

PROPS = dict(bow=BOW, drumstick=[box(-.3, -.3, -9, .3, .3, 2, 'cream'), box(-.4, -.4, -9.8, .4, .4, -8.8, 'cream')], mallet=[box(-.2, -.2, -8, .2, .2, 2, 'darkwood'), box(-.9, -.9, -9.5, .9, .9, -7.7, 'pink')], maraca=MARACA('red'), hand_bell=BELL('steel'))

# ------------------------------------------------------------------ write it all
def model(boxes, display=None):
    m = {'textures': {'0': 'rhythmmod:item/instruments', 'particle': 'rhythmmod:item/instruments'}, 'elements': boxes, 'gui_light': 'side'}
    if display: m['display'] = display
    return m

def pictures():
    put(A, 'textures/item/instruments.png', palette())
    # energy that runs over somebody: bright veins that tile, coloured in the game
    veins = Image.new('RGB', (64, 64)); r = random.Random(3); waves = [(r.randint(1, 4), r.randint(1, 4), r.random() * 6.3, r.random() * 6.3) for _ in range(5)]
    for x in range(64):
        for y in range(64):
            v = sum(math.sin(2 * math.pi * (a * x + (b if i % 2 else -b) * y) / 64 + p + 1.6 * math.sin(2 * math.pi * y * (i % 3 + 1) / 64 + q)) for i, (a, b, p, q) in enumerate(waves)) / 2
            k = int(255 * max(0, 1 - abs(v) * 2.6) ** 1.6 + 16); veins.putpixel((x, y), (min(255, k),) * 3)
    put(A, 'textures/entity/aura.png', veins)
    S = 64
    def arrow(fill, edge):
        """pointing left, four times the size, then scaled down"""
        im = Image.new('RGBA', (S * 4, S * 4), (0, 0, 0, 0)); d = ImageDraw.Draw(im)
        p = [(26, 128), (128, 26), (166, 64), (134, 96), (230, 96), (230, 160), (134, 160), (166, 192), (128, 230)]
        d.polygon(p, fill=fill); d.line(p + p[:2], fill=edge, width=20, joint='curve')
        return im.resize((S, S), Image.LANCZOS)
    def gem(fill, edge):
        im = Image.new('RGBA', (S * 4, S * 4), (0, 0, 0, 0)); d = ImageDraw.Draw(im)
        d.ellipse((14, 58, 242, 214), fill=edge); d.ellipse((32, 68, 224, 192), fill=fill)
        if fill[3] > 200: d.ellipse((78, 84, 178, 146), fill=(255, 255, 255, 255)); d.ellipse((96, 96, 160, 134), fill=(210, 210, 210, 255))
        return im.resize((S, S), Image.LANCZOS)
    def heart(fill, edge):
        im = Image.new('RGBA', (S * 4, S * 4), (0, 0, 0, 0)); d = ImageDraw.Draw(im)
        g = [(2, 1, 5), (9, 1, 5), (1, 2, 7), (8, 2, 7), (1, 3, 14), (1, 4, 14), (1, 5, 14), (1, 6, 14), (2, 7, 12), (2, 8, 12), (3, 9, 10), (4, 10, 8), (5, 11, 6), (6, 12, 4), (7, 13, 2)]
        for o, c in ((10, edge), (0, fill)):
            for x, y, w in g: d.rectangle((x * 16 - o, y * 16 + 8 - o, (x + w) * 16 - 1 + o, y * 16 + 23 + o), fill=c)
        return im.resize((S, S), Image.LANCZOS)
    def bar(fill, edge):
        im = Image.new('RGBA', (S * 4, S * 4), (0, 0, 0, 0)); d = ImageDraw.Draw(im)
        d.rounded_rectangle((6, 88, 250, 168), 26, fill=edge); d.rounded_rectangle((22, 102, 234, 154), 16, fill=fill)
        return im.resize((S, S), Image.LANCZOS)
    def star(fill, edge):
        """the extra note in the middle: a chubby star with a bright face"""
        im = Image.new('RGBA', (S * 4, S * 4), (0, 0, 0, 0)); d = ImageDraw.Draw(im)
        def pts(R, r, cy=136): return [(128 + (R if i % 2 == 0 else r) * math.sin(math.pi * i / 5), cy - (R if i % 2 == 0 else r) * math.cos(math.pi * i / 5)) for i in range(10)]
        def fat(p, w, c):
            d.polygon(p, fill=c); d.line(p + p[:2], fill=c, width=w, joint='curve')
            for x, y in p: d.ellipse((x - w / 2, y - w / 2, x + w / 2, y + w / 2), fill=c)
        if fill[3] > 200: fat(pts(94, 50), 44, edge); fat(pts(94, 50), 12, fill)
        else: # the one that stands still: an outline
            fat(pts(94, 50), 42, edge); q = Image.new('L', im.size, 0); e = ImageDraw.Draw(q); p = pts(94, 50); e.polygon(p, fill=255); e.line(p + p[:2], fill=255, width=4, joint='curve')
            im.paste(Image.new('RGBA', im.size, fill), (0, 0), q)
        if fill == (255, 255, 255, 255): # a darker rim inside, so it reads as a badge once it's coloured
            d.polygon(pts(66, 34), fill=(214, 214, 214, 255)); d.polygon(pts(50, 25, 132), fill=(255, 255, 255, 255))
        return im.resize((S, S), Image.LANCZOS)
    for name, f in dict(arrow=arrow, gem=gem, heart=heart, bar=bar, star=star).items():
        note, ring, lit = f((255, 255, 255, 255), (40, 36, 52, 255)), f((30, 28, 40, 130), (175, 178, 195, 255)), f((255, 255, 255, 235), (255, 255, 255, 255))
        # a little light from above
        px = note.load()
        for y in range(S):
            for x in range(S):
                r, g, b, a = px[x, y]; k = 1.0 - max(0, y - 20) / S * .32
                px[x, y] = (int(r * k), int(g * k), int(b * k), a)
        sheet = Image.new('RGBA', (S * 3, S), (0, 0, 0, 0))
        for i, im in enumerate((note, ring, lit)): sheet.paste(im, (i * S, 0))
        put(A, f'textures/gui/{name}.png', sheet)
    # blocks
    r = random.Random(9)
    def tile(base, f=None):
        im = Image.new('RGBA', (16, 16)); d = im.load()
        for y in range(16):
            for x in range(16):
                k = 1 + r.uniform(-.04, .04)
                if x in (0, 15) or y in (0, 15): k *= .75
                d[x, y] = shade(rgb(COLORS[base]), k) + (255,)
        if f: f(ImageDraw.Draw(im), im)
        return im
    neon = ['magenta', 'cyan', 'lime', 'red']
    def front(d, im):
        d.rectangle((2, 2, 13, 9), fill=(14, 12, 24, 255))
        for i, c in enumerate(neon):
            x = 3 + i * 3; col = rgb(COLORS[c]) + (255,)
            d.rectangle((x, 3 + (i * 5) % 4, x + 1, 4 + (i * 5) % 4), fill=col); d.rectangle((x, 8, x + 1, 8), fill=shade(col[:3], .6) + (255,))
            d.rectangle((x, 11, x + 1, 13), fill=col)
    put(A, 'textures/block/stage_front.png', tile('dark', front))
    put(A, 'textures/block/stage_side.png', tile('dark', lambda d, im: [d.rectangle((2, 3 + i * 3, 13, 3 + i * 3), fill=shade(rgb(COLORS['black']), 1) + (255,)) for i in range(4)]))
    def top(d, im):
        for i, c in enumerate(neon): d.rectangle((2 + i * 3, 9, 4 + i * 3 - (i == 3), 12), fill=rgb(COLORS[c]) + (255,))
        d.rectangle((2, 3, 13, 6), fill=(14, 12, 24, 255)); d.rectangle((3, 4, 9, 4), fill=rgb(COLORS['cyan']) + (255,))
    put(A, 'textures/block/stage_top.png', tile('dark', top))
    def cone(d, im):
        d.ellipse((3, 5, 12, 14), fill=(12, 12, 16, 255), outline=rgb(COLORS['grey']) + (255,)); d.ellipse((6, 8, 9, 11), fill=rgb(COLORS['steel']) + (255,)); d.ellipse((6, 1, 9, 4), fill=rgb(COLORS['grey']) + (255,))
    put(A, 'textures/block/speaker_front.png', tile('black', cone)); put(A, 'textures/block/speaker_side.png', tile('black'))
    for c in ('magenta', 'cyan', 'lime', 'orange'):
        def glow(d, im, c=c):
            b = rgb(COLORS[c])
            for y in range(1, 15):
                for x in range(1, 15): k = 1.25 - math.hypot(x - 7.5, y - 7.5) / 13; im.putpixel((x, y), shade(b, k) + (255,))
        put(A, f'textures/block/dance_floor_{c}.png', tile('dark', glow))
    # icon
    im = Image.new('RGBA', (128, 128), (22, 18, 38, 255))
    for (x, y), c, t in (((0, 32), 'magenta', 0), ((32, 62), 'cyan', 90), ((32, 2), 'lime', -90), ((64, 32), 'red', 180)): im.alpha_composite(arrow(rgb(COLORS[c]) + (255,), (255, 255, 255, 255)).rotate(t), (x, y))
    put(A, 'icon.png', im)

def write():
    pictures()
    lang = {}
    for name, boxes in PROPS.items(): put(A, f'models/prop/{name}.json', model(boxes))
    for id, i in INST.items():
        rx, ry, rz, sc = i['gui']
        third = {'rotation': [0, 180, 0], 'translation': [0, 2, 1], 'scale': [.55, .55, .55]}
        small = sum((b['to'][k] - b['from'][k]) for b in i['boxes'][:1] for k in range(3)) < 14
        first = {'rotation': [0, 200, 0], 'translation': [0, 2, 0], 'scale': [.4, .4, .4]}
        put(A, f'models/item/{id}.json', model(i['boxes'], {'gui': {'rotation': [rx, ry, rz], 'translation': [0, 0, 0], 'scale': [sc] * 3}, 'thirdperson_righthand': third, 'thirdperson_lefthand': third, 'firstperson_righthand': first, 'firstperson_lefthand': first,
            'ground': {'translation': [0, 3, 0], 'scale': [.4] * 3}, 'fixed': {'rotation': [0, 180, 0], 'scale': [.55] * 3}}))
        put(A, f'instruments/{id}.json', {'attach': i['attach'], 'position': list(i['at']), 'rotation': list(i['turn']), 'scale': i['scale'], 'program': i['program'],
            'props': [{'model': f'rhythmmod:prop/{m}', 'attach': a, 'position': list(p), 'rotation': list(r)} for m, a, p, r in i['props']]})
        anims = pose_all(id, i['anims']())
        put(A, f'animations/{id}.animation.json', {'format_version': '1.8.0', 'animations': {k: v for k, v in anims.items()}})
        lang[f'item.rhythmmod.{id}'] = i['name']
        put(D, f'recipe/{id}.json', {'type': 'minecraft:crafting_shapeless', 'category': 'misc', 'group': 'rhythmmod_instruments', 'ingredients': [{'item': 'minecraft:note_block'}] + [{'item': c} for c in i['craft']], 'result': {'id': f'rhythmmod:{id}', 'count': 1}})
    with open(os.path.join(A, 'instruments', 'list.txt'), 'w') as f: f.write('\n'.join(INST))
    # blocks
    FACES = {'north': {}, 'east': {'y': 90}, 'south': {'y': 180}, 'west': {'y': 270}}
    for b, t in (('stage', dict(front='stage_front', side='stage_side', top='stage_top')), ('speaker', dict(front='speaker_front', side='speaker_side', top='speaker_side'))):
        put(A, f'models/block/{b}.json', {'parent': 'minecraft:block/orientable', 'textures': {k: f'rhythmmod:block/{v}' for k, v in t.items()}})
        put(A, f'blockstates/{b}.json', {'variants': {f'facing={f}': {'model': f'rhythmmod:block/{b}', **r} for f, r in FACES.items()}})
    for c in ('magenta', 'cyan', 'lime', 'orange'):
        put(A, f'models/block/dance_floor_{c}.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': f'rhythmmod:block/dance_floor_{c}'}}); put(A, f'blockstates/dance_floor_{c}.json', {'variants': {'': {'model': f'rhythmmod:block/dance_floor_{c}'}}})
        lang[f'block.rhythmmod.dance_floor_{c}'] = c.capitalize() + ' Dance Floor'
        put(D, f'recipe/dance_floor_{c}.json', {'type': 'minecraft:crafting_shaped', 'category': 'building', 'pattern': ['GGG', 'GDG', 'GGG'], 'key': {'G': {'item': 'minecraft:glowstone_dust'}, 'D': {'item': f'minecraft:{c}_dye'}}, 'result': {'id': f'rhythmmod:dance_floor_{c}', 'count': 8}})
    lang['block.rhythmmod.stage'], lang['block.rhythmmod.speaker'] = 'Rhythm Stage', 'Speaker'
    put(D, 'recipe/stage.json', {'type': 'minecraft:crafting_shaped', 'category': 'misc', 'pattern': ['GGG', 'INI', 'IRI'], 'key': {'G': {'item': 'minecraft:glass_pane'}, 'I': {'item': 'minecraft:iron_ingot'}, 'N': {'item': 'minecraft:note_block'}, 'R': {'item': 'minecraft:redstone'}}, 'result': {'id': 'rhythmmod:stage', 'count': 1}})
    put(D, 'recipe/speaker.json', {'type': 'minecraft:crafting_shaped', 'category': 'building', 'pattern': ['WWW', 'WNW', 'WRW'], 'key': {'W': {'item': 'minecraft:black_wool'}, 'N': {'item': 'minecraft:note_block'}, 'R': {'item': 'minecraft:redstone'}}, 'result': {'id': 'rhythmmod:speaker', 'count': 2}})
    for b in ['stage', 'speaker'] + [f'dance_floor_{c}' for c in ('magenta', 'cyan', 'lime', 'orange')]:
        put(A, f'models/item/{b}.json', {'parent': f'rhythmmod:block/{b}'})
        put(D, f'loot_table/blocks/{b}.json', {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': f'rhythmmod:{b}'}], 'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
    lang.update({'itemGroup.rhythmmod': 'Encore Edition', 'key.categories.rhythmmod': 'Encore Edition', 'key.rhythmmod.menu': 'Open song menu'})
    put(A, 'lang/en_us.json', lang)
    put(ROOT, 'data/minecraft/tags/block/mineable/pickaxe.json', {'values': ['rhythmmod:stage'] + [f'rhythmmod:dance_floor_{c}' for c in ('magenta', 'cyan', 'lime', 'orange')]})
    put(ROOT, 'data/minecraft/tags/block/mineable/axe.json', {'values': ['rhythmmod:speaker']})
    print(len(INST), 'instruments,', sum(len(i['boxes']) for i in INST.values()), 'boxes')

if __name__ == '__main__': write()
