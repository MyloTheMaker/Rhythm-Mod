package dev.rhythmmod.song;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;

/** A song being worked on: one part of one difficulty at a time, with undo. The chart editor's screen sits on top of this. */
public final class Editing {
    private record Snap(String diff, String part, List<Note> notes, List<Cue> cues, List<double[]> timing) {}
    public final Song song;
    public String diff, part;
    private final Deque<Snap> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
    public boolean dirty;
    private List<Note> clip = List.of();

    public Editing(Song original, String diff, String part) {
        song = Song.fromJson(original.toJson().toString());
        song.id = original.id;
        this.diff = song.charts.containsKey(diff) ? diff : song.charts.keySet().iterator().next();
        this.part = part;
        part();
    }
    public Chart chart() { return song.charts.get(diff); }
    public Part part() { Chart c = chart(); Part p = c.parts.get(part); if (p == null) { p = c.parts.values().iterator().next(); part = p.id; } return p; }
    public List<Note> notes() { return part().notes; }

    private Snap snap() { return new Snap(diff, part, new ArrayList<>(notes()), new ArrayList<>(song.cues), song.timing.stream().map(double[]::clone).toList()); }
    /** Call before changing something. */
    public void mark() { undo.push(snap()); while (undo.size() > 300) undo.removeLast(); redo.clear(); dirty = true; }
    private boolean back(Deque<Snap> from, Deque<Snap> to) {
        if (from.isEmpty()) return false;
        Snap s = from.pop();
        if (!song.charts.containsKey(s.diff) || !song.charts.get(s.diff).parts.containsKey(s.part)) return false;
        diff = s.diff; part = s.part;
        to.push(snap());
        notes().clear(); notes().addAll(s.notes);
        song.cues.clear(); song.cues.addAll(s.cues);
        song.timing.clear(); s.timing.forEach(t -> song.timing.add(t.clone()));
        return dirty = true;
    }
    public boolean undo() { return back(undo, redo); }
    public boolean redo() { return back(redo, undo); }

    public void sort() { notes().sort(Comparator.comparingDouble(Note::time).thenComparingInt(Note::lane)); }
    /** The nearest line of the grid. snap = how many to a beat */
    public double snap(double ms, int snap) { return Twists.time(song, Math.round(song.beatAt(ms) * snap) / (double) snap); }
    public double beat(double beat) { return Twists.time(song, beat); }

    /** The note at a place, or -1. A long note counts all the way. */
    public int at(double ms, int lane, double near) {
        int best = -1;
        double d = near;
        for (int i = 0; i < notes().size(); i++) { Note n = notes().get(i); if (n.lane() != lane) continue; if (n.time() > ms + near) break; double q = Math.abs(n.time() - ms); if (q <= d) { d = q; best = i; } else if (best < 0 && n.length() > 0 && ms > n.time() && ms < n.end()) best = i; }
        return best;
    }
    /** Puts a note down, or takes away the one that's there. True = there's a note now. */
    public boolean toggle(double ms, int lane, Kind kind, double near) {
        mark();
        int i = at(ms, lane, near);
        if (i >= 0) { notes().remove(i); return false; }
        put(new Note(ms, lane, 0, -1, kind));
        return true;
    }
    public void put(Note n) { notes().removeIf(o -> o.lane() == n.lane() && Math.abs(o.time() - n.time()) < 30); notes().add(n); sort(); }
    /** How long a note is held, up to a moment. */
    public void stretch(int i, double till) { if (i < 0 || i >= notes().size()) return; Note n = notes().get(i); double l = till - n.time(); notes().set(i, new Note(n.time(), n.lane(), l < 60 || n.kind().avoid() ? 0 : l, n.pitch(), n.kind())); dirty = true; }
    public void kind(int i, Kind k) { mark(); notes().set(i, notes().get(i).as(k)); if (k.avoid()) stretch(i, 0); }

