package dev.rhythmmod.client;

import com.mojang.authlib.GameProfile;
import dev.rhythmmod.Chunk;
import dev.rhythmmod.Msg;
import dev.rhythmmod.RhythmMod;
import dev.rhythmmod.song.Chart;
import dev.rhythmmod.song.Kind;
import dev.rhythmmod.song.Note;
import dev.rhythmmod.song.Part;
import dev.rhythmmod.song.Run;
import dev.rhythmmod.song.Song;
import dev.rhythmmod.song.Store;
import dev.rhythmmod.song.Synth;
import dev.rhythmmod.song.SynthTrack;
import dev.rhythmmod.song.Twists;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** The song being played (or about to be), and the group it's played in. One at a time. */
public final class Session {
    public static final UUID BOT = UUID.nameUUIDFromBytes("rhythmmod bot".getBytes(StandardCharsets.UTF_8));

    /** Somebody playing in this song. */
    public static final class Player {
        public UUID id;
        public String name, instrument;
        public int side;
        public Part part;
        public Run run;
        /** what their own game says (ours counts along between messages) */
        public int score, combo;
        public double health = .5, acc = 1;
        public boolean me, bot;
        /** when each lane was last pressed / missed, for the lights */
        public long[] lit, down;
        public Run.Judge said;
        public long saidAt, missedAt;
        PoseSet poses = new PoseSet();
        double[] botMiss;
        /** the last lights that already had their sparks, and the sparks */
        long[] burst;
        final List<double[]> sparks = new ArrayList<>();
        /** on rails: where the targets are, when each was hit (ns), what was fired (x, y, when, 1 = hit 2 = shouldn't have 0 = nothing), and where the last one was */
        dev.rhythmmod.song.Rails rails;
        long[] gone;
        final List<double[]> shots = new ArrayList<>();
        double lastX, lastY;
        /** what the song does to their notes: upside down (0 to 1), swaying (0 to 1), and the player's own twists */
        double flip, wave;
        java.util.Set<String> twists = java.util.Set.of();
        long ouchAt;
        /** who they are right now, when the song changes singers */
        String singer = "";
        /** how much of the notes is hidden, when a song wants them played from memory */
        double veil;
        long singerAt;
        boolean alt;
        /** the level a song from A Dance of Fire and Ice came from */
        Scene scene;
        final java.util.Set<String> known = new java.util.HashSet<>();
        int next;
    }

    // the group
    public static CompoundTag lobby;
    /** a menu closed the group's screen on purpose */
    private static String asked = "";
    /** the group whose screen has been opened already */
    private static int shown = -1;
    private static byte[][] coming;
    private static int got;
    public static double download = -1;
    private static byte[] sending;
    private static int sent;

    // the show
    public static Song song;
    public static Chart chart;
    public static final Map<UUID, Player> players = new LinkedHashMap<>();
    public static Player me;
    public static SongPlayer sound;
    /** the mod plays for you; helped = it did so at some point in this song */
    public static boolean auto, helped;
    public static boolean on, loading, solo, local, watching, failed, over, turns;
    public static String mode = "solo", diff = "";
    /** the next of the song's events to act on, and its pictures */
    private static int cue;
    static final Map<String, net.minecraft.resources.ResourceLocation> PICTURES = new java.util.HashMap<>();
    static final Map<String, int[]> SIZES = new java.util.HashMap<>();
    /** how the song's own level looks, when it has one */
    static Scene scene;
    /** where to begin when a chart is tried out in the editor (ms) */
    static double start;
    /** the game style the song itself switched to, "" = the one you picked */
    static String styled = "";
    static boolean testing() { return song != null && EditorScreen.ID.equals(song.id); }
    /** when Overdrive last began */
    static long boosted;
    public static Vec3 center = Vec3.ZERO;
    public static float yaw;
    public static double rate = 1;
    public static CompoundTag results;
    private static int generation;
    private static Npc botBody;
    private static final IntArrayList hits = new IntArrayList(), downs = new IntArrayList(), ups = new IntArrayList();
    private static boolean told;

    private static Minecraft mc() { return Minecraft.getInstance(); }
    public static boolean canTalk() { return mc().getConnection() != null && ClientPlayNetworking.canSend(Msg.TYPE); }
    public static void send(Msg m) { if (canTalk()) ClientPlayNetworking.send(m); }

    // ---------------------------------------------------------------- the group

    public static List<CompoundTag> members() { List<CompoundTag> l = new ArrayList<>(); if (lobby != null) for (Tag t : lobby.getList("members", Tag.TAG_COMPOUND)) l.add((CompoundTag) t); return l; }
    public static CompoundTag mine() { for (CompoundTag m : members()) if (m.getUUID("id").equals(mc().player.getUUID())) return m; return new CompoundTag(); }
    public static boolean host() { return lobby != null && mc().player != null && lobby.getUUID("host").equals(mc().player.getUUID()); }
    public static void leave() { send(Msg.of("leave")); lobby = null; stop(); }

