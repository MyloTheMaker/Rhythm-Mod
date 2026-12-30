package dev.rhythmmod.client;

import java.util.function.Function;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** How everything works, a page at a time. The first page starts the practice song. */
public class GuideScreen extends Screen {
    private record Page(String name, String text, String button, Function<GuideScreen, Screen> to) {}
    private static final Page[] PAGES = {
        new Page("Start here", "Welcome to Encore Edition!\n\nNever played a rhythm game? The tutorial is a short song that shows you the keys one at a time. If a step goes wrong, it does it again with you. It takes about two minutes.\n\nThe other pages explain the rest. You can come back here any time with the Help button.", "Play the tutorial", null),
        new Page("Weeks", "The menu opens with the backslash key, by using an instrument, or with a Rhythm Stage block.\n\nA week is a few songs in a row, with one score for all of them. Four come with the mod: Soundcheck shows you the special notes, System Failure throws everything at you, in Lights Out you play to keep the light on, and Out of Orbit is a road for two small planets.\n\nWeeks from FNF mods you import show up there too. If the mod has a story, people talk between the songs. Press Story... to write your own.", "Open the weeks", s -> new WeekScreen(null)),
        new Page("Freeplay", "Freeplay has every song. Click one, pick a difficulty and an instrument, and press Play. Slow a song down with Song speed to practice, or press Preview to watch it first.\n\nSome songs have more than four lanes. The star is the one in the middle (the space bar).\n\nSongs that came together are in a group: click its name to open it. Your best score is next to the song.", "Open Freeplay", s -> new SongScreen(null, false)),
        new Page("Game styles", "The same song can be a different rhythm game. There are " + Styles.Style.values().length + " styles: a neon road like Fortnite Festival, a guitar neck, a dance pad, circles, a drum, a ring, blocks to slice, slimes to bonk, piano tiles, two dancing planets and more.\n\nThe keys stay the same. In Festival Drum and Runner any key of the right kind works, and in Orbit any key at all, unless it's a battle.\n\nLive Band and the Two buttons twist need just left and right.\n\nOverdrive works in all of them: good hits fill it up. When it's half full, press Shift (or a trigger) and everything counts double for a while.", "See the styles", StyleScreen::new),
        new Page("Special notes", "Some songs have notes that do something else. Round ones with spikes are mines: don't press them! A yellow triangle hurts a lot when you miss it. Green heals, gold gives points and Overdrive. Others turn round, disappear, or change lanes on the way.\n\nSongs can also change singers, flip the notes, or put rain and static on the screen. If that's too much, or flashing lights are a problem for you, set Song effects to Calm or Off in the settings.\n\nTwists add mines, special notes and more to any song.", "Open the twists", TwistScreen::new),
        new Page("Controllers", "Plug one in and play: D-pad or stick on the left, the four buttons on the right, shoulders for the star. A trigger starts Overdrive, Start pauses.\n\nIn this mod's menus the D-pad jumps between buttons and the stick moves the pointer. A picks, B goes back, Y plays the song, LB and RB scroll.\n\nYou can choose your own buttons, and set up arcade sticks, dance mats and guitars.", "Set the buttons", KeysScreen::new),
        new Page("Rail Shooter", "You sit on the front of a train, and there are lamps along the line. Point at one, and shoot when its ring closes.\n\nWith a mouse: click, or press any of your keys. With a Wii Remote: point it at the screen and press B or A. The D-pad puts the aim back in the middle. With a controller: aim with a stick, shoot with the triggers.\n\nLong ones move. Keep the button down and stay on them. Spiky ones aren't lamps, leave them alone.\n\nWeek 5 is made for it, but every song works: pick Rail Shooter under Game style.", "Game styles", StyleScreen::new),
        new Page("Wii Remotes", "Press Connect, take the battery cover off the remote and press the small red SYNC button. You don't need a PIN, the mod takes care of that. Next time, any button on the remote connects it again.\n\nWith nothing plugged in, every song only needs two buttons: 1 and 2, or A and B when you hold it upright. For more lanes, plug in a Nunchuk, a Classic Controller, a Guitar Hero guitar or drums, or a Taiko drum. Every one of them has its own buttons, and you can change them.\n\nShake it twice for Overdrive. The song Little Red Button is made for trying it out.", "Connect one", WiiScreen::new),
        new Page("Get more songs", "Find songs searches eleven sites and downloads right into the game: FNF mods, osu! maps, A Dance of Fire and Ice levels, Clone Hero, Beat Saber, Trombone Champ, MIDI files, folk tunes, free music, classical and netlabels.\n\nPlain music works too. The mod listens to it and makes the notes.", "Find songs", BrowseScreen::new),
        new Page("Use your own files", "Drop files, folders, zips, 7z or rar onto the song menu. Whole FNF mods go in as one file.\n\nMore than 60 kinds of files work: charts from other rhythm games, sheet music, tracker modules, singing synths and any audio.\n\nA chart needs its music beside it. Right-click a song twice to remove it.", "Open the import folder", s -> { net.minecraft.Util.getPlatform().openFile(Library.inbox().toFile()); return s; }),
        new Page("Make charts", "Pick a song in Freeplay and press Edit. For music of your own, drop the file onto the song menu first: you get a chart to start from, or press New for an empty one.\n\nTime runs downwards. Click to put a note, drag it down to make it long, click it again to take it away. Press Listen and tap your keys to write notes as you go. Try it plays from where you are.\n\nEvents (flashes, spins, rain, new singers) go in the column on the right. Songs with the same week name end up as a week. Share makes one file for a friend.\n\nThe song Blank Page is there to practice on: half of it has no notes yet.", "Open Freeplay", s -> new SongScreen(null, false)),
        new Page("Make tracks", "Press Track in the chart editor and the notes become a road, like in A Dance of Fire and Ice.\n\nHow far the road turns is how long a tile lasts: straight on is one beat, a left turn is half a beat. The buttons 1, 3/4, 1/2 and 1/4 put down the next tile, or use the keys around S for a direction.\n\nTap it plays the music and lays a tile whenever you press a key. Then pick a tile and give it something: a camera, a filter, colours, text, pictures.\n\nF1 shows all the keys.", null, null),
        new Page("Play together", "Battle: up to 4 against 4. With nobody on the other side, the Rhythm Bot plays.\n\nBand: up to 8 players, everyone with their own part and instrument.\n\nFriends join from the message in chat or the Join button. Whoever doesn't have the song gets it from you. The server needs the mod too.", null, null),
        new Page("Pose", "Poses lets you pick a style, then change how you look in every pose: left, down, up, right, between notes, missed, won and lost.\n\nPick a body part and move the sliders. Other players see your poses.", "Open the poses", PoseScreen::new),
        new Page("Animate", "Animate makes a pose move your own way.\n\n1. Click somewhere on the line at the bottom.\n2. Pick a body part and move the sliders. A diamond appears: that moment is kept.\n3. Click further along and do it again.\n4. Press Play.\n\nIdeas gives you ready-made moves to change. Share copies your animation as text for a friend.", "Start animating", s -> new AnimScreen(s, Config.now.instrument, 1)),
        new Page("If hits feel off", "Headphones without a wire play sound late, so good hits look bad. Play a song, and the results tell you how early or late you were and can set the delay for you.\n\nIn Settings you can also change the keys, how fast and which way the notes go, how they look and the camera.", "Open the settings", SettingsScreen::new)};
    private final Screen from;
    private int page;
    GuideScreen(Screen from, int page) { super(Component.literal("Help")); this.from = from; this.page = page; }

