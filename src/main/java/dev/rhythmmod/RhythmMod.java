package dev.rhythmmod;

import dev.rhythmmod.server.Lobbies;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class RhythmMod implements ModInitializer {
    public static final String ID = "rhythmmod";
    public static final Logger LOG = LoggerFactory.getLogger("Rhythm Mod");
    public static final Map<String, Item> INSTRUMENTS = new LinkedHashMap<>();

    /** Set by the client. instrument and stage may be null. */
    public interface Menu { void open(String instrument, BlockPos stage); }
    public static Menu openMenu = (i, s) -> {};

    public static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(ID, path); }

    @Override
    public void onInitialize() {
        for (String i : lines("/assets/rhythmmod/instruments/list.txt")) INSTRUMENTS.put(i, Registry.register(BuiltInRegistries.ITEM, id(i), new InstrumentItem(i, new Item.Properties().stacksTo(1))));
        Map<String, Block> blocks = new LinkedHashMap<>();
        blocks.put("stage", new StageBlock(BlockBehaviour.Properties.of().strength(1.5f).sound(SoundType.METAL).lightLevel(s -> 7), true));
        blocks.put("speaker", new StageBlock(BlockBehaviour.Properties.of().strength(1f).sound(SoundType.WOOD), false));
        for (String c : new String[]{"magenta", "cyan", "lime", "orange"}) blocks.put("dance_floor_" + c, new Block(BlockBehaviour.Properties.of().strength(.8f).sound(SoundType.GLASS).lightLevel(s -> 12)));
        blocks.forEach((n, b) -> { Registry.register(BuiltInRegistries.BLOCK, id(n), b); Registry.register(BuiltInRegistries.ITEM, id(n), new BlockItem(b, new Item.Properties())); });
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, id("tab"), FabricItemGroup.builder().title(Component.translatable("itemGroup.rhythmmod")).icon(() -> new ItemStack(INSTRUMENTS.get("electric_guitar")))
            .displayItems((p, out) -> { INSTRUMENTS.values().forEach(out::accept); blocks.values().forEach(out::accept); }).build());

        PayloadTypeRegistry.playC2S().register(Msg.TYPE, Msg.CODEC);
        PayloadTypeRegistry.playS2C().register(Msg.TYPE, Msg.CODEC);
        PayloadTypeRegistry.playC2S().register(Chunk.TYPE, Chunk.CODEC);
        PayloadTypeRegistry.playS2C().register(Chunk.TYPE, Chunk.CODEC);
        Lobbies.init();
    }

    /** The lines of a text file in the mod. */
    public static List<String> lines(String path) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(RhythmMod.class.getResourceAsStream(path), StandardCharsets.UTF_8))) { return r.lines().filter(l -> !l.isBlank()).toList(); }
        catch (IOException | NullPointerException e) { LOG.error("Missing from the mod: {}", path); return List.of(); }
    }
}
