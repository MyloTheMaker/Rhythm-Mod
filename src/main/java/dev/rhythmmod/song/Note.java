package dev.rhythmmod.song;

/** One note: when (ms), which lane, how long it's held (ms, 0 = a tap), its pitch as a MIDI number (-1 = none) and what's special about it. */
public record Note(double time, int lane, double length, int pitch, Kind kind) {
    public Note(double time, int lane, double length, int pitch) { this(time, lane, length, pitch, Kind.NORMAL); }
    public double end() { return time + length; }
    public Note as(Kind k) { return new Note(time, lane, length, pitch, k); }
    public Note at(double t) { return new Note(t, lane, length, pitch, kind); }
    public Note in(int l) { return new Note(time, l, length, pitch, kind); }
}
