package dev.rhythmmod.song;

import java.util.LinkedHashMap;

/** One difficulty of a song. */
public final class Chart {
    public double speed = 1;
    public final LinkedHashMap<String, Part> parts = new LinkedHashMap<>();
    public Part add(Part p) { parts.put(p.id, p); return p; }
}
