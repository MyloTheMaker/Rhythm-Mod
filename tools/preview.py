#!/usr/bin/env python3
"""Draws a stand-in player with an instrument, to look at poses without starting the game:
python3 tools/preview.py out.png [clip] [seconds] [instrument ...]"""
import json, math, os, sys
import numpy as np
from PIL import Image, ImageDraw
R = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'rhythmmod')
load = lambda p: json.load(open(os.path.join(R, p)))
TEX = np.array(Image.open(os.path.join(R, 'textures/item/instruments.png')).convert('RGB'))
def T(x, y, z): m = np.eye(4); m[:3, 3] = x, y, z; return m
def S(s): return np.diag([s, s, s, 1.0])
def rot(ax, deg):
    a = math.radians(deg); c, s = math.cos(a), math.sin(a); m = np.eye(4)
    i, j = {'x': (1, 2), 'y': (2, 0), 'z': (0, 1)}[ax]
    m[i, i] = c; m[j, j] = c; m[i, j] = -s; m[j, i] = s
    return m
def zyx(r): return rot('z', r[2]) @ rot('y', r[1]) @ rot('x', r[0])
def sample(ch, t):
    if ch is None: return np.zeros(3)
    ks = sorted((float(k), v) for k, v in ch.items())
    if t <= ks[0][0]: return np.array(ks[0][1], float)
    for (a, va), (b, vb) in zip(ks, ks[1:]):
        if t <= b: f = (t - a) / (b - a); f = f * f * (3 - 2 * f); return np.array(va, float) * (1 - f) + np.array(vb, float) * f
    return np.array(ks[-1][1], float)
FACES = [((0, 1, 2, 3), .8), ((5, 4, 7, 6), .8), ((4, 0, 3, 7), .6), ((1, 5, 6, 2), .6), ((3, 2, 6, 7), 1), ((4, 5, 1, 0), .5)]
def quads(out, M, lo, hi, color):
    x0, y0, z0 = lo; x1, y1, z1 = hi
    v = np.array([[x0, y0, z0, 1], [x1, y0, z0, 1], [x1, y1, z0, 1], [x0, y1, z0, 1], [x0, y0, z1, 1], [x1, y0, z1, 1], [x1, y1, z1, 1], [x0, y1, z1, 1]], float) @ M.T
    for idx, sh in FACES: out.append((v[list(idx), :3], color, None))
def item(out, M, path):
    for e in load(path)['elements']:
        m = M @ T(-8, -8, -8)
        if 'rotation' in e:
            r = e['rotation']; m = m @ T(*r['origin']) @ rot(r['axis'], r['angle']) @ T(*[-c for c in r['origin']])
        u, v = e['faces']['north']['uv'][:2]
        quads(out, m, e['from'], e['to'], TEX[int(v * 4) + 3, int(u * 4) + 3] * 1.0)
def scene(id, clipname, t):
    inst, an = load(f'instruments/{id}.json'), load(f'animations/{id}.animation.json')['animations']
    val = {}
    for name, tt in (('idle', 0.0), (clipname, t)):
        if name not in an: continue
        for b, ch in an[name]['bones'].items():
            for k in ch: val[b, k] = sample(ch[k], tt)
    g = lambda b, k='rotation': val.get((b, k), np.zeros(3))
    p = g('root', 'position')
    root = T(p[0] * -1, 24 - p[1], p[2]) @ zyx(g('root')) @ T(0, -24, 0)
    body = root @ T(0, 12, 0) @ zyx(g('body')) @ T(0, -12, 0)
    parts = {'body': body, 'head': body @ zyx(g('head')), 'right_arm': body @ T(-5, 2, 0) @ zyx(g('right_arm')), 'left_arm': body @ T(5, 2, 0) @ zyx(g('left_arm')),
             'right_leg': root @ T(-1.9, 12, 0) @ zyx(g('right_leg')), 'left_leg': root @ T(1.9, 12, 0) @ zyx(g('left_leg'))}
    out = []
    skin, shirt, jeans, hair = np.array([222, 178, 140.]), np.array([70, 160, 170.]), np.array([70, 74, 150.]), np.array([70, 48, 36.])
    quads(out, parts['head'], (-4, -8, -4), (4, 0, 4), skin); quads(out, parts['head'], (-4.2, -8.2, -4.05), (4.2, -5, 4.2), hair)
    for x in (-2, 2): quads(out, parts['head'], (x - .9, -4.6, -4.2), (x + .9, -3.6, -4), np.array([30, 30, 60.]))
    quads(out, parts['body'], (-4, 0, -2), (4, 12, 2), shirt)
    for s, x in (('right_arm', -3), ('left_arm', -1)): quads(out, parts[s], (x, -2, -2), (x + 4, 4, 2), shirt); quads(out, parts[s], (x, 4, -2), (x + 4, 10, 2), skin)
    for s in ('right_leg', 'left_leg'): quads(out, parts[s], (-2, 0, -2), (2, 12, 2), jeans)
    flip = rot('z', 180)
    def at(a):
        if a == 'ground': return T(0, 24, 0) @ flip
        if a in ('right_hand', 'left_hand'): return parts[a.replace('hand', 'arm')] @ T(-1 if a[0] == 'r' else 1, 9, 0) @ flip
        return parts[a] @ flip
    ip = g('instrument', 'position')
    item(out, at(inst['attach']) @ T(*inst['position']) @ T(*ip) @ zyx(inst['rotation']) @ zyx(g('instrument')) @ S(inst['scale']), f'models/item/{id}.json')
    for q in inst['props']: item(out, at(q['attach']) @ T(*q['position']) @ zyx(q['rotation']), 'models/prop/' + q['model'].split('/')[1] + '.json')
    return out
