package dev.rhythmmod.song;

import java.util.ArrayList;
import java.util.List;

/** Turns beats (or ticks) into ms. Marks are {beat, bpm}, stops {beat, ms}. */
public final class Tempo {
    private final List<double[]> marks = new ArrayList<>(), stops = new ArrayList<>();
    public void bpm(double beat, double bpm) { if (bpm > 0) { marks.removeIf(m -> m[0] == beat); marks.add(new double[]{beat, bpm}); marks.sort(java.util.Comparator.comparingDouble(m -> m[0])); } }
    public void stop(double beat, double ms) { stops.add(new double[]{beat, ms}); }
    public double ms(double beat) {
        double ms = 0, at = 0, bpm = marks.isEmpty() ? 120 : marks.get(0)[1];
        for (double[] m : marks) {
            if (m[0] >= beat) break;
            if (m[0] > at) { ms += (m[0] - at) * 60000 / bpm; at = m[0]; }
            bpm = m[1];
        }
        ms += (beat - at) * 60000 / bpm;
        for (double[] s : stops) if (s[0] < beat) ms += s[1];
        return ms;
    }
    public double bpmAt(double beat) { double b = marks.isEmpty() ? 120 : marks.get(0)[1]; for (double[] m : marks) { if (m[0] > beat) break; b = m[1]; } return b; }
    public void write(Song s, double shift) { for (double[] m : marks) s.timing.add(new double[]{ms(m[0]) + shift, m[1]}); }
}
