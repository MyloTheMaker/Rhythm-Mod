# Rhythm Mod

A rhythm game inside Minecraft 1.21.1 (Fabric): 24 instruments with their own moves, a stage camera, solo songs, battles and bands, and songs imported from almost anywhere.

Needs Fabric API. To play together, put it on the server and on every client. On a server without it you can still play alone. Works next to ChaosSuper, HeroVR and DeltaItems, and needs none of them.

## Playing

- Press **\\** (backslash), use an instrument, or use a **Rhythm Stage** block. Pick a song and press **Play**.
- Keys: **D F J K** or the arrow keys. Songs with 5 to 9 lanes use more keys; change them in Settings > Keys. Controllers work by themselves (arrows and face buttons, Options pauses).
- **Esc** pauses when you play alone. In a group, press it twice to leave.
- **Battle:** up to 4 against 4. With nobody on the other side, the Rhythm Bot plays.
- **Band:** up to 8 players, each with their own part and instrument.
- Others join from the message in chat, the **Join** button or `/rhythm join <number>`. `/rhythm watch <number>` is for the audience, who hear the song too. Players who don't have the song get it from the host.
- With a Rhythm Stage, the band stands behind the block and faces the way it faces.

If hits feel off, play a song and look at the results: the mod measures how early or late you were and can set the delay for you (Bluetooth headphones need this).

## Importing songs

Drop files, folders or zips onto the song menu, or put them into `config/rhythmmod/import` and open the menu.

| From | Files |
|---|---|
| Friday Night Funkin' | Charts from Psych, Kade and other engines (`.json`), base game `.fnfc` and `-chart.json`, Codename Engine, whole mod folders. Instrumental and voices are found by themselves; a voice goes quiet when its singer misses |
| Deltarune | Chart editor files (`music_timing_*.txt`), Enhanced Rhythm Songs, Lightners Live NEO (`.neo`). Kris, Susie and Ralsei are the three parts, lyrics included |
| MIDI | `.mid`, `.midi`, `.kar`: every channel becomes a part of the band |
| Minecraft | Note Block Studio `.nbs` |
| osu! | `.osz`, `.osu`, all modes |
| Others | StepMania/Etterna `.sm` `.ssc`, Clone Hero/YARG `notes.chart` `notes.mid`, Quaver `.qp` `.qua`, Malody `.mcz` `.mc`, Beat Saber zips |
| Just audio | `.mp3` `.ogg` `.wav` `.flac` `.opus`: the mod finds the beat and writes lead, drums and bass in four difficulties. Anything else (`.m4a`, videos...) needs [ffmpeg](https://ffmpeg.org) installed or placed in `config/rhythmmod` |

Charts need their music beside them. Right-click a song twice to remove it.

## LED hat

Settings > **LED hat** > On, then **Connect the hat**. A page opens in your browser; press Connect there and keep it open. It needs a computer with Bluetooth, and Chrome or Edge. Off by default, and only this computer can reach the page.

## Your own animations

Put a Blockbench (Bedrock) animation file at `config/rhythmmod/animations/<instrument>.animation.json`. Clips it has replace the mod's: `idle` (one second = one beat), `left`, `down`, `up`, `right` (and `left_b`... for every other hit), `miss`, `win`, `lose`. Bones: `root`, `body`, `head`, `right_arm`, `left_arm`, `right_leg`, `left_leg`, `instrument`. Start from the files in `src/main/resources/assets/rhythmmod/animations`.

## Working on it

- `tools/make_assets.py` makes the instruments, poses and textures; `tools/preview.py` draws them without the game.
- `./gradlew songTests` checks the importers, chart maker, synth and scoring.
- Actions > client-check plays the mod in the real game and takes pictures: `solo` next to ChaosSuper and HeroVR, `duo` with two players.

Uses JLayer (LGPL), jFLAC (Apache/BSD) and Concentus (BSD), packed inside unchanged. The hat's Bluetooth protocol comes from BryanGEP/casco-led (MIT) and Liberated Bread (Apache 2.0).
