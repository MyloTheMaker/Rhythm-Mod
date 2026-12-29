package dev.rhythmmod.client;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import dev.rhythmmod.RhythmMod;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.TreeMap;

/** Your best results, for songs and for whole weeks: config/rhythmmod/scores.json */
final class Scores {
    static final class Best { long score; double acc; int missed = -1; int plays; }
    private static TreeMap<String, Best> all;

    private static Path file() { return Config.dir().resolve("scores.json"); }
    private static TreeMap<String, Best> all() {
        if (all != null) return all;
        try { if (Files.exists(file())) all = new Gson().fromJson(Files.readString(file()), new TypeToken<TreeMap<String, Best>>() {}.getType()); } catch (Exception e) { RhythmMod.LOG.warn("Couldn't read the scores: {}", e.toString()); }
        return all = all == null ? new TreeMap<>() : all;
    }
    static Best of(String key) { return all().get(key); }
    static String song(String id, String diff, String part) { return "song|" + id + "|" + diff + "|" + part; }
    static String week(String name, String diff) { return "week|" + name + "|" + diff; }
    /** True when it's a new record. */
    static boolean add(String key, long score, double acc, int missed) {
        Best b = all().computeIfAbsent(key, k -> new Best());
        b.plays++;
        boolean record = score > b.score;
        if (record) b.score = score;
        b.acc = Math.max(b.acc, acc);
        if (b.missed < 0 || missed < b.missed) b.missed = missed;
        try { Files.createDirectories(Config.dir()); Files.writeString(file(), new Gson().toJson(all)); } catch (Exception e) { RhythmMod.LOG.warn("Couldn't save the scores: {}", e.toString()); }
        return record;
    }
    private Scores() {}
}
