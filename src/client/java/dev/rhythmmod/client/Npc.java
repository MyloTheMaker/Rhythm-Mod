package dev.rhythmmod.client;

import com.mojang.authlib.GameProfile;
import dev.rhythmmod.RhythmMod;
import dev.rhythmmod.song.Cue;
import dev.rhythmmod.song.Song;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.player.PlayerModelPart;

/** Somebody from the stories, on the stage or in a conversation. */
final class Npc extends RemotePlayer {
    static final String BOT = "Rhythm Bot", MIRROR = "Mirror You";
    private static final Map<String, PlayerSkin> SKINS = new java.util.HashMap<>();
    static {
        for (String s : new String[]{"vee", "nova", "juno", "cinder", "brook"}) skin(s, PlayerSkin.Model.SLIM);
        for (String s : new String[]{"echo", "otis", "moth", "virus", "glitch_king", "bot"}) skin(s, PlayerSkin.Model.WIDE);
        SKINS.put("rhythm_bot", SKINS.get("bot"));
        SKINS.put("sparks", SKINS.get("virus")); // what it calls itself in Loose Wires
    }
    private static void skin(String n, PlayerSkin.Model m) { SKINS.put(n, new PlayerSkin(RhythmMod.id("textures/entity/npc/" + n + ".png"), null, null, null, m, true)); }
    /** who you play against in the songs of the first two weeks; later ones say so themselves */
    private static final Map<String, String> FOES = Map.of("Warm Up", "Vee", "Backstage", "Vee", "Spotlight", "Nova", "Loose Wires", "Virus", "Channel Surfing", "Virus", "Glitch in the System", "Virus");

    String who;
    Npc(ClientLevel level, GameProfile p, String who) { super(level, p); this.who = who; }

    /** The skin of somebody from the stories. */
    static PlayerSkin skinOf(String who) { return SKINS.get(key(who)); }
    private static String key(String who) { return who.toLowerCase(Locale.ROOT).replace(' ', '_'); }
    static boolean mirror(String who) { return who.equalsIgnoreCase(MIRROR); }
    static boolean known(String who) { return mirror(who) || SKINS.containsKey(key(who)); }
    /** Who stands on the other side at the start of a song. */
    static String foe(Song s, String part) {
        if (!part.equals("opponent")) return BOT;
        for (Cue c : s.cues) if (c.type().equals("npc") && known(c.text())) return c.text();
        String n = s.artist.equals("Rhythm Mod") ? FOES.get(s.title) : null;
        return n == null ? BOT : n;
    }

    @Override public PlayerSkin getSkin() {
        var me = Minecraft.getInstance().player;
        if (mirror(who) && me != null) return me.getSkin();
        PlayerSkin s = SKINS.get(key(who));
        return s != null ? s : super.getSkin();
    }
    @Override public boolean isModelPartShown(PlayerModelPart p) { var me = Minecraft.getInstance().player; return !mirror(who) || me == null || me.isModelPartShown(p); }
}
