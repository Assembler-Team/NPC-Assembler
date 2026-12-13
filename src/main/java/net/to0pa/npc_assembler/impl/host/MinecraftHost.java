package net.to0pa.npc_assembler.impl.host;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;
import net.to0pa.npc_assembler.api.value.ItemSpec;
import net.to0pa.npc_assembler.impl.host.game.DataFunctions;
import net.to0pa.npc_assembler.impl.host.game.EffectFunctions;
import net.to0pa.npc_assembler.impl.host.game.ItemFunctions;
import net.to0pa.npc_assembler.impl.host.game.NpcFunctions;
import net.to0pa.npc_assembler.impl.host.game.VariableFunctions;
import net.to0pa.npc_assembler.impl.host.game.WorldFunctions;
import net.to0pa.npc_assembler.impl.vm.HostObject;
import net.to0pa.npc_assembler.impl.vm.host.HostFunction;
import net.to0pa.npc_assembler.impl.vm.host.HostRegistry;
import org.jetbrains.annotations.ApiStatus;

/**
 * The host of the game.
 */
@ApiStatus.Internal
public final class MinecraftHost {
    private static final HostRegistry<MinecraftHostContext> REGISTRY = create();

    private MinecraftHost() {}

    private static HostRegistry<MinecraftHostContext> create() {
        HostRegistry<MinecraftHostContext> registry = BuiltinHost.registry(MinecraftHost::item);
        ItemFunctions.register(registry);
        EffectFunctions.register(registry);
        NpcFunctions.register(registry);
        WorldFunctions.register(registry);
        DataFunctions.register(registry);
        VariableFunctions.register(registry);
        return registry;
    }

    /**
     * Adds a function of an addon.
     */
    public static void register(HostFunction<MinecraftHostContext> function) {
        REGISTRY.register(function);
    }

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
