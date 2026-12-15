package net.to0pa.npc_assembler.api.block;

/**
 * A titled group of blocks inside a {@link BlockCategory} of the editor palette (for example Chat or Effect in
 * Advanced). Give one to a block type with {@link BlockKind.Builder#subcategory(BlockSubcategory)}. Within a category, the blocks
 * without a subcategory come first (under the category's own title), then the subcategories, highest
 * {@link #weight} first (the order their first block was registered in for equal weights).
 *
 * @param translationKey the lang key of its title, e.g. {@code mymod.npc_subcategory.magic}
 * @param weight         the ordering weight inside its category
 */
public record BlockSubcategory(String translationKey, int weight) {
}
