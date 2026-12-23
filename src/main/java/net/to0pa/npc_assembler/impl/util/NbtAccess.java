package net.to0pa.npc_assembler.impl.util;

import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.ApiStatus;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

// Reads tags the same way on every version: 1.21.5+ returns optionals, older versions fall back to empty values.
@ApiStatus.Internal
public final class NbtAccess {
    private NbtAccess() {}

    public static boolean hasCompound(CompoundTag tag, String key) {
        return tag.get(key) instanceof CompoundTag;
    }

    public static boolean hasString(CompoundTag tag, String key) {
        return tag.contains(key) && tag.get(key).getId() == Tag.TAG_STRING;
    }

    public static boolean hasList(CompoundTag tag, String key) {
        return tag.get(key) instanceof ListTag;
    }

    public static String string(CompoundTag tag, String key) {
        //? if >=1.21.5 {
        /*return tag.getStringOr(key, "");
        *///?} else {
        return tag.getString(key);
        //?}
    }

    public static boolean bool(CompoundTag tag, String key) {
        //? if >=1.21.5 {
        /*return tag.getBooleanOr(key, false);
        *///?} else {
        return tag.getBoolean(key);
        //?}
    }

    public static double number(CompoundTag tag, String key, double fallback) {
        //? if >=1.21.5 {
        /*return tag.getDoubleOr(key, fallback);
        *///?} else {
        return tag.contains(key) ? tag.getDouble(key) : fallback;
        //?}
    }

    public static CompoundTag compound(CompoundTag tag, String key) {
        //? if >=1.21.5 {
        /*return tag.getCompoundOrEmpty(key);
        *///?} else {
        return tag.getCompound(key);
        //?}
    }

    public static CompoundTag compound(ListTag list, int index) {
        //? if >=1.21.5 {
        /*return list.getCompoundOrEmpty(index);
        *///?} else {
        return list.getCompound(index);
        //?}
    }

    // A list of compounds, or an empty list.
    public static ListTag compounds(CompoundTag tag, String key) {
        //? if >=1.21.5 {
        /*return tag.getListOrEmpty(key);
        *///?} else {
        return tag.getList(key, Tag.TAG_COMPOUND);
        //?}
    }

    public static int[] ints(CompoundTag tag, String key) {
        //? if >=1.21.5 {
        /*return tag.getIntArray(key).orElseGet(() -> new int[0]);
        *///?} else {
        return tag.getIntArray(key);
        //?}
    }

    public static Set<String> keys(CompoundTag tag) {
        //? if >=1.21.5 {
        /*return tag.keySet();
        *///?} else {
        return tag.getAllKeys();
        //?}
    }

    public static double toDouble(NumericTag tag) {
        //? if >=1.21.5 {
        /*return tag.doubleValue();
        *///?} else {
        return tag.getAsDouble();
        //?}
    }

    public static long toLong(NumericTag tag) {
        //? if >=1.21.5 {
        /*return tag.longValue();
        *///?} else {
        return tag.getAsLong();
        //?}
    }

    // The text of a string tag without quotes, any other tag as SNBT.
    public static String toText(Tag tag) {
        //? if >=1.21.5 {
        /*return tag.asString().orElseGet(tag::toString);
        *///?} else {
        return tag.getAsString();
        //?}
    }

    // UUIDs are saved as an int array, like vanilla does.
    public static void putUuid(CompoundTag tag, String key, UUID uuid) {
        tag.putIntArray(key, UUIDUtil.uuidToIntArray(uuid));
    }

    public static Optional<UUID> uuid(CompoundTag tag, String key) {
        int[] ints = ints(tag, key);
        return ints.length == 4 ? Optional.of(UUIDUtil.uuidFromIntArray(ints)) : Optional.empty();
    }
}
