package dev.rhythmmod.client;

import dev.rhythmmod.RhythmMod;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.client.Minecraft;

/** Plays a bit of a song while it's selected in a menu: fades in, goes round, and is gone when you move on. */
final class Preview {
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "Rhythm Mod preview"); t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY); return t; });
    private static final double LONG = 16000;
    private static String wanted = "", playing = "";
    private static long since;
    private static boolean asked;
    private static volatile int turn;
    private static SongPlayer sound;
    static boolean on() { return sound != null; }
    static String playing() { return sound == null ? "" : playing; }

    interface Source { List<SongPlayer.Track> get() throws Exception; }
    private static Source source;

    /** Call it all the time while something is selected; it starts once that has been the case for a moment. */
    static void want(Library.Entry e) {
        if (e == null || !Config.now.listen) { stop(); return; }
        want(e.song().id, () -> {
            double from = e.song().previewAt();
            List<SongPlayer.Track> l = new ArrayList<>();
            for (SongPlayer.Track t : Session.tracks(e, e.song(), false)) l.add(new SongPlayer.Track(null, t.pcm().cut(from, LONG)));
            return l;
        }, 350);
    }
    static void want(String id, Source s, int wait) {
        if (id.equals(wanted)) return;
        wanted = id;
        source = s;
        since = System.currentTimeMillis() + wait;
        asked = false;
        turn++;
    }
    static void stop() { wanted = ""; turn++; source = null; }

    static void frame() {
        Minecraft mc = Minecraft.getInstance();
        if (!wanted.isEmpty() && (Session.sound != null || !(mc.screen instanceof SongScreen) && !(mc.screen instanceof BrowseScreen) && !(mc.screen instanceof WeekScreen))) stop();
        if (sound != null) {
            double t = sound.time();
            boolean going = !playing.equals(wanted);
            float want = going || t > LONG - 1300 ? 0 : 1;
            sound.fade += Math.signum(want - sound.fade) * Math.min(Math.abs(want - sound.fade), going ? .06f : .025f);
            sound.mix(p -> false);
            if (going && sound.fade <= .01) { sound.close(); sound = null; }
            else if (t > LONG) { sound.seek(-300); sound.play(); }
        }
        if (sound == null && !wanted.isEmpty() && !asked && System.currentTimeMillis() > since && source != null) {
            asked = true;
            int my = turn;
            String id = wanted;
            Source s = source;
            WORK.execute(() -> {
                if (my != turn) return;
                try {
                    List<SongPlayer.Track> l = s.get();
                    mc.execute(() -> {
                        if (my != turn || l.isEmpty()) return;
                        playing = id;
                        sound = new SongPlayer(l, 0, 1);
                        sound.fade = 0;
                        sound.play();
                        mc.getMusicManager().stopPlaying();
                    });
                } catch (Throwable e) { RhythmMod.LOG.info("No preview: {}", e.toString()); }
            });
        }
    }
    private Preview() {}
}
