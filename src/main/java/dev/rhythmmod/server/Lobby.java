package dev.rhythmmod.server;

import dev.rhythmmod.Chunk;
import dev.rhythmmod.Msg;
import dev.rhythmmod.RhythmMod;
import dev.rhythmmod.song.Store;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** A group picking and playing a song together. One player alone is a lobby too. */
final class Lobby {
    enum State { OPEN, LOADING, PLAYING, BOWING }
    static final int A = 0, B = 1, AUDIENCE = 2, MAX = 16;

    static final class Member {
        final UUID id;
        final String name;
        int side = AUDIENCE;
        String part = "", instrument = "microphone";
        boolean ready, have, loaded, done;
        CompoundTag result = new CompoundTag(), poses = new CompoundTag();
        Vec3 from;
        float yaw, pitch;
        /** next piece of the song to send them, -1 = none */
        int next = -1;
        Member(ServerPlayer p) { id = p.getUUID(); name = p.getGameProfile().getName(); }
    }

    final int id;
    final MinecraftServer server;
    UUID host;
    ServerLevel level;
    Vec3 anchor;
    float yaw;
    boolean stage;
    String mode = "solo", diff = "", hash = "";
    boolean turns;
    double rate = 1;
    CompoundTag song = new CompoundTag();
    final List<Member> members = new ArrayList<>();
    State state = State.OPEN;
    private int timer;
    private double seconds;
    private byte[][] coming;
    private byte[] pack;
    private int got;

    Lobby(int id, ServerPlayer host) { this.id = id; server = host.server; this.host = host.getUUID(); level = host.serverLevel(); anchor = host.position(); yaw = host.getYRot(); }

    Member member(UUID u) { for (Member m : members) if (m.id.equals(u)) return m; return null; }
    ServerPlayer player(Member m) { return server.getPlayerList().getPlayer(m.id); }
    boolean performing(Member m) { return m.side != AUDIENCE; }
    private List<Member> side(int s) { return members.stream().filter(m -> m.side == s).toList(); }
    private boolean playing() { return state == State.LOADING || state == State.PLAYING; }

    // ---------------------------------------------------------------- talking

