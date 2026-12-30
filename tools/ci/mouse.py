#!/usr/bin/env python3
"""Moves the real mouse pointer in the in-game check: the game says how far off it is and when to shoot."""
import os, subprocess, sys, time
f = f'{sys.argv[1]}/aim-mouse'
while not os.path.exists(f): time.sleep(.1)
print('here', os.environ.get('DISPLAY'), flush=True)
x = subprocess.Popen(['xdotool', '-'], stdin=subprocess.PIPE, text=True)
down, n, f = False, 0, open(f)
while True:
    l = f.readline()
    if not l.endswith('\n'): time.sleep(.002); continue
    a, b, s = l.split(); a, b = float(a) * .5, float(b) * .5
    if abs(a) >= .6 or abs(b) >= .6: x.stdin.write(f'mousemove_relative -- {round(a)} {round(b)}\n')
    if (s == '1') != down: down = not down; x.stdin.write(('mousedown' if down else 'mouseup') + ' 1\n')
    x.stdin.flush(); n += 1
    if n % 400 == 0: print(n, 'moves', flush=True)
