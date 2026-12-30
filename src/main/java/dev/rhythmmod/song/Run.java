package dev.rhythmmod.song;

import java.util.ArrayList;
import java.util.List;

/** One player's go at one part: what they hit, how well, and how they're doing. Doesn't know about the game around it. */
public final class Run {
    public enum Judge {
        SICK(350, 1), GOOD(200, .75), OK(100, .5), BAD(50, .2), MISS(0, 0);
        public final int points;
        public final double worth;
        Judge(int points, double worth) { this.points = points; this.worth = worth; }
    }
    public static final double[] WINDOWS = {45, 90, 130, 165};
    public static final double LATE = WINDOWS[3];
    private static final byte WAITING = 0, HIT = 1, MISSED = 2, PASSED = 3;

    public final List<Note> notes;
    public final int lanes;
    private final byte[] state;
    /** the hold being held in each lane, -1 = none; when the key came up during it */
    private final int[] holding;
    private final double[] letGo, heldTo;
    private int first;

    public int score, combo, best, seen;
    /** how many mines were hit */
    public int ouch;
    public final int[] counts = new int[5];
    public double health = .5;
    private double worth;
    /** Overdrive: how full it is (0 to 1), and from when to when it runs. */
    public double energy;
    private double boostFrom = -1e9, boostTill = -1e9;
    public boolean boosting(double t) { return t >= boostFrom && t < boostTill; }
    public double boostLeft(double t) { return boosting(t) ? (boostTill - t) / 16000 : 0; }
    /** Uses it up, if there is at least half. */
    public boolean boost(double t) { if (energy < .5 || boosting(t)) return false; boostFrom = t; boostTill = t + energy * 16000; energy = 0; return true; }
    /** how early (-) or late (+) the hits were, for the delay setting */
    public double offBy;
    public int offCount;

    public Run(Part p) {
        notes = new ArrayList<>(p.notes);
        lanes = p.lanes;
        state = new byte[notes.size()];
        holding = new int[lanes];
        letGo = new double[lanes];
        heldTo = new double[lanes];
        java.util.Arrays.fill(holding, -1);
    }

    /** Notes that come together count as one: the first of them, or null when all of them have to be pressed. */
    private int[] pair;
    /** until when a press in a lane may be the other key of a pair that's done already */
    private double[] spare;
    /** the ones let go because their partner was hit; whoever shows this run to others empties it */
    public final List<Integer> let = new ArrayList<>();
    /** Either key is enough for notes that come at the same time. */
    public void either() {
        pair = new int[notes.size()];
        spare = new double[lanes];
        java.util.Arrays.fill(spare, -1e9);
        int head = -1;
        for (int i = 0; i < pair.length; i++) {
            pair[i] = i;
            if (notes.get(i).kind().avoid()) continue;
            if (head >= 0 && notes.get(i).time() - notes.get(head).time() < 12) pair[i] = head; else head = i;
        }
    }
    public boolean pairs() { return pair != null; }
    /** drawn as an outline: its partner is the real one */
    public boolean echo(int i) { return pair != null && pair[i] != i; }
    /** Somebody else's game says this one doesn't count. */
    public void pass(int i) { if (i >= 0 && i < state.length && state[i] == WAITING) { state[i] = PASSED; advance(); } }
    private void partners(int i) {
        if (pair == null) return;
        for (int k = pair[i]; k < pair.length && notes.get(k).time() - notes.get(pair[i]).time() < 12; k++)
            if (k != i && pair[k] == pair[i] && state[k] == WAITING) { state[k] = PASSED; let.add(k); spare[notes.get(k).lane()] = notes.get(k).time() + LATE; }
    }

    /** Leaves out the notes of the other side's turns. */
    public static Part turns(Song s, Part p, int side) {
        Part o = new Part(p.id, p.name, p.instrument).lanes(p.lanes);
        for (Note n : p.notes) if (Math.floorMod((int) Math.floor(s.beatAt(n.time() + 1) / 16), 2) == side) o.notes.add(n);
        return o;
    }

    public boolean waiting(int i) { return state[i] == WAITING; }
    /** gone, whether it was hit or rightly left alone */
    public boolean passed(int i) { return state[i] == PASSED; }
    public boolean missed(int i) { return state[i] == MISSED; }
    public boolean held(int lane) { return holding[lane] >= 0; }
    public boolean holds(int i) { return holding[notes.get(i).lane()] == i; }
    public double accuracy() { return seen == 0 ? 1 : worth / seen; }
    public int first() { return first; }
    public boolean done(double t) { return first >= notes.size() && java.util.Arrays.stream(holding).allMatch(h -> h < 0); }
    public boolean full() { return seen > 0 && counts[4] == 0; }
    public String grade() {
        double a = accuracy() * 100;
        return seen == 0 ? "-" : counts[4] == 0 && a >= 99.5 ? "S+" : a >= 95 ? "S" : a >= 88 ? "A" : a >= 78 ? "B" : a >= 65 ? "C" : a >= 50 ? "D" : "F";
    }

