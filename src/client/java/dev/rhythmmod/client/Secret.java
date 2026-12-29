package dev.rhythmmod.client;

import dev.rhythmmod.song.Song;

/** The hidden song. It switches the game style whether you like it or not. Press the question mark in the settings until it gives in. */
final class Secret {
    private static final String[] SAYS = {"?", "Nothing here", "Really", "Please stop", "Last warning"};
    private static int asked;

    static boolean is(Song s) { return s != null && s.title.equals("Identity Crisis") && s.artist.equals("Rhythm Mod"); }
    static boolean hidden(Song s) { return !Config.now.found && is(s); }
    static String says() { return Config.now.found ? "Identity Crisis" : SAYS[asked]; }
    /** True when it starts. */
    static boolean ask() {
        if (!Config.now.found && ++asked < SAYS.length) return false;
        for (Library.Entry e : Library.all()) if (is(e.song())) {
            asked = 0;
            Config.now.found = true;
            Config.save();
            Library.version++;
            Week.stop();
            var c = e.song().charts;
            Session.playSolo(e, c.containsKey(Config.now.diff) ? Config.now.diff : "normal", "player", Config.now.instrument, 1, false, null);
            return true;
        }
        asked = 0;
        return false;
    }
    private Secret() {}
}
