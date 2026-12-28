package dev.rhythmmod.song;

/** One note: when (ms), which lane, how long it's held (ms, 0 = a tap) and its pitch as a MIDI number (-1 = none). */
public record Note(double time, int lane, double length, int pitch) {
    public double end() { return time + length; }
}
