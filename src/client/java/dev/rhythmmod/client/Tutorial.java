package dev.rhythmmod.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.rhythmmod.song.Chart;
import dev.rhythmmod.song.Note;
import dev.rhythmmod.song.Part;
import dev.rhythmmod.song.Song;
import dev.rhythmmod.song.SynthTrack;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** A song that teaches the game. A step that goes badly is done again. */
final class Tutorial {
    static final String ID = "rhythmmod-tutorial";
    private static final double BEAT = 600;
    private static final int[] PITCH = {60, 64, 67, 72};
    private static final int LAST_TRY = 3;

    /** From and to in beats; {1} to {4} in the text become your keys. */
    private record Step(int from, int to, int lanes, String text) {}
    private static final List<Step> STEPS = new ArrayList<>();
    private static Library.Entry entry;
    /** the notes with four lanes, and those with the star */
    private static Part four, five;
    private static int step, tries;
    static int again; // for the check
    private static long praised;

    static boolean on() { return Session.song != null && ID.equals(Session.song.id); }

    private static final Object[][] PLAN = { // beats, text, 5 if it has the star, then beat, lane, length for each note
        {8, "Hi! Arrows come {way} the screen. When one reaches the arrow that stands still, press its key."},
        {12, "This is LEFT. Press {1} each time a pink arrow gets there.", 4, 0, 0, 6, 0, 0, 8, 0, 0, 10, 0, 0},
        {12, "Now DOWN: that's {2}.", 4, 1, 0, 6, 1, 0, 8, 1, 0, 10, 1, 0},
        {12, "UP is {3}.", 4, 2, 0, 6, 2, 0, 8, 2, 0, 10, 2, 0},
        {12, "And RIGHT is {4}.", 4, 3, 0, 6, 3, 0, 8, 3, 0, 10, 3, 0},
        {16, "All four together, one after the other.", 4, 0, 0, 5, 1, 0, 6, 2, 0, 7, 3, 0, 8, 3, 0, 9, 2, 0, 10, 1, 0, 11, 0, 0, 12, 0, 0, 13, 3, 0, 14, 1, 0},
        {20, "Notes with a tail are long: keep the key down until the tail is gone.", 4, 0, 2, 8, 3, 2, 12, 1, 3, 16, 2, 3},
        {16, "Sometimes two come at once. Press both.", 4, 0, 0, 4, 3, 0, 6, 1, 0, 6, 2, 0, 8, 0, 0, 8, 2, 0, 10, 1, 0, 10, 3, 0, 12, 0, 0, 12, 3, 0},
        {16, "Some songs, like the ones from Clone Hero, have a fifth note in the middle: the STAR. Press {5} for it.", 5, 4, 2, 0, 6, 2, 0, 8, 2, 0, 10, 2, 0, 12, 2, 2},
        {16, "With the star there, the other four stay where they were, just further apart.", 5, 4, 0, 0, 5, 1, 0, 6, 2, 0, 7, 3, 0, 8, 4, 0, 10, 4, 0, 11, 2, 0, 12, 0, 0, 13, 2, 0, 14, 3, 0},
        {28, "That's all there is to it! Here's a bit of everything.", 5, 4, 0, 0, 5, 3, 0, 6, 1, 0, 7, 4, 0, 8, 2, 0, 9, 3, 0, 10, 4, 1.5, 12, 0, 0, 13, 1, 0, 14, 2, 0, 15, 4, 0, 16, 0, 0, 16, 4, 0, 18, 1, 0, 18, 3, 0, 20, 2, 1, 22, 0, 1, 24, 2, 3}};

    static Library.Entry entry() {
        if (entry != null) return entry;
        Song s = new Song();
        s.id = ID;
        s.title = "Tutorial";
        s.artist = "Rhythm Mod";
        s.source = "Comes with the mod";
        s.timing.add(new double[]{0, 60000 / BEAT});
        four = new Part("player", "Player", "microphone");
        five = new Part("player", "Player", "microphone").lanes(5);
        SynthTrack tune = new SynthTrack(), bass = new SynthTrack(), drums = new SynthTrack(), pad = new SynthTrack();
        tune.program = 80; tune.part = "player"; bass.program = 33; drums.drums = true; pad.program = 4;
        int at = 0;
        STEPS.clear();
        for (Object[] o : PLAN) {
            int len = (int) o[0];
            boolean star = o.length % 3 == 0;
            Part p = star ? five : four;
            STEPS.add(new Step(at, at + len, p.lanes, (String) o[1]));
            for (int i = star ? 3 : 2; i < o.length; i += 3) {
                double beat = at + ((Number) o[i]).doubleValue(), l = ((Number) o[i + 2]).doubleValue();
                int lane = (int) o[i + 1], high = star ? new int[]{60, 64, 76, 67, 72}[lane] : PITCH[lane];
                p.notes.add(new Note(beat * BEAT, lane, l * BEAT, high));
                tune.notes.add(new double[]{beat * BEAT, Math.max(.45, l) * BEAT, high + 12, .7});
            }
            at += len;
        }
        int[] roots = {36, 43, 45, 41};
        for (int b = 0; b < at; b++) {
            int r = roots[b / 4 % 4];
            if (b % 2 == 0) { bass.notes.add(new double[]{b * BEAT, BEAT * .9, r, .7}); drums.notes.add(new double[]{b * BEAT, 100, 36, .8}); } else drums.notes.add(new double[]{b * BEAT, 100, 38, .45});
            drums.notes.add(new double[]{(b + .5) * BEAT, 60, 42, .35});
            if (b % 4 == 0) for (int q : r == 45 ? new int[]{57, 60, 64} : new int[]{r + 24, r + 28, r + 31}) pad.notes.add(new double[]{b * BEAT, BEAT * 3.6, q, .3});
        }
        s.synth.addAll(List.of(tune, bass, drums, pad));
        Chart c = new Chart();
        c.speed = .9;
        c.add(four);
        five.tidy();
        s.charts.put("easy", c);
        s.tidy();
        return entry = new Library.Entry(s, null, false);
    }

