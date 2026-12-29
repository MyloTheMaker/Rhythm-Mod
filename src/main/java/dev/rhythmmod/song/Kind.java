package dev.rhythmmod.song;

/** Special notes. The number each has is what's saved, so new ones go at the end. */
public enum Kind {
    NORMAL,
    /** leave it alone: hitting it hurts */
    MINE,
    /** leave it alone: hitting it takes nearly everything */
    DEATH,
    /** missing it hurts a lot more than usual */
    MUST,
    /** gives energy back */
    HEAL,
    /** worth more, and fills Overdrive */
    GOLD,
    /** goes away from you first and comes back */
    BACK,
    /** fades out before it arrives */
    GHOST,
    /** changes lanes on its way */
    SWAP,
    /** another way of singing or playing it */
    ALT,
    /** the singer doesn't move for it */
    QUIET;
    public boolean avoid() { return this == MINE || this == DEATH; }
    static Kind of(int i) { return i > 0 && i < values().length ? values()[i] : NORMAL; }
}
