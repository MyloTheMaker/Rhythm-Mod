"""Writes a small made-up level for A Dance of Fire and Ice that uses most kinds of effects. Usage: adofai_level.py <folder>"""
import json, os, subprocess, sys
root = sys.argv[1]; os.makedirs(root + '/art', exist_ok=True)
def im(*a): subprocess.run(['convert', *a], check=True)
im('-size', '1280x720', 'gradient:#1b0f3a-#a0306a', '-quality', '90', root + '/bg.jpg')
im('-size', '200x200', 'xc:none', '-fill', 'white', '-draw', 'polygon 100,5 125,75 195,75 140,118 160,190 100,148 40,190 60,118 5,75 75,75', 'PNG32:' + root + '/art/Star.png')
im('-size', '300x300', 'xc:none', '-fill', 'none', '-stroke', 'white', '-strokewidth', '14', '-draw', 'circle 150,150 150,12', 'PNG32:' + root + '/art/ring.png')
subprocess.run(['ffmpeg', '-loglevel', 'error', '-y', '-i', '/tmp/beat.wav', root + '/song.ogg'], check=True)
ang = [0] * 8 + [0, 90, 0, 90, 0, 90, 0, 90] + [0] * 6 + [45, 90, 45, 0, 315, 270, 315, 0] + [0, 60, 999, 0, 60, 999, 0] + [0] * 8 + [90, 180, 90, 0] * 4 + [0] * 14
acts = []
def ev(floor, type, **k): acts.append(dict(floor=floor, eventType=type, **k))
T = lambda n: [n, 'ThisTile']
for f in (9, 11, 13, 15): ev(f, 'Twirl')
for f in (39, 41, 43, 45): ev(f, 'Twirl')
ev(4, 'MoveCamera', duration=4, relativeTo='Player', position=[0, 0], rotation=0, zoom=170, angleOffset=0, ease='InOutSine')
ev(8, 'ColorTrack', trackColorType='Rainbow', trackColor='ffffff', secondaryTrackColor='000000', trackColorAnimDuration=2, trackColorPulse='Forward', trackPulseLength=10, trackStyle='Neon')
ev(8, 'MoveDecorations', duration=4, tag='star', positionOffset=[2, 1], rotationOffset=360, scale=[160, 160], angleOffset=0, ease='OutBack')
ev(12, 'SetFilter', filter='VHS', enabled='Enabled', intensity=70, disableOthers='Disabled', duration=0, angleOffset=0)
ev(12, 'Bloom', enabled='Enabled', threshold=40, intensity=70, color='ffffff', angleOffset=0)
ev(16, 'MoveCamera', duration=2, rotation=20, zoom=130, angleOffset=0, ease='OutCubic')
ev(16, 'MoveTrack', startTile=T(2), endTile=T(6), gapLength=0, duration=2, positionOffset=[0, 1.5], rotationOffset=45, scale=[70, 70], opacity=100, angleOffset=0, ease='OutElastic')
ev(19, 'MoveTrack', startTile=T(-1), endTile=T(3), gapLength=0, duration=1, positionOffset=[0, 0], rotationOffset=0, scale=[100, 100], angleOffset=0, ease='OutQuad')
ev(22, 'ColorTrack', trackColorType='Glow', trackColor='21e6ff', secondaryTrackColor='ff2b6a', trackColorAnimDuration=1, trackColorPulse='None', trackPulseLength=10, trackStyle='Standard')
ev(22, 'SetFilter', filter='VHS', enabled='Disabled', intensity=0, disableOthers='Enabled', duration=0, angleOffset=0)
ev(22, 'Flash', duration=2, plane='Background', startColor='ffffff', startOpacity=100, endColor='ffffff', endOpacity=0, angleOffset=0, ease='Linear')
ev(22, 'CustomBackground', color='06121f', bgImage='', imageColor='ffffff', parallax=[100, 100], bgDisplayMode='FitToScreen', lockRot='Disabled', loopBG='Disabled', unscaledSize=100, angleOffset=0)
ev(24, 'SetFilter', filter='Aberration', enabled='Enabled', intensity=100, disableOthers='Disabled', duration=0, angleOffset=0)
ev(24, 'SetFilter', filter='Fisheye', enabled='Enabled', intensity=60, disableOthers='Disabled', duration=2, angleOffset=0, ease='Linear')
ev(30, 'ShakeScreen', duration=2, strength=100, intensity=100, fadeOut='Enabled', angleOffset=0)
ev(31, 'SetFilter', filter='Fisheye', enabled='Disabled', intensity=0, disableOthers='Enabled', duration=0, angleOffset=0)
ev(31, 'SetSpeed', speedType='Multiplier', beatsPerMinute=100, bpmMultiplier=1.0)
ev(37, 'SetFilter', filter='Neon', enabled='Enabled', intensity=100, disableOthers='Enabled', duration=0, angleOffset=0)
ev(37, 'MoveCamera', duration=1, relativeTo='Tile', position=[3, 1], rotation=0, zoom=220, angleOffset=0, ease='OutSine')
ev(46, 'SetFilter', filter='Neon', enabled='Disabled', intensity=0, disableOthers='Enabled', duration=0, angleOffset=0)
ev(46, 'SetFilter', filter='Rain', enabled='Enabled', intensity=100, disableOthers='Disabled', duration=0, angleOffset=0)
ev(46, 'MoveCamera', duration=2, relativeTo='Player', position=[0, 0], rotation=-10, zoom=120, angleOffset=0, ease='InOutSine')
ev(50, 'Hold', duration=1, distanceMultiplier=0, landingAnimation='Disabled')
ev(56, 'SetFilter', filter='Grayscale', enabled='Enabled', intensity=100, disableOthers='Enabled', duration=2, angleOffset=0, ease='Linear')
dec = [dict(floor=6, eventType='AddDecoration', decorationImage='art/Star.png', position=[1, 2], relativeTo='Tile', pivotOffset=[0, 0], rotation=0, scale=[100, 100], tile=[1, 1], color='ffd34a', opacity=100, depth=5, parallax=[0, 0], tag='star', imageSmoothing='Enabled'),
       dict(floor=0, eventType='AddDecoration', decorationImage='art/ring.png', position=[0, 0], relativeTo='Global', rotation=0, scale=[300, 300], tile=[1, 1], color='ffffff', opacity=25, depth=20, parallax=[100, 100], tag='ring', imageSmoothing='Enabled'),
       dict(floor=0, eventType='AddDecoration', decorationImage='art/ring.png', position=[-3.6, 2.2], relativeTo='Camera', rotation=0, scale=[40, 40], tile=[1, 1], color='21e6ff', opacity=90, depth=-9, parallax=[0, 0], tag='hud', imageSmoothing='Enabled'),
       dict(floor=3, eventType='AddText', decText='made for\nthe check', font='Default', position=[1, -1.6], relativeTo='Tile', rotation=8, scale=[100, 100], color='ffffff', opacity=100, depth=-1, parallax=[0, 0], tag='words')]