    public static void receive(Msg m) {
        CompoundTag t = m.tag();
        // a song only this game knows about (the tutorial): late news about the one before doesn't touch it
        if (local && song != null && List.of("closed", "go", "results").contains(m.kind())) { if (m.kind().equals("closed")) lobby = null; return; }
        switch (m.kind()) {
            case "lobby" -> {
                boolean fresh = shown != t.getInt("id");
                lobby = t;
                fetch();
                if (!t.getString("mode").equals("solo") && fresh && !on) { shown = t.getInt("id"); if (!(mc().screen instanceof LobbyScreen)) mc().setScreen(new LobbyScreen()); }
                if (mc().screen instanceof LobbyScreen s) s.refresh();
            }
            case "closed" -> { lobby = null; if (mc().screen instanceof LobbyScreen) mc().setScreen(null); if (!over) stop(); }
            case "upload" -> upload(t.getString("hash"));
            case "note" -> say(t.getString("text"));
            case "list" -> { if (mc().screen instanceof GroupsScreen g) g.show(t.getList("list", Tag.TAG_COMPOUND)); }
            case "prepare" -> prepare(t);
            case "go" -> { if (song != null && !on && sound != null) go(); }
            case "hits" -> hits(t);
            case "bow" -> { UUID u = t.getUUID("who"); if (local && song != null && players.containsKey(u)) break; if (t.getString("how").equals("stop")) Performers.stop(u); else Performers.end(u, t.getString("how")); }
            case "results" -> { if (solo && me != null) return; // done() already did it, and the next song of a week may be on by now
                results = t; over = true; finish(); }
            default -> { }
        }
    }
    static void say(String s) { if (mc().player != null) mc().player.displayClientMessage(Component.literal(s), true); }

    /** Gets the group's song if it isn't here. */
    private static void fetch() {
        String h = lobby.getString("hash");
        if (h.isEmpty() || mine().getBoolean("have")) return;
        if (Library.get(h) != null) { if (!asked.equals("have" + h)) { asked = "have" + h; send(Msg.of("have").with("hash", h)); } return; }
        if (asked.equals(h)) return;
        asked = h;
        coming = null;
        got = 0;
        download = 0;
        send(Msg.of("need").with("hash", h));
    }
    public static void chunk(Chunk c) {
        if (lobby == null || !c.song().equals(lobby.getString("hash")) || c.count() < 1 || c.count() > Chunk.count(Store.MAX_PACK)) return;
        if (c.index() == 0) { coming = new byte[c.count()][]; got = 0; }
        if (coming == null || c.count() != coming.length || c.index() != got) return;
        coming[got++] = c.data();
        download = got / (double) coming.length;
        if (got < coming.length) return;
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        for (byte[] b : coming) o.writeBytes(b);
        coming = null;
        String h = c.song();
        Library.receive(h, o.toByteArray(), () -> { download = -1; asked = "have" + h; send(Msg.of("have").with("hash", h)); });
    }
    private static void upload(String h) {
        Library.Entry e = Library.get(h);
        if (e == null || e.folder() == null) return;
        CompletableFuture.supplyAsync(() -> { try { return Store.pack(e.folder()); } catch (Exception x) { mc().execute(() -> say("Can't share it: " + x.getMessage())); return null; } }).thenAccept(b -> mc().execute(() -> { sending = b; sent = 0; }));
    }

    // ---------------------------------------------------------------- getting ready

    /** Starts a song for one player. Goes through the server when it has the mod, so others can see it; otherwise it's just for you. */
    public static void playSolo(Library.Entry e, String diff, String part, String instrument, double speed, boolean takeTurns, net.minecraft.core.BlockPos stage) {
        CompoundTag t = Msg.of("create").with("mode", "solo").with("diff", diff).with("hash", e.song().id).with("rate", speed).with("turns", takeTurns).with("song", Library.about(e.song())).tag();
        CompoundTag m = new CompoundTag();
        m.putString("part", part);
        m.putString("instrument", instrument);
        m.put("poses", PoseSet.of(instrument).tag());
        t.put("me", m);
        if (stage != null) t.putLong("stage", stage.asLong());
        if (!e.song().id.equals(EditorScreen.ID)) start = 0;
        if (canTalk() && !e.song().id.equals(Tutorial.ID) && !e.song().id.equals(EditorScreen.ID)) { send(new Msg(t)); return; }
        ListTag l = new ListTag();
        m.putUUID("id", mc().player.getUUID());
        m.putString("name", mc().player.getGameProfile().getName());
        m.putInt("side", 0);
        l.add(m);
        t.put("members", l);
        Vec3 p = mc().player.position();
        t.putDouble("x", p.x); t.putDouble("y", p.y); t.putDouble("z", p.z);
        t.putFloat("yaw", mc().player.getYRot());
        prepare(t);
        local = true;
    }

