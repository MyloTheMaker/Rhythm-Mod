package dev.rhythmmod;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Everything the two sides tell each other, except song files. "k" says what it is. */
public record Msg(CompoundTag tag) implements CustomPacketPayload {
    public static final Type<Msg> TYPE = new Type<>(RhythmMod.id("msg"));
    public static final StreamCodec<RegistryFriendlyByteBuf, Msg> CODEC = StreamCodec.of((b, m) -> ByteBufCodecs.COMPOUND_TAG.encode(b, m.tag), b -> new Msg(ByteBufCodecs.COMPOUND_TAG.decode(b)));
    public static Msg of(String kind) { CompoundTag t = new CompoundTag(); t.putString("k", kind); return new Msg(t); }
    public String kind() { return tag.getString("k"); }
    public Msg with(String key, String v) { tag.putString(key, v); return this; }
    public Msg with(String key, int v) { tag.putInt(key, v); return this; }
    public Msg with(String key, double v) { tag.putDouble(key, v); return this; }
    public Msg with(String key, boolean v) { tag.putBoolean(key, v); return this; }
    public Msg with(String key, net.minecraft.nbt.Tag v) { tag.put(key, v); return this; }
    @Override public Type<Msg> type() { return TYPE; }
}
