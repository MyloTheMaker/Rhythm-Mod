package dev.rhythmmod.server;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** Mobs can't hurt somebody in the middle of a song or a conversation: they can't look around or fight back. Everything else still can. */
final class Peace {
    private record Spot(Vec3 at, long till) {}
    private static final Map<UUID, Spot> SPOTS = new HashMap<>();
    static void start() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((who, source, amount) -> !(who instanceof ServerPlayer p && source.getEntity() instanceof Mob && safe(p)));
        ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> SPOTS.remove(h.player.getUUID()));
    }
    /** Their game says so every other second. It only counts while they stay where they are. */
    static void keep(ServerPlayer p) { SPOTS.put(p.getUUID(), new Spot(p.position(), System.currentTimeMillis() + 5000)); }
    private static boolean safe(ServerPlayer p) { Spot s = SPOTS.get(p.getUUID()); return s != null && System.currentTimeMillis() < s.till && s.at.distanceToSqr(p.position()) < 9; }
    private Peace() {}
}
