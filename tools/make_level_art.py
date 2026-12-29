"""Pictures for the levels of Week 4: make_level_art.py <textures folder>. Needs the skins from make_skins.py there."""
import math, random, sys
from PIL import Image, ImageDraw, ImageFilter
T = sys.argv[1]; O = T + '/level'
import os; os.makedirs(O, exist_ok=True)
S = 4
def soft(w, h, paint):
    im = Image.new('RGBA', (w * S, h * S), (0, 0, 0, 0)); paint(ImageDraw.Draw(im)); return im.resize((w, h), Image.LANCZOS)
def sky(name, stops, stars, seed, hills=()):
    r = random.Random(seed); w, h = 640, 360; im = Image.new('RGB', (w, h)); d = ImageDraw.Draw(im)
    for y in range(h):
        q = y / (h - 1) * (len(stops) - 1); i = min(len(stops) - 2, int(q)); f = q - i
        d.line((0, y, w, y), fill=tuple(int(a + (b - a) * f) for a, b in zip(stops[i], stops[i + 1])))
    glow = Image.new('RGB', (w, h)); g = ImageDraw.Draw(glow)
    for _ in range(9): x, y, q = r.randrange(w), r.randrange(h), r.randrange(40, 130); c = r.choice(stops); g.ellipse((x - q, y - q, x + q, y + q), fill=tuple(int(v * .55) for v in c))
    im = Image.blend(im, Image.composite(glow, im, Image.new('L', (w, h), 255)).filter(ImageFilter.GaussianBlur(50)), .35); d = ImageDraw.Draw(im)
    for _ in range(stars): x, y = r.randrange(w), int(r.random() ** 1.4 * h); v = r.randrange(120, 255); d.point((x, y), (v, v, min(255, v + 20))); 
    for _ in range(stars // 12): x, y = r.randrange(w), int(r.random() ** 1.6 * h * .8); d.line((x - 1, y, x + 1, y), (255, 255, 255)); d.line((x, y - 1, x, y + 1), (255, 255, 255))
    for base, amp, c in hills: # roofs, far away
        x = 0
        while x < w: b = r.randrange(18, 46); t = h - base - r.randrange(amp); d.rectangle((x, t, x + b, h), c); [d.point((x + k, t + 4 + j), (255, 206, 120)) for k in range(3, b - 2, 5) for j in range(0, base, 7) if r.random() < .22]; x += b
    im.save(f'{O}/{name}.png')
sky('dusk', [(14, 12, 40), (48, 28, 84), (150, 70, 110), (244, 150, 104)], 150, 1, ((46, 34, (34, 22, 58)), (20, 30, (18, 14, 34))))
sky('deep', [(4, 10, 24), (8, 26, 58), (12, 46, 84), (6, 18, 44)], 220, 2)
sky('space', [(8, 4, 22), (34, 12, 62), (70, 22, 80), (18, 8, 40)], 420, 3)
def star(d):
    p = [(64 * S + math.cos(math.radians(a * 36 - 90)) * (60 if a % 2 == 0 else 26) * S, 64 * S + math.sin(math.radians(a * 36 - 90)) * (60 if a % 2 == 0 else 26) * S) for a in range(10)]; d.polygon(p, (255, 255, 255, 255))
soft(128, 128, star).save(f'{O}/star.png')
soft(128, 128, lambda d: d.ellipse((6 * S, 6 * S, 122 * S, 122 * S), outline=(255, 255, 255, 255), width=7 * S)).save(f'{O}/ring.png')
def ball(name, base, spots, seed, ring=None):
    r = random.Random(seed); n = 160 * S; im = Image.new('RGBA', (n, n), (0, 0, 0, 0)); d = ImageDraw.Draw(im); R = 52 * S; c = n // 2
    body = Image.new('RGB', (n, n), base); b = ImageDraw.Draw(body)
    for _ in range(12): x, y, q = r.randrange(n), r.randrange(n), r.randrange(5, 16) * S; b.ellipse((x - q, y - q * .8, x + q, y + q * .8), fill=tuple(int(v * r.choice(spots)) for v in base))
    shade = Image.new('L', (n, n), 0); ImageDraw.Draw(shade).ellipse((c - R * 1.25, c - R * 1.25, c + R * .75, c + R * .75), fill=255); shade = shade.filter(ImageFilter.GaussianBlur(R * .3))
    body = Image.composite(body, Image.eval(body, lambda v: int(v * .42)), shade)
    m = Image.new('L', (n, n), 0); ImageDraw.Draw(m).ellipse((c - R, c - R, c + R, c + R), fill=255)
    if ring: d.ellipse((c - R * 1.45, c - R * .34, c + R * 1.45, c + R * .34), outline=ring, width=6 * S)
    im.paste(body, (0, 0), m)
    if ring: # the front half goes over it
        f = Image.new('RGBA', (n, n), (0, 0, 0, 0)); ImageDraw.Draw(f).arc((c - R * 1.45, c - R * .34, c + R * 1.45, c + R * .34), 0, 180, ring, 6 * S); im.alpha_composite(f)
    im.resize((160, 160), Image.LANCZOS).save(f'{O}/{name}.png')
ball('planet', (232, 232, 240), (.78, .88, .7), 5, (255, 255, 255, 200)); ball('moon', (244, 236, 214), (.86, .9, .8), 9)
for who in ('cinder', 'brook'): # their heads, in a round frame
    k = Image.open(f'{T}/entity/npc/{who}.png'); h = k.crop((8, 8, 16, 16)); h.alpha_composite(k.crop((40, 8, 48, 16))); o = soft(128, 128, lambda d: (d.ellipse((2 * S, 2 * S, 126 * S, 126 * S), fill=(255, 255, 255, 255)), d.ellipse((7 * S, 7 * S, 121 * S, 121 * S), fill=(30, 24, 52, 255)))); o.alpha_composite(h.resize((72, 72), 0), (28, 28)); o.save(f'{O}/{who}.png')
