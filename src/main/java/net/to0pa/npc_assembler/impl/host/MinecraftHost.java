package net.to0pa.npc_assembler.impl.host;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;
import net.to0pa.npc_assembler.impl.block.ItemSpec;
import net.to0pa.npc_assembler.vm.HostObject;
import net.to0pa.npc_assembler.vm.host.HostRegistry;
import org.jetbrains.annotations.ApiStatus;

/**
 * The host of the game.
 */
@ApiStatus.Internal
public final class MinecraftHost {
    private static final HostRegistry<MinecraftHostContext> REGISTRY = BuiltinHost.registry(MinecraftHost::item);

    private MinecraftHost() {}

    public static HostRegistry<MinecraftHostContext> registry() {
        return REGISTRY;
    }

    // the payload is an ItemSpec as SNBT: {id:"minecraft:diamond",count:3,data:{...}}
    private static HostObject item(String payload) {
        CompoundTag tag;
        try {
            tag = TagParser.parseTag(payload);
        } catch (CommandSyntaxException e) {
            throw new IllegalArgumentException(e.getMessage(), e);
        }
        ItemSpec spec = ItemSpec.CODEC.parse(NbtOps.INSTANCE, tag).result()
                .orElseThrow(() -> new IllegalArgumentException("not an item: " + payload));
        return new ItemObject(spec);
    }
}