for i in range(6): dec.append(dict(floor=24 + i * 2, eventType='AddDecoration', decorationImage='art/Star.png', position=[0, 2.4 if i % 2 else -2.4], relativeTo='Tile', rotation=i * 20, scale=[60, 60], tile=[1, 1], color='ff2b6a', opacity=80, depth=3, parallax=[0, 0], tag='s%d' % i, imageSmoothing='Enabled'))
level = json.dumps(dict(angleData=ang, settings=dict(version=13, artist='Check', song='Level Check', author='The check', songFilename='song.ogg', bpm=120, volume=100, offset=1000, pitch=100, trackColorType='Stripes', trackColor='debb7b', secondaryTrackColor='b08a4a', trackColorAnimDuration=2, trackColorPulse='None', trackPulseLength=10, trackStyle='Standard', trackAnimation='Grow', beatsAhead=6, trackDisappearAnimation='Fade', beatsBehind=6, backgroundColor='101121', bgImage='bg.jpg', bgImageColor='ffffff', parallax=[100, 100], bgDisplayMode='FitToScreen', relativeTo='Player', position=[0, 0], rotation=0, zoom=130), actions=acts, decorations=dec), indent=1)
# real levels are never clean: commas too many, commas missing, tabs and line breaks inside texts
level = level.replace('"settings": {', '"settings": {\n "requiredMods": [],,').replace('],\n "decorations"', ']\n "decorations"').replace('made for\\nthe check', 'made for\nthe check').replace('\n}', ',\n}')
assert ',,' in level and ']\n "decorations"' in level
open(root + '/main.adofai', 'w', encoding='utf-8-sig').write(level)
