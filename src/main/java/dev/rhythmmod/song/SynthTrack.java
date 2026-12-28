package dev.rhythmmod.song;

import java.util.ArrayList;
import java.util.List;

/** Notes the mod plays with its own sounds, for songs that come without audio (MIDI, note block songs). */
public final class SynthTrack {
    public int program;
    public boolean drums;
    /** The part this belongs to: it goes quiet when that player misses. Null = always heard. */
    public String part;
    /** time ms, duration ms, pitch, loudness 0..1 */
    public final List<double[]> notes = new ArrayList<>();
}