    private static void prepare(CompoundTag t) {
        if (mc().player == null) return;
        ListTag ms = t.getList("members", Tag.TAG_COMPOUND);
        UUID self = mc().player.getUUID();
        boolean mineToo = false;
        for (Tag x : ms) if (((CompoundTag) x).getUUID("id").equals(self)) mineToo = true;
        CompoundTag about = t.getCompound("song"), diff = about.getCompound("diffs").getCompound(t.getString("diff"));
        for (Tag x : ms) {
            CompoundTag c = (CompoundTag) x;
            if (c.getInt("side") == 2) continue;
            int lanes = 4;
            for (Tag p : diff.getList("parts", Tag.TAG_COMPOUND)) if (((CompoundTag) p).getString("id").equals(c.getString("part"))) lanes = ((CompoundTag) p).getInt("lanes");
            Performers.start(c.getUUID("id"), c.getString("instrument"), about.getDouble("bpm") * Math.max(.5, t.getDouble("rate")), lanes, PoseSet.read(c.getCompound("poses")));
        }
        if (!mineToo) return; // just passing by
        stop();
        for (Tag x : ms) { CompoundTag c = (CompoundTag) x; if (c.getInt("side") != 2) Performers.start(c.getUUID("id"), c.getString("instrument"), about.getDouble("bpm"), 4, PoseSet.read(c.getCompound("poses"))); }
        Library.Entry e = Library.get(t.getString("hash"));
        if (e == null || !e.song().charts.containsKey(t.getString("diff"))) { send(Msg.of("loaded")); return; }
        mode = t.getString("mode");
        solo = mode.equals("solo");
        Session.diff = t.getString("diff");
        cue = 0;
        styled = "";
        java.util.Set<String> twists = Tutorial.ID.equals(e.song().id) || EditorScreen.ID.equals(e.song().id) || !mineToo ? java.util.Set.of() : twists(e.song(), solo);
        song = Twists.apply(e.song(), twists, solo);
        chart = song.charts.get(Session.diff);
        for (var q : song.cues) if (q.time() < 5 && q.type().equals("style")) styled = q.text(); // right from the countdown
        local = false;
        turns = t.getBoolean("turns") && !chart.parts.containsKey("opponent");
        rate = Math.max(.5, Math.min(2, t.getDouble("rate")));
        center = new Vec3(t.getDouble("x"), t.getDouble("y"), t.getDouble("z"));
        yaw = t.getFloat("yaw");
        players.clear();
        results = null;
        over = failed = told = false;
        auto = helped = solo && Config.now.botplay && !Tutorial.ID.equals(song.id);
        me = null;
        for (Tag x : ms) {
            CompoundTag c = (CompoundTag) x;
            if (c.getInt("side") == 2) continue;
            Player p = player(c.getUUID("id"), c.getString("name"), c.getString("instrument"), c.getInt("side"), c.getString("part"));
            p.poses = PoseSet.read(c.getCompound("poses"));
            if (p.id.equals(self)) { me = p; p.me = true; p.twists = twists; either(); }
        }
        watching = me == null;
        opponent();
        for (Player p : players.values()) Performers.start(p.id, p.instrument, song.bpmAt(0), p.part.lanes, p.poses);
        loading = true;
        int gen = ++generation;
        Song s = song;
        boolean backwards = solo && twists.contains("backwards");
        pictures(e, s, gen);
        Scene.Raw[] raw = {null};
        boolean looks = me != null && !backwards && Scene.wanted(e, s);
        CompletableFuture.supplyAsync(() -> { if (looks) raw[0] = Scene.read(e); return tracks(e, s, backwards); }).whenComplete((tracks, err) -> mc().execute(() -> {
            if (gen != generation) { if (raw[0] != null) raw[0].close(); return; }
            if (raw[0] != null && me != null) { me.scene = scene = new Scene(raw[0]); }
            loading = false;
            if (err != null) { RhythmMod.LOG.error("Loading {}", s.title, err); say("Couldn't load the music: " + (err.getCause() == null ? err : err.getCause()).getMessage()); }
            sound = new SongPlayer(tracks == null ? List.of() : tracks, start > 0 ? start - 1800 * rate : -3000 * rate, rate);
            if (start > 0) for (Player p : players.values()) p.run.begin(start - 20);
            if (local) go(); else send(Msg.of("loaded"));
        }));
        if (!watching) mc().setScreen(new PlayScreen());
        else if (mc().screen instanceof LobbyScreen) mc().setScreen(null);
    }

    /** The player's twists, and two buttons where that's what the song is played with: a bare Wii Remote, or the style that's made for it. */
    static java.util.Set<String> twists(Song s, boolean alone) {
        java.util.Set<String> l = new java.util.TreeSet<>(Config.now.twists);
        boolean opening = s.cues.stream().anyMatch(c -> c.time() < 5 && c.type().equals("style"));
        String first = Config.now.style;
        for (var c : s.cues) if (c.time() < 5 && c.type().equals("style")) first = c.text();
        if (first.equals(Styles.Style.RAILS.id) && !(s.scene && Config.now.scene > 0)) { l.remove("two"); if (alone) l.add("rails"); return l; }
        if (alone && !(s.scene && Config.now.scene > 0) && (Config.now.wiiTwo && Pad.wii && Pad.active() && dev.rhythmmod.client.devices.Wii.bare() || !opening && Config.now.style.equals(Styles.Style.LIVE.id))) l.add("two");
        return l;
    }

