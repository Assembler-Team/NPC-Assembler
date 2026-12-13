package net.to0pa.npc_assembler.client.impl;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.to0pa.npc_assembler.NpcAssembler;
import org.jetbrains.annotations.ApiStatus;

import java.io.InputStream;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.IntPredicate;

@ApiStatus.Internal
public final class Slice {
    private static final Map<ResourceLocation, Slice> CACHE = new HashMap<>();

    // "border"/"padding": one number for all sides, or per-side numbers (-1 = keep the current side).
    private static final Codec<int[]> SIDES_CODEC = Codec.either(Codec.INT, Codec.unboundedMap(Codec.STRING, Codec.INT)).comapFlatMap(
            either -> either.map(
                    all -> DataResult.success(new int[]{all, all, all, all}),
                    map -> DataResult.success(new int[]{
                            map.getOrDefault("left", -1), map.getOrDefault("top", -1),
                            map.getOrDefault("right", -1), map.getOrDefault("bottom", -1)})),
            sides -> {
                if (sides[0] == sides[1] && sides[1] == sides[2] && sides[2] == sides[3]) {
                    return Either.left(sides[0]);
                }
                return Either.right(Map.of("left", sides[0], "top", sides[1], "right", sides[2], "bottom", sides[3]));
            });

    private record Fixed(int width, int height) {
        private static final Codec<Fixed> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.INT.xmap(value -> Math.max(0, value), value -> value).optionalFieldOf("width", 0).forGetter(Fixed::width),
                Codec.INT.xmap(value -> Math.max(0, value), value -> value).optionalFieldOf("height", 0).forGetter(Fixed::height)
        ).apply(instance, Fixed::new));
    }

    private record SliceMeta(boolean fit, String scaling, Optional<int[]> border, Optional<int[]> padding,
                             Optional<Fixed> fixed) {
        private static final Codec<SliceMeta> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.BOOL.optionalFieldOf("fit", true).forGetter(SliceMeta::fit),
                Codec.STRING.optionalFieldOf("scaling", "tile").forGetter(SliceMeta::scaling),
                SIDES_CODEC.optionalFieldOf("border").forGetter(SliceMeta::border),
                SIDES_CODEC.optionalFieldOf("padding").forGetter(SliceMeta::padding),
                Fixed.CODEC.optionalFieldOf("fixed").forGetter(SliceMeta::fixed)
        ).apply(instance, SliceMeta::new));
    }

    private static final Codec<SliceMeta> FILE_CODEC = SliceMeta.CODEC.fieldOf(NpcAssembler.MOD_ID).codec();

    public int width = 16;
    public int height = 16;
    public int left;
    public int top;
    public int right;
    public int bottom;
    public int padLeft;
    public int padTop;
    public int padRight;
    public int padBottom;
    public boolean stretch;
    public int fixedWidth;
    public int fixedHeight;
    public boolean fit = true;

    private Slice() {}

    // Cached per texture. Cleared on client resource reloads (ClientHooks#init). A generated selected texture
    // (see SelectedTextures) is cut like the texture it was made from.
    public static Slice of(ResourceLocation texture) {
        return CACHE.computeIfAbsent(texture, tex -> load(SelectedTextures.source(tex)));
    }

    public static void reload(ResourceManager resourceManager) {
        CACHE.clear();
    }

    private static Slice load(ResourceLocation texture) {
        Slice slice = new Slice();
        int[] pixels = null;
        ResourceManager resources = Minecraft.getInstance().getResourceManager();
        try {
            Optional<Resource> png = resources.getResource(texture);
            if (png.isPresent()) {
                try (InputStream in = png.get().open();
                     NativeImage image = NativeImage.read(in)) {
                    slice.width = image.getWidth();
                    slice.height = image.getHeight();
                    pixels = new int[slice.width * slice.height];
                    for (int y = 0; y < slice.height; y++) {
                        for (int x = 0; x < slice.width; x++) {
                            pixels[y * slice.width + x] = image.getPixelRGBA(x, y);
                        }
                    }
                }
            }
        } catch (Exception e) {
            NpcAssembler.LOGGER.warn("Could not read size of {}", texture, e);
        }
        int fallback = Math.max(1, Math.min(slice.width, slice.height) / 4);
        slice.left = slice.top = slice.right = slice.bottom = fallback;
        try {
            Optional<Resource> meta = resources.getResource(texture.withSuffix(".mcmeta"));
            if (meta.isPresent()) {
                try (Reader reader = meta.get().openAsReader()) {
                    JsonElement json = JsonParser.parseReader(reader);
                    FILE_CODEC.parse(JsonOps.INSTANCE, json)
                            .resultOrPartial(error -> NpcAssembler.LOGGER.warn("Ignoring bad {}.mcmeta entry: {}", texture, error))
                            .ifPresent(slice::apply);
                }
            }
        } catch (Exception e) {
            NpcAssembler.LOGGER.warn("Could not read {}.mcmeta, using defaults", texture, e);
        }
        // a texture with no border repeats as a whole (a pattern), so it is never narrowed
        if (pixels != null && slice.fit && slice.left + slice.top + slice.right + slice.bottom > 0) {
            slice.fitRepeatingBand(pixels);
        }
        return slice;
    }

    // Narrows the repeating band to the longest identical run, so notches don't mark when repeated.
    private void fitRepeatingBand(int[] px) {
        Optional<int[]> rows = longestRun(top, height - bottom, index -> rowEquals(px, index, index + 1));
        if (rows.isPresent()) {
            top = rows.get()[0];
            bottom = height - rows.get()[1];
        }
        Optional<int[]> cols = longestRun(left, width - right, index -> colEquals(px, index, index + 1));
        if (cols.isPresent()) {
            left = cols.get()[0];
            right = width - cols.get()[1];
        }
    }

    private static Optional<int[]> longestRun(int from, int to, IntPredicate sameAsNext) {
        if (to - from <= 1) {
            return Optional.empty();
        }
        boolean uniform = true;
        for (int i = from; i < to - 1; i++) {
            if (!sameAsNext.test(i)) {
                uniform = false;
                break;
            }
        }
        if (uniform) {
            return Optional.empty();
        }
        int bestStart = from;
        int bestLen = 1;
        int start = from;
        for (int i = from; i < to; i++) {
            if (i == to - 1 || !sameAsNext.test(i)) {
                int len = i + 1 - start;
                if (len > bestLen) {
                    bestLen = len;
                    bestStart = start;
                }
                start = i + 1;
            }
        }
        return Optional.of(new int[]{bestStart, bestStart + bestLen});
    }

    private boolean rowEquals(int[] px, int row, int otherRow) {
        for (int x = 0; x < width; x++) {
            if (px[row * width + x] != px[otherRow * width + x]) {
                return false;
            }
        }
        return true;
    }

    private boolean colEquals(int[] px, int col, int otherCol) {
        for (int y = 0; y < height; y++) {
            if (px[y * width + col] != px[y * width + otherCol]) {
                return false;
            }
        }
        return true;
    }

    private void apply(SliceMeta meta) {
        fit = meta.fit();
        stretch = "stretch".equals(meta.scaling());
        meta.fixed().ifPresent(fixed -> {
            fixedWidth = fixed.width();
            fixedHeight = fixed.height();
        });
        meta.border().ifPresent(border -> {
            if (border[0] >= 0) left = border[0];
            if (border[1] >= 0) top = border[1];
            if (border[2] >= 0) right = border[2];
            if (border[3] >= 0) bottom = border[3];
        });
        meta.padding().ifPresent(padding -> {
            padLeft = Math.max(0, padding[0]);
            padTop = Math.max(0, padding[1]);
            padRight = Math.max(0, padding[2]);
            padBottom = Math.max(0, padding[3]);
        });
    }
}
