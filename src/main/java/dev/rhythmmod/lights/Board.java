package dev.rhythmmod.lights;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** A keyboard whose keys can be lit one by one, and where every key is. */
public interface Board extends AutoCloseable {
    /** its name, to show to people */
    String name();
    /** The colour of every key: GLFW's number for it, and 0xRRGGBB. */
    void show(Map<Integer, Integer> keys) throws java.io.IOException;
    /** gives the lights back */
    @Override void close();

    /** Every key we light: {row, column} on a full keyboard, 6 by 22. */
    Map<Integer, int[]> PLACES = places();
    /** what OpenRGB calls them */
    Map<String, Integer> NAMES = names();

    private static Map<Integer, int[]> places() {
        Map<Integer, int[]> m = new LinkedHashMap<>();
        m.put(256, new int[]{0, 1});
        for (int i = 0; i < 12; i++) m.put(290 + i, new int[]{0, 3 + i});
        row(m, 1, 1, 96, 49, 50, 51, 52, 53, 54, 55, 56, 57, 48, 45, 61, 259);
        row(m, 2, 1, 258, 81, 87, 69, 82, 84, 89, 85, 73, 79, 80, 91, 93, 92);
        row(m, 3, 1, 280, 65, 83, 68, 70, 71, 72, 74, 75, 76, 59, 39, -1, 257);
        row(m, 4, 1, 340, -1, 90, 88, 67, 86, 66, 78, 77, 44, 46, 47, -1, 344);
        row(m, 5, 1, 341, 343, 342, -1, -1, -1, 32);
        row(m, 5, 11, 346, -1, 348, 345, 263, 264, 262);
        m.put(265, new int[]{4, 16});
        row(m, 1, 15, 260, 268, 266); row(m, 2, 15, 261, 269, 267);
        return m;
    }
    private static void row(Map<Integer, int[]> m, int row, int col, int... keys) { for (int k : keys) { if (k > 0) m.put(k, new int[]{row, col}); col++; } }
    private static Map<String, Integer> names() {
        Map<String, Integer> m = new HashMap<>();
        for (int c = 'A'; c <= 'Z'; c++) m.put("Key: " + (char) c, c);
        for (int c = '0'; c <= '9'; c++) m.put("Key: " + (char) c, c);
        for (int i = 1; i <= 12; i++) m.put("Key: F" + i, 289 + i);
        Object[] o = {"Escape", 256, "`", 96, "-", 45, "=", 61, "Backspace", 259, "Tab", 258, "[", 91, "]", 93, "\\ (ANSI)", 92, "\\", 92, "Caps Lock", 280, ";", 59, "'", 39, "Enter", 257, "Enter (ISO)", 257, "Left Shift", 340, "Right Shift", 344, ",", 44, ".", 46, "/", 47,
            "Left Control", 341, "Left Windows", 343, "Left Alt", 342, "Space", 32, "Right Alt", 346, "Menu", 348, "Right Control", 345, "Left Arrow", 263, "Down Arrow", 264, "Right Arrow", 262, "Up Arrow", 265, "Insert", 260, "Delete", 261, "Home", 268, "End", 269, "Page Up", 266, "Page Down", 267};
        for (int i = 0; i < o.length; i += 2) m.put("Key: " + o[i], (Integer) o[i + 1]);
        return m;
    }
}
