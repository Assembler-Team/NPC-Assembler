package net.to0pa.npc_assembler.impl.block;

import net.minecraft.core.Registry;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.api.block.BlockCategory;
import net.to0pa.npc_assembler.api.block.BlockSubcategory;
import net.to0pa.npc_assembler.api.NpcAssemblerRegistries;
import org.jetbrains.annotations.ApiStatus;

// The built-in palette categories, registered into NpcAssemblerRegistries#BLOCK_CATEGORIES on class load.
@ApiStatus.Internal
public final class BlockCategories {
    public static final BlockCategory BASIC = Registry.register(NpcAssemblerRegistries.BLOCK_CATEGORIES, NpcAssembler.id("basic"), new BlockCategory(10));
    public static final BlockCategory ADVANCED = Registry.register(NpcAssemblerRegistries.BLOCK_CATEGORIES, NpcAssembler.id("advanced"), new BlockCategory(10));
    public static final BlockCategory DATA = Registry.register(NpcAssemblerRegistries.BLOCK_CATEGORIES, NpcAssembler.id("data"), new BlockCategory(10));
    // blocks that will be removed: last in the category panel, with a warning on top of their blocks
    public static final BlockCategory LEGACY = Registry.register(NpcAssemblerRegistries.BLOCK_CATEGORIES, NpcAssembler.id("legacy"), new BlockCategory(-100));

    // Advanced's and Data's titled groups, in palette order.
    public static final BlockSubcategory CHAT = sub("advanced.chat", 30);
    public static final BlockSubcategory EFFECT = sub("advanced.effect", 20);
    public static final BlockSubcategory WORLD = sub("advanced.world", 10);
    public static final BlockSubcategory LOGIC = sub("data.logic", 60);
    public static final BlockSubcategory VARIABLES = sub("data.variables", 55);
    public static final BlockSubcategory ENTITY_DATA = sub("data.entity_data", 50);
    public static final BlockSubcategory SCOREBOARD = sub("data.scoreboard", 40);
    public static final BlockSubcategory NUMBERS = sub("data.numbers", 30);
    public static final BlockSubcategory TEXT = sub("data.text", 20);
    public static final BlockSubcategory BLOCKS = sub("data.blocks", 10);
    public static final BlockSubcategory ITEMS = sub("data.items", 5);

    private static BlockSubcategory sub(String path, int weight) {
        return new BlockSubcategory("npc_assembler.editor.palette." + path, weight);
    }

    private BlockCategories() {}
}
