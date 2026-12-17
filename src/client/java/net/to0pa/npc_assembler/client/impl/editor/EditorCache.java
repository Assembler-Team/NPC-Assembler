package net.to0pa.npc_assembler.client.impl.editor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.to0pa.npc_assembler.api.NpcAssemblerRegistries;
import net.to0pa.npc_assembler.api.block.BlockCategory;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.client.api.BlockEditors;
import net.to0pa.npc_assembler.impl.block.BlockPin;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Pre-warms editor CPU metadata caches off-thread and uploads editor textures on the render thread during
 * Minecraft's client resource reload (startup splash and F3+T), avoiding a first-open stutter in {@link EditorScreen}.
 */
@ApiStatus.Internal
public final class EditorCache {
    private static final String EDITOR_TEXTURES_PREFIX = "textures/gui/editor";
    private static final String BLOCK_SKIN_PREFIX = "textures/gui/editor/block_";

    private static Set<ResourceLocation> cached = Set.of();

    private EditorCache() {}

    // The textures uploaded on the last resource reload, for the debug window.
    static Set<ResourceLocation> cachedTextures() {
        return cached;
    }

    public record Prepared(
            Map<ResourceLocation, List<int[]>> holeInsideRuns,
            Map<ResourceLocation, int[]> shading,
            Map<ResourceLocation, BlockPainter.SliceMeta> sliceMeta,
            Map<ResourceLocation, Optional<ResourceLocation>> categoryIcons,
            Set<ResourceLocation> editorTextures,
            @Nullable List<BlockPin> pinnedBlocks,
            @Nullable List<Integer> colorHistory) {
    }

    /**
     * Runs on a background resource-reload worker thread: decodes hole masks, computes block shading colors,
     * parses slice metadata, resolves category icons, and reads local editor preference JSONs.
     */
    public static Prepared prepare(ResourceManager resources) {
        BuiltinEditors.init();

        Map<ResourceLocation, List<int[]>> holeInsideRuns = new HashMap<>();
        holeInsideRuns.put(BlockPainter.HOLE_INSIDE, BlockPainter.readHoleInside(resources, BlockPainter.HOLE_INSIDE));
        holeInsideRuns.put(BlockPainter.LOGIC_HOLE_INSIDE, BlockPainter.readHoleInside(resources, BlockPainter.LOGIC_HOLE_INSIDE));

        Set<ResourceLocation> editorTextures = new LinkedHashSet<>(
                resources.listResources(EDITOR_TEXTURES_PREFIX, id -> id.getPath().endsWith(".png")).keySet());
        Set<ResourceLocation> skins = new LinkedHashSet<>();
        skins.add(BlockPainter.BASE);
        skins.add(BlockPainter.UNKNOWN);
        editorTextures.add(BlockPainter.BASE);
        editorTextures.add(BlockPainter.UNKNOWN);

        for (BlockKind kind : NpcAssemblerRegistries.BLOCK_KINDS) {
            ResourceLocation skin = BlockEditors.get(kind).texture(kind);
            if (skin != null) {
                skins.add(skin);
                editorTextures.add(skin);
            }
        }
        for (ResourceLocation texture : editorTextures) {
            if (isBlockSkinPath(texture.getPath())) {
                skins.add(texture);
            }
        }

        Map<ResourceLocation, int[]> shading = new HashMap<>();
        for (ResourceLocation skin : skins) {
            shading.put(skin, BlockPainter.readShading(resources, skin));
        }

        Map<ResourceLocation, BlockPainter.SliceMeta> sliceMeta = new HashMap<>();
        for (ResourceLocation texture : editorTextures) {
            sliceMeta.put(texture, BlockPainter.readSliceMeta(resources, texture));
        }

        Map<ResourceLocation, Optional<ResourceLocation>> categoryIcons = new HashMap<>();
        for (BlockCategory category : NpcAssemblerRegistries.BLOCK_CATEGORIES) {
            ResourceLocation categoryId = category.id();
            if (categoryId == null) {
                continue;
            }
            Optional<ResourceLocation> icon = NpcImGui.resolveCategoryIcon(resources, categoryId);
            categoryIcons.put(categoryId, icon);
            icon.ifPresent(editorTextures::add);
        }

        List<BlockPin> pinnedBlocks = PinnedBlocks.isLoaded() ? null : PinnedBlocks.readFromDisk();
        List<Integer> colorHistory = ColorHistory.isLoaded() ? null : ColorHistory.readFromDisk();
        return new Prepared(holeInsideRuns, shading, sliceMeta, categoryIcons, editorTextures, pinnedBlocks, colorHistory);
    }

    /**
     * Runs on the render thread while Minecraft's loading overlay is active: installs prepared CPU caches,
     * resolves block shapes and kind metadata, and uploads editor PNGs into {@link TextureManager}.
     */
    public static void apply(Prepared prepared, ResourceManager resources) {
        BlockEditors.clearShapeCache();
        BlockPainter.applyPreloaded(prepared.holeInsideRuns(), prepared.shading(), prepared.sliceMeta());

        Set<ResourceLocation> texturesToWarm = new LinkedHashSet<>(prepared.editorTextures());
        for (BlockKind kind : NpcAssemblerRegistries.BLOCK_KINDS) {
            texturesToWarm.add(BlockEditors.texture(kind));
            ResourceLocation[] shape = BlockEditors.shape(kind);
            Collections.addAll(texturesToWarm, shape);
            for (ResourceLocation piece : shape) {
                BlockPainter.ensureSliceMeta(resources, piece);
            }
        }

        NpcImGui.applyPreloadedCategoryIcons(prepared.categoryIcons());
        EditorScreen.warmKindCaches();
        if (prepared.pinnedBlocks() != null) {
            PinnedBlocks.applyPreloaded(prepared.pinnedBlocks());
        }
        if (prepared.colorHistory() != null) {
            ColorHistory.applyPreloaded(prepared.colorHistory());
        }

        cached = texturesToWarm;
        TextureManager textureManager = Minecraft.getInstance().getTextureManager();
        for (ResourceLocation texture : texturesToWarm) {
            textureManager.getTexture(texture);
        }
    }

    private static boolean isBlockSkinPath(String path) {
        return path.startsWith(BLOCK_SKIN_PREFIX)
                && !path.endsWith("_arm.png")
                && !path.endsWith("_footer.png")
                && !path.endsWith("_branch.png")
                && !path.endsWith("_developped.png")
                && !path.endsWith("_selected.png")
                && !path.endsWith("_selected_blue.png");
    }
}