    static void start() {
        step = tries = again = 0;
        praised = 0;
        Session.leave();
        Session.playSolo(entry(), "easy", "player", Config.now.instrument, 1, false, null);
    }

    /** Every frame: did that step go well enough? */
    static void watch(double t) {
        if (Session.me == null) return;
        if (t < -500) step = tries = 0;
        if (step >= STEPS.size()) return;
        Step s = STEPS.get(step);
        lanes(s.lanes);
        if (t < -500) return;
        if (t < (s.to - .7) * BEAT) return;
        int all = 0, missed = 0;
        for (int i = 0; i < Session.me.run.notes.size(); i++) { double at = Session.me.run.notes.get(i).time() / BEAT; if (at >= s.from && at < s.to) { all++; if (Session.me.run.missed(i)) missed++; } }
        if (missed * 2 > all && ++tries < LAST_TRY) {
            again++;
            Session.me.run.rewind(s.from * BEAT);
            Session.sound.seek(s.from * BEAT);
            return;
        }
        if (all > 0 && missed == 0) praised = System.currentTimeMillis();
        tries = 0;
        step++;
    }

    /** Changes to the notes with or without the star. */
    private static void lanes(int n) {
        Session.Player me = Session.me;
        if (me.part.lanes == n) return;
        int score = me.run.score, combo = me.run.combo;
        double health = me.run.health;
        me.part = n == 5 ? five : four;
        me.run = new dev.rhythmmod.song.Run(me.part);
        me.run.score = score; me.run.combo = combo; me.run.health = health;
        me.lit = new long[n];
        me.down = new long[n];
        Performers.start(me.id, me.instrument, 60000 / BEAT, n, me.poses);
    }

    private static String wiiOr(int n, int i) { if (!Pad.wii) return Pad.called(Pad.of(n)[i][0]); int[] b = dev.rhythmmod.client.devices.Wii.of(dev.rhythmmod.client.devices.Wii.way(), n)[i]; return b.length == 0 ? "-" : Pad.called(b[0]); }
    static String key(int lane) { return key(lane, Session.me == null ? 4 : Session.me.part.lanes); }
    static String key(int lane, int of) { if (Pad.active() && Pad.wii) { int[] b = dev.rhythmmod.client.devices.Wii.of(dev.rhythmmod.client.devices.Wii.way(), of)[lane]; return b.length == 0 ? "-" : Pad.brief(b[0]); } if (Pad.active()) { int[] b = Pad.of(of)[lane]; int at = 0; if (b.length > 1 && !(Pad.there() && b[0] < Pad.RAW)) at = b.length - 1; return b.length == 0 ? "-" : Pad.brief(b[at]); } String s = InputConstants.Type.KEYSYM.getOrCreate(Config.now.keysFor(of)[lane]).getDisplayName().getString(); return s.length() > 5 ? s.substring(0, 5) : s; }

    static void draw(GuiGraphics g, int width, int height, double t) {
        if (step >= STEPS.size()) return;
        String[] arrows = {"left", "down", "up", "right"};
        String s = STEPS.get(step).text.replace("{way}", Config.now.down ? "down" : "up");
        for (int i = 0; i < 4; i++) s = s.replace("{" + (i + 1) + "}", Pad.active() ? wiiOr(4, i) : key(i, 4) + " or the " + arrows[i] + " arrow key");
        s = s.replace("{5}", Pad.active() ? wiiOr(5, 2) : key(2, 5).equals("Space") ? "the space bar" : key(2, 5));
        if (tries > 0) s = "Let's try that once more. " + s;
        var f = Minecraft.getInstance().font;
        int w = Math.min(230, (int) (width * .42)), x = 12, y = 62;
        var l = f.split(Component.literal(s), w - 16);
        Ui.panel(g, x, y, w, l.size() * 11 + 26);
        g.drawString(f, "Step " + (step + 1) + " of " + STEPS.size(), x + 8, y + 7, 0xFF000000 | Highway.CYAN, false);
        if (System.currentTimeMillis() - praised < 2500) g.drawString(f, "Great!", x + w - 8 - f.width("Great!"), y + 7, 0xFF000000 | Highway.LIME, false);
        for (int i = 0; i < l.size(); i++) g.drawString(f, l.get(i), x + 8, y + 20 + i * 11, Ui.TEXT, false);
    }
    private Tutorial() {}
}