    /** Double notes, for those who asked for one key to be enough, and for those who only have one gun. */
    private static void either() { if ((Config.now.either || Styles.now() == Styles.Style.RAILS) && !Tutorial.ID.equals(song.id)) me.run.either(); }

    private static Player player(UUID id, String name, String instrument, int side, String part) {
        Player p = new Player();
        p.id = id; p.name = name; p.instrument = instrument; p.side = side;
        Part x = chart.parts.getOrDefault(part, chart.parts.values().iterator().next());
        p.part = turns && !solo ? Run.turns(song, x, side) : x;
        p.run = new Run(p.part);
        p.lit = new long[p.part.lanes];
        p.down = new long[p.part.lanes];
        players.put(id, p);
        return p;
    }

    /** Someone to play against when there's nobody: always for songs with an opponent, and in battles with an empty side. */
    private static void opponent() {
        boolean empty = players.values().stream().noneMatch(p -> p.side == 1), duel = chart.parts.containsKey("player") && chart.parts.containsKey("opponent");
        if (me == null || !(mode.equals("battle") && empty || solo && duel)) return;
        String part = !duel ? me.part.id : me.part.id.equals("opponent") ? "player" : "opponent";
        String inst = chart.parts.get(part).instrument;
        String foe = Npc.foe(song, part);
        Player b = player(BOT, foe, RhythmMod.INSTRUMENTS.containsKey(inst) ? inst : "microphone", 1, part);
        b.bot = true;
        Random r = new Random(7);
        b.botMiss = new double[b.run.notes.size()];
        for (int i = 0; i < b.botMiss.length; i++) b.botMiss[i] = r.nextDouble();
        try {
            if (mc().level == null) return;
            double a = Math.toRadians(yaw);
            Vec3 from = me.id.equals(mc().player.getUUID()) ? mc().player.position() : center;
            Vec3 at = from.add(-Math.cos(a) * 4.6, 0, -Math.sin(a) * 4.6);
            botBody = new Npc(mc().level, new GameProfile(BOT, "Rhythm Bot"), foe);
            for (double dy : new double[]{0, 1, -1, 2, -2}) if (mc().level.noCollision(botBody.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(at.add(0, dy, 0)))) { at = at.add(0, dy, 0); break; }
            float turn = yaw - (mode.equals("battle") ? 32 : 25);
            botBody.setId(-77_041);
            botBody.moveTo(at.x, at.y, at.z, turn, 0);
            botBody.yBodyRot = botBody.yBodyRotO = botBody.yHeadRot = botBody.yHeadRotO = turn;
            botBody.setOldPosAndRot();
            botBody.setNoGravity(true);
            mc().level.addEntity(botBody);
        } catch (RuntimeException e) { RhythmMod.LOG.warn("No body for the bot: {}", e.toString()); botBody = null; }
    }

    /** Decodes the recordings and plays the written notes. Away from the game's thread. */
    static List<SongPlayer.Track> tracks(Library.Entry e, Song s, boolean backwards) {
        List<SongPlayer.Track> out = new ArrayList<>();
        java.util.Set<String> have = new java.util.HashSet<>();
        for (Song.Stem st : s.stems) try { out.add(new SongPlayer.Track(st.part, turned(Pcm.read(st.file, Files.readAllBytes(e.folder().resolve(st.file))), s.length, backwards))); } catch (Exception x) { RhythmMod.LOG.warn("Skipped {}", st.file, x); have.add(st.file + ": " + x.getMessage()); }
        if (out.isEmpty() && !have.isEmpty()) throw new IllegalStateException(have.iterator().next());
        Map<String, List<SynthTrack>> groups = new LinkedHashMap<>();
        for (SynthTrack t : s.synth) groups.computeIfAbsent(t.part == null ? "" : t.part, k -> new ArrayList<>()).add(t);
        groups.forEach((k, v) -> out.add(new SongPlayer.Track(k.isEmpty() ? null : k, new Pcm(Synth.render(v, s.length), 1, Synth.RATE))));
        return out;
    }

    private static Pcm turned(Pcm p, double length, boolean backwards) { return backwards ? p.backwards(length) : p; }
    /** The pictures a mod shows over the song. */
    private static void pictures(Library.Entry e, Song s, int gen) {
        for (var l : PICTURES.values()) mc().getTextureManager().release(l);
        PICTURES.clear();
        SIZES.clear();
        if (e.folder() == null || s.pictures.isEmpty()) return;
        for (String f : s.pictures) CompletableFuture.supplyAsync(() -> { try (var in = Files.newInputStream(e.folder().resolve(f))) { return com.mojang.blaze3d.platform.NativeImage.read(in); } catch (Exception x) { RhythmMod.LOG.warn("Skipped the picture {}: {}", f, x.toString()); return null; } }).thenAccept(i -> mc().execute(() -> {
            if (i == null) return;
            if (gen != generation || i.getWidth() > 8192 || i.getHeight() > 8192) { i.close(); return; }
            SIZES.put(f, new int[]{i.getWidth(), i.getHeight()});
            PICTURES.put(f, mc().getTextureManager().register("rhythmmod_picture", new net.minecraft.client.renderer.texture.DynamicTexture(i)));
        }));
    }

