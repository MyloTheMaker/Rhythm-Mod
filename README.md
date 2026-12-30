# Encore Edition

*A rhythm mod for Minecraft*

A rhythm game inside Minecraft 1.21.1 (Fabric): 50 instruments with their own moves, a stage camera, solo songs, battles and bands, and songs imported from almost anywhere, with the special notes and effects of the mods they come from.

Needs Fabric API. To play together, put it on the server and on every client. On a server without it you can still play alone. Made to sit next to ChaosSuper, HeroVR and DeltaItems, and needs none of them.

## Playing

New to rhythm games? Press **Help** in the menu and play the tutorial. It shows the keys one at a time and repeats a step that goes wrong.

- Press **\\** (backslash), use an instrument, or use a **Rhythm Stage** block. The menu has **Weeks**, **Freeplay** and everything else.
- Keys: **D F J K** or the arrow keys. Songs with 5 to 9 lanes (Clone Hero has 5) use more keys, and a star for the one in the middle, on the **space bar**; change them in Settings > Keys. Controllers: see below.
- **Esc** pauses when you play alone. In a group, press it twice to leave.
- **Battle:** up to 4 against 4. With nobody on the other side, the Rhythm Bot plays.
- **Band:** up to 8 players, each with their own part and instrument.
- Others join from the message in chat, the **Join** button or `/rhythm join <number>`. `/rhythm watch <number>` is for the audience, who hear the song too. Players who don't have the song get it from the host.
- With a Rhythm Stage, the band stands behind the block and faces the way it faces.

- **Main menu:** you and the band, playing the theme song. Every button has somebody of its own. Weeks and Freeplay work right from there: they open a small world with a stage. Other mods' buttons are still in the normal menu, one click away (**Normal menu**), and **Settings > Main menu** turns ours off.
- **Weeks:** a few songs in a row without stopping, with one score for all of them. Everybody plays the instrument the song asks for, and your best is kept for each difficulty. Four weeks come with the mod, and the weeks of FNF mods you import show up by themselves.
  - **Week 1: Soundcheck** (Warm Up, Backstage, Spotlight) introduces the special notes one at a time, then puts on a show.
  - **Week 2: System Failure** (Loose Wires, Channel Surfing, Glitch in the System) has mines, a song that keeps switching to another kind of rhythm game, and a finale with everything at once.
  - **Week 3: Lights Out** (Power Cut, Follow Me, Daybreak): the light runs on your playing, and one song has to be played back from memory. Easy and normal leave a trace of the notes to go by.
  - **Week 4: Out of Orbit** (Small Steps, Turn Around, Out of Orbit): levels like in A Dance of Fire and Ice. One button, a road that bends and speeds up, and three planets at the end.
  - **Week 5: Last Train** (Mind the Gap, Tunnel Vision, End of the Line): a rail shooter. Aim, and shoot the lamps on the beat.
  - **Week 6: Last Quarter** (Winner Stays On, Love All, One More Ledge): three old arcade machines, a fight, a tennis match and a climb.
- **Charter:** **Edit** in Freeplay changes any song's notes or starts an empty level. Click notes in, or listen and tap along; add events, try it from anywhere, save it, share it as one file. Give songs the same week name and they become a week. The song Blank Page is half empty so you can practice.
- **Tracks:** **Track** in the charter turns the notes into a road like in A Dance of Fire and Ice, which you then change tile by tile or tap anew, with cameras, filters, flashes, colours, text and pictures.
- **Story:** people can talk before and after each song of a week. The built-in weeks have a story, FNF mods bring theirs along (portraits too), and **Story...** in the Weeks menu lets you write your own or change what's there. It's just text:
  ```
  Vee: Is this thing on?
  You [happy]: Loud and clear!
  A line without a name is the narrator.
  == after the song ==
  Vee: Not bad.
  @face Vee = vee.png
  ```
  "You" is whoever plays, and `{you}` is their name. A mood in brackets can have its own portrait: `@face Vee [angry] = vee_angry.png`. Portraits are PNG files in the song's folder (**Folder** opens it). Whoever has none gets a body. The text is kept as `dialogue.txt` beside the song, and it goes along when you pass the song's folder on.
- **Freeplay:** every song by itself, with any style, twist and instrument. It remembers your best score for each one. **Play from here on** still plays the rest of a pack in a row.

- **Botplay:** the mod plays the song for you, to watch it or learn it. Settings > **Botplay**, or press **B** while a song is paused. Only when you play alone.

- **Double notes:** with Settings > **Double notes** on **Either key**, one key is enough when notes come at the same time. One of them looks normal, the others are only an outline.