    public List<Note> between(double from, double to) { return notes().stream().filter(n -> n.time() >= from - 1 && n.time() <= to + 1).toList(); }
    public int copy(double from, double to) { clip = between(from, to).stream().map(n -> new Note(song.beatAt(n.time()) - song.beatAt(from), n.lane(), song.beatAt(n.end()) - song.beatAt(n.time()), n.pitch(), n.kind())).toList(); return clip.size(); }
    public int cut(double from, double to) { int k = copy(from, to); if (k > 0) { mark(); notes().removeAll(between(from, to)); } return k; }
    /** The copied notes, from here on, in time with the beat even when the tempo is another one. */
    public int paste(double at) {
        if (clip.isEmpty()) return 0;
        mark();
        double b = song.beatAt(at);
        for (Note n : clip) { double t = beat(b + n.time()); if (n.lane() < part().lanes) put(new Note(t, n.lane(), n.length() < .05 ? 0 : beat(b + n.time() + n.length()) - t, n.pitch(), n.kind())); }
        return clip.size();
    }
    public void mirror(double from, double to) { mark(); int k = part().lanes; List<Note> l = between(from, to); notes().removeAll(l); for (Note n : l) notes().add(n.in(k - 1 - n.lane())); sort(); }
    public void clear() { mark(); notes().clear(); }

    /** Moves everything onto the grid. */
    public int align(int snap) { mark(); int k = 0; List<Note> l = new ArrayList<>(notes()); notes().clear(); for (Note n : l) { double t = snap(n.time(), snap); if (Math.abs(t - n.time()) > .5) k++; put(new Note(t, n.lane(), n.length() > 0 ? Math.max(0, snap(n.end(), snap) - t) : 0, n.pitch(), n.kind())); } return k; }

    /** A new difficulty: empty, or like this one. */
    public String add(String name, boolean same) {
        String id = name.isBlank() ? "new" : name.trim();
        while (song.charts.containsKey(id)) id += "'";
        Chart c = new Chart(), from = chart();
        c.speed = from.speed;
        for (Part p : from.parts.values()) { Part q = new Part(p.id, p.name, p.instrument).lanes(p.lanes); if (same || !p.id.equals(part)) q.notes.addAll(p.notes); c.add(q); }
        song.charts.put(id, c);
        diff = id;
        dirty = true;
        return id;
    }
    public boolean remove() { if (song.charts.size() < 2) return false; song.charts.remove(diff); diff = song.charts.keySet().iterator().next(); part(); undo.clear(); redo.clear(); return dirty = true; }
    public void rename(String name) {
        if (name.isBlank() || song.charts.containsKey(name.trim())) return;
        java.util.LinkedHashMap<String, Chart> all = new java.util.LinkedHashMap<>();
        song.charts.forEach((k, v) -> all.put(k.equals(diff) ? name.trim() : k, v));
        song.charts.clear(); song.charts.putAll(all);
        diff = name.trim(); undo.clear(); redo.clear(); dirty = true;
    }
    public void lanes(int n) { n = n == 2 ? 2 : Math.max(4, Math.min(9, n)); mark(); Part p = part(); int was = p.lanes; List<Note> l = new ArrayList<>(p.notes); p.lanes = n; p.notes.clear(); int k = n; for (Note x : l) if (x.lane() < k) p.notes.add(x); undo.pop(); if (n != was) { undo.clear(); redo.clear(); } }

    /** The tempo from the start (the whole song for most), and when the first beat is. Notes stay where they are. */
    public void tempo(double bpm, double offset) { mark(); double[] t = song.timing.get(0); t[1] = Math.max(20, Math.min(999, bpm)); t[0] = offset; }

    public void cue(Cue c) { mark(); song.cues.add(c); song.cues.sort(Comparator.comparingDouble(Cue::time)); }
    public boolean uncue(double ms, double near) { int best = -1; double d = near; for (int i = 0; i < song.cues.size(); i++) { double q = Math.abs(song.cues.get(i).time() - ms); if (q < d) { d = q; best = i; } } if (best < 0) return false; mark(); song.cues.remove(best); return true; }

    /** A copy that can be played or saved, or null when it has no notes at all. */
    public Song done() { Song s; try { s = Song.fromJson(song.toJson().toString()); } catch (IllegalArgumentException e) { return null; } s.id = song.id; return s; }
}
