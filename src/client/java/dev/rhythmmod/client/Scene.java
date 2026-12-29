package dev.rhythmmod.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.rhythmmod.RhythmMod;
import dev.rhythmmod.song.Kind;
import dev.rhythmmod.song.Level;
import dev.rhythmmod.song.Note;
import dev.rhythmmod.song.Run;
import dev.rhythmmod.song.Store;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

/** A level from A Dance of Fire and Ice the way its maker made it: the path, camera, background, decorations and filters. */
final class Scene {
    private record Look(ResourceLocation at, double w, double h) {}
    /** what was read from disk, on its way to the graphics card */
    static final class Raw { Level level; final Map<String, NativeImage> images = new HashMap<>(); final Map<String, Double> scale = new HashMap<>(); void close() { images.values().forEach(NativeImage::close); images.clear(); } }

    final Level level;
    private final Map<String, Look> looks = new HashMap<>();
    /** the note on each tile, for whoever plays it (-1 = none) */
    private final Map<Run, int[]> notes = new WeakHashMap<>();

    /** what the editor is trying out */
    static JsonObject trying;
    static boolean wanted(Library.Entry e, dev.rhythmmod.song.Song s) { return Config.now.scene > 0 && s.scene && (EditorScreen.ID.equals(e.song().id) ? trying != null : e.folder() == null || Files.isRegularFile(e.folder().resolve(Store.LEVEL))); }
    /** The level that belongs to a song, with the list of its pictures: beside it, or in the mod. Null when it has none. */
    static JsonObject source(Library.Entry e) {
        if (EditorScreen.ID.equals(e.song().id)) return trying;
        try {
            if (e.folder() != null) { Path f = e.folder().resolve(Store.LEVEL); return Files.isRegularFile(f) ? JsonParser.parseString(Files.readString(f)).getAsJsonObject() : null; }
            try (var in = Scene.class.getResourceAsStream("/assets/rhythmmod/songs/" + Stories.slug(e) + ".level.json")) { return in == null ? null : JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject(); }
        } catch (Exception x) { RhythmMod.LOG.warn("The level of {} can't be read: {}", e.song().title, x.toString()); return null; }
    }
    /** pictures that come with the mod */
    static final String[] OURS = {"star", "ring", "planet", "moon", "cinder", "brook"};
    private static java.io.InputStream picture(Path folder, String f) throws java.io.IOException {
        if (!f.startsWith("builtin/")) return f.matches("look\\d+\\.png") && folder != null ? Files.newInputStream(folder.resolve(f)) : null;
        return f.matches("builtin/[a-z_]+") ? Scene.class.getResourceAsStream("/assets/rhythmmod/textures/level/" + f.substring(8) + ".png") : null;
    }

