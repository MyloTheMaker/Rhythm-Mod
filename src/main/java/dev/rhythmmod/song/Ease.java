package dev.rhythmmod.song;

/** How something gets from here to there. The names are the ones everybody uses: InOutSine, OutBack... */
public final class Ease {
    public static double at(String name, double x) {
        x = Math.max(0, Math.min(1, x));
        if (name == null || name.equals("Linear") || name.isEmpty()) return x;
        if (name.endsWith("Flash")) { double k = 1 - Math.abs(((x * 3) % 1) * 2 - 1); return x >= 1 ? 1 : name.equals("InFlash") ? k * x : name.equals("OutFlash") ? k * (1 - x) + x : k; }
        if (name.startsWith("InOut")) { String n = name.substring(5); return x < .5 ? in(n, x * 2) / 2 : 1 - in(n, 2 - x * 2) / 2; }
        if (name.startsWith("Out")) return 1 - in(name.substring(3), 1 - x);
        if (name.startsWith("In")) return in(name.substring(2), x);
        return x;
    }
    private static double in(String n, double x) {
        if (x <= 0) return 0;
        if (x >= 1) return 1;
        return switch (n) {
            case "Sine" -> 1 - Math.cos(x * Math.PI / 2);
            case "Quad" -> x * x;
            case "Cubic" -> x * x * x;
            case "Quart" -> x * x * x * x;
            case "Quint" -> x * x * x * x * x;
            case "Expo" -> Math.pow(2, 10 * x - 10);
            case "Circ" -> 1 - Math.sqrt(1 - x * x);
            case "Back" -> 2.70158 * x * x * x - 1.70158 * x * x;
            case "Elastic" -> -Math.pow(2, 10 * x - 10) * Math.sin((x * 10 - 10.75) * 2 * Math.PI / 3);
            case "Bounce" -> 1 - bounce(1 - x);
            default -> x;
        };
    }
    private static double bounce(double x) {
        if (x < 1 / 2.75) return 7.5625 * x * x;
        if (x < 2 / 2.75) return 7.5625 * (x -= 1.5 / 2.75) * x + .75;
        if (x < 2.5 / 2.75) return 7.5625 * (x -= 2.25 / 2.75) * x + .9375;
        return 7.5625 * (x -= 2.625 / 2.75) * x + .984375;
    }
    private Ease() {}
}