    /** A key went down. Returns the note it hit, or -1 (nothing there: that's allowed and costs nothing). */
    public int press(int lane, double t) {
        if (lane < 0 || lane >= lanes) return -1;
        if (holding[lane] >= 0 && letGo[lane] >= 0) { letGo[lane] = -1; return -1; } // caught the hold again in time
        if (pair != null && t < spare[lane]) { // both keys were pressed anyway: that must not use up the note after it
            double was = spare[lane] - LATE, next = 1e9;
            for (int i = first; i < notes.size() && notes.get(i).time() <= t + LATE; i++) if (state[i] == WAITING && notes.get(i).lane() == lane && !notes.get(i).kind().avoid()) { next = notes.get(i).time(); break; }
            spare[lane] = -1e9;
            if (Math.abs(t - was) <= Math.abs(t - next)) return -1;
        }
        for (int i = first; i < notes.size() && notes.get(i).time() <= t + LATE; i++) {
            Note n = notes.get(i);
            if (state[i] != WAITING || n.lane() != lane || n.time() < t - LATE || n.kind().avoid()) continue;
            shoot(i, t);
            return i;
        }
        // nothing to hit there: a mine, then? You have to be quite close to set one off
        for (int i = first; i < notes.size() && notes.get(i).time() <= t + 75; i++) if (state[i] == WAITING && notes.get(i).lane() == lane && notes.get(i).kind().avoid() && notes.get(i).time() > t - 75) { hit(i, Judge.BAD); return i; }
        return -1;
    }

    /** Hits this very note, as well as it was timed. */
    public void shoot(int i, double t) {
        double off = t - notes.get(i).time(), a = Math.abs(off);
        if (!notes.get(i).kind().avoid()) { offBy += off; offCount++; }
        hit(i, a <= WINDOWS[0] ? Judge.SICK : a <= WINDOWS[1] ? Judge.GOOD : a <= WINDOWS[2] ? Judge.OK : Judge.BAD);
    }
    /** The note that's being held in a lane, or -1; and whether its key came up just now. */
    public int holding(int lane) { return holding[lane]; }
    public boolean slipping(int lane) { return holding[lane] >= 0 && letGo[lane] >= 0; }

    public Judge last = Judge.SICK;
    /** Hits a note with a given result (also used for bots and for showing what others did). */
    public void hit(int i, Judge j) {
        if (i < 0 || i >= state.length || state[i] != WAITING) return;
        Note n = notes.get(i);
        if (n.kind().avoid()) { // ouch
            state[i] = HIT;
            last = Judge.MISS;
            ouch++;
            combo = 0;
            health = Math.max(0, health - (n.kind() == Kind.DEATH ? .75 : .2));
            advance();
            return;
        }
        state[i] = HIT;
        partners(i);
        last = j;
        counts[j.ordinal()]++;
        seen++;
        worth += j.worth;
        score += (j.points + Math.min(combo, 100)) * (boosting(n.time()) ? 2 : 1);
        if (!boosting(n.time())) energy = Math.min(1, energy + (j == Judge.SICK ? .0125 : j == Judge.GOOD ? .008 : .002));
        best = Math.max(best, ++combo);
        health = Math.min(1, health + new double[]{.023, .015, .004, -.01}[j.ordinal()] + (n.kind() == Kind.HEAL ? .2 : 0));
        if (n.kind() == Kind.GOLD) { score += 500; if (!boosting(n.time())) energy = Math.min(1, energy + .06); }
        if (n.length() > 0) { holding[n.lane()] = i; letGo[n.lane()] = -1; heldTo[n.lane()] = n.time(); }
        advance();
    }

    public void miss(int i) {
        if (i < 0 || i >= state.length || state[i] != WAITING) return;
        if (notes.get(i).kind().avoid()) { state[i] = PASSED; advance(); return; } // well done
        state[i] = MISSED;
        partners(i);
        last = Judge.MISS;
        counts[4]++;
        seen++;
        combo = 0;
        health = Math.max(0, health - (notes.get(i).kind() == Kind.MUST ? .25 : .045));
        advance();
    }

    public void release(int lane, double t) { if (lane >= 0 && lane < lanes && holding[lane] >= 0 && letGo[lane] < 0) letGo[lane] = Math.max(0, t); }

    /** Lets time pass. Returns the notes that were missed just now. */
    public List<Integer> update(double t) { return update(t, LATE); }
    /** patience = how long after its time a note counts as missed (longer for players whose hits come over the network) */
    public List<Integer> update(double t, double patience) {
        List<Integer> out = List.of();
        for (int i = first; i < notes.size() && notes.get(i).time() < t - LATE; i++) if (state[i] == WAITING && notes.get(i).kind().avoid()) state[i] = PASSED;
        advance();
        for (int i = first; i < notes.size() && notes.get(i).time() < t - patience; i++) if (state[i] == WAITING && !echo(i)) { if (out.isEmpty()) out = new ArrayList<>(); out.add(i); }
        for (int i : out) miss(i);
        for (int l = 0; l < lanes; l++) {
            int h = holding[l];
            if (h < 0) continue;
            double end = notes.get(h).end(), to = Math.min(t, end);
            if (letGo[l] >= 0 && t - letGo[l] > 180 && letGo[l] < end - 150) { holding[l] = -1; if (combo > 0) combo = 0; health = Math.max(0, health - .02); continue; }
            if (to > heldTo[l]) {
                int was = (int) (heldTo[l] / 10), now = (int) (to / 10);
                score += (now - was) * (boosting(to) ? 4 : 2);
                health = Math.min(1, health + (now - was) * .00045);
                heldTo[l] = to;
            }
            if (t >= end) holding[l] = -1;
        }
        return out;
    }

    /** Starting in the middle: what came before is over, and doesn't count. */
    public void begin(double t) { for (int i = 0; i < state.length; i++) if (state[i] == WAITING && notes.get(i).time() < t) state[i] = PASSED; advance(); }

    /** Everything from here on is still to come (the tutorial does a step again). */
    public void rewind(double t) {
        first = notes.size();
        for (int i = notes.size() - 1; i >= 0 && notes.get(i).time() >= t; i--) { if (state[i] == MISSED) { counts[4]--; seen--; } state[i] = WAITING; first = i; }
        java.util.Arrays.fill(holding, -1);
        advance();
    }
    private void advance() { while (first < state.length && state[first] != WAITING) first++; }
}
