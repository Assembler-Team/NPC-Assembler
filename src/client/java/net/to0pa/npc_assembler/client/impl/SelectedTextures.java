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
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

// The selected look of a block skin (or hole outline), made in game from the normal texture: its black outline
// turns white (or blue for multi-selection). The outline is every opaque black pixel connected (8 ways) to a black
// pixel touching a transparent pixel or the texture's edge, so black details inside the block stay black. If a
// resource pack supplies an explicit <path>_selected.png override, that texture is used instead.
@ApiStatus.Internal
public final class SelectedTextures {
    private static final int BLACK = 0xFF000000; // opaque black, the same in either channel order
    private static final int WHITE = 0xFFFFFFFF;
    // the multi-selection's blue (#2A8CFF), in NativeImage's ABGR pixel order (getPixelRGBA / setPixelRGBA)
    private static final int BLUE = 0xFFFF8C2A;
    private static final String SELECTED_SUFFIX = "_selected.png";
    private static final String BLUE_SUFFIX = "_selected_blue.png";

    // normal texture -> its selected / multi-selected texture
    private static final Map<ResourceLocation, ResourceLocation> SELECTED = new HashMap<>();
    private static final Map<ResourceLocation, ResourceLocation> SELECTED_BLUE = new HashMap<>();
    // selected texture -> its normal texture (for Slice .mcmeta lookup)
    private static final Map<ResourceLocation, ResourceLocation> SOURCE = new HashMap<>();
    // dynamically generated textures owned by us, closed on resource reload so off-heap NativeImages do not leak
    private static final Map<ResourceLocation, DynamicTexture> GENERATED = new HashMap<>();

    private SelectedTextures() {}

    // The selected look of tex (made the first time it is asked for). Render thread only.
    public static ResourceLocation of(ResourceLocation tex) {
        return of(tex, SELECTED, SELECTED_SUFFIX, WHITE);
    }

    // The multi-selected look of tex (Shift / Ctrl + click in the editor): the outline turns blue.
    public static ResourceLocation blue(ResourceLocation tex) {
        return of(tex, SELECTED_BLUE, BLUE_SUFFIX, BLUE);
    }

    private static ResourceLocation of(ResourceLocation tex, Map<ResourceLocation, ResourceLocation> cache,
                                       String suffix, int color) {
        ResourceLocation selected = cache.get(tex);
        if (selected != null) {
            return selected;
        }
        ResourceLocation candidate = variantId(tex, suffix);
        if (Minecraft.getInstance().getResourceManager().getResource(candidate).isPresent()
                || make(tex, candidate, color)) {
            selected = candidate;
            SOURCE.put(selected, tex);
        } else {
            selected = tex; // unreadable texture: drawn unselected
        }
        cache.put(tex, selected);
        return selected;
    }

    private static ResourceLocation variantId(ResourceLocation tex, String suffix) {
        String path = tex.getPath();
        String base = path.endsWith(".png") ? path.substring(0, path.length() - 4) : path;
        return tex.withPath(base + suffix);
    }

    // The texture a selected texture was made from (for its size and .png.mcmeta), or tex itself.
    public static ResourceLocation source(ResourceLocation tex) {
        return SOURCE.getOrDefault(tex, tex);
    }

    // Resource reload: release and close every generated DynamicTexture so normal textures can be re-derived.
    public static void reload(ResourceManager resourceManager) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> {
            for (Map.Entry<ResourceLocation, DynamicTexture> entry : GENERATED.entrySet()) {
                minecraft.getTextureManager().release(entry.getKey());
                entry.getValue().close();
            }
            GENERATED.clear();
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
        try {
            colorOutline(image, color);
            DynamicTexture dynamic = new DynamicTexture(image);
            Minecraft.getInstance().getTextureManager().register(selected, dynamic);
            GENERATED.put(selected, dynamic);
            return true;
        } catch (RuntimeException e) {
            image.close();
            throw e;
        }
    }

    private static void colorOutline(NativeImage image, int color) {
        int w = image.getWidth();
        int h = image.getHeight();
        boolean[] outline = new boolean[w * h];
        int[] queue = new int[w * h];
        int head = 0;
        int tail = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (image.getPixelRGBA(x, y) == BLACK && touchesOutside(image, x, y)) {
                    int index = y * w + x;
                    outline[index] = true;
                    queue[tail++] = index;
                }
            }
        }
        // spread through the black pixels connected to those
        while (head < tail) {
            int index = queue[head++];
            int x = index % w;
            int y = index / w;
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    int nx = x + dx;
                    int ny = y + dy;
                    if (nx < 0 || ny < 0 || nx >= w || ny >= h) {
                        continue;
                    }
                    int neighbor = ny * w + nx;
                    if (outline[neighbor] || image.getPixelRGBA(nx, ny) != BLACK) {
                        continue;
                    }
                    outline[neighbor] = true;
                    queue[tail++] = neighbor;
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
        int w = image.getWidth();
        int h = image.getHeight();
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                int nx = x + dx;
                int ny = y + dy;
                if (nx < 0 || ny < 0 || nx >= w || ny >= h
                        || (image.getPixelRGBA(nx, ny) >>> 24) == 0) {
                    return true;
                }
            }
        }
        return false;
    }
}
