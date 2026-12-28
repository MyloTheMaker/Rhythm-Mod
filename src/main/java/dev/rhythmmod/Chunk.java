package dev.rhythmmod;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** A piece of a song on its way to somebody who doesn't have it. */
public record Chunk(String song, int index, int count, byte[] data) implements CustomPacketPayload {
    public static final int SIZE = 30000;
    public static final Type<Chunk> TYPE = new Type<>(RhythmMod.id("chunk"));
    public static final StreamCodec<RegistryFriendlyByteBuf, Chunk> CODEC = StreamCodec.of(
        (b, c) -> { b.writeUtf(c.song, 40); b.writeVarInt(c.index); b.writeVarInt(c.count); b.writeByteArray(c.data); },
        b -> new Chunk(b.readUtf(40), b.readVarInt(), b.readVarInt(), b.readByteArray(SIZE)));
    public static int count(int bytes) { return (bytes + SIZE - 1) / SIZE; }
    public static Chunk of(String song, byte[] all, int i) { return new Chunk(song, i, count(all.length), java.util.Arrays.copyOfRange(all, i * SIZE, Math.min(all.length, (i + 1) * SIZE))); }
    @Override public Type<Chunk> type() { return TYPE; }
}