def draw(qs, size=230, yaw=28, pitch=12):
    cam = rot('x', -pitch) @ rot('y', yaw) @ T(0, -10, 0)
    img = np.zeros((size, size, 3)) + np.array([34, 30, 52]); zb = np.full((size, size), 1e9)
    k = size / 46
    L = np.array([.35, -.8, -.45]); L /= np.linalg.norm(L)
    for v, c, _ in qs:
        n = np.cross(v[1] - v[0], v[3] - v[0]); ln = np.linalg.norm(n)
        if ln < 1e-9: continue
        sh = .62 + .38 * abs(np.dot(n / ln, L))
        w = np.c_[v, np.ones(4)] @ cam.T
        X, Y, Z = size / 2 + w[:, 0] * k, size / 2 + w[:, 1] * k, w[:, 2]
        for tri in ((0, 1, 2), (0, 2, 3)):
            x, y, z = X[list(tri)], Y[list(tri)], Z[list(tri)]
            den = (y[1] - y[2]) * (x[0] - x[2]) + (x[2] - x[1]) * (y[0] - y[2])
            if abs(den) < 1e-9: continue
            x0, x1, y0, y1 = max(0, int(x.min())), min(size - 1, int(x.max()) + 1), max(0, int(y.min())), min(size - 1, int(y.max()) + 1)
            if x1 < x0 or y1 < y0: continue
            gx, gy = np.meshgrid(np.arange(x0, x1 + 1), np.arange(y0, y1 + 1))
            a = ((y[1] - y[2]) * (gx - x[2]) + (x[2] - x[1]) * (gy - y[2])) / den; b = ((y[2] - y[0]) * (gx - x[2]) + (x[0] - x[2]) * (gy - y[2])) / den; cc = 1 - a - b
            zz = a * z[0] + b * z[1] + cc * z[2]
            m = (a >= -.001) & (b >= -.001) & (cc >= -.001) & (zz < zb[y0:y1 + 1, x0:x1 + 1])
            zb[y0:y1 + 1, x0:x1 + 1][m] = zz[m]; img[y0:y1 + 1, x0:x1 + 1][m] = np.clip(c * sh, 0, 255)
    return Image.fromarray(img.astype('uint8'))
if __name__ == '__main__':
    out, clipname, t = sys.argv[1], sys.argv[2] if len(sys.argv) > 2 else 'idle', float(sys.argv[3]) if len(sys.argv) > 3 else 0
    ids = sys.argv[4:] or open(os.path.join(R, 'instruments/list.txt')).read().split()
    clips = clipname.split(',')
    cells = [(i, c) for i in ids for c in clips]
    cols = len(clips) if len(clips) > 1 else 6
    if len(clips) in (2, 3): cols *= 2
    sz = 230
    sheet = Image.new('RGB', (cols * sz, math.ceil(len(cells) / cols) * sz)); d = ImageDraw.Draw(sheet)
    for n, (i, c) in enumerate(cells):
        x, y = n % cols * sz, n // cols * sz
        sheet.paste(draw(scene(i, c, t), sz), (x, y)); d.text((x + 6, y + 4), f'{i} {c}', fill=(255, 255, 255))
    sheet.save(out)