    void tell(Member m, Msg msg) { ServerPlayer p = player(m); if (p != null && ServerPlayNetworking.canSend(p, Msg.TYPE)) ServerPlayNetworking.send(p, msg); }
    void tellAll(Msg msg) { for (Member m : List.copyOf(members)) tell(m, msg); }
    /** The members and everybody close enough to see. */
    private void around(Msg msg, UUID except) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.getUUID().equals(except) || member(p.getUUID()) == null && (p.level() != level || p.position().distanceToSqr(anchor) > 72 * 72) || !ServerPlayNetworking.canSend(p, Msg.TYPE)) continue;
            ServerPlayNetworking.send(p, msg);
        }
    }

    void sync() { tellAll(new Msg(write("lobby"))); }

    CompoundTag write(String kind) {
        CompoundTag t = Msg.of(kind).with("id", id).with("mode", mode).with("diff", diff).with("hash", hash).with("turns", turns).with("rate", rate).with("song", song).with("state", state.name()).tag();
        t.putUUID("host", host);
        ListTag l = new ListTag();
        for (Member m : members) {
            CompoundTag c = new CompoundTag();
            c.putUUID("id", m.id);
            c.putString("name", m.name);
            c.putInt("side", m.side);
            c.putString("part", m.part);
            c.putString("instrument", m.instrument);
            c.put("poses", m.poses);
            c.putBoolean("ready", m.ready);
            c.putBoolean("have", m.have);
            l.add(c);
        }
        t.put("members", l);
        return t;
    }

    // ---------------------------------------------------------------- coming and going

    void add(ServerPlayer p, boolean watch) {
        Member m = new Member(p);
        members.add(m);
        if (!watch && !playing()) m.side = mode.equals("battle") && side(A).size() > side(B).size() ? B : mode.equals("solo") && !side(A).isEmpty() ? AUDIENCE : side(A).size() >= 8 ? AUDIENCE : A;
        if (performing(m)) m.part = freePart(m);
        sync();
        if (playing()) { m.side = AUDIENCE; sync(); }
    }

    /** True when nobody's left. */
    boolean remove(UUID u) {
        Member m = member(u);
        if (m == null) return members.isEmpty();
        back(m);
        members.remove(m);
        around(Msg.of("bow").with("who", net.minecraft.nbt.NbtUtils.createUUID(u)).with("how", "stop"), null);
        ServerPlayer p = server.getPlayerList().getPlayer(u);
        if (p != null && ServerPlayNetworking.canSend(p, Msg.TYPE)) ServerPlayNetworking.send(p, Msg.of("closed"));
        if (members.isEmpty()) return true;
        if (u.equals(host)) {
            host = members.get(0).id;
            if (pack == null) { coming = null; for (Member o : members) o.next = -1; if (!members.get(0).have) { hash = ""; song = new CompoundTag(); } }
        }
        sync();
        if (playing() && members.stream().noneMatch(this::performing)) finish(); else check();
        return false;
    }

    private CompoundTag diffTag() { return song.getCompound("diffs").getCompound(diff); }

    /** A part nobody on this side has yet: in a battle side A sings the player's and side B the opponent's, if the song has them. */
    private String freePart(Member me) {
        ListTag parts = diffTag().getList("parts", Tag.TAG_COMPOUND);
        List<String> ids = new ArrayList<>();
        for (Tag p : parts) ids.add(((CompoundTag) p).getString("id"));
        if (ids.isEmpty()) return "";
        if (mode.equals("battle") && ids.contains("player") && ids.contains("opponent")) return me.side == B ? "opponent" : "player";
        for (String i : ids) if (members.stream().noneMatch(m -> m != me && m.side == me.side && m.part.equals(i))) return i;
        return ids.get(0);
    }
    private boolean hasPart(String id) { for (Tag p : diffTag().getList("parts", Tag.TAG_COMPOUND)) if (((CompoundTag) p).getString("id").equals(id)) return true; return false; }

    // ---------------------------------------------------------------- what members ask for

    void handle(ServerPlayer p, CompoundTag t) {
        Member me = member(p.getUUID());
        if (me == null) return;
        boolean boss = me.id.equals(host);
        switch (t.getString("k")) {
            case "set" -> { if (boss && state == State.OPEN) set(t); }
            case "me" -> {
                if (state != State.OPEN) return;
                if (t.contains("side")) {
                    int s = Math.max(0, Math.min(2, t.getInt("side")));
                    if (s == B && !mode.equals("battle")) s = A;
                    if (s != AUDIENCE && s != me.side && side(s).size() >= (mode.equals("solo") ? 1 : mode.equals("battle") ? 4 : 8)) return;
                    me.side = s;
                    me.part = freePart(me);
                }
                if (t.contains("part") && hasPart(t.getString("part"))) me.part = t.getString("part");
                if (RhythmMod.INSTRUMENTS.containsKey(t.getString("instrument"))) me.instrument = t.getString("instrument");
                if (t.contains("poses") && t.getCompound("poses").sizeInBytes() < 24_000) me.poses = t.getCompound("poses").copy();
                if (t.contains("ready")) me.ready = t.getBoolean("ready");
                sync();
            }
            case "have" -> { if (t.getString("hash").equals(hash)) { me.have = true; me.next = -1; sync(); } }
            case "need" -> {
                if (!t.getString("hash").equals(hash) || hash.isEmpty() || boss) return;
                me.have = false;
                me.next = 0;
                if (pack == null && coming == null) { got = 0; coming = new byte[0][]; tell(member(host), Msg.of("upload").with("hash", hash)); }
            }
            case "start" -> { if (boss && state == State.OPEN) start(p); }
            case "loaded" -> { if (state == State.LOADING) { me.loaded = true; check(); } }
            case "hits" -> { if (state == State.PLAYING && performing(me)) hits(me, t); }
            case "done" -> {
                if (state != State.PLAYING || me.done) return;
                me.done = true;
                CompoundTag r = new CompoundTag();
                for (String k : new String[]{"score", "best", "sick", "good", "ok", "bad", "miss"}) r.putInt(k, Math.max(0, t.getInt(k)));
                r.putDouble("acc", Math.max(0, Math.min(1, t.getDouble("acc"))));
                r.putString("grade", cut(t.getString("grade"), 3));
                r.putBoolean("failed", t.getBoolean("failed"));
                me.result = r;
                check();
            }
            case "kick" -> { if (boss && t.hasUUID("who") && !t.getUUID("who").equals(host)) Lobbies.leave(server, t.getUUID("who")); }
            default -> { }
        }
    }

    private static String cut(String s, int n) { return s.length() > n ? s.substring(0, n) : s; }

    void set(CompoundTag t) {
        if (t.contains("mode")) {
            String m = t.getString("mode");
            if (m.equals("solo") || m.equals("battle") || m.equals("team")) mode = m;
            int n = 0;
            for (Member x : members) { if (x.side == B && !mode.equals("battle")) x.side = A; if (performing(x) && mode.equals("solo") && n++ > 0) x.side = AUDIENCE; }
        }
        if (t.contains("turns")) turns = t.getBoolean("turns");
        if (t.contains("rate")) rate = Math.max(.5, Math.min(2, t.getDouble("rate")));
        if (t.contains("song") && t.getString("hash").matches("[0-9a-f]{40}") && t.getCompound("song").sizeInBytes() < 200_000) {
            song = t.getCompound("song");
            if (!hash.equals(t.getString("hash"))) { hash = t.getString("hash"); pack = null; coming = null; for (Member m : members) { m.have = m.id.equals(host); m.next = -1; m.ready = false; } }
        }
        if (t.contains("diff") && song.getCompound("diffs").contains(t.getString("diff"))) diff = t.getString("diff");
        for (Member m : members) if (performing(m) && !hasPart(m.part)) m.part = freePart(m);
        sync();
    }

    private void hits(Member me, CompoundTag t) {
        int[] n = t.getIntArray("n"), l = t.getIntArray("l"), u = t.getIntArray("u");
        if (n.length > 200 || l.length > 200 || u.length > 200) return;
        Msg m = Msg.of("hits").with("who", net.minecraft.nbt.NbtUtils.createUUID(me.id)).with("score", t.getInt("score")).with("combo", t.getInt("combo")).with("health", t.getDouble("health")).with("acc", t.getDouble("acc"));
        m.tag().putIntArray("n", n);
        m.tag().putIntArray("l", l);
        m.tag().putIntArray("u", u);
        around(m, me.id);
    }

    // ---------------------------------------------------------------- sharing the song

    void chunk(ServerPlayer p, Chunk c) {
        if (!p.getUUID().equals(host) || coming == null || pack != null || !c.song().equals(hash) || c.count() < 1 || c.count() > Chunk.count(Store.MAX_PACK)) return;
        if (c.index() == 0) { coming = new byte[c.count()][]; got = 0; }
        if (coming.length != c.count() || c.index() != got) return; // they come in order or not at all
        coming[got++] = c.data();
        if (got < coming.length) return;
        int size = 0;
        for (byte[] b : coming) size += b.length;
        byte[] all = new byte[size];
        int at = 0;
        for (byte[] b : coming) { System.arraycopy(b, 0, all, at, b.length); at += b.length; }
        coming = null;
        pack = all;
    }

    // ---------------------------------------------------------------- the show

    private void start(ServerPlayer hostPlayer) {
        List<Member> band = members.stream().filter(this::performing).toList();
        if (hash.isEmpty() || band.isEmpty() || diffTag().isEmpty()) return;
        for (Member m : members) if (performing(m) && (!m.have || !m.ready && !m.id.equals(host))) { tell(member(host), Msg.of("note").with("text", m.name + (m.have ? " isn't ready yet" : " is still getting the song"))); return; }
        state = State.LOADING;
        timer = 20 * 90;
        seconds = Math.min(3600, Math.max(5, song.getDouble("length") / 1000)) / rate;
        for (Member m : members) { m.loaded = m.done = false; m.result = new CompoundTag(); if (!m.have) m.loaded = true; }
        if (!stage) { level = hostPlayer.serverLevel(); anchor = hostPlayer.position(); yaw = hostPlayer.getYRot(); }
        place();
        around(show("prepare"), null);
    }

    private Msg show(String kind) {
        CompoundTag t = write(kind);
        t.putDouble("x", anchor.x); t.putDouble("y", anchor.y); t.putDouble("z", anchor.z);
        t.putFloat("yaw", yaw);
        t.putString("dim", level.dimension().location().toString());
        return new Msg(t);
    }

    /** Puts everyone on their marks: two sides turned towards each other, or a band in a curve. Only people who are here already. */
    private void place() {
        List<Member> a = side(A), b = side(B);
        if (!mode.equals("battle")) {
            int front = a.size() > 5 ? a.size() / 2 : a.size();
            for (int i = 0; i < a.size(); i++) {
                boolean back = i >= front;
                int n = back ? a.size() - front : front, k = back ? i - front : i;
                double x = (k - (n - 1) / 2.0) * 2.7;
                if (a.size() > 1 || stage) mark(a.get(i), x, -Math.abs(x) * .22 - (back ? 2.8 : 0), (float) (x * -5));
                else turn(a.get(i), 0);
            }
            return;
        }
        for (int i = 0; i < a.size(); i++) mark(a.get(i), -2.3 - i * 1.7, -i * 1.1, 32);
        for (int i = 0; i < b.size(); i++) mark(b.get(i), 2.3 + i * 1.7, -i * 1.1, -32);
    }

    /** x = to the performers' right, z = towards the audience */
    private void mark(Member m, double x, double z, float turn) {
        ServerPlayer p = player(m);
        if (p == null || p.level() != level || p.position().distanceToSqr(anchor) > 64 * 64 || p.isPassenger() || p.isSleeping() || p.isSpectator() || !p.isAlive()) return;
        double r = Math.toRadians(yaw), fx = -Math.sin(r), fz = Math.cos(r), rx = -Math.cos(r), rz = -Math.sin(r);
        Vec3 at = anchor.add(rx * x + fx * z, 0, rz * x + fz * z);
        for (double dy : new double[]{0, .5, 1, -.5, -1, 1.5, 2, -1.5, -2}) {
            Vec3 q = at.add(0, dy, 0);
            AABB box = p.getDimensions(Pose.STANDING).makeBoundingBox(q);
            if (!level.noCollision(p, box) || level.noCollision(p, box.move(0, -.55, 0)) || level.containsAnyLiquid(box)) continue;
            m.from = p.position(); m.yaw = p.getYRot(); m.pitch = p.getXRot();
            p.teleportTo(level, q.x, q.y, q.z, yaw + turn, 0);
            return;
        }
        turn(m, turn);
    }
    private void turn(Member m, float turn) { ServerPlayer p = player(m); if (p != null && p.level() == level) p.teleportTo(level, p.getX(), p.getY(), p.getZ(), yaw + turn, 0); }

    private void back(Member m) {
        ServerPlayer p = player(m);
        if (p != null && m.from != null && p.level() == level && p.isAlive() && p.position().distanceToSqr(m.from) < 80 * 80) p.teleportTo(level, m.from.x, m.from.y, m.from.z, m.yaw, m.pitch);
        m.from = null;
    }

    private void check() {
        if (state == State.LOADING && members.stream().allMatch(m -> m.loaded)) {
            state = State.PLAYING;
            timer = mode.equals("solo") ? 20 * 3600 * 4 : (int) ((seconds + 25) * 20); // alone you can pause
            around(show("go"), null);
        } else if (state == State.PLAYING && members.stream().allMatch(m -> !performing(m) || m.done)) finish();
    }

    private void finish() {
        state = State.BOWING;
        timer = 20 * 5;
        long[] sum = new long[2];
        int[] n = new int[2];
        for (Member m : members) if (performing(m)) { sum[m.side] += m.result.getInt("score"); n[m.side]++; }
        double a = n[0] == 0 ? 0 : sum[0] / (double) n[0], b = n[1] == 0 ? 0 : sum[1] / (double) n[1];
        int winner = !mode.equals("battle") || n[0] == 0 || n[1] == 0 ? -1 : a == b ? 2 : a > b ? 0 : 1;
        ListTag l = new ListTag();
        for (Member m : members) if (performing(m)) {
            CompoundTag r = m.result.copy();
            r.putUUID("id", m.id);
            r.putString("name", m.name);
            r.putInt("side", m.side);
            r.putString("instrument", m.instrument);
            l.add(r);
            boolean won = winner == 2 || winner == m.side || winner == -1 && !r.getBoolean("failed") && r.getDouble("acc") > .5;
            around(Msg.of("bow").with("who", net.minecraft.nbt.NbtUtils.createUUID(m.id)).with("how", won ? "win" : "lose"), null);
        }
        tellAll(Msg.of("results").with("winner", winner).with("mode", mode).with("list", l));
    }

    void tick() {
        // the song, a few pieces a tick for each who needs it
        if (pack != null) for (Member m : members) {
            ServerPlayer p = player(m);
            for (int i = 0; i < 6 && m.next >= 0 && p != null; i++) {
                if (m.next >= Chunk.count(pack.length)) { m.next = -1; break; }
                ServerPlayNetworking.send(p, Chunk.of(hash, pack, m.next++));
            }
        }
        if (state == State.OPEN || --timer > 0) return;
        if (state == State.LOADING) { for (Member m : members) if (!m.loaded) { m.side = AUDIENCE; m.loaded = true; } if (members.stream().noneMatch(this::performing)) finish(); else check(); }
        else if (state == State.PLAYING) finish();
        else {
            for (Member m : members) { back(m); m.ready = false; }
            for (Member m : members) around(Msg.of("bow").with("who", net.minecraft.nbt.NbtUtils.createUUID(m.id)).with("how", "stop"), null);
            state = State.OPEN;
            if (mode.equals("solo")) Lobbies.close(this); else sync();
        }
    }
}