    /** What the song's events do to the people in it. What they do to the screen is up to Show. */
    private static void cues(double t) {
        for (; cue < song.cues.size() && song.cues.get(cue).time() <= t; cue++) {
            dev.rhythmmod.song.Cue c = song.cues.get(cue);
            if (c.type().equals("style") && (Config.now.effects > 0 || Secret.is(song))) styled = c.text();
            if (Config.now.effects == 0 || !List.of("singer", "pose", "alt").contains(c.type())) continue;
            for (Player p : players.values()) {
                if (!p.part.id.equals(c.who())) continue;
                if (c.type().equals("alt")) p.alt = c.a() > 0;
                if (c.type().equals("pose")) {
                    String a = c.text().toLowerCase();
                    Performers.pose(p.id, a.contains("left") ? "left" : a.contains("down") ? "down" : a.contains("up") ? "up" : a.contains("right") ? "right" : a.contains("miss") || a.contains("hurt") || a.contains("scared") || a.contains("hit") ? "miss" : "middle");
                }
                if (c.type().equals("singer")) {
                    boolean first = p.known.add(c.text());
                    p.singer = c.text();
                    p.singerAt = System.nanoTime();
                    if (first && !c.text().isEmpty()) { Performers.pose(p.id, "middle"); puff(p, colorOf(c.text())); }
                }
            }
        }
        for (Player p : players.values()) {
            // the ones with a skin of their own don't need to glow to be somebody else
            if (p.bot && botBody != null) botBody.who = !p.singer.isEmpty() && Npc.known(p.singer) ? p.singer : p.name;
            Performers.aura(p.id, p.run.boosting(t) ? Overdrive.GOLD : p.singer.isEmpty() || p.bot && Npc.known(p.singer) && !Npc.mirror(p.singer) ? 0 : colorOf(p.singer));
        }
    }
    static int colorOf(String who) { return new int[]{0xFF4A5E, 0xB45CFF, 0x35D6FF, 0x74E84A, 0xFFA23A, 0xFF4FA3, 0x4A7DFF, 0xFFE04A, 0x3BE0B0, 0xF08CFF}[Math.floorMod(who.toLowerCase().hashCode() * 31 >> 3, 10)]; }
    private static void puff(Player p, int c) {
        Vec3 v = whereIs(p, 1);
        if (v == null || mc().level == null) return;
        var dust = new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f((c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f), 1.7f);
        for (int i = 0; i < 70; i++) { double a = i * .7, r = .5 + i % 5 * .12; mc().level.addParticle(dust, v.x + Math.cos(a) * r, v.y + i * .03, v.z + Math.sin(a) * r, 0, .05, 0); if (i % 3 == 0) mc().level.addParticle(net.minecraft.core.particles.ParticleTypes.END_ROD, v.x, v.y + 1, v.z, Math.cos(a) * .12, .04, Math.sin(a) * .12); }
    }

    private static void go() {
        on = true;
        sound.play();
        mc().getMusicManager().stopPlaying();
    }

    // ---------------------------------------------------------------- playing

    /** Song time in ms, as it's heard (the delay setting is for headphones that lag behind). */
    public static double time() { return sound == null ? -3000 : sound.time() - Config.now.delay * rate; }
    public static double beat() { return song == null ? 0 : song.beatAt(time()); }
    static double beatOf(UUID u) { return on && song != null && players.containsKey(u) ? beat() : Double.NaN; }

    /** Every frame. */
    public static void frame() {
        if (sound == null || song == null) return;
        double t = time();
        sound.mix(part -> { for (Player p : players.values()) if (p.part.id.equals(part) && System.nanoTime() - p.missedAt < 900_000_000L && p.missedAt != 0) return true; return false; });
        if (!on || !sound.running()) return;
        cues(t);
        for (Player p : players.values()) {
            if (p.bot) bot(p, t);
            if (p.me && !failed) {
                if (auto) botplay(p, t);
                List<Integer> m = p.run.update(t);
                for (int i : m) { hits.add(i << 3 | 4); missed(p); Performers.miss(p.id); }
                p.score = p.run.score; p.combo = p.run.combo; p.health = p.run.health; p.acc = p.run.accuracy();
                if (Config.now.fail && !Tutorial.on() && p.run.health <= 0 && p.run.seen > 8) { failed = true; if (solo) { over = true; sound.pause(); } }
            } else if (!p.me) {
                // their notes are only missed when their game says so; holds end by themselves
                p.run.update(t, p.bot ? Run.LATE : 2500);
                if (p.bot) { p.score = p.run.score; p.combo = p.run.combo; p.acc = p.run.accuracy(); }
            }
        }
        if (Tutorial.on()) Tutorial.watch(t);
        if (!told && (t > song.length + 600 || failed && !solo)) done();
    }