    @Override protected void init() {
        int w = Math.min(130, width / 3), y = 30, h = Math.min(22, (height - 64) / PAGES.length);
        for (int i = 0; i < PAGES.length; i++) { int k = i; addRenderableWidget(new Ui.Flat(8, y + i * h, w, h - 3, PAGES[i].name, () -> { page = k; rebuildWidgets(); }).accent(i == 0 ? Highway.LIME : Highway.CYAN).on(page == i)); }
        Page p = PAGES[page];
        int x = w + 20, r = width - x - 8;
        if (p.button != null) addRenderableWidget(new Ui.Flat(x, height - 54, Math.min(200, r), 20, p.button, () -> { if (p.to == null) Tutorial.start(); else { Screen n = p.to.apply(this); if (n != this) minecraft.setScreen(n); } }).accent(Highway.PINK).on(true));
        if (page + 1 < PAGES.length) addRenderableWidget(new Ui.Flat(width - 214, height - 28, 100, 20, "Next page", () -> { page++; rebuildWidgets(); }).accent(Highway.CYAN));
        addRenderableWidget(new Ui.Flat(width - 108, height - 28, 100, 20, page == 0 ? "Not now" : "Close", this::onClose));
    }
    @Override public void onClose() { minecraft.setScreen(from); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int mx, int my, float p) {
        Ui.back(g, width, height);
        g.drawString(font, "How to play", 8, 12, Ui.TEXT, false);
        int x = Math.min(130, width / 3) + 20, w = width - x - 8;
        Ui.panel(g, x, 30, w, height - 90);
        int y = 38;
        for (var l : font.split(Component.literal(PAGES[page].text), w - 16)) { if (y > height - 72) break; g.drawString(font, l, x + 8, y, Ui.TEXT, false); y += 10; }
    }
}