If hits feel off, play a song and look at the results: the mod measures how early or late you were and can set the delay for you (Bluetooth headphones need this).

- **Preview:** a song plays a bit of itself when you click it. The **Preview** button shows it playing in your style, with a bar to jump around in it.

## Controllers

Plug one in or connect it, before or during the game. No other mod is needed.

- **Playing:** D-pad or left stick on the left, the four buttons on the right, shoulders for the star. A trigger starts Overdrive and Start pauses.
- **Menus** of this mod: D-pad jumps from button to button, the left stick moves the pointer, A picks, B goes back, Y plays the song, LB and RB scroll. If you have Controlify, Controllable or MidnightControls, the menus are left to them.
- **Settings > Keys and controllers** sets the buttons for 4 to 9 lanes and shows what the controller sends, so arcade sticks, dance mats and drums that the computer doesn't know can be set up too. **Strum** is for guitars: hold the notes and play them with the strum bar.

### Wii Remotes

Windows asks for a PIN that nobody can type: it's the computer's own Bluetooth address, as raw bytes. The mod sends it for you.

1. **Settings > Keys and controllers > Wii Remote > Connect one...**, and press **Connect**.
2. Take off the battery cover and press the small red **SYNC** button. The four lights blink while it looks.
3. That's it. Next time, any button on the remote connects it again. If one was paired before and won't come back, press **Forget them all** and start over.

Hold it sideways (D-pad left, 1 and 2 right) or upright, or plug in a **Nunchuk**, **Classic Controller**, **Guitar Hero guitar or drums**, or **Taiko drum**. Each has its own lanes, which you can change. Up to four remotes work at once, and the **Wii U Pro Controller** connects the same way. With nothing plugged in, songs are changed to **two buttons**, so 1 and 2 are all you need (A and B upright); that can be switched off on the connect screen. Two quick shakes start Overdrive. In the **Rail Shooter** style you point it at the lamps: that needs MotionPlus (built into newer remotes, a plug-on for older ones), and without it you tilt the remote instead (on Linux the system's own Wii driver keeps the MotionPlus asleep, so it's tilting there too). B or A shoots, the D-pad puts the aim back in the middle. Linux works too if your user may read the remote (a udev rule for `hidraw`, vendor `057e`); Macs can't pair Wii Remotes any more. Don't use Dolphin at the same time.

## Special notes and song events

Songs can have more than plain notes. They come from the mods and games you import, from the built-in song **Glitch in the System**, and from twists.

| Note | |
|---|---|
| Mine, death | Don't press these. A mine costs energy, a death note nearly all of it |
| Must-hit (yellow triangle) | Missing it hurts much more |
| Heal, gold | Gives energy; gives points and Overdrive |
| Boomerang | Nearly arrives, goes back, and comes again |
| Ghost | Disappears on the way |
| Lane change | Starts in the lane next door |

Events can change who is singing on a track (with a name and an aura), play poses, change the note speed, zoom, shake, tilt, spin or flip the notes, swap the sides, fade, flash, show text and pictures, and put things over the screen: rain, snow, static, glitches, fire, blood, letterbox and more.

**Settings > Song effects** turns them down (**Calm** leaves out everything that flashes or shakes) or off. Flashes are never faster than about three a second.

## Twists

Freeplay > **Twists**, any number at once: Mirror, Shuffle, Minefield, Special notes, Backwards (music included), Surprise show, Hidden, Sudden, Wobble, Upside down, Lights out. The ones that change the notes only work when you play alone.

## Game styles

Freeplay > **Game style** (also in Settings) plays any song as a different kind of rhythm game, with a preview of each:

| Style | Like |
|---|---|
| Arrows | Friday Night Funkin' |
| Main Stage | Fortnite Festival |
| Rock Neck | Guitar Hero, Clone Hero |
| Dance Pad | DDR, StepMania: arrows coloured by the beat |
| Circles | osu! |
| Festival Drum | Taiko: inside and outside keys |
| Ring | maimai |
| Block Slicer | Beat Saber |
| Targets | Project DIVA |
| Runner | Muse Dash: ground and air keys |
| Key Machine | beatmania, DJMAX |
| Piano Tiles | Piano Tiles |
| Sheet Music | reading notes off a stave |
| Orbit | A Dance of Fire and Ice: the path is made from the song's rhythm, and one key is enough |
| Live Band | Lightners Live (Deltarune): two buttons, with your bandmates beside you |
| Rail Shooter | Rez, House of the Dead: ride along, aim, and shoot the lamps on the beat |
| Showdown | old fighting games: stop every hit, hit back, and win by K.O. |
| Rally | tennis: run to where the ball comes down and send it back |
| Climb | jump from ledge to ledge, from the ground to the stars |

