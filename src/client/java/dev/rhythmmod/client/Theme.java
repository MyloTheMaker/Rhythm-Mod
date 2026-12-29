package dev.rhythmmod.client;

import dev.rhythmmod.RhythmMod;
import dev.rhythmmod.song.Chart;
import dev.rhythmmod.song.Song;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.sounds.SoundSource;

/** The music of the main menu. It goes on in the menus behind it, and stops when a world is loaded. */
final class Theme {
    private static List<SongPlayer.Track> tracks;
    private static boolean asked, wanted;
    private static SongPlayer sound;
    private static Song song;

    static boolean on() { return wanted; }
    static Song song() {
        if (song == null) for (Library.Entry e : Library.all()) if (e.folder() == null && e.song().title.equals("Encore")) song = e.song();
        return song;
    }
    static Chart chart() { Song s = song(); return s == null ? null : s.charts.getOrDefault("normal", s.charts.values().iterator().next()); }
    /** Without sound the band still keeps time. */
    static double time() { return sound == null ? -1 : sound.time(); }

    static void start() {
        Minecraft mc = Minecraft.getInstance();
        Song s = song();
        if (s == null || mc.getOverlay() != null) return;
        if (!wanted) mc.getMusicManager().stopPlaying();
        wanted = true;
        if (tracks == null) {
            if (asked) return;
            asked = true;
            Thread t = new Thread(() -> {
                try { var l = Session.tracks(new Library.Entry(s, null, false), s, false); mc.execute(() -> tracks = l); } catch (Exception e) { RhythmMod.LOG.warn("No menu music: {}", e.toString()); }
            }, "Encore theme");
            t.setDaemon(true);
            t.start();
            return;
        }
        if (sound == null) { sound = new SongPlayer(tracks, 0, 1); sound.fade = 0; sound.play(); }
    }

    static void frame() {
        Minecraft mc = Minecraft.getInstance();
        if (wanted && (mc.level != null || mc.screen instanceof LevelLoadingScreen || mc.screen instanceof ReceivingLevelScreen || mc.screen instanceof ConnectScreen || mc.screen instanceof ProgressScreen || mc.screen instanceof GenericMessageScreen)) wanted = false;
        if (sound == null) return;
        // as loud as the game's own music
        float want = !wanted || Preview.on() ? 0 : .8f * mc.options.getSoundSourceVolume(SoundSource.MUSIC);
        sound.fade += Math.signum(want - sound.fade) * Math.min(Math.abs(want - sound.fade), .025f);
        if (sound.time() > song.length) { sound.seek(0); sound.play(); }
        sound.mix(p -> false);
        if (!wanted && sound.fade <= .01) { sound.close(); sound = null; }
    }
    private Theme() {}
}
