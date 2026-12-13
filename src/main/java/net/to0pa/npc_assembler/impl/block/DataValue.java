package net.to0pa.npc_assembler.impl.block;

import com.mojang.serialization.Codec;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;

// Value block "Entity data": reads an entity's NBT data at a path and gives, depending on "Returns":
// - Logic: whether the data satisfies the check (exists / matches / greater / less),
// - Number: the number at the path,
// - Text: the data at the path as text (a string tag's text, else its SNBT).
// Its value type follows "Returns", so it only fits holes of that type (the editor pops it out of a hole that no
// longer takes it). Nothing at the path (Number/Text): no value, so the setting uses its menu value.
@ApiStatus.Internal
public final class DataValue extends InlineValue<Object> implements TargetHolder {
    public enum Returns implements StringRepresentable {
        NUMBER(ValueType.NUMBER), LOGIC(ValueType.BOOLEAN), TEXT(ValueType.TEXT);

        public static final Codec<Returns> CODEC = StringRepresentable.fromEnum(Returns::values);

        public final ValueType<?> type;

        Returns(ValueType<?> type) {
            this.type = type;
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }

        public String translationKey() {
            return "npc_assembler.editor.data_value_returns." + getSerializedName();
        }
    }

    // the path can be external (a Text hole), and so can the Entity choice
    public static final ExternalSetting<String> PATH_SETTING =
            new ExternalSetting<>("path", "npc_assembler.editor.line.data_path", ValueType.TEXT);
    // Logic only, for matches / greater / less: the value compared with
    public static final ExternalSetting<String> VALUE_SETTING =
            new ExternalSetting<>("value", "npc_assembler.editor.line.data_value", ValueType.TEXT);
    private static final int MAX_INLINE_LENGTH = 16;
    private static final List<ExternalSetting<?>> SETTINGS = List.of(PATH_SETTING, DataCondition.ENTITY_SETTING, VALUE_SETTING);
    private static final List<ExternalSetting<?>> SHOWN = List.of(PATH_SETTING, DataCondition.ENTITY_SETTING);

    public Returns returns;
    public DataCondition.Target target;
    // the entity's UUID when target is UUID
    public String uuid = "";
    public String path;
    // Logic only
    public DataCondition.Check check;
    public String value;

    public DataValue(String id, Returns returns, DataCondition.Target target, String path, DataCondition.Check check, String value) {
        super(id);
        this.returns = returns;
        this.target = target;
        this.path = path;
        this.check = check;
        this.value = value;
    }

    public static DataValue createDefault() {
        return new DataValue(null, Returns.NUMBER, DataCondition.Target.NPC, "Health", DataCondition.Check.EXISTS, "");
    }

    @Override
    @SuppressWarnings("unchecked")
    public ValueType<Object> valueType() {
        return (ValueType<Object>) returns.type;
    }

    @Override
    public List<ExternalSetting<?>> externalSettings() {
        return SETTINGS;
    }

    // [path] of [entity] while either is external (the other one shown as its text), else a plain value block
    @Override
    public List<ExternalSetting<?>> holes() {
        boolean value = usesValue();
        if (!isExternal(PATH_SETTING.key()) && !isExternal(DataCondition.ENTITY_SETTING.key())
                && !(value && isExternal(VALUE_SETTING.key()))) {
            return List.of();
        }
        return value ? SETTINGS : SHOWN;
    }

    // whether the check takes a value (Logic: matches / greater / less)
    public boolean usesValue() {
        return returns == Returns.LOGIC && check.needsValue();
    }

    @Override
    public @Nullable String inlineText(ExternalSetting<?> setting) {
        if (setting == VALUE_SETTING) {
            return truncate(value);
        }
        if (setting == PATH_SETTING) {
            return truncate(path);
        }
        return DataCondition.whoName(target);
    }

    private static String truncate(String text) {
        return text.length() > MAX_INLINE_LENGTH ? text.substring(0, MAX_INLINE_LENGTH - 1) + "\u2026" : text;
    }

    @Override
    public Component symbolText() {
        return Component.translatable("npc_assembler.editor.target_of_word");
    }

    // [path] of [entity] <check> [value]
    @Override
    public Component symbolText(int index) {
        return index == 2 ? Component.translatable(check.translationKey()) : symbolText();
    }

    @Override
    public DataCondition.Target target() {
        return target;
    }

    @Override
    public void setTarget(DataCondition.Target target) {
        this.target = target;
    }

    @Override
    public String uuid() {
        return uuid;
    }

    @Override
    public void setUuid(String uuid) {
        this.uuid = DataCondition.clampUuid(uuid);
    }

    @Override
    public @Nullable Object ownValue(ExternalSetting<?> setting) {
        if (setting == VALUE_SETTING) {
            return value;
        }
        return setting == PATH_SETTING ? path : TargetHolder.ownValue(this, setting);
    }

    @Override
    public void setOwnValue(ExternalSetting<?> setting, Object value) {
        if (setting == VALUE_SETTING && value instanceof String text) {
            this.value = text.length() > EditData.MAX_LENGTH ? text.substring(0, EditData.MAX_LENGTH) : text;
        } else if (setting == PATH_SETTING && value instanceof String text) {
            path = text.length() > EditData.MAX_PATH_LENGTH ? text.substring(0, EditData.MAX_PATH_LENGTH) : text;
        } else {
            TargetHolder.setOwnValue(this, setting, value);
        }
    }

    // a path or value in a hole is checked when it runs
    public boolean isValid() {
        if (!isExternal(PATH_SETTING.key()) && EditData.parsePath(path).isEmpty()) {
            return false;
        }
        return returns != Returns.LOGIC || isExternal(VALUE_SETTING.key())
                || DataCondition.isValidCheckValue(check, value);
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.DATA_VALUE;
    }

    @Override
    protected void write(ValueOutput output) {
        output.store("returns", Returns.CODEC, returns);
        DataCondition.writeTarget(output, target, DataCondition.Target.NPC, uuid);
        if (!path.isEmpty()) {
            output.putString("path", path);
        }
        if (check != DataCondition.Check.EXISTS) {
            output.store("check", DataCondition.Check.CODEC, check);
        }
        if (check.needsValue() && !value.isEmpty()) {
            output.putString("value", value);
        }
    }

    static DataValue read(String id, ValueInput input) {
        DataValue block = new DataValue(id,
                input.read("returns", Returns.CODEC).orElse(Returns.NUMBER),
                DataCondition.readTarget(input, DataCondition.Target.NPC),
                input.getStringOr("path", ""),
                input.read("check", DataCondition.Check.CODEC).orElse(DataCondition.Check.EXISTS),
                input.getStringOr("value", ""));
        block.uuid = DataCondition.readUuid(input);
        return block;
    }

    @Override
    public DataValue copy() {
        DataValue copy = copyExternals(new DataValue(id, returns, target, path, check, value));
        copy.uuid = uuid;
        return copy;
    }
}