    private static void bot(Player p, double t) {
        List<Note> n = p.run.notes;
        for (; p.next < n.size() && n.get(p.next).time() <= t; p.next++) {
            Note x = n.get(p.next);
            if (x.kind().avoid()) { p.run.miss(p.next); continue; }
            boolean duel = p.part.id.equals("opponent") || p.part.id.equals("player");
            if (!duel && p.botMiss[p.next] < .05) { p.run.miss(p.next); continue; }
            p.run.hit(p.next, duel || p.botMiss[p.next] > .35 ? Run.Judge.SICK : Run.Judge.GOOD);
            light(p, x);
            if (x.length() > 0) p.down[x.lane()] = System.nanoTime() + (long) (x.length() / rate * 1e6);
        }
        for (int l = 0; l < p.part.lanes; l++) if (p.down[l] != 0 && !p.run.held(l)) { p.down[l] = 0; Performers.release(p.id, l); }
    }
    /** Botplay: every note right on time. */
    private static void botplay(Player p, double t) {
        long now = System.nanoTime();
        List<Note> n = p.run.notes;
        for (int l = 0; l < p.part.lanes; l++) if (p.down[l] != 0 && !p.run.held(l) && now - p.down[l] > 90_000_000L) { p.down[l] = 0; ups.add(l); Performers.release(p.id, l); }
        for (int i = p.run.first(); i < n.size() && n.get(i).time() <= t; i++) {
            Note x = n.get(i);
            if (!p.run.waiting(i) || x.kind().avoid()) continue;
            p.run.hit(i, Run.Judge.SICK);
            hits.add(i << 3);
            downs.add(x.lane());
            p.said = Run.Judge.SICK;
            p.saidAt = now;
            light(p, x);
            p.down[x.lane()] = now;
        }
    }
    static void auto(boolean b) { if (!solo || me == null || Tutorial.on()) return; helped |= b; auto = false; for (int l = 0; l < me.part.lanes; l++) if (me.down[l] != 0) release(l); auto = b; }
    private static void light(Player p, Note n) { p.lit[n.lane()] = System.nanoTime(); p.missedAt = 0; if (n.kind() != Kind.QUIET) Performers.hit(p.id, n.lane(), n.length() > 0, p.alt || n.kind() == Kind.ALT); }
    /** A mine went off. */
    private static void ouch(Player p) { missed(p); p.ouchAt = System.nanoTime(); Performers.miss(p.id); if (p.me && mc().player != null) mc().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(), 1.6f, .5f)); }
    private static void missed(Player p) { p.missedAt = p.saidAt = System.nanoTime(); p.said = Run.Judge.MISS; }

    /** Overdrive: everything counts double for a while. */
    static void boost() {
        if (me == null || !on || failed || Tutorial.on() || !me.run.boost(time())) return;
        boosted = System.nanoTime();
        if (mc().player != null) mc().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.BEACON_POWER_SELECT, 1.4f));
    }
    /** In the styles with two kinds of notes: the lane each key really went to. */
    private static final int[] went = {0, 1, 2, 3, 4, 5, 6, 7, 8};

    /** You pressed a lane. */
    static void press(int lane) {
        if (me != null && lane < went.length) {
            went[lane] = lane;
            Styles.Style s = Styles.now();
            if (s.pairs() && !mode.equals("battle") && !auto) {
                double best = 1e9, bang = 1e9;
                for (int i = me.run.first(); i < me.run.notes.size(); i++) {
                    Note n = me.run.notes.get(i);
                    if (n.time() > time() + Run.LATE) break;
                    if (!me.run.waiting(i) || n.time() < time() - Run.LATE || n.kind().avoid() && (best < 1e9 || Math.abs(n.time() - time()) > 75) || Styles.kind(s, n.lane(), me.part.lanes) != Styles.kind(s, lane, me.part.lanes)) continue;
                    if (n.kind().avoid()) { if (bang == 1e9) { bang = n.time(); went[lane] = n.lane(); } continue; }
                    if (n.time() < best) { best = n.time(); went[lane] = n.lane(); }
                }
                lane = went[lane];
            }
        }
        if (me == null || !on || failed || auto || !sound.running() || lane >= me.part.lanes) return;
        me.down[lane] = System.nanoTime();
        downs.add(lane);
        boolean again = me.run.held(lane);
        int i = me.run.press(lane, time());
        if (i >= 0) {
            hits.add(i << 3 | me.run.last.ordinal());
            if (me.run.notes.get(i).kind().avoid()) { ouch(me); return; }
            me.said = me.run.last;
            me.saidAt = System.nanoTime();
            light(me, me.run.notes.get(i));
        } else if (!again) Performers.hit(me.id, lane, false);
    }
    // ---------------------------------------------------------------- on rails

    /** how long before its time a target comes into view (ms), the way it's drawn right now */
    static double ahead = 1700;
    static dev.rhythmmod.song.Rails rails(Player p) { if (p.rails == null) p.rails = new dev.rhythmmod.song.Rails(p.run.notes, p.part.lanes); return p.rails; }
    private static double off(int i, double t, double[] size) { double[] a = rails(me).at(i, me.run.waiting(i) ? Styles.far(me.run.notes.get(i), t, ahead) : 0, t); size[0] = a[2]; return Math.hypot(a[0] - Aim.x, a[1] - Aim.y); }
    /** Shoots at whatever the sight is on. */
    static void shoot() {
        if (me == null || !on || failed || auto || !sound.running()) return;
        double t = time(), reach = dev.rhythmmod.song.Rails.SIZE * Aim.help();
        int best = -1, bang = -1;
        double[] size = {1};
        for (int i = me.run.first(); i < me.run.notes.size(); i++) {
            Note n = me.run.notes.get(i);
            if (n.time() > t + Run.LATE) break;
            if (!me.run.waiting(i) || me.run.echo(i) || n.time() < t - Run.LATE) continue;
            double d = off(i, t, size);
            if (n.kind().avoid()) { if (bang < 0 && Math.abs(n.time() - t) <= 75 && d < dev.rhythmmod.song.Rails.SIZE) bang = i; continue; }
            if (d <= reach * Math.max(.75, size[0])) { best = i; break; }
        }
        if (best < 0) best = bang;
        if (best < 0) { var w = mc().getWindow(); me.shots.add(new double[]{w.getGuiScaledWidth() / 2.0 + Aim.x * w.getGuiScaledHeight() / 2.0, w.getGuiScaledHeight() / 2.0 + Aim.y * w.getGuiScaledHeight() / 2.0, System.nanoTime(), 0}); return; }
        Note n = me.run.notes.get(best);
        me.run.shoot(best, t);
        hits.add(best << 3 | me.run.last.ordinal());
        me.down[n.lane()] = System.nanoTime();
        downs.add(n.lane());
        if (n.kind().avoid()) { ouch(me); return; }
        me.said = me.run.last;
        me.saidAt = System.nanoTime();
        light(me, n);
    }
    /** Long ones have to be followed with the button down. */
    static void follow(boolean trigger) {
        if (me == null || !on || auto) return;
        double t = time();
        double[] size = {1};
        for (int l = 0; l < me.part.lanes; l++) {
            int i = me.run.holding(l);
            if (i >= 0) {
                boolean ok = trigger && off(i, t, size) <= dev.rhythmmod.song.Rails.SIZE * Math.max(1.8, Aim.help() * 1.5);
                if (!ok && !me.run.slipping(l)) me.run.release(l, t); else if (ok && me.run.slipping(l)) me.run.press(l, t);
            } else if (me.down[l] != 0 && System.nanoTime() - me.down[l] > 90_000_000L) { me.down[l] = 0; ups.add(l); Performers.release(me.id, l); }
        }
    }
    /** A stick is no mouse: the sight leans towards the next target when it's close. */
    static void pull(double k) {
        if (me == null || !on || auto) return;
        double t = time();
        double[] size = {1};
        for (int i = me.run.first(); i < me.run.notes.size(); i++) {
            Note n = me.run.notes.get(i);
            if (n.time() > t + 600) return;
            if (!me.run.waiting(i) || n.kind().avoid() || me.run.echo(i)) continue;
            if (off(i, t, size) > dev.rhythmmod.song.Rails.SIZE * 3.2) return;
            double[] a = rails(me).at(i, Styles.far(n, t, ahead), t);
            double q = 1 - Math.exp(-k);
            Aim.x += (a[0] - Aim.x) * q; Aim.y += (a[1] - Aim.y) * q;
            return;
        }
    }

    static void release(int lane) {
        if (lane < went.length) lane = went[lane];
        if (me == null || lane >= me.part.lanes || auto && me.down[lane] != 0 && me.run.held(lane)) return;
        me.down[lane] = 0;
        ups.add(lane);
        me.run.release(lane, time());
        Performers.release(me.id, lane);
    }

    /** Somebody else hit or missed something. */
    private static void hits(CompoundTag t) {
        UUID u = t.getUUID("who");
        Player p = players.get(u);
        if (p != null && !p.me) {
            for (int x : t.getIntArray("n")) {
                int i = x >> 3, j = x & 7;
                if (i < 0 || i >= p.run.notes.size() || j > 5) continue;
                if (j == 5) { p.run.pass(i); continue; }
                Note n = p.run.notes.get(i);
                if (j == 4 && n.kind().avoid()) { p.run.hit(i, Run.Judge.BAD); ouch(p); } else if (j == 4) { p.run.miss(i); missed(p); Performers.miss(u); } else { p.run.hit(i, Run.Judge.values()[j]); p.said = p.run.last; p.saidAt = System.nanoTime(); light(p, n); }
            }
            for (int l : t.getIntArray("u")) if (l >= 0 && l < p.part.lanes) { p.run.release(l, time()); Performers.release(u, l); }
            p.score = t.getInt("score"); p.combo = t.getInt("combo"); p.health = t.getDouble("health"); p.acc = t.getDouble("acc");
        } else if (p == null) {
            for (int l : t.getIntArray("l")) Performers.hit(u, l, true);
            for (int l : t.getIntArray("u")) Performers.release(u, l);
        }
    }

    private static void done() {
        told = true;
        if (me == null) { if (local) stop(); return; }
        int[] c = me.run.counts;
        Msg m = Msg.of("done").with("score", me.run.score).with("best", me.run.best).with("acc", me.run.accuracy()).with("grade", failed ? "F" : me.run.grade()).with("failed", failed)
            .with("sick", c[0]).with("good", c[1]).with("ok", c[2]).with("bad", c[3]).with("miss", c[4]);
        if (!local) { send(m); if (!solo) return; }
        CompoundTag r = m.tag().copy(), all = new CompoundTag();
        r.putUUID("id", me.id); r.putString("name", me.name); r.putInt("side", 0); r.putString("instrument", me.instrument);
        ListTag l = new ListTag();
        l.add(r);
        all.put("list", l); all.putString("mode", "solo"); all.putInt("winner", -1);
        results = all;
        over = true;
        Performers.end(me.id, failed || me.run.accuracy() < .5 ? "lose" : "win");
        if (players.containsKey(BOT)) Performers.end(BOT, failed || me.run.accuracy() < .5 ? "win" : "lose");
        finish();
    }
    /** The show's over: the results come up while everybody takes a bow. */
    private static void finish() {
        if (testing()) { stop(); mc().setScreen(EditorScreen.back); }
        else if (solo && Week.flow()) return;
        else if (Tutorial.on()) { stop(); mc().setScreen(new GuideScreen(null, 1)); }
        else if (mc().screen instanceof PlayScreen) mc().setScreen(new ResultsScreen(results, me));
        else if (watching) { // don't put a screen in front of somebody who's walking around
            CompoundTag top = null;
            for (Tag x : results.getList("list", Tag.TAG_COMPOUND)) if (top == null || ((CompoundTag) x).getInt("score") > top.getInt("score")) top = (CompoundTag) x;
            if (top != null) say("Best of the show: " + top.getString("name") + " with " + String.format("%,d", top.getInt("score")));
            stop();
        }
    }

    static void restart() {
        if (!solo || me == null || sound == null) return;
        sound.seek(start > 0 ? start - 1500 * rate : -2000 * rate);
        failed = over = told = false;
        helped = auto;
        cue = 0;
        styled = "";
        for (Player p : players.values()) { p.run = new Run(p.part); if (p.me) either(); p.score = p.combo = p.next = 0; p.health = .5; p.acc = 1; p.said = null; p.missedAt = 0; p.singer = ""; p.alt = false; p.known.clear(); if (start > 0) p.run.begin(start - 20); java.util.Arrays.fill(p.down, 0); Performers.start(p.id, p.instrument, song.bpmAt(0), p.part.lanes, p.poses); }
        sound.play();
    }

    /** Puts everything away. */
    public static void stop() {
        generation++;
        if (sound != null) sound.close();
        sound = null;
        on = loading = false;
        for (UUID u : players.keySet()) Performers.stop(u);
        players.clear();
        me = null;
        watching = false;
        song = null;
        if (scene != null) scene.close();
        scene = null;
        styled = "";
        for (var l : PICTURES.values()) mc().getTextureManager().release(l);
        PICTURES.clear();
        SIZES.clear();
        if (botBody != null && mc().level != null) mc().level.removeEntity(botBody.getId(), Entity.RemovalReason.DISCARDED);
        botBody = null;
        hits.clear(); downs.clear(); ups.clear();
    }

    /** Twenty times a second. */
    static void tick() {
        Week.tick();
        if ((song != null && me != null || mc().screen instanceof TalkScreen) && mc().player != null) {
            if (mc().player.tickCount % 40 == 0) send(Msg.of("busy")); // mobs leave you alone meanwhile
            if (solo && song != null && mc().player.isDeadOrDying()) { Week.stop(); leave(); return; }
        }
        if (mc().level == null) { shown = -1; asked = ""; if (song != null || lobby != null) { lobby = null; stop(); } Performers.clear(); return; }
        if (me != null) { for (int i : me.run.let) hits.add(i << 3 | 5); me.run.let.clear(); }
        if (on) {
            if (me != null && !local && canTalk() && !(hits.isEmpty() && downs.isEmpty() && ups.isEmpty())) {
                Msg m = Msg.of("hits").with("score", me.score).with("combo", me.combo).with("health", me.health).with("acc", me.acc);
                m.tag().putIntArray("n", hits.toIntArray());
                m.tag().putIntArray("l", downs.toIntArray());
                m.tag().putIntArray("u", ups.toIntArray());
                send(m);
            }
            if (mc().level.getGameTime() % 10 == 0) mc().getSoundManager().stop(null, SoundSource.MUSIC);
        }
        hits.clear(); downs.clear(); ups.clear();
        if (me != null && mc().player != null && (on || loading)) { var p = mc().player; p.yBodyRot = p.getYRot(); p.yHeadRot = p.getYRot(); }
        // the song, on its way to the others
        for (int i = 0; i < 5 && sending != null; i++) {
            if (lobby == null || sent >= Chunk.count(sending.length)) { sending = null; break; }
            ClientPlayNetworking.send(Chunk.of(lobby.getString("hash"), sending, sent++));
        }
    }

    public static Vec3 whereIs(Player p, float partial) {
        if (p.bot) return botBody == null ? null : botBody.position();
        if (mc().level == null) return null;
        var e = mc().level.getPlayerByUUID(p.id);
        return e == null ? null : e.getPosition(partial);
    }
    private Session() {}
}
