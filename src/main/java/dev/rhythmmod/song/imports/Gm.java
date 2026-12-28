package dev.rhythmmod.song.imports;

/** Which of the mod's instruments plays a General MIDI program. */
final class Gm {
    static String instrument(int program) {
        if (program < 0) return "piano";
        if (program == 9 || program == 11 || program >= 12 && program <= 14 || program == 8 || program == 10) return "xylophone";
        if (program == 105) return "banjo";
        if (program == 46) return "harp";
        if (program == 21 || program == 23) return "accordion";
        if (program == 57) return "trombone";
        if (program == 79) return "ocarina";
        if (program >= 52 && program <= 54 || program == 85 || program == 91) return "microphone";
        if (program >= 42 && program <= 43) return "cello";
        return switch (program / 8) {
            case 0, 2 -> "piano";
            case 3 -> program < 26 ? "acoustic_guitar" : "electric_guitar";
            case 4 -> "bass_guitar";
            case 5, 6 -> "violin";
            case 7 -> "trumpet";
            case 8 -> "saxophone";
            case 9 -> "flute";
            case 10 -> "keytar";
            case 11 -> "launchpad";
            case 12 -> "theremin";
            case 13 -> "harp";
            case 14 -> "drum_kit";
            default -> "dj_deck";
        };
    }
    private static final String[] FAMILY = {"Piano", "Bells", "Organ", "Guitar", "Bass", "Strings", "Ensemble", "Brass", "Reeds", "Flute", "Synth lead", "Synth pad", "Effects", "World", "Percussion", "Sounds"};
    static String name(int program) { return program < 0 ? "Piano" : FAMILY[program / 8]; }
    private Gm() {}
}
