package dev.rhythmmod.song;

/**
 * Something that happens during a song besides its notes. a and b depend on the type:
 * flash (text colour, a seconds), fade (text colour, a seconds, b how dark from now on), shake (a seconds, b how hard), zoom (a how much, a short push),
 * zoomto (a how close, b seconds), speed (a times as fast, b seconds to get there), singer (who = part, text = who sings it now), pose (who, text = which),
 * overlay (text which, a seconds or 0 for good, b how strong, 0 = off), picture (text file, a seconds or 0 for good, b how strong), text (text, a seconds),
 * flip (a 1 = upside down), swap (a 1 = the sides change places), hud (a how visible, b seconds), spin (a turns, b seconds), tilt (a degrees, b seconds),
 * wobble (a how much, 0 = off), kiai (a 1 = the chorus), section (text), alt (who, a 1 = on)
 */
public record Cue(double time, String type, String who, String text, double a, double b) {
    public Cue(double time, String type, double a, double b) { this(time, type, "", "", a, b); }
    public Cue at(double t) { return new Cue(t, type, who, text, a, b); }
}
