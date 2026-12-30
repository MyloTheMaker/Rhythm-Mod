#!/usr/bin/env python3
"""A made-up Wii Remote for the in-game check, on Linux's virtual HID bus. Answers like the real one (wiibrew.org/wiki/Wiimote)."""
import glob, os, struct, subprocess, sys, threading, time
RUN = sys.argv[1]
IN = {0x20: 6, 0x21: 21, 0x22: 4, 0x30: 2, 0x31: 5, 0x32: 10, 0x33: 17, 0x34: 21, 0x35: 21, 0x36: 21, 0x37: 21, 0x3d: 21, 0x3e: 21, 0x3f: 21}
OUT = {0x11: 1, 0x12: 2, 0x13: 1, 0x14: 1, 0x15: 1, 0x16: 21, 0x17: 6, 0x18: 21, 0x19: 1, 0x1a: 1}
rd = bytes([0x05, 0x01, 0x09, 0x05, 0xa1, 0x01, 0x15, 0x00, 0x26, 0xff, 0x00, 0x75, 0x08])
for i, n in OUT.items(): rd += bytes([0x85, i, 0x95, n, 0x06, 0x00, 0xff, 0x09, 0x01, 0x91, 0x00])
for i, n in IN.items(): rd += bytes([0x85, i, 0x95, n, 0x06, 0x00, 0xff, 0x09, 0x01, 0x81, 0x00])
rd += b'\xc0'
fd = os.open('/dev/uhid', os.O_RDWR); lock = threading.Lock()
def event(kind, data): 
    with lock: os.write(fd, struct.pack('<I', kind) + data)
event(11, b'Nintendo RVL-CNT-01'.ljust(128, b'\0') + b'made up'.ljust(64, b'\0') + b'00:19:1d:00:00:01'.ljust(64, b'\0') + struct.pack('<HHIIII', len(rd), 5, 0x57e, 0x306, 0x600, 0) + rd)
mode, b, ext, plain55, plain, data, acc = 0x30, 0, None, False, False, b'\xff' * 6, [128, 128, 154]
def report(r): event(12, struct.pack('<H', len(r)) + bytes(r))
def bb(): return [b & 255, b >> 8]
def status(): report([0x20, *bb(), 0x12 if ext else 0x10, 0, 0, 0xB4])
def state():
    if mode == 0x30: report([mode, *bb()]); return
    x = (data if plain else bytes([77, 3, 200, 9, 41, 66])) + bytes(15)
    if mode == 0x34: report([mode, *bb(), *x[:19]])
    else: report(([mode, *bb(), *acc, *x[:16]])[:IN[mode] + 1] if mode in IN else [0x30, *bb()])
def listen():
    global mode, plain, plain55
    while True:
        e = os.read(fd, 5000); k = struct.unpack_from('<I', e)[0]
        if k == 9: event(10, struct.pack('<IHH', struct.unpack_from('<I', e, 4)[0], 5, 0))
        if k == 13: event(14, struct.pack('<IH', struct.unpack_from('<I', e, 4)[0], 0))
        if k != 6: continue
        w = e[4:4 + struct.unpack_from('<H', e, 4 + 4096)[0]]; i = w[0]
        if i == 0x15: status()
        if i == 0x12: mode = w[2]; print('mode %02x' % mode, flush=True)
        if i == 0x16:
            good = ext is not None and w[1] & 4 and w[2] == 0xA4
            if good and w[4] == 0xF0: plain55 = w[6] == 0x55
            if good and w[4] == 0xFB: plain = plain55 and w[6] == 0
            report([0x22, *bb(), 0x16, 0 if good else 7])
        if i == 0x17:
            at, n = w[3] << 8 | w[4], w[5] << 8 | w[6]
            if w[1] & 4 and ext and w[2] == 0xA4: d = (bytes(0xFA) + (ext if plain else bytes([1, 2, 3, 4, 5, 6])))[at & 255:][:n]; report([0x21, *bb(), (max(1, len(d)) - 1) << 4, w[3], w[4], *d.ljust(16, b'\0')])
            elif w[1] & 4: report([0x21, *bb(), 0xF7, w[3], w[4], *bytes(16)])
            else: report([0x21, *bb(), (min(16, n) - 1) << 4, w[3], w[4], *bytes(16)])
threading.Thread(target=listen, daemon=True).start()
def always():
    while True:
        for p in glob.glob('/dev/hidraw*'): subprocess.run(['chmod', 'a+rw', p])
        time.sleep(1)
threading.Thread(target=always, daemon=True).start()
def steady():
    while True: state(); time.sleep(.01)
threading.Thread(target=steady, daemon=True).start()
K = dict(left=1, right=2, down=4, up=8, plus=16, two=0x100, one=0x200, B=0x400, A=0x800, minus=0x1000, home=0x8000)
def press(*k, hold=.12, rest=.13):
    global b
    b = sum(K[x] for x in k); time.sleep(hold); b = 0; time.sleep(rest)
def wait(f):
    for _ in range(9000):
        if os.path.exists(f'{RUN}/{f}'): print(f, flush=True); return
        time.sleep(.1)
def plug(i):
    global ext, plain, plain55, mode
    ext = i; plain = plain55 = False; mode = 0x30; status()
print('here', flush=True)
wait('wii-press')
press('two'); press('one'); press('up', 'A'); b = K['two'] | K['left']; time.sleep(1.2); b = 0
acc[0] = 255; time.sleep(.05); acc[0] = 128; time.sleep(.4)
data = bytes([128, 128, 0, 0, 0, 0xFF]); plug(bytes([0, 0, 0xA4, 0x20, 0, 0])); time.sleep(1); data = bytes([128, 128, 0, 0, 0, 0xFC]); time.sleep(.3); data = bytes([128, 128, 0, 0, 0, 0xFF]); time.sleep(.2); plug(None)
wait('wii-menu'); time.sleep(.5)
for _ in range(3): press('left')  # held sideways that's down
press('up'); press('down')
wait('wii-play')
for _ in range(9): press('one', hold=.1, rest=.1); press('two', hold=.1, rest=.1)
press('B')
time.sleep(1.2); data = bytes([32, 32, 15, 15, 0xFF, 0xFF]); plug(bytes([0, 0, 0xA4, 0x20, 1, 3])); time.sleep(.8)
for _ in range(9):
    for f in (0xEF, 0xBF, 0xF7, 0xDF): data = bytes([32, 32, 15, 15, 0xFF, f]); time.sleep(.09); data = bytes([32, 32, 15, 15, 0xFF, 0xFF]); time.sleep(.05)
print('done', flush=True); time.sleep(600)
