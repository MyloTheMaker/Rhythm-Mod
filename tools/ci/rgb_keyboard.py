#!/usr/bin/env python3
"""A made-up OpenRGB server with one keyboard, for the in-game check. Says what the keys look like now and then."""
import socket, struct, time
KEYS = ['Key: ' + k for k in ['Escape', 'D', 'F', 'J', 'K', 'Space', 'A', 'L', '1', '9', 'F1', 'F12', 'Left Shift', 'Left Arrow', 'Right Arrow']]
def s(t): t = t.encode() + b'\0'; return struct.pack('<H', len(t)) + t
l = socket.create_server(('127.0.0.1', 6742))
while True:
    c, _ = l.accept(); f = c.makefile('rb'); n, last = 0, 0; print('somebody is here', flush=True)
    while True:
        h = f.read(16)
        if len(h) < 16: print('gone after', n, 'pictures', flush=True); break
        dev, kind, size = struct.unpack_from('<III', h, 4); d = f.read(size); a = None
        if kind == 50: print('client', d, flush=True)
        if kind == 0: a = struct.pack('<I', 1)
        if kind == 1:
            m = s('Direct') + struct.pack('<9iH', *range(9), 0)
            a = struct.pack('<i', 5) + s('Check Board') + s('d') + s('1') + s('s') + s('l') + struct.pack('<Hi', 1, 0) + m + struct.pack('<H', 0) + struct.pack('<H', len(KEYS)) + b''.join(s(k) + struct.pack('<I', 0) for k in KEYS) + struct.pack('<H', len(KEYS)) + bytes(4 * len(KEYS)); a = struct.pack('<I', len(a) + 4) + a
        if a is not None: c.sendall(b'ORGB' + struct.pack('<III', dev, kind, len(a)) + a)
        if kind == 1050:
            n += 1
            if time.time() - last > 4: last = time.time(); print(' '.join(f'{k[5:]}=%02x%02x%02x' % tuple(d[6 + i * 4:9 + i * 4]) for i, k in enumerate(KEYS)), flush=True)
        if kind in (1100, 1101): print('mode', kind, flush=True)
