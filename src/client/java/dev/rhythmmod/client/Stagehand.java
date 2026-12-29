package dev.rhythmmod.client;

import dev.rhythmmod.RhythmMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.BackupConfirmScreen;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/** Songs need a world. From the main menu that's this one: flat, always evening, and a stage. */
final class Stagehand {
    private static final String WORLD = "encore_stage";
    /** we're in that world, sent there by the main menu */
    static boolean here;
    private static java.util.function.Supplier<Screen> then;
    private static boolean ready;
    private static int calm;

    static void go(Screen from, java.util.function.Supplier<Screen> open) {
        Minecraft mc = Minecraft.getInstance();
        then = open;
        ready = false;
        here = true;
        calm = 0;
        if (mc.getLevelSource().levelExists(WORLD)) { mc.createWorldOpenFlows().openWorld(WORLD, () -> { forget(); mc.setScreen(from); }); return; }
        GameRules r = new GameRules();
        for (var k : java.util.List.of(GameRules.RULE_DAYLIGHT, GameRules.RULE_DOMOBSPAWNING, GameRules.RULE_WEATHER_CYCLE, GameRules.RULE_DO_WARDEN_SPAWNING, GameRules.RULE_DO_PATROL_SPAWNING, GameRules.RULE_DO_TRADER_SPAWNING, GameRules.RULE_DOINSOMNIA)) r.getRule(k).set(false, null);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, new LevelSettings("Encore Stage", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, r, WorldDataConfiguration.DEFAULT), new WorldOptions(7, false, false),
            a -> a.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), from);
    }
    static void forget() { here = false; then = null; }

    static void tick(Minecraft mc) {
        if (!here || then == null) return;
        if (mc.level == null) {
            // "make a backup first?" There's nothing in this world that isn't built again
            if (mc.screen instanceof BackupConfirmScreen b) for (var w : b.children()) if (w instanceof Button q && q.getMessage().equals(Component.translatable("selectWorld.backupJoinSkipButton"))) { q.onPress(); return; }
            return;
        }
        if (mc.player == null) return;
        var server = mc.getSingleplayerServer();
        if (server == null) { forget(); return; }
        if (!ready) { ready = true; var id = mc.player.getUUID(); server.execute(() -> { ServerPlayer p = server.getPlayerList().getPlayer(id); if (p != null) build(server.overworld(), p); }); return; }
        if (mc.screen != null || ++calm < 12) return;
        Screen s = then.get();
        then = null;
        if (!Config.now.met) { Config.now.met = true; Config.save(); s = new GuideScreen(s, 0); }
        mc.setScreen(s);
    }

    private static Block ours(String n) { return BuiltInRegistries.BLOCK.get(RhythmMod.id(n)); }
    private static void fill(ServerLevel l, int x0, int y0, int z0, int x1, int y1, int z1, BlockState s) { for (BlockPos b : BlockPos.betweenClosed(x0, y0, z0, x1, y1, z1)) l.setBlock(b, s, 2); }
    private static void build(ServerLevel l, ServerPlayer p) {
        if (!l.getBlockState(new BlockPos(0, -61, 0)).is(ours("dance_floor_cyan"))) {
            BlockState speaker = ours("speaker").defaultBlockState();
            if (speaker.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) speaker = speaker.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH);
            fill(l, -9, -61, -7, 9, -61, 5, Blocks.POLISHED_BLACKSTONE.defaultBlockState());
            fill(l, -7, -61, -4, 7, -61, 3, ours("dance_floor_magenta").defaultBlockState());
            fill(l, -5, -61, -3, 5, -61, 2, ours("dance_floor_cyan").defaultBlockState());
            fill(l, -9, -60, -7, 9, -54, -7, Blocks.BLACK_CONCRETE.defaultBlockState());
            fill(l, -8, -60, -6, -7, -57, -6, speaker);
            fill(l, 7, -60, -6, 8, -57, -6, speaker);
            l.setDefaultSpawnPos(new BlockPos(0, -60, 0), 0);
        }
        l.setDayTime(13200);
        p.teleportTo(l, .5, -60, .5, 0, 0);
    }

    /** Done with a song that was started from Freeplay: back to the list, or to nothing at all in a world of your own. */
    static Screen back() { return here ? new SongScreen(null, false) : null; }
    /** To the main menu. */
    static void leave() {
        Minecraft mc = Minecraft.getInstance();
        forget();
        Session.leave();
        boolean local = mc.isLocalServer();
        if (mc.level != null) mc.level.disconnect();
        if (local) mc.disconnect(new GenericMessageScreen(Component.translatable("menu.savingLevel"))); else mc.disconnect();
        mc.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
    }
    private Stagehand() {}
}
