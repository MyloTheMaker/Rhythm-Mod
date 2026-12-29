package dev.rhythmmod.client;

import dev.rhythmmod.song.Note;
import dev.rhythmmod.song.Part;
import dev.rhythmmod.song.Run;

/** Somebody who never misses, for previews. */
final class Auto {
    static Session.Player of(Part x) {
        Session.Player p = new Session.Player();
        p.part = x;
        p.run = new Run(x);
        if (Config.now.either) p.run.either();
        p.me = true;
        p.lit = new long[x.lanes];
        p.down = new long[x.lanes];
        return p;
    }
    static void play(Session.Player p, double t) {
        long now = System.nanoTime();
        for (int l = 0; l < p.part.lanes; l++) if (p.down[l] != 0 && !p.run.held(l) && now - p.down[l] > 90_000_000L) p.down[l] = 0;
        for (int i = p.run.first(); i < p.run.notes.size() && p.run.notes.get(i).time() <= t; i++) {
            Note n = p.run.notes.get(i);
            if (!p.run.waiting(i) || n.kind().avoid() || n.time() < t - Run.LATE) continue;
            p.run.hit(i, Run.Judge.SICK);
            p.said = Run.Judge.SICK;
            p.saidAt = p.lit[n.lane()] = p.down[n.lane()] = now;
        }
        p.run.update(t);
        p.combo = p.run.combo;
    }
    private Auto() {}
}
