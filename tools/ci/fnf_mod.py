"""Writes a small made-up Psych Engine week mod: two songs with music, one week. Usage: fnf_mod.py <folder> <name>"""
import json, os, subprocess, sys
root, name = sys.argv[1:3]
def put(p, t):
    p = os.path.join(root, p); os.makedirs(os.path.dirname(p), exist_ok=True); open(p, "w").write(json.dumps(t))
songs = [name + "one", name + "two"]
put("TestMod/pack.json", {"name": "Test Mod " + name, "description": "made for the check"})
put("TestMod/weeks/week1.json", {"songs": [[s.capitalize(), "dad", [146, 113, 253]] for s in songs], "storyName": "The " + name + " week", "weekName": "Week " + name, "difficulties": "Easy, Hard"})
EVENTS = [[500, [["Change Character", "dad", "test-demon"], ["Set Cam Zoom", "1.1", "1"]]], [600, [["Show Overlay", "frame", "20"], ["Rain", "on", ""]]], [1500, [["Something Nobody Knows", "1", "2"]]]]
os.makedirs(f"{root}/TestMod/images", exist_ok=True)
subprocess.run(["convert", "-size", "640x360", "xc:none", "-fill", "none", "-stroke", "#ff2bd6", "-strokewidth", "26", "-draw", "rectangle 13,13 627,347", f"PNG32:{root}/TestMod/images/frame.png"], check=True)
for k, s in enumerate(songs):
    for d, every in (("easy", 4), ("hard", 2)):
        notes = [{"sectionNotes": [[(b * 16 + i) * 125, (i // every + b + k) % 4, 200 if i % 8 == 0 else 0] for i in range(0, 16, every)], "mustHitSection": b % 2 == 1, "sectionBeats": 4, "lengthInSteps": 16, "bpm": 120, "changeBPM": False} for b in range(18)]
        put(f"TestMod/data/{s}/{s}-{d}.json", {"song": {"song": s.capitalize(), "bpm": 120, "speed": 2, "needsVoices": False, "player1": "bf", "player2": "dad", "gfVersion": "gf", "notes": notes, "events": EVENTS if k == 0 else []}})
    os.makedirs(f"{root}/TestMod/songs/{s}", exist_ok=True)
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", "/tmp/beat.wav", f"{root}/TestMod/songs/{s}/Inst.ogg"], check=True)