The notes and keys are the same in all of them, so everybody in a group can pick their own. In Festival Drum and Runner any key of the right kind works, and in Orbit any key at all, except in battles.

**Overdrive:** good hits fill a meter. From half full, press **Shift** (or a trigger on a controller) and everything counts double until it runs out.

## Your own poses

Freeplay > **Poses**. Pick an instrument and a style (Classic, Big, Chill, Rock, Dance, Cute, Robot), then change any pose: left, down, up, right, the star in the middle, between notes, missed, won, lost. Move the whole body, chest, head, arms, legs or instrument with the sliders, copy a pose to the other side, and press **Try it out**. Other players see your poses. They are kept in `config/rhythmmod/poses.json`.

### Animating them

**Poses > Animate it** makes a pose move your own way. Click on the line at the bottom, pick a body part and move the sliders: that moment is kept as a diamond, and the body moves from one to the next. Drag diamonds to change when they happen (up to 16 for each pose).

- **Ideas** gives you ready-made moves to change: spin, jump, headbang, kick, wave, bow
- **Next** is how it gets to the next moment: smooth, straight, all at once, or with a bounce
- **Base** starts from the mod's own move, or from standing still
- **Hold here** is where the animation waits during a long note
- **Share** copies the animation as text; **Load** pastes one

## Finding songs in the game

Freeplay > **Find songs** searches and downloads without leaving the game:

- **FNF** mods from GameBanana
- **osu!** maps from the public mirrors osu.direct and Mino
- **ADOFAI** (A Dance of Fire and Ice) levels from The Universal Forum, about 17,000 of them, with their original look
- **Clone Hero** charts from Chorus Encore, **Beat Saber** maps from BeatSaver, **Trombone** Champ charts from TootTally
- **MIDI** files from BitMidi, **Folk tunes** from The Session
- **Free music** (Creative Commons) from Openverse, **Classical** from Wikimedia Commons, **Netlabels** albums from the Internet Archive: the mod makes the charts

**More sites** has links to Note Block World, StepMania Online, Etterna, Quaver, BMS Search and others. Most of those need an account, so they open in your web browser; drop what you download onto the song menu. The mod only contacts a site when you open its tab.

## Importing songs

Drop files, folders or archives onto the song menu, or put them into `config/rhythmmod/import` and open the menu. Archives can be `.zip`, `.7z`, `.rar` or `.tar` (also `.gz`, `.bz2`, `.xz`), with more archives inside. A whole FNF mod with all its weeks is fine as one file.

