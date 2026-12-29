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
    private record Step(int from, int to, String text) {}
    private static final List<Step> STEPS = new ArrayList<>();
    private static Library.Entry entry;
    private static int step, tries;
    static int again; // for the check
    private static long praised;

    static boolean on() { return Session.song != null && ID.equals(Session.song.id); }

    private static final Object[][] PLAN = { // beats, text, then beat, lane, length for each note
        {8, "Hi! Arrows come {way} the screen. When one reaches the arrow that stands still, press its key."},
        {12, "This is LEFT. Press {1} each time a pink arrow gets there.", 4, 0, 0, 6, 0, 0, 8, 0, 0, 10, 0, 0},
        {12, "Now DOWN: that's {2}.", 4, 1, 0, 6, 1, 0, 8, 1, 0, 10, 1, 0},
        {12, "UP is {3}.", 4, 2, 0, 6, 2, 0, 8, 2, 0, 10, 2, 0},
        {12, "And RIGHT is {4}.", 4, 3, 0, 6, 3, 0, 8, 3, 0, 10, 3, 0},
        {16, "All four together, one after the other.", 4, 0, 0, 5, 1, 0, 6, 2, 0, 7, 3, 0, 8, 3, 0, 9, 2, 0, 10, 1, 0, 11, 0, 0, 12, 0, 0, 13, 3, 0, 14, 1, 0},
        {20, "Notes with a tail are long: keep the key down until the tail is gone.", 4, 0, 2, 8, 3, 2, 12, 1, 3, 16, 2, 3},
        {16, "Sometimes two come at once. Press both.", 4, 0, 0, 4, 3, 0, 6, 1, 0, 6, 2, 0, 8, 0, 0, 8, 2, 0, 10, 1, 0, 10, 3, 0, 12, 0, 0, 12, 3, 0},
        {28, "That's all there is to it! Here's a bit of everything.", 4, 0, 0, 5, 2, 0, 6, 1, 0, 7, 3, 0, 8, 0, 0, 8.5, 1, 0, 9, 2, 0, 10, 3, 1.5, 12, 0, 0, 13, 2, 0, 14, 1, 0, 14.5, 2, 0, 15, 3, 0, 16, 0, 0, 16, 3, 0, 18, 1, 0, 18, 2, 0, 20, 0, 1, 22, 3, 1, 24, 0, 3, 24, 3, 3}};

    static Library.Entry entry() {
        if (entry != null) return entry;
        Song s = new Song();
        s.id = ID;
        s.title = "Tutorial";
        s.artist = "Rhythm Mod";
        s.source = "Comes with the mod";
        s.timing.add(new double[]{0, 60000 / BEAT});
        Part p = new Part("player", "Player", "microphone");
        SynthTrack tune = new SynthTrack(), bass = new SynthTrack(), drums = new SynthTrack(), pad = new SynthTrack();
        tune.program = 80; tune.part = "player"; bass.program = 33; drums.drums = true; pad.program = 4;
        int at = 0;
        STEPS.clear();
        for (Object[] o : PLAN) {
            int len = (int) o[0];
            STEPS.add(new Step(at, at + len, (String) o[1]));
            for (int i = 2; i < o.length; i += 3) {
                double beat = at + ((Number) o[i]).doubleValue(), l = ((Number) o[i + 2]).doubleValue();
                int lane = (int) o[i + 1];
                p.notes.add(new Note(beat * BEAT, lane, l * BEAT, PITCH[lane]));
                tune.notes.add(new double[]{beat * BEAT, Math.max(.45, l) * BEAT, PITCH[lane] + 12, .7});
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
        c.add(p);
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
        if (t < -500) { step = tries = 0; return; }
        if (step >= STEPS.size()) return;
        Step s = STEPS.get(step);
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

    static String key(int lane) { String s = InputConstants.Type.KEYSYM.getOrCreate(Config.now.keysFor(4)[lane]).getDisplayName().getString(); return s.length() > 5 ? s.substring(0, 5) : s; }

    static void draw(GuiGraphics g, int width, int height, double t) {
        if (step >= STEPS.size()) return;
        String[] arrows = {"left", "down", "up", "right"};
        String s = STEPS.get(step).text.replace("{way}", Config.now.down ? "down" : "up");
        for (int i = 0; i < 4; i++) s = s.replace("{" + (i + 1) + "}", key(i) + " or the " + arrows[i] + " arrow key");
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
