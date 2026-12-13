package net.to0pa.npc_assembler.api.block;

import net.to0pa.npc_assembler.api.value.ValueType;
import net.minecraft.core.Direction;
import org.jspecify.annotations.Nullable;

/**
 * A setting of a block that can be turned external with the coin button in its settings panel. An
 * external setting gets a hole on the block that takes a {@link ValueBlock} of {@link #type}. Settings
 * with the same {@link #line} share one line on the block (and one coin, which turns them all external);
 * the line shows the first one's {@link #translationKey}. A block lists its settings in
 * {@link Program#externalSettings()} and reads them with {@link BlockCompiler#setting}.
 *
 * @param key             the name the setting is saved under in the block's {@code external} compound
 * @param translationKey  the text shown on the block's line, in front of the holes
 * @param type            the values the hole takes
 * @param line            settings with the same line are shown on one line, their holes side by side
 * @param argument        null, or a value for the {@code %s} in the line's text (e.g. a page number)
 * @param axis            null, or the coordinate this setting is when it is one of a position's x, y or z: a value
 *                        block in its hole can then give the matching coordinate (see {@link BlockCompiler#axis()})
 */
public record ExternalSetting<T>(String key, String translationKey, ValueType<T> type, String line, @Nullable String argument,
                                 Direction.@Nullable Axis axis) {
    /**
     * A setting on its own line.
     */
    public ExternalSetting(String key, String translationKey, ValueType<T> type) {
        this(key, translationKey, type, key, null, null);
    }

    public ExternalSetting(String key, String translationKey, ValueType<T> type, String line) {
        this(key, translationKey, type, line, null, null);
    }

    public ExternalSetting(String key, String translationKey, ValueType<T> type, String line, @Nullable String argument) {
        this(key, translationKey, type, line, argument, null);
    }

    /**
     * One coordinate of a position (x, y or z of {@code axis}): the settings of one position share {@code line}.
     */
    public static ExternalSetting<Double> coordinate(String key, String translationKey, String line, Direction.Axis axis) {
        return new ExternalSetting<>(key, translationKey, ValueType.NUMBER, line, null, axis);
    }
}
