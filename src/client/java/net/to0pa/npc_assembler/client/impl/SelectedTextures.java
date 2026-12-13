package net.to0pa.npc_assembler.client.impl;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.to0pa.npc_assembler.NpcAssembler;
import org.jetbrains.annotations.ApiStatus;

import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

// The selected look of a block skin (or hole outline), made in game from the normal texture: its black outline
// turns white. The outline is every opaque black pixel that is connected (8 ways) to a black pixel touching a
// transparent pixel or the texture's edge, so black details inside the block (such as the "?" of the unknown
// block) stay black. The result is registered as a texture under <path>_selected.png and is cut like the normal
// texture (Slice uses the normal texture's .png.mcmeta for it), so no _selected.png files are needed.
@ApiStatus.Internal
public final class SelectedTextures {
    private static final int BLACK = 0xFF000000; // opaque black, the same in either channel order
    private static final int WHITE = 0xFFFFFFFF;
    // the multi-selection's blue (#2A8CFF), in NativeImage's ABGR pixel order (getPixelRGBA / setPixelRGBA)
    private static final int BLUE = 0xFFFF8C2A;
    // normal texture -> its generated selected texture
    private static final Map<ResourceLocation, ResourceLocation> SELECTED = new HashMap<>();
    // normal texture -> its generated multi-selected (blue outline) texture
    private static final Map<ResourceLocation, ResourceLocation> SELECTED_BLUE = new HashMap<>();
    // generated selected texture -> its normal texture
    private static final Map<ResourceLocation, ResourceLocation> SOURCE = new HashMap<>();

    private SelectedTextures() {}

    // The selected look of tex (made the first time it is asked for). Render thread only.
    public static ResourceLocation of(ResourceLocation tex) {
        return of(tex, SELECTED, "_selected.png", WHITE);
    }

    // The multi-selected look of tex (Shift / Ctrl + click in the editor): the outline turns blue.
    public static ResourceLocation blue(ResourceLocation tex) {
        return of(tex, SELECTED_BLUE, "_selected_blue.png", BLUE);
    }

    private static ResourceLocation of(ResourceLocation tex, Map<ResourceLocation, ResourceLocation> made, String suffix, int color) {
        ResourceLocation selected = made.get(tex);
        if (selected == null) {
            selected = ResourceLocation.tryParse(tex.getNamespace() + ":" + tex.getPath().replace(".png", suffix));
            if (selected == null || !make(tex, selected, color)) {
                selected = tex; // unreadable texture: drawn unselected
            }
            made.put(tex, selected);
            SOURCE.put(selected, tex);
        }
        return selected;
    }

    // The texture a selected texture was made from (for its size and .png.mcmeta), or tex itself.
    public static ResourceLocation source(ResourceLocation tex) {
        return SOURCE.getOrDefault(tex, tex);
    }

    // Resource reload: the normal textures may have changed, so the selected ones are made again when next drawn.
    public static void reload(ResourceManager resourceManager) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> {
            for (ResourceLocation selected : SOURCE.keySet()) {
                if (!SOURCE.get(selected).equals(selected)) {
                    minecraft.getTextureManager().release(selected);
                }
            }
            SELECTED.clear();
            SELECTED_BLUE.clear();
            SOURCE.clear();
        });
    }

    private static boolean make(ResourceLocation tex, ResourceLocation selected, int color) {
        Optional<Resource> png = Minecraft.getInstance().getResourceManager().getResource(tex);
        if (png.isEmpty()) {
            return false;
        }
        NativeImage image;
        try (InputStream in = png.get().open()) {
            image = NativeImage.read(in);
        } catch (Exception e) {
            NpcAssembler.LOGGER.warn("Could not read {} to make its selected look", tex, e);
            return false;
        }
        colorOutline(image, color);
        Minecraft.getInstance().getTextureManager().register(selected, new DynamicTexture(image));
        return true;
    }

    private static void colorOutline(NativeImage image, int color) {
        int w = image.getWidth();
        int h = image.getHeight();
        boolean[] outline = new boolean[w * h];
        ArrayDeque<Integer> todo = new ArrayDeque<>();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (image.getPixelRGBA(x, y) == BLACK && touchesOutside(image, x, y)) {
                    outline[y * w + x] = true;
                    todo.add(y * w + x);
                }
            }
        }
        // spread through the black pixels connected to those
        while (!todo.isEmpty()) {
            int index = todo.poll();
            int x = index % w;
            int y = index / w;
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    int nx = x + dx;
                    int ny = y + dy;
                    if (nx < 0 || ny < 0 || nx >= w || ny >= h || outline[ny * w + nx]) {
                        continue;
                    }
                    if (image.getPixelRGBA(nx, ny) == BLACK) {
                        outline[ny * w + nx] = true;
                        todo.add(ny * w + nx);
                    }
                }
            }
        }
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (outline[y * w + x]) {
                    image.setPixelRGBA(x, y, color);
                }
            }
        }
    }

    // whether a neighbor (8 ways) of (x, y) is transparent or off the texture
    private static boolean touchesOutside(NativeImage image, int x, int y) {
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                int nx = x + dx;
                int ny = y + dy;
                if (nx < 0 || ny < 0 || nx >= image.getWidth() || ny >= image.getHeight()
                        || (image.getPixelRGBA(nx, ny) >>> 24) == 0) {
                    return true;
                }
            }
        }
        return false;
    }
}
