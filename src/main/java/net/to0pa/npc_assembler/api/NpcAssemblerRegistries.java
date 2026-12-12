package net.to0pa.npc_assembler.api;

import net.to0pa.npc_assembler.api.block.BlockCategory;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.Platform;

/**
 * The mod's custom registries, in one place (the analog of Minecraft's {@code BuiltInRegistries}).
 * Each is created by the loader's API through {@link Platform#createRegistry}: FabricRegistryBuilder
 * on Fabric, NewRegistryEvent on NeoForge, a plain {@code MappedRegistry} on Forge 1.20.1 (whose
 * NewRegistryEvent only yields {@code IForgeRegistry}, not a vanilla {@code Registry}).
 * Not synced over the network: both sides register the same block types at startup.
 */
public final class NpcAssemblerRegistries {
    public static final ResourceKey<Registry<BlockKind>> BLOCK_KINDS_KEY = ResourceKey.createRegistryKey(NpcAssembler.id("block_kind"));
    public static final ResourceKey<Registry<BlockCategory>> BLOCK_CATEGORIES_KEY = ResourceKey.createRegistryKey(NpcAssembler.id("block_category"));

    public static final Registry<BlockKind> BLOCK_KINDS = Platform.INSTANCE.createRegistry(BLOCK_KINDS_KEY);
    public static final Registry<BlockCategory> BLOCK_CATEGORIES = Platform.INSTANCE.createRegistry(BLOCK_CATEGORIES_KEY);

    private NpcAssemblerRegistries() {}
}
