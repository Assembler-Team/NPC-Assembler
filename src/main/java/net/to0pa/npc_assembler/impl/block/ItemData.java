package net.to0pa.npc_assembler.impl.block;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.to0pa.npc_assembler.impl.backport.valueio.ProblemReporter;
import net.to0pa.npc_assembler.impl.backport.valueio.TagValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.Optional;
import java.util.stream.Stream;

// Saves whole item stacks with their custom data (NBT on 1.20.1, components on 1.21.1), in the writing version's format.
@ApiStatus.Internal
public final class ItemData {
    private ItemData() {}

    public static final Codec<Tag> RAW_TAG_CODEC = Codec.PASSTHROUGH.comapFlatMap(
            dynamic -> DataResult.success(dynamic.convert(NbtOps.INSTANCE).getValue()),
            tag -> new Dynamic<>(NbtOps.INSTANCE, tag));

    public static final Codec<CompoundTag> RAW_CODEC = RAW_TAG_CODEC.comapFlatMap(
            tag -> {
                if (tag instanceof CompoundTag compound) {
                    return DataResult.success(compound);
                }
                return DataResult.error(() -> "Not a compound tag");
            },
            tag -> tag);

    public static boolean isCustom(ItemStack stack) {
        //? if >=1.21 {
        return !stack.isEmpty() && !stack.getComponentsPatch().isEmpty();
        //?} else {
        /*return !stack.isEmpty() && stack.hasTag();
         *///?}
    }

    public static Optional<CompoundTag> save(ItemStack stack, HolderLookup.Provider registries) {
        if (stack.isEmpty()) {
            return Optional.empty();
        }
        //? if >=1.21.6 {
        /*return Optional.of((CompoundTag) ItemStack.CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), stack).getOrThrow());
        *///?} elif >=1.21 {
        return Optional.of((CompoundTag) stack.save(registries));
        //?} else {
        /*return Optional.of(stack.save(new CompoundTag()));
         *///?}
    }

    // The stack saved in tag, or empty when it can't be read (vanilla never throws here).
    public static ItemStack load(@Nullable CompoundTag tag, HolderLookup.Provider registries) {
        if (tag == null) {
            return ItemStack.EMPTY;
        }
        //? if >=1.21.6 {
        /*return ItemStack.OPTIONAL_CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE), tag).result().orElse(ItemStack.EMPTY);
        *///?} elif >=1.21 {
        return ItemStack.parseOptional(registries, tag);
        //?} else {
        /*return ItemStack.of(tag);
         *///?}
    }

    public static String itemId(@Nullable CompoundTag tag) {
        if (tag == null) {
            return "";
        }
        ValueInput input = TagValueInput.create(ProblemReporter.DISCARDING, HolderLookup.Provider.create(Stream.empty()), tag);
        return input.getStringOr("id", "");
    }

    public static String itemId(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }
}
