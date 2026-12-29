package dev.rhythmmod.client;

import dev.rhythmmod.song.Chart;
import dev.rhythmmod.song.Song;
import java.util.List;

/** A whole week (or pack) played in a row, with one score for all of it. */
final class Week {
    static String name = "";
    private static List<Library.Entry> songs = List.of();
    private static int at;
    static long total;
    static double acc;
    private static String diff = "", part = "";
    private static double rate = 1;
    private static boolean counted;
    /** played from the Weeks menu: one song after the other without stopping, everybody with the song's own instrument, and the best score is kept */
    static boolean story, record;
    static int missed;
    private static long goAt;
    private static int finished;

    static List<Library.Entry> of(String pack) { return Library.all().stream().filter(e -> e.song().pack.equals(pack)).sorted(java.util.Comparator.comparingInt((Library.Entry e) -> e.song().order).thenComparing(e -> e.song().title)).toList(); }

    static void start(Library.Entry from, String d, String p, double r) {
        songs = of(from.song().pack);
        at = Math.max(0, songs.indexOf(from));
        name = from.song().pack;
        diff = d; part = p; rate = r; total = 0; acc = 0; counted = story = record = false; missed = finished = 0; goAt = 0;
        play();
    }
    static void story(List<Library.Entry> l, String pack, String d) {
        if (l.isEmpty()) return;
        songs = l; at = 0; name = pack; diff = d; part = "player"; rate = 1; total = 0; acc = 0; counted = record = false; story = true; missed = finished = 0; goAt = 0;
        play();
    }
    /** A song of the week is over. True = the next one comes by itself, no results in between. */
    static boolean flow() {
        if (!story || !on() || Session.failed || Session.me == null) return false;
        count(Session.me.run.score, Session.me.run.accuracy());
        if (!Session.helped) finished++;
        missed += Session.me.run.counts[4];
        if (next() == null) { if (finished == songs.size()) record = Scores.add(Scores.week(name, diff), total, acc / songs.size(), missed); if (Stories.of(songs.get(at)).after.isEmpty()) return false; var r = Session.results; var me = Session.me; tell(songs.get(at), false, () -> net.minecraft.client.Minecraft.getInstance().setScreen(new ResultsScreen(r, me))); return true; }
        goAt = System.currentTimeMillis() + 2600;
        return true;
    }
    static boolean waiting() { return goAt > 0; }
    static int color() { return WeekScreen.colorOf(name); }
    /** People talk first, if they have something to say. */
    private static void tell(Library.Entry e, boolean before, Runnable then) {
        dev.rhythmmod.song.Talk t = story ? Stories.of(e) : null;
        var l = t == null ? List.<dev.rhythmmod.song.Talk.Line>of() : before ? t.before : t.after;
        if (l.isEmpty()) { then.run(); return; }
        net.minecraft.client.Minecraft.getInstance().setScreen(new TalkScreen(t, l, Stories.folder(e), color(), then));
    }
    static void tick() { if (goAt == 0) return; if (!on()) { goAt = 0; return; } if (System.currentTimeMillis() < goAt) return; goAt = 0; advance(); }
    /** The difficulty that was picked, or the closest thing this song has. */
    private static String diffOf(Song s) { List<String> l = List.copyOf(s.charts.keySet()); return l.contains(diff) ? diff : l.contains(Config.now.diff) ? Config.now.diff : l.get(Math.min(1, l.size() - 1)); }
    private static void play() { Library.Entry e = songs.get(at); tell(e, true, () -> begin(e)); }
    private static void begin(Library.Entry e) {
        if (songs.isEmpty()) return;
        if (net.minecraft.client.Minecraft.getInstance().screen instanceof TalkScreen) net.minecraft.client.Minecraft.getInstance().setScreen(null);
        String d = diffOf(e.song());
        Chart c = e.song().charts.get(d);
        counted = false;
        String p = c.parts.containsKey(part) ? part : c.parts.keySet().iterator().next();
        Session.playSolo(e, d, p, story && dev.rhythmmod.RhythmMod.INSTRUMENTS.containsKey(c.parts.get(p).instrument) ? c.parts.get(p).instrument : Config.now.instrument, rate, false, null);
    }

    static boolean on() { return !songs.isEmpty() && Session.solo && Session.song != null && at < songs.size() && songs.get(at).song().id.equals(Session.song.id); }
    static Library.Entry next() { return on() && at + 1 < songs.size() ? songs.get(at + 1) : null; }
    static void count(long score, double a) { if (on() && !counted) { counted = true; total += score; acc += a; } }
    static void uncount(long score, double a) { if (on() && counted) { counted = false; total -= score; acc -= a; } }
    static void advance() { if (!story) { at++; play(); return; } tell(songs.get(at), false, () -> { if (songs.isEmpty()) return; at++; play(); }); }
    static void stop() { songs = List.of(); story = false; goAt = 0; }
    static int place() { return at + 1; }
    static int size() { return songs.size(); }
    private Week() {}
}
