package net.to0pa.npc_assembler.impl.network;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.to0pa.npc_assembler.NpcAssembler;
//? if <1.20.5 {
/*import net.minecraft.network.codec.ByteBufCodecs;
*///?}
import org.jetbrains.annotations.ApiStatus;

// Like ByteBufCodecs.fromCodecWithRegistries, but reads NBT with a bigger accounter (vanilla caps at 2 MB).
@ApiStatus.Internal
public final class PacketCodecs {
    // NBT accounter limit for packet payloads: 2 bytes per string char, so allow 2x the payload cap plus slack.
    public static final int MAX_LARGE_PACKET_SIZE = 8 << 20;
    public static final long MAX_NBT_BYTES = 2L * MAX_LARGE_PACKET_SIZE + (1 << 16);

    //? if >=1.20.5 {
    public static final StreamCodec<ByteBuf, ResourceLocation> RESOURCE_LOCATION = ResourceLocation.STREAM_CODEC;
    //?} else {
    /*public static final StreamCodec<ByteBuf, ResourceLocation> RESOURCE_LOCATION = ByteBufCodecs.RESOURCE_LOCATION;
    *///?}

    private PacketCodecs() {}

    public static <T> StreamCodec<RegistryFriendlyByteBuf, T> fromCodecWithRegistries(Codec<T> codec) {
        return StreamCodec.of(
                (buf, value) -> buf.writeNbt(encode(codec, buf, value)),
                buf -> decode(codec, buf));
    }

    private static <T> CompoundTag encode(Codec<T> codec, RegistryFriendlyByteBuf buf, T value) {
        //? if >=1.20.5 {
        return (CompoundTag) codec.encodeStart(buf.registryAccess().createSerializationContext(NbtOps.INSTANCE), value)
                .resultOrPartial(NpcAssembler.LOGGER::warn).orElseThrow(() -> new IllegalStateException("Could not encode packet value"));
        //?} else {
        /*return (CompoundTag) codec.encodeStart(NbtOps.INSTANCE, value)
                .resultOrPartial(NpcAssembler.LOGGER::warn).orElseThrow(() -> new IllegalStateException("Could not encode packet value"));
        *///?}
    }

    private static <T> T decode(Codec<T> codec, RegistryFriendlyByteBuf buf) {
        //? if >=1.20.5 {
        return codec.parse(buf.registryAccess().createSerializationContext(NbtOps.INSTANCE), buf.readNbt(accounter()))
                .resultOrPartial(NpcAssembler.LOGGER::warn).orElseThrow(() -> new IllegalStateException("Could not decode packet value"));
        //?} else {
        /*return codec.parse(NbtOps.INSTANCE, buf.readNbt(accounter()))
                .resultOrPartial(NpcAssembler.LOGGER::warn).orElseThrow(() -> new IllegalStateException("Could not decode packet value"));
        *///?}
    }

    private static NbtAccounter accounter() {
        //? if >=1.21 {
        return NbtAccounter.create(MAX_NBT_BYTES);
        //?} else {
        /*return new NbtAccounter(MAX_NBT_BYTES);
         *///?}
    }
}
