package dev.rhythmmod.server;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import dev.rhythmmod.Chunk;
import dev.rhythmmod.Msg;
import dev.rhythmmod.StageBlock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** All the lobbies on this server. */
public final class Lobbies {
    private static final Map<Integer, Lobby> ALL = new LinkedHashMap<>();
    private static int last;

    public static void init() {
        Peace.start();
        ServerPlayNetworking.registerGlobalReceiver(Msg.TYPE, (m, c) -> handle(c.player(), m.tag()));
        ServerPlayNetworking.registerGlobalReceiver(Chunk.TYPE, (m, c) -> { Lobby l = of(c.player().getUUID()); if (l != null) l.chunk(c.player(), m); });
        ServerTickEvents.END_SERVER_TICK.register(s -> { for (Lobby l : List.copyOf(ALL.values())) l.tick(); });
        ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> leave(s, h.getPlayer().getUUID()));
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> ALL.clear());
        CommandRegistrationCallback.EVENT.register((d, a, e) -> d.register(Commands.literal("rhythm")
            .then(Commands.literal("join").then(Commands.argument("id", IntegerArgumentType.integer(1)).executes(c -> join(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "id"), false))))
            .then(Commands.literal("watch").then(Commands.argument("id", IntegerArgumentType.integer(1)).executes(c -> join(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "id"), true))))
            .then(Commands.literal("leave").executes(c -> { leave(c.getSource().getServer(), c.getSource().getPlayerOrException().getUUID()); return 1; }))
            .then(Commands.literal("list").executes(c -> list(c.getSource())))));
    }

    static Lobby of(UUID u) { for (Lobby l : ALL.values()) if (l.member(u) != null) return l; return null; }

    static void leave(MinecraftServer s, UUID u) { Lobby l = of(u); if (l != null && l.remove(u)) ALL.remove(l.id); }
    static void close(Lobby l) { ALL.remove(l.id); l.tellAll(Msg.of("closed")); }

    private static int join(ServerPlayer p, int id, boolean watch) {
        Lobby l = ALL.get(id);
        if (l == null || l.members.size() >= Lobby.MAX) { p.sendSystemMessage(Component.literal(l == null ? "That group is gone." : "That group is full.").withStyle(ChatFormatting.RED)); return 0; }
        if (!ServerPlayNetworking.canSend(p, Msg.TYPE)) return 0;
        if (l.member(p.getUUID()) != null) return 1;
        leave(p.server, p.getUUID());
        l.add(p, watch);
        return 1;
    }

    private static int list(CommandSourceStack s) {
        if (ALL.isEmpty()) s.sendSuccess(() -> Component.literal("Nobody is playing right now."), false);
        for (Lobby l : ALL.values()) s.sendSuccess(() -> line(l), false);
        return ALL.size();
    }

    private static MutableComponent line(Lobby l) {
        String host = l.member(l.host) == null ? "?" : l.member(l.host).name;
        return Component.literal("♪ " + host + (l.mode.equals("battle") ? " wants a rhythm battle! " : l.mode.equals("team") ? " is starting a band! " : " is playing. ")).withStyle(ChatFormatting.LIGHT_PURPLE)
            .append(button("[Join]", "/rhythm join " + l.id, ChatFormatting.GREEN)).append(" ").append(button("[Watch]", "/rhythm watch " + l.id, ChatFormatting.AQUA));
    }
    private static Component button(String text, String command, ChatFormatting color) { return Component.literal(text).withStyle(s -> s.withColor(color).withBold(true).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))); }

    private static void handle(ServerPlayer p, CompoundTag t) {
        if (t.getString("k").equals("busy")) { Peace.keep(p); return; }
        Lobby l = of(p.getUUID());
        switch (t.getString("k")) {
            case "create" -> {
                if (l != null) leave(p.server, p.getUUID());
                Lobby n = new Lobby(++last, p);
                if (t.contains("stage")) {
                    BlockPos at = BlockPos.of(t.getLong("stage"));
                    BlockState s = p.level().isLoaded(at) && at.closerToCenterThan(p.position(), 16) ? p.level().getBlockState(at) : null;
                    if (s != null && s.getBlock() instanceof StageBlock) {
                        n.stage = true;
                        n.yaw = s.getValue(HorizontalDirectionalBlock.FACING).toYRot();
                        n.anchor = Vec3.atBottomCenterOf(at.relative(s.getValue(HorizontalDirectionalBlock.FACING).getOpposite(), 3));
                    }
                }
                ALL.put(n.id, n);
                n.add(p, false);
                n.member(p.getUUID()).have = true;
                n.set(t);
                CompoundTag me = t.getCompound("me");
                me.putString("k", "me");
                n.handle(p, me);
                if (n.mode.equals("solo")) { CompoundTag s = new CompoundTag(); s.putString("k", "start"); n.handle(p, s); }
                else for (ServerPlayer o : p.serverLevel().getPlayers(x -> x != p && x.distanceToSqr(p) < 64 * 64 && ServerPlayNetworking.canSend(x, Msg.TYPE))) o.sendSystemMessage(line(n));
            }
            case "join" -> join(p, t.getInt("id"), t.getBoolean("watch"));
            case "leave" -> leave(p.server, p.getUUID());
            case "list" -> {
                ListTag out = new ListTag();
                for (Lobby x : ALL.values()) { CompoundTag c = new CompoundTag(); c.putInt("id", x.id); c.putString("host", x.member(x.host) == null ? "?" : x.member(x.host).name); c.putString("mode", x.mode); c.putString("song", x.song.getString("title")); c.putInt("players", x.members.size()); c.putBoolean("busy", x.state != Lobby.State.OPEN); out.add(c); }
                ServerPlayNetworking.send(p, Msg.of("list").with("list", out));
            }
            default -> { if (l != null) l.handle(p, t); }
        }
    }
    private Lobbies() {}
}
