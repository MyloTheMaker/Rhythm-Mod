package dev.rhythmmod.song.imports;

import dev.rhythmmod.song.Chart;
import dev.rhythmmod.song.Part;
import dev.rhythmmod.song.Song;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Puts difficulties in order: the fewest notes first. */
final class Sorting {
    static void byCount(Song s) {
        List<Map.Entry<String, Chart>> l = new ArrayList<>(s.charts.entrySet());
        l.sort(java.util.Comparator.comparingInt(e -> e.getValue().parts.values().stream().mapToInt((Part p) -> p.notes.size()).max().orElse(0)));
        LinkedHashMap<String, Chart> m = new LinkedHashMap<>();
        l.forEach(e -> m.put(e.getKey(), e.getValue()));
        s.charts.clear();
        s.charts.putAll(m);
    }
    private Sorting() {}
}
