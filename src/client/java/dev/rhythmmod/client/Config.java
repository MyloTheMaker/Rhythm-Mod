package dev.rhythmmod.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.rhythmmod.RhythmMod;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

/** This player's settings: config/rhythmmod/settings.json */
public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static Config now = new Config();

    public String skin = "arrow", style = "classic", hatLook = "lanes", instrument = "microphone", diff = "normal";
    public boolean down = false, tilt = false, camera = true, bump = true, fail = false, center = false, hat = false, splash = true, met = false, botplay = false, listen = true, strum = false, either = false, found = false, title = true;
    /** changes to the song, see Twists */
    public java.util.TreeSet<String> twists = new java.util.TreeSet<>();
    /** what songs may do to the screen: 2 = everything, 1 = no flashing or shaking, 0 = nothing */
    public int effects = 2;
    /** levels from A Dance of Fire and Ice: 2 = the way they were made, 1 = with your stage behind them, 0 = like any other song */
    public int scene = 2;
    /** controller buttons for 4 to 9 lanes (null = the normal ones), and for Overdrive */
    public int[][][] pads;
    public int[] padBoost = {Pad.RT, Pad.LT};
    /** Wii Remotes: look for them, how one is held, whether shaking it starts Overdrive, and the player's own lanes for each way to hold it */
    public boolean wii = true, wiiShake = true;
    public String wiiHold = "sideways";
    public java.util.Map<String, int[][]> wiiLanes = new java.util.HashMap<>();
    /** the song on the keyboard's own lights */
    public boolean keyLights = false;
    public double speed = 1, volume = .8, delay = 0, cover = .45;
    public int hatPort = 36505;
    /** keys for 4, 5, ... 9 lanes */
    public int[][] keys = {{68, 70, 74, 75}, {68, 70, 32, 74, 75}, {83, 68, 70, 74, 75, 76}, {83, 68, 70, 32, 74, 75, 76}, {65, 83, 68, 70, 74, 75, 76, 59}, {65, 83, 68, 70, 32, 74, 75, 76, 59}};

    /** the two keys when there are only two lanes */
    public int[] two = {70, 74};
    /** controller buttons for those (null = the normal ones), and whether a plain Wii Remote gets them by itself */
    public int[][] padTwo;
    public boolean wiiTwo = true;
    /** aiming on rails: how far the sight goes, and how close is close enough (0 = close, 2 = roughly) */
    public double aimSpeed = 1;
    public int aimHelp = 1;

    public static Path dir() { return FabricLoader.getInstance().getConfigDir().resolve("rhythmmod"); }
    public static void load() {
        try {
            Path p = dir().resolve("settings.json");
            if (Files.exists(p)) { Config c = GSON.fromJson(Files.readString(p), Config.class); if (c != null) now = c; }
        } catch (Exception e) { RhythmMod.LOG.warn("Couldn't read the settings, using the defaults: {}", e.toString()); }
        int[][] d = new Config().keys;
        if (now.keys == null || now.keys.length != d.length) now.keys = d;
        for (int i = 0; i < d.length; i++) if (now.keys[i] == null || now.keys[i].length != d[i].length) now.keys[i] = d[i];
        if (now.skin == null) now.skin = "arrow";
        if (now.style == null) now.style = "classic";
        if (now.hatLook == null) now.hatLook = "lanes";
        if (!RhythmMod.INSTRUMENTS.containsKey(now.instrument)) now.instrument = "microphone";
        if (now.diff == null) now.diff = "normal";
        if (now.twists == null) now.twists = new java.util.TreeSet<>();
        now.twists.retainAll(dev.rhythmmod.song.Twists.ALL.keySet());
        if (now.two == null || now.two.length != 2) now.two = new Config().two;
        if (now.wiiHold == null) now.wiiHold = "sideways";
        if (now.wiiLanes == null) now.wiiLanes = new java.util.HashMap<>();
        if (now.padBoost == null) now.padBoost = new Config().padBoost;
        now.aimSpeed = Math.max(.3, Math.min(3, now.aimSpeed));
        now.aimHelp = Math.max(0, Math.min(2, now.aimHelp));
        now.scene = Math.max(0, Math.min(2, now.scene));
        now.effects = Math.max(0, Math.min(2, now.effects));
    }
    public static void save() {
        try { Files.createDirectories(dir()); Files.writeString(dir().resolve("settings.json"), GSON.toJson(now)); } catch (Exception e) { RhythmMod.LOG.warn("Couldn't save the settings: {}", e.toString()); }
    }
    public int[] keysFor(int lanes) { return lanes == 2 ? two : keys[Math.max(4, Math.min(9, lanes)) - 4]; }
}
