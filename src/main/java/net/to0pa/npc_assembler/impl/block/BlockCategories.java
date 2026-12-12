package net.to0pa.npc_assembler.impl.block;

import net.minecraft.core.Registry;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.api.block.BlockCategory;
import net.to0pa.npc_assembler.api.NpcAssemblerRegistries;
import org.jetbrains.annotations.ApiStatus;

// The built-in palette categories, registered into NpcAssemblerRegistries#BLOCK_CATEGORIES on class load.
@ApiStatus.Internal
public final class BlockCategories {
    public static final BlockCategory BASIC = Registry.register(NpcAssemblerRegistries.BLOCK_CATEGORIES, NpcAssembler.id("basic"), new BlockCategory(10));
    public static final BlockCategory ADVANCED = Registry.register(NpcAssemblerRegistries.BLOCK_CATEGORIES, NpcAssembler.id("advanced"), new BlockCategory(10));
    public static final BlockCategory WORLD = Registry.register(NpcAssemblerRegistries.BLOCK_CATEGORIES, NpcAssembler.id("world"), new BlockCategory(10));
    public static final BlockCategory DATA = Registry.register(NpcAssemblerRegistries.BLOCK_CATEGORIES, NpcAssembler.id("data"), new BlockCategory(10));

    private BlockCategories() {}
}