    /** Away from the game's thread. Null when there's nothing to show. */
    static Raw read(Library.Entry e0) { return read(source(e0), e0.folder()); }
    static Raw read(JsonObject o, Path folder) {
        if (o == null) return null;
        Raw r = new Raw();
        try {
            r.level = new Level(o.getAsJsonObject("level"));
            long all = 0;
            if (o.has("files")) for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("files").entrySet()) {
                String[] f = e.getValue().getAsString().split(":");
                if (all > 900L << 20) continue;
                try (var in = picture(folder, f[0])) { if (in == null) continue; NativeImage i = NativeImage.read(in); all += 4L * i.getWidth() * i.getHeight(); r.images.put(e.getKey(), i); if (f.length > 1) r.scale.put(e.getKey(), Double.parseDouble(f[1])); }
                catch (Exception x) { RhythmMod.LOG.warn("Skipped the picture {}: {}", e.getKey(), x.toString()); }
            }
            return r;
        } catch (Exception e) { RhythmMod.LOG.warn("The level's looks can't be read: {}", e.toString()); r.close(); return null; }
    }
    /** On the game's thread. */
    Scene(Raw r) {
        level = r.level;
        r.images.forEach((k, i) -> {
            double f = r.scale.getOrDefault(k, 1.0);
            int w = i.getWidth(), h = i.getHeight();
            DynamicTexture t = new DynamicTexture(i);
            t.setFilter(true, false);
            looks.put(k, new Look(Minecraft.getInstance().getTextureManager().register("rhythmmod_look", t), w * f, h * f));
        });
        r.images.clear();
    }
    /** The same pictures with a changed level, for the track editor. The old one is no good any more. */
    Scene(Level l, Scene old) { level = l; looks.putAll(old.looks); old.looks.clear(); }
    /** Where to look from instead of the level's own camera (x, y, zoom), for the track editor: then every tile shows, whether it's its time or not. */
    double[] eye;
    double[] at(int i) { return new double[]{sx(level.tileX(i), level.tileY(i)), sy(level.tileX(i), level.tileY(i)), unit}; }
    /** a spot on the screen as a place in the level */
    double[] spot(double x, double y) { double a = (x - midX) / unit, b = -(y - midY) / unit; return new double[]{camX + a * cos - b * sin, camY + a * sin + b * cos}; }
    void close() { for (Look l : looks.values()) Minecraft.getInstance().getTextureManager().release(l.at); looks.clear(); }

    private int[] notes(Run r) {
        return notes.computeIfAbsent(r, k -> {
            int[] a = new int[level.n];
            java.util.Arrays.fill(a, -1);
            for (int i = 0; i < r.notes.size(); i++) { if (r.notes.get(i).kind().avoid()) continue; double at = r.notes.get(i).time(); int f = level.on(at + 2); if (Math.abs(level.time[f] - at) < 3) { while (f > 0 && level.time[f - 1] == level.time[f]) f--; if (a[f] < 0) a[f] = i; } }
            return a;
        });
    }

    // ---------------------------------------------------------------- drawing

    // where things in the level are on the screen right now
    private double midX, midY, camX, camY, unit, flat, cos, sin, spin;
    private GuiGraphics g;
    private Styles pen;
    private double sx(double x, double y) { return midX + ((x - camX) * cos + (y - camY) * sin) * unit; }
    private double sy(double x, double y) { return midY - (-(x - camX) * sin + (y - camY) * cos) * unit; }
    private static int argb(double a, int c) { return (int) (Math.max(0, Math.min(1, a)) * 255) << 24 | c & 0xFFFFFF; }

    /** Everything but the filters. */
    void draw(GuiGraphics g, Session.Player p, double t, double x0, double y0, double x1, double y1) {
        this.g = g;
        pen = Styles.pen(g);
        level.at(t);
        double[] c = eye != null ? new double[]{eye[0], eye[1], 0, eye[2]} : level.camera(t);
        double w = x1 - x0, h = y1 - y0;
        boolean calm = Config.now.effects < 2;
        midX = (x0 + x1) / 2; midY = (y0 + y1) / 2; camX = c[0]; camY = c[1]; spin = Config.now.effects == 0 ? 0 : c[2];
        flat = h / 6.667; unit = flat / c[3];
        cos = Math.cos(Math.toRadians(spin)); sin = Math.sin(Math.toRadians(spin));

        background(x0, y0, x1, y1);
        int on = level.on(t);
        double an = Math.toRadians(level.angle(t)), r = level.radius[on], ax = level.tileX(on), ay = level.tileY(on), bx = ax + Math.cos(an) * r, by = ay + Math.sin(an) * r;
        // who is standing: they take turns, but a hop doesn't count
        int swaps = on; for (int i = 0; i < on; i++) if (level.mid[i]) swaps++;
        double[][] planets = swaps % 2 == 0 ? new double[][]{{ax, ay}, {bx, by}} : new double[][]{{bx, by}, {ax, ay}};
        if (level.three[on]) { double c3 = an + (level.cw[on] ? 1 : -1) * Math.PI / 3; planets = new double[][]{planets[0], planets[1], {ax + Math.cos(c3) * r, ay + Math.sin(c3) * r}}; }
        decorations(false, planets, x0, y0, x1, y1);
        if (!calm) flash(0, t, x0, y0, x1, y1);
        tiles(p, t, on, x0, y0, x1, y1);
        planets(t, on, planets);
        decorations(true, planets, x0, y0, x1, y1);
        g.flush();
        Glow.sparks(g, p.sparks);
        if (p.burst == null || p.burst.length != p.lit.length) p.burst = p.lit.clone();
        for (int l = 0; l < p.lit.length; l++) if (p.burst[l] != p.lit[l]) { p.burst[l] = p.lit[l]; Glow.burst(p.sparks, sx(ax, ay), sy(ax, ay), level.tileColor(on, t), Math.min(40, unit * .5), p.run.boosting(t)); }
        if (Config.now.effects > 0) {
            for (String[] k : new String[][]{{"Rain", "rain"}, {"Blizzard", "snow"}, {"PixelSnow", "snow"}, {"Petals", "petals"}, {"PetalsInstant", "petals"}, {"LightWater", "glow"}}) { double a = level.filter(k[0]); if (a > .01) Show.overlay(g, k[1], Math.min(1, a), (int) Math.ceil(x1), (int) Math.ceil(y1), t / 500); }
        }
        if (!calm) flash(1, t, x0, y0, x1, y1);
        g.flush();
    }
    private void flash(int plane, double t, double x0, double y0, double x1, double y1) { double[] f = level.flash(plane, t); if (f != null) pen.rect(x0, y0, x1, y1, argb(Math.min(plane == 1 ? .85 : 1, f[1]), (int) f[0])); }

    private void background(double x0, double y0, double x1, double y1) {
        boolean own = Config.now.scene == 2;
        if (own) pen.rect(x0, y0, x1, y1, 0xFF000000 | level.bgColor); else pen.rect(x0, y0, x1, y1, argb(Config.now.cover, level.bgColor));
        Look l = looks.get(level.bgImage);
        if (l == null || !own) return;
        double w = x1 - x0, h = y1 - y0, px = l.w / 150 * level.bgSize * unit, py = l.h / 150 * level.bgSize * unit, ox = midX - camX * (1 - level.bgParX) * unit, oy = midY + camY * (1 - level.bgParY) * unit;
        int c = 0xFF000000 | level.bgTint;
        switch (level.bgMode) {
            case "Tiled" -> { double u0 = (x0 - ox) / px + .5, v0 = (y0 - oy) / py + .5; image(l, new double[]{x0, y0, x1, y0, x1, y1, x0, y1}, u0, v0, u0 + w / px, v0 + h / py, c); }
            case "Unscaled" -> image(l, box(ox, oy, px, py, level.bgLock ? 0 : -spin), 0, 0, 1, 1, c);
            default -> { double f = Math.max(w / l.w, h / l.h); image(l, box(midX, midY, l.w * f, l.h * f, 0), 0, 0, 1, 1, c); }
        }
    }
    /** The corners of a turned rectangle: top left, top right, bottom right, bottom left. Degrees go the way they do in the level. */
    private static double[] box(double x, double y, double w, double h, double deg) {
        double a = Math.toRadians(-deg), c = Math.cos(a), s = Math.sin(a), ux = c * w / 2, uy = s * w / 2, vx = -s * h / 2, vy = c * h / 2;
        return new double[]{x - ux - vx, y - uy - vy, x + ux - vx, y + uy - vy, x + ux + vx, y + uy + vy, x - ux + vx, y - uy + vy};
    }
    private void image(Look l, double[] q, double u0, double v0, double u1, double v1, int c) {
        g.flush();
        Matrix4f m = g.pose().last().pose();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        double[] u = {u0, u1, u1, u0}, v = {v0, v0, v1, v1};
        for (int i = 0; i < 4; i++) b.addVertex(m, (float) q[i * 2], (float) q[i * 2 + 1], 0).setUv((float) u[i], (float) v[i]).setColor(c);
        MeshData d = b.build();
        if (d == null) return;
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, l.at);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        BufferUploader.drawWithShader(d);
        RenderSystem.enableCull();
    }

    private void decorations(boolean front, double[][] planets, double x0, double y0, double x1, double y1) {
        double far = Math.hypot(x1 - x0, y1 - y0);
        int shown = 0;
        for (Level.Deco d : level.sorted()) {
            if (d.depth < 0 != front || !d.shown) continue;
            double a = Math.min(1, d.get(Level.Deco.O)), wx = d.get(Level.Deco.X), wy = d.get(Level.Deco.Y), w = d.get(Level.Deco.SX), h = d.get(Level.Deco.SY), turn = d.get(Level.Deco.R);
            if (a <= .004 || w == 0 || h == 0 || shown > 1500) continue;
            boolean screen = d.rel.startsWith("Camera");
            double u = screen || d.same ? flat : unit, x, y;
            if (screen) { x = midX + wx * flat; y = midY - wy * flat; }
            else {
                switch (d.rel) { case "Tile", "LastPosition" -> { wx += level.x[d.floor]; wy += level.y[d.floor]; } case "RedPlanet" -> { wx += planets[0][0]; wy += planets[0][1]; } case "BluePlanet" -> { wx += planets[1][0]; wy += planets[1][1]; } default -> { } }
                double fx = d.get(Level.Deco.FX), fy = d.get(Level.Deco.FY);
                wx += camX * fx + d.get(Level.Deco.GX); wy += camY * fy + d.get(Level.Deco.GY);
                x = sx(wx, wy); y = sy(wx, wy);
                if (!d.still) turn -= spin;
            }
            double px = d.get(Level.Deco.PX), py = d.get(Level.Deco.PY);
            if (px != 0 || py != 0) { double q = Math.toRadians(turn), c = Math.cos(q), s = Math.sin(q); x += (px - (px * c - py * s)) * u; y -= (py - (px * s + py * c)) * u; }
            int col = argb(a, (int) d.get(Level.Deco.CR) << 16 | (int) d.get(Level.Deco.CG) << 8 | (int) d.get(Level.Deco.CB));
            if (d.kind.equals("AddText")) { words(d.text, x, y, u * .5 / 8 * w, u * .5 / 8 * h, turn, col); shown++; continue; }
            if (d.kind.equals("AddObject")) {
                if (d.object().equals("Planet")) { double r = u * .23 * Math.abs(w); pen.oval(x, y, r, r, col); }
                else { double q = Math.toRadians(turn), e = q + Math.toRadians(180 - d.objectAngle()); strip(x, y, q + Math.PI, u * Math.abs(w), argb(a, 0x0D0A18), col, d.objectStyle()); strip(x, y, e, u * Math.abs(w), argb(a, 0x0D0A18), col, d.objectStyle()); }
                shown++;
                continue;
            }
            Look l = looks.get(d.image);
            if (l == null) continue;
            double iw = l.w / 150 * w * d.tileX * u, ih = l.h / 150 * h * d.tileY * u, size = Math.hypot(iw, ih) / 2;
            if (x + size < x0 || x - size > x1 || y + size < y0 || y - size > y1 || size < .3) continue;
            image(l, box(x, y, iw, ih, turn), 0, 0, d.tileX, d.tileY, col);
            shown++;
        }
    }
    private void words(String s, double x, double y, double w, double h, double turn, int c) {
        if ((c >>> 24) < 8 || s.isBlank()) return;
        Font f = Minecraft.getInstance().font;
        String[] l = s.replaceAll("<[^>]{1,40}>", "").replace("\\n", "\n").split("\n");
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees((float) -turn));
        g.pose().scale((float) Math.abs(w), (float) Math.abs(h), 1);
        for (int i = 0; i < l.length; i++) g.drawString(f, l[i], -f.width(l[i]) / 2, (int) ((i - l.length / 2.0) * 10) + 1, c, false);
        g.pose().popPose();
    }

    // ---------------------------------------------------------------- the path

    private double lineW, lineH;
    /** Half a tile: from its middle to one of its ends. */
    private void strip(double x, double y, double dir, double u, int edge, int fill, String style) {
        double ex = x + Math.cos(dir) * u * .5, ey = y - Math.sin(dir) * u * .5, w = u * .55;
        boolean neon = style.startsWith("Neon"), thin = style.equals("Minimal");
        if (thin) w *= .6;
        if (neon) { pen.line(x, y, ex, ey, w + u * .05, fill); pen.line(x, y, ex, ey, w - u * .05, style.equals("NeonLight") ? (fill & 0xFF000000) | Highway.tint(fill, .45f) : (fill & 0xFF000000) | 0x08060E); }
        else { if (!style.equals("Basic") && !thin) pen.line(x, y, ex, ey, w + u * .08, edge); pen.line(x, y, ex, ey, w, fill); }
    }
    private void tiles(Session.Player p, double t, int on, double x0, double y0, double x1, double y1) {
        int[] has = notes(p.run);
        double pad = unit * 1.6;
        int drawn = 0;
        List<double[]> shine = new java.util.ArrayList<>();
        for (int i = level.n - 1; i >= 0; i--) {
            double wx = level.tileX(i), wy = level.tileY(i), x = sx(wx, wy), y = sy(wx, wy);
            boolean moving = level.comes[0] != null; // always true: those on their way in may start from further off
            if (x < x0 - pad * 6 || x > x1 + pad * 6 || y < y0 - pad * 6 || y > y1 + pad * 6 || !moving) continue;
            double[] c = eye != null ? new double[]{0, 0, 0, 1, 1} : level.coming(i, t);
            if (c == null) continue;
            if (c[0] != 0 || c[1] != 0) { x = sx(wx + c[0], wy + c[1]); y = sy(wx + c[0], wy + c[1]); }
            double u = unit * level.radius[i] * c[3] * Math.abs(level.tileW(i)), a = c[4];
            if (u < .4 || x < x0 - u || x > x1 + u || y < y0 - u || y > y1 + u || drawn++ > 2600) continue;
            double turn = Math.toRadians(level.tileTurn(i) + c[2] - spin), in = Math.toRadians(i == 0 ? 180 : level.exit[i - 1] + 180) + turn, out = Math.toRadians(level.exit[i]) + turn;
            String style = level.tileStyle(i);
            int at = has[i], col = level.tileColor(i, t);
            Run run = p.run;
            if (at >= 0 && run.missed(at)) col = Level.mix(col, 0xB02030, .6);
            int fill = argb(a, col), edge = argb(a, Highway.tint(col, .28f));
            boolean neon = style.startsWith("Neon"), last = i == level.n - 1;
            double w = u * .55;
            if (level.mid[i]) { // a midspin is a wedge
                double q = in, tip = u * .32;
                pen.tri(x + Math.cos(q) * u * .5 + Math.sin(q) * w / 2, y - Math.sin(q) * u * .5 + Math.cos(q) * w / 2, x + Math.cos(q) * u * .5 - Math.sin(q) * w / 2, y - Math.sin(q) * u * .5 - Math.cos(q) * w / 2, x - Math.cos(q) * tip, y + Math.sin(q) * tip, edge);
                double k = .84;
                pen.tri(x + (Math.cos(q) * u * .5 + Math.sin(q) * w / 2) * k, y + (-Math.sin(q) * u * .5 + Math.cos(q) * w / 2) * k, x + (Math.cos(q) * u * .5 - Math.sin(q) * w / 2) * k, y + (-Math.sin(q) * u * .5 - Math.cos(q) * w / 2) * k, x - Math.cos(q) * tip * k, y + Math.sin(q) * tip * k, fill);
                continue;
            }
            // the round corner first, then its two arms
            if (neon) { pen.oval(x, y, (w + u * .05) / 2, (w + u * .05) / 2, fill); } else if (!style.equals("Basic")) pen.oval(x, y, (w + u * .08) / 2, (w + u * .08) / 2, edge);
            strip(x, y, in, u, edge, fill, style);
            if (!last) strip(x, y, out, u, edge, fill, style);
            double jr = neon ? (w - u * .05) / 2 : w / 2;
            pen.oval(x, y, jr, jr, neon ? style.equals("NeonLight") ? argb(a, Highway.tint(col, .45f)) : argb(a, 0x08060E) : fill);
            if (!neon && !style.equals("Basic")) { // a thin line where one tile ends and the next begins
                double ex = x + Math.cos(in) * u * .5, ey = y - Math.sin(in) * u * .5;
                pen.line(ex + Math.sin(in) * w * .5, ey + Math.cos(in) * w * .5, ex - Math.sin(in) * w * .5, ey - Math.cos(in) * w * .5, Math.max(.6, u * .03), argb(a * .55, Highway.tint(col, .28f)));
            }
            if (neon) shine.add(new double[]{x, y, u * .75, col, .22 * a});
            if (at >= 0 && !run.waiting(at) && !run.missed(at)) { double k = Math.max(0, 1 - (t - level.time[i]) / 420); if (k > 0) shine.add(new double[]{x, y, u * 1.1, 0xFFFFFF, .7 * k * a}); }
            icon(i, x, y, u, a, turn);
            if (at >= 0) {
                Note n = run.notes.get(at);
                if (n.kind() != Kind.NORMAL && run.waiting(at)) pen.badge(n.kind(), x, y, u * .2, a);
                if (run.holds(at) && n.length() > 0) pen.arc(x, y, u * .36, u * .36, u * .08, -Math.PI / 2, -Math.PI / 2 + Math.PI * 2 * Math.max(0, Math.min(1, (t - n.time()) / n.length())), argb(a, 0xFFFFFF));
                if (Session.mode.equals("battle") && p == Session.me && i > on && run.waiting(at) && u > 14) Highway.text(g, Tutorial.key(n.lane(), p.part.lanes), x, y - u * .5, .8, argb(a, 0xFFFFFF));
            }
        }
        if (!shine.isEmpty()) { Glow.begin(g); for (double[] s : shine) Glow.spot(s[0], s[1], s[2], (int) s[3], s[4]); Glow.end(); }
    }
    private void icon(int i, double x, double y, double u, double a, double turn) {
        switch (level.icon[i]) {
            case 1 -> { boolean cw = level.cw[i]; int c = argb(a, 0xA45CFF); double r = u * .15; for (int k = 0; k < 2; k++) { double b = k * Math.PI + turn; pen.arc(x, y, r, r, u * .055, b, b + 2.2, c); double e = cw ? b + 2.2 : b, s = cw ? 1 : -1; pen.tri(x + Math.cos(e) * r * 1.6, y + Math.sin(e) * r * 1.6, x + Math.cos(e) * r * .4, y + Math.sin(e) * r * .4, x + Math.cos(e + s * .75) * r * 1.05, y + Math.sin(e + s * .75) * r * 1.05, c); } }
            case 2, 3 -> { boolean fast = level.icon[i] == 2; int c = argb(a, fast ? 0xFF4A4A : 0x4A9BFF); double d = -Math.toRadians(level.exit[i]) - turn + (fast ? 0 : Math.PI), q = u * .13; for (int k = -1; k <= (fast ? 0 : -1); k++) { double ox = x + Math.cos(d) * q * (k + .5) * 1.5, oy = y + Math.sin(d) * q * (k + .5) * 1.5; if (!fast) { ox = x; oy = y; } pen.tri(ox + Math.cos(d) * q, oy + Math.sin(d) * q, ox + Math.cos(d + 2.2) * q, oy + Math.sin(d + 2.2) * q, ox + Math.cos(d - 2.2) * q, oy + Math.sin(d - 2.2) * q, c); } }
            case 4 -> { pen.rect(x - u * .1, y - u * .17, x - u * .07, y + u * .17, argb(a, 0xFFFFFF)); pen.tri(x - u * .07, y - u * .17, x + u * .15, y - u * .07, x - u * .07, y + u * .03, argb(a, 0x4AE07A)); }
            case 5 -> pen.circle(x, y, u * .2, u * .05, argb(a, 0xFFD34A));
            default -> { }
        }
    }

    private void planets(double t, int on, double[][] at) {
        int[][] cols = {{0xFF4A1E, 0xFFC27A}, {0x2C8BFF, 0xB8EAFF}, {0x34D86A, 0xC8FFD0}};
        double r = unit * .22;
        Glow.begin(g);
        for (int k = 26; k > 0; k--) { // a tail for whoever is flying
            double b = t - k * 9;
            int j = level.on(b);
            if (level.time[Math.min(level.n - 1, j + 1)] <= level.time[j] && j + 1 < level.n) continue;
            int swaps = j; for (int i = Math.max(0, j - 400); i < j; i++) if (level.mid[i]) swaps++;
            double f = 1 - k / 27.0, a = Math.toRadians(level.angle(b)), wx = level.tileX(j) + Math.cos(a) * level.radius[j], wy = level.tileY(j) + Math.sin(a) * level.radius[j];
            int w = (swaps & 1) == 0 ? 1 : 0;
            Glow.spot(sx(wx, wy), sy(wx, wy), r * (.4 + 1.1 * f) * level.planetSize(w), cols[w][0], .42 * f);
        }
        for (int k = 0; k < at.length; k++) Glow.spot(sx(at[k][0], at[k][1]), sy(at[k][0], at[k][1]), r * 2.5 * level.planetSize(k & 1), cols[k][0], .7);
        Glow.end();
        for (int k = 0; k < at.length; k++) { double x = sx(at[k][0], at[k][1]), y = sy(at[k][0], at[k][1]), q = r * level.planetSize(k & 1); pen.oval(x, y, q, q, 0xFF000000 | cols[k][1], 0xFF000000 | cols[k][0]); }
    }

    // ---------------------------------------------------------------- filters: over the whole picture, by the graphics card

    private static PostChain chain;
    private static int cw, ch;
    private static boolean broken;
    /** Which knob of the shader each of the level's filters turns, and how far. */
    private static final Object[][] KNOBS = {{"Grayscale", "Gray", 1.0}, {"Sepia", "Sepia", 1.0}, {"Invert", "Invert", 1.0}, {"VHS", "Vhs", 1.0}, {"EightiesTV", "Tv", 1.0}, {"FiftiesTV", "Tv", 1.0}, {"FiftiesTV", "Gray", 1.0}, {"Arcade", "Tv", .8}, {"Arcade", "Aber", .3}, {"LED", "Dots", 1.0}, {"SuperDot", "Dots", 1.0}, {"Compression", "Pixel", .35}, {"Compression", "Poster", .4}, {"Glitch", "Glitch", 1.0}, {"Pixelate", "Pixel", 1.0},
        {"Waves", "Waves", 1.0}, {"WaterDrop", "Waves", .5}, {"Static", "Static", 1.0}, {"Grain", "Grain", 1.0}, {"MotionBlur", "Blur", .35}, {"Blur", "Blur", 1.0}, {"GaussianBlur", "Blur", 1.0}, {"BlurFocus", "Focus", 1.0}, {"Fisheye", "Fish", 1.0}, {"Aberration", "Aber", 1.0}, {"Drawing", "Edge", 1.0}, {"Drawing", "Gray", .7}, {"EdgeBlackLine", "Edge", 1.0}, {"Neon", "Neon", 1.0}, {"NightVision", "Night", 1.0}, {"Funk", "Funk", 1.0}, {"Tunnel", "Fish", 1.3}, {"Weird3D", "Aber", 1.4}, {"HexagonBlack", "Hexa", 1.0}, {"Posterize", "Poster", 1.0}, {"OilPaint", "Poster", .5}, {"Sharpen", "Sharp", 1.0}, {"Contrast", "Contrast", 1.0}};
    private static final java.util.Set<String> LOUD = java.util.Set.of("Glitch", "Static", "Vhs", "Funk", "Tv", "Invert");

    void filters(GuiGraphics g, double t) {
        if (broken || Config.now.effects == 0) return;
        Map<String, Double> k = new HashMap<>();
        for (Object[] o : KNOBS) { double v = level.filter((String) o[0]) * (double) o[2]; if (Math.abs(v) > .004 && !(Config.now.effects == 1 && LOUD.contains((String) o[1]))) k.merge((String) o[1], v, Double::sum); }
        double[] tile = level.tiling(), roll = level.scroll(t);
        double bloom = level.bloom();
        if (k.isEmpty() && bloom <= .004 && tile[0] == 1 && tile[1] == 1 && roll[0] == 0 && roll[1] == 0) return;
        Minecraft mc = Minecraft.getInstance();
        var main = mc.getMainRenderTarget();
        try {
            g.flush();
            if (chain == null) { chain = new PostChain(mc.getTextureManager(), mc.getResourceManager(), main, RhythmMod.id("shaders/post/scene.json")); cw = 0; }
            if (cw != main.width || ch != main.height) chain.resize(cw = main.width, ch = main.height);
            for (String s : new String[]{"Gray", "Sepia", "Invert", "Vhs", "Tv", "Dots", "Pixel", "Poster", "Glitch", "Waves", "Static", "Grain", "Blur", "Focus", "Fish", "Aber", "Edge", "Neon", "Night", "Funk", "Hexa", "Sharp", "Contrast"}) chain.setUniform(s, (float) Math.max(-3, Math.min(3, k.getOrDefault(s, 0.0))));
            chain.setUniform("Bloom", (float) Math.min(4, bloom)); chain.setUniform("BloomFrom", (float) level.threshold());
            chain.setUniform("BloomR", (level.bloomColor >> 16 & 255) / 255f); chain.setUniform("BloomG", (level.bloomColor >> 8 & 255) / 255f); chain.setUniform("BloomB", (level.bloomColor & 255) / 255f);
            chain.setUniform("TileX", (float) tile[0]); chain.setUniform("TileY", (float) tile[1]); chain.setUniform("ScrollX", (float) (roll[0] % 1)); chain.setUniform("ScrollY", (float) (roll[1] % 1));
            chain.setUniform("Clock", (float) (t / 1000 % 600));
            RenderSystem.disableBlend();
            RenderSystem.disableDepthTest();
            RenderSystem.resetTextureMatrix();
            chain.process(mc.getTimer().getGameTimeDeltaTicks());
            used = k.keySet().toString() + (bloom > 0 ? " bloom" : "");
        } catch (Exception e) { RhythmMod.LOG.error("The level's filters don't work here, playing without them", e); broken = true; }
        main.bindWrite(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
    }
    /** for the check */
    static String used = "";
    static void reload() { if (chain != null) chain.close(); chain = null; broken = false; }
}