| From | Files |
|---|---|
| Friday Night Funkin' | Charts from Psych, Kade and other engines (`.json`), base game `.fnfc` and `-chart.json`, Codename Engine, whole mod folders. Instrumental and voices are found by themselves; a voice goes quiet when its singer misses |
| Deltarune | Chart editor files (`music_timing_*.txt`), Enhanced Rhythm Songs, Lightners Live NEO (`.neo`). Kris, Susie and Ralsei are the three parts, lyrics included |
| MIDI | `.mid`, `.midi`, `.kar`: every channel becomes a part of the band |
| Minecraft | Note Block Studio `.nbs` |
| osu! | `.osz`, `.osu`, all modes |
| BMS family | `.bms` `.bme` `.bml` `.pms` `.bmson`, DTXMania `.dtx` `.gda`, with their sound clips mixed together |
| Arcade | maimai (simai `maidata.txt`, `.ma2`), Chunithm `.c2s`, O2Jam `.ojn` with `.ojm`, Dynamix `.xml`, Deemo `.json`, Taiko `.tja`, Dance With Intensity `.dwi`, Pump It Up `.ucs`, K-Shoot Mania `.ksh` `.kson`, Arcaea `.aff`, Chunithm `.sus`, A Dance of Fire and Ice `.adofai`, Phigros and Re:PhiEdit `.json`, Trombone Champ `.tmb`, Sound Space `.txt`, Rhythia `.sspm` |
| Phones and VR | Cytoid `.cytoidlevel`, BanG Dream (Bestdori `.json`), Project Sekai `.usc`, Synth Riders `.synth`, Audica `.audica`, Muse Dash `.mdm` |
| Tracker music | `.mod` `.xm` `.s3m` `.it`, played with their own samples |
| Written music | MusicXML `.musicxml` `.mxl`, ABC `.abc`, LMMS `.mmp` `.mmpz`, BeepBox `.json`, Guitar Pro 7/8 `.gp`, MuseScore `.mscz` `.mscx`, ringtones `.rtttl` |
| Singing synths | UTAU `.ust`, OpenUtau `.ustx`, Synthesizer V `.svp`, VOCALOID `.vsqx` `.vpr` |
| Karaoke | UltraStar `.txt`, and `.lrc` lyrics beside an audio file |
| Others | Rocksmith arrangements `.xml`, StepMania/Etterna `.sm` `.ssc`, Clone Hero/YARG `notes.chart` `notes.mid` `.sng`, Quaver `.qp` `.qua`, Malody `.mcz` `.mc`, Beat Saber zips |
| Just audio | `.mp3` `.ogg` `.wav` `.flac` `.opus`: the mod finds the beat and writes lead, drums and bass in four difficulties. Anything else (`.m4a`, videos...) needs [ffmpeg](https://ffmpeg.org) installed or placed in `config/rhythmmod` |

Charts need their music beside them. Right-click a song (or a whole pack) twice to remove it. ### What comes over from FNF mods

The mod reads what a song does and does it its own way. Nothing from a mod is ever run.

- Events from Psych, the base game and Codename Engine, `events.json`, and custom events by what their name or script says
- Custom note types, by what their script sets (`ignoreNote`, `hitCausesMiss`, `missHealth`...) or their name
- Lua and Haxe scripts, when they do something at a step or beat: flashes, shakes, fades, zooms, tweens, character changes, texts, and pictures put on the HUD
- One track with several singers (`GF Sing`, `gfSection`, `Change Character`)

After an import it says what it understood and what it didn't. Cutscenes, videos, shaders, modcharts that move single arrows, and mechanics written in code are not played. Mines from StepMania, bombs from Beat Saber, star power from Clone Hero, kiai from osu! and Taiko's Go-Go time come over too.

Songs you imported before 1.0 need importing again to get all this.

### Levels from A Dance of Fire and Ice

These look the way they do in the original game, on the whole screen: their own path, tile colours and styles, moving tiles, camera, backgrounds, decorations, texts, flashes, shaking, bloom and filters (VHS, glitch, neon, fisheye, aberration, rain and about 30 more). The difficulty **original** has every tile, and any key works; easy, normal and hard have fewer.

Settings > **ADOFAI levels** can also show them over your own stage, or play them like any other song in the style you picked. **Song effects** on Calm leaves out the filters that flash.

Not shown: background videos, and the parts only the game itself can do (particles, 3 planets on screen, free roam areas). The looks stay on your computer: in a group, others get the notes and the music, and need to import the level themselves to see it. Levels you imported before 1.1 need importing again.

## Experimental

Things that haven't been tried on enough real hardware yet are in Settings > **Experimental**, and in the code in `client/experimental`. All of it is off until you turn it on.

### LED hat

**Keyboard lights** puts the song on an RGB keyboard. Your keys brighten as notes come, hits ripple outwards, the number row shows how you're doing and the F keys show Overdrive. It finds Razer keyboards through Synapse, Logitech G keyboards through G HUB, and any other brand through [OpenRGB](https://openrgb.org) with its SDK server started. When you leave the mod's screens, the keyboard gets its own lights back.

Settings > Experimental > **LED hat** > On, then **Connect the hat**. A page opens in your browser; press Connect there and keep it open. It needs a computer with Bluetooth, and Chrome or Edge. Off by default, and only this computer can reach the page.

## Your own animations

Put a Blockbench (Bedrock) animation file at `config/rhythmmod/animations/<instrument>.animation.json`. Clips it has replace the mod's: `idle` (one second = one beat), `left`, `down`, `up`, `right`, `middle` (and `left_b`... for every other hit), `miss`, `win`, `lose`. Bones: `root`, `body`, `head`, `right_arm`, `left_arm`, `right_leg`, `left_leg`, `instrument`. Start from the files in `src/main/resources/assets/rhythmmod/animations`.

## Working on it

- `tools/make_assets.py` makes the instruments, poses and textures; `tools/preview.py` draws them without the game.
- `./gradlew songTests` checks the importers, chart maker, synth and scoring.
- Actions > client-check plays the mod in the real game and takes pictures: `solo` next to ChaosSuper and HeroVR, `duo` with two players.

Uses JLayer (LGPL), jFLAC (Apache/BSD) and Concentus (BSD), junrar (UnRar licence, for opening rar files only) and XZ for Java (0BSD), packed inside unchanged. The hat's Bluetooth protocol comes from BryanGEP/casco-led (MIT) and Liberated Bread (Apache 2.0).

---
NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.
