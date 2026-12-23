package net.to0pa.npc_assembler.impl.block;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import net.minecraft.commands.arguments.NbtPathArgument;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.Entity;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.runtime.BlockContext;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import net.to0pa.npc_assembler.impl.util.EntityAccess;
import net.to0pa.npc_assembler.impl.util.NbtAccess;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

// Shared entity-target and NBT-data helpers used by DataValue, ScoreboardValue, ScoreboardModify,
// EntityPositionValue and the data host functions.
@ApiStatus.Internal
public final class DataCondition {
    private DataCondition() {}

    // Who a block reads or changes: the NPC, the player, or the entity whose UUID is typed (or given by a Text value
    // block in the UUID hole). An entity that isn't loaded, or a text that isn't a UUID, finds nothing.
    public enum Target implements StringRepresentable {
        NPC, PLAYER, UUID;

        public static final Codec<Target> CODEC = StringRepresentable.fromEnum(Target::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }

        public String translationKey() {
            return "npc_assembler.editor.data_condition_target." + getSerializedName();
        }
    }

    public enum Check implements StringRepresentable {
        EXISTS,
        // The data at the path matches. For compounds/lists only the given keys must be there.
        MATCHES,
        GREATER,
        LESS;

        public static final Codec<Check> CODEC = StringRepresentable.fromEnum(Check::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }

        public String translationKey() {
            return "npc_assembler.editor.data_condition_check." + getSerializedName();
        }

        public boolean needsValue() {
            return this != EXISTS;
        }
    }

    // The Entity setting of every block with a Target choice. Turned external, the whole choice becomes a Text hole
    // that takes the entity's UUID: NPC UUID / Player UUID, or any Text value block. An empty hole uses the choice.
    public static final ExternalSetting<String> ENTITY_SETTING =
            new ExternalSetting<>("entity", "npc_assembler.editor.line.target_entity", ValueType.TEXT);
    public static final int MAX_UUID_LENGTH = 64;
    public static final List<ExternalSetting<?>> TARGET_SETTINGS = List.of(ENTITY_SETTING);

    // A UUID typed or taken from a value block, cut to MAX_UUID_LENGTH.
    public static String clampUuid(String text) {
        return text.length() > MAX_UUID_LENGTH ? text.substring(0, MAX_UUID_LENGTH) : text;
    }

    // Saves a block's target and, for UUID, its uuid (shared by every block with a Target choice).
    static void writeTarget(ValueOutput output, Target target, Target fallback, String uuid) {
        if (target != fallback) {
            output.store("target", Target.CODEC, target);
        }
        if (target == Target.UUID && !uuid.isEmpty()) {
            output.putString("uuid", uuid);
        }
    }

    static Target readTarget(ValueInput input, Target fallback) {
        return input.read("target", Target.CODEC).orElse(fallback);
    }

    static String readUuid(ValueInput input) {
        return clampUuid(input.getStringOr("uuid", ""));
    }

    // The holes a value block with a Target choice shows inside it: the Entity hole, while it is external.
    static List<ExternalSetting<?>> targetHoles(Program block) {
        return block.isExternal(ENTITY_SETTING.key()) ? TARGET_SETTINGS : List.of();
    }

    // The holes of Entity data / Get score while their first setting (path / objective) or their Entity choice is
    // external: [first] of [entity], a setting that isn't external shown as its text (see inlineText).
    static List<ExternalSetting<?>> targetHoles(Program block, ExternalSetting<?> first, List<ExternalSetting<?>> both) {
        return block.isExternal(first.key()) || block.isExternal(ENTITY_SETTING.key()) ? both : List.of();
    }

    // The short name of the entity: NPC / Player / UUID.
    public static String whoName(Target target) {
        return Component.translatable(switch (target) {
            case NPC -> "npc_assembler.editor.entity_position_npc";
            case PLAYER -> "npc_assembler.editor.entity_position_player";
            case UUID -> "npc_assembler.editor.entity_position_uuid";
        }).getString();
    }

    // The text before the UUID hole of such a value block: "<what> of".
    static Component targetPrefix(Component what) {
        return Component.translatable("npc_assembler.editor.target_of", what);
    }

    // The tags at path in the entity's data (path filled with ${player}/${self}), empty when the path is invalid
    // or nothing is there. Used by the Entity data value block (DataValue).
    public static Optional<List<Tag>> find(Entity entity, BlockContext context, String path) {
        Optional<NbtPathArgument.NbtPath> parsedPath = EditData.parsePath(context.fill(path));
        if (parsedPath.isEmpty()) {
            return Optional.empty();
        }
        CompoundTag root = EntityAccess.save(entity);
        try {
            List<Tag> found = parsedPath.get().get(root);
            return found.isEmpty() ? Optional.empty() : Optional.of(found);
        } catch (CommandSyntaxException e) {
            return Optional.empty(); // nothing at the path
        }
    }

    public static boolean test(Entity entity, BlockContext context, String path, Check check, String value) {
        Optional<List<Tag>> found = find(entity, context, path);
        if (found.isEmpty()) {
            return false;
        }
        if (check == Check.EXISTS) {
            return true;
        }
        Optional<Tag> expected = EditData.parseValue(context.fill(value));
        if (expected.isEmpty()) {
            return false;
        }
        for (Tag tag : found.get()) {
            if (matches(check, expected.get(), tag)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matches(Check check, Tag expected, Tag actual) {
        if (check == Check.MATCHES) {
            return NbtUtils.compareNbt(expected, actual, true);
        }
        if (!(expected instanceof NumericTag wanted) || !(actual instanceof NumericTag number)) {
            return false;
        }
        if (check == Check.GREATER) {
            return NbtAccess.toDouble(number) > NbtAccess.toDouble(wanted);
        }
        return NbtAccess.toDouble(number) < NbtAccess.toDouble(wanted);
    }

    static boolean isValidCheckValue(Check check, String value) {
        if (!check.needsValue()) {
            return true;
        }
        Optional<Tag> expected = EditData.parseValue(value);
        return expected.isPresent() && (check == Check.MATCHES || expected.get() instanceof NumericTag);
    }
}
