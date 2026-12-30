package dev.rhythmmod.client;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.NativeImage;
import dev.rhythmmod.RhythmMod;
import dev.rhythmmod.song.Talk;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import org.lwjgl.glfw.GLFW;

/** People talking, before or after a song. Whoever has no picture gets a body. */
public class TalkScreen extends Screen {
    private record Face(ResourceLocation at, int w, int h) {}
    private final List<Talk.Line> lines;
    private final Talk talk;
    private final Path folder;
    private final int color;
    private final Runnable then;
    private final Map<String, Face> faces = new HashMap<>();
    private final Map<String, Npc> bodies = new HashMap<>();
    private final Talk.Line[] stand = new Talk.Line[2];
    private final double[] lit = new double[2], in = new double[2];
    private CameraType view;
    private boolean hidden, done, loaded;
    private int at, ticks;
    private double typed;

    TalkScreen(Talk talk, List<Talk.Line> lines, Path folder, int color, Runnable then) {
        super(Component.literal("Story"));
        this.talk = talk; this.lines = lines; this.folder = folder; this.color = color; this.then = then;
    }

    @Override protected void init() {
        if (view == null) {
            view = minecraft.options.getCameraType();
            hidden = minecraft.options.hideGui;
            if (!StageCamera.Vr.on()) { minecraft.options.hideGui = true; if (Config.now.camera && Session.song != null) minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK); }
            step(0);
        }
        addRenderableWidget(new Ui.Flat(width - 62, 8, 54, 16, "Skip", this::finish));
        if (loaded) return;
        loaded = true;
        for (String f : new java.util.HashSet<>(talk.faces.values())) try (var s = Files.exists(folder.resolve(f)) ? Files.newInputStream(folder.resolve(f)) : TalkScreen.class.getResourceAsStream("/assets/rhythmmod/textures/gui/story/" + f)) {
            if (s == null) continue;
            NativeImage i = NativeImage.read(s);
            if (i.getWidth() > 4096 || i.getHeight() > 4096) { i.close(); continue; }
            faces.put(f, new Face(minecraft.getTextureManager().register("rhythmmod_face", new DynamicTexture(i)), i.getWidth(), i.getHeight()));
        } catch (Exception e) { RhythmMod.LOG.warn("No portrait {}: {}", f, e.toString()); }
    }
    @Override public void removed() {
        if (view != null) { minecraft.options.setCameraType(view); minecraft.options.hideGui = hidden; view = null; }
        for (Face f : faces.values()) minecraft.getTextureManager().release(f.at);
        faces.clear();
        loaded = false;
    }
    private void step(int by) {
        at += by;
        typed = 0;
        if (at >= lines.size()) { finish(); return; }
        Talk.Line l = lines.get(at);
        if (l.who().isEmpty()) return;
        int side = talk.onRight(l.who()) ? 1 : 0;
        if (stand[side] == null || !stand[side].who().equalsIgnoreCase(l.who())) in[side] = 0;
        stand[side] = l;
    }
    private void finish() { if (done) return; done = true; then.run(); }
    private String words() { return lines.get(Math.min(at, lines.size() - 1)).text().replace("{you}", minecraft.getUser().getName()); }
    void next() { if (done) return; if (typed < words().length()) typed = words().length(); else step(1); }

    @Override public void tick() {
        ticks++;
        if (done) return;
        String w = words(), who = lines.get(at).who();
        if (typed >= w.length()) return;
        int was = (int) typed;
        typed += 1.7;
        if (ticks % 2 == 0 && was < w.length() && Character.isLetterOrDigit(w.charAt(was))) minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BIT.value(), who.isEmpty() ? .6f : .8f + (who.toLowerCase().hashCode() & 15) / 15f * .9f, .16f));
    }
    @Override public boolean mouseClicked(double x, double y, int b) { if (super.mouseClicked(x, y, b)) return true; next(); return true; }
    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER || key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_RIGHT || key == GLFW.GLFW_KEY_Z) { next(); return true; }
        return super.keyPressed(key, scan, mods);
    }
    @Override public void onClose() { finish(); }
    @Override public boolean isPauseScreen() { return false; }

    private LivingEntity body(String who) {
        if (Talk.you(who) || minecraft.level == null) return minecraft.player;
        return bodies.computeIfAbsent(who.toLowerCase(), k -> new Npc(minecraft.level, new GameProfile(UUID.nameUUIDFromBytes(("rhythmmod " + k).getBytes(StandardCharsets.UTF_8)), "Someone"), who));
    }
    private void person(GuiGraphics g, int side, int floor, float partial) {
        Talk.Line l = stand[side];
        if (l == null) return;
        boolean speaks = at < lines.size() && lines.get(at).who().equalsIgnoreCase(l.who());
        lit[side] += ((speaks ? 1 : 0) - lit[side]) * .2;
        in[side] += (1 - in[side]) * .16;
        double x = side == 0 ? width * .2 : width * .8, tall = height * .62 * (1 + .04 * lit[side]);
        x += (side == 0 ? -1 : 1) * 70 * (1 - in[side]);
        double hop = speaks && typed < words().length() ? 2.5 * Math.abs(Math.sin((ticks + partial) * .55)) : 0;
        float v = (float) ((.42 + .58 * lit[side]) * in[side]);
        String f = talk.face(l);
        Face p = f == null ? null : faces.get(f);
        if (p != null) {
            double k = Math.min(tall / p.h, width * .4 / p.w), w = p.w * k, h = p.h * k;
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            g.setColor(v, v, v, (float) in[side]);
            g.pose().pushPose();
            g.pose().translate(x - w / 2, floor - h - hop, 0);
            g.pose().scale((float) k, (float) k, 1);
            g.blit(p.at, 0, 0, 0, 0, p.w, p.h, p.w, p.h);
            g.pose().popPose();
            g.setColor(1, 1, 1, 1);
            return;
        }
        LivingEntity e = body(l.who());
        if (e == null) return;
        int s = (int) (tall * .74), cy = (int) (floor - tall * .27 - hop);
        g.setColor(v, v, v, 1);
        float to = (float) (x + (side == 0 ? 60 : -60));
        // waist up: the box covers the rest
        g.pose().pushPose();
        g.pose().translate(0, 0, 130); // well in front of the background, or parts of them end up behind it
        InventoryScreen.renderEntityInInventoryFollowsMouse(g, (int) (x - tall * .6), (int) (cy - tall), (int) (x + tall * .6), (int) (cy + tall), s, .0625f, to, cy, e);
        g.pose().popPose();
        g.setColor(1, 1, 1, 1);
    }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float p) {
        if (minecraft.level == null) Ui.back(g, width, height);
        g.fillGradient(0, 0, width, height, 0xB0100E1A, 0xE0000000 | Highway.tint(color, .16f));
        int floor = height - 74;
        Glow.begin(g);
        for (int i = 0; i < 2; i++) if (stand[i] != null) Glow.spot(i == 0 ? width * .2 : width * .8, floor - height * .3, height * .42, color, .1 + .16 * lit[i]);
        Glow.end();
        // nobody can get in front of the words, whatever else draws people differently
        g.enableScissor(0, 0, width, floor);
        person(g, 0, floor, p);
        person(g, 1, floor, p);
        g.flush();
        g.disableScissor();
        com.mojang.blaze3d.systems.RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        Talk.Line l = lines.get(Math.min(at, lines.size() - 1));
        int x0 = Math.max(10, width / 2 - 260), x1 = width - x0, side = l.who().isEmpty() ? -1 : talk.onRight(l.who()) ? 1 : 0;
        g.fill(x0, floor, x1, height - 14, 0xF0141222);
        g.fill(x0, floor, x1, floor + 2, 0xFF000000 | color);
        if (side >= 0) {
            String n = l.who().equalsIgnoreCase("you") ? minecraft.getUser().getName() : l.who();
            int w = font.width(n) + 14, nx = side == 0 ? x0 + 8 : x1 - 8 - w;
            g.fill(nx, floor - 9, nx + w, floor + 7, 0xFF000000 | color);
            g.drawString(font, n, nx + 7, floor - 5, Ui.INK, false);
        }
        String w = words();
        int y = floor + 14, left = Math.min(w.length(), (int) typed);
        // broken into lines as a whole, so words don't jump to the next one while they're typed
        for (var part : font.getSplitter().splitLines(w, x1 - x0 - 24, net.minecraft.network.chat.Style.EMPTY)) {
            String s = part.getString();
            if (left <= 0 || y > height - 24) break;
            String show = s.substring(0, Math.min(s.length(), left));
            g.drawString(font, show, side < 0 ? (x0 + x1 - font.width(s)) / 2 : x0 + 12, y, side < 0 ? 0xFFCFC9EE : 0xFFFFFFFF, false);
            left -= s.length() + 1;
            y += 11;
        }
        if (typed >= w.length() && ticks / 8 % 2 == 0) g.drawString(font, "\u25B6", x1 - 14, height - 25, 0xFF000000 | color, false);
        g.drawString(font, Pad.active() && Pad.there() ? Pad.button(Pad.A) + ": next   " + Pad.button(Pad.B) + ": skip" : "Enter: next   Esc: skip", x0 + 2, height - 11, 0xFF7F79A3, false);
        g.pose().popPose();
    }
}
