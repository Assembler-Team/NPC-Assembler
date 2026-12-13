package net.to0pa.npc_assembler.impl.block;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.Entity;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ValueBlock;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;

import java.util.Locale;

// Value block "Entity data": the Check entity data block (DataCondition) as a value. It reads the NPC's or
// player's NBT data at a path and gives, depending on "Returns":
// - Logic: the check (exists / matches / greater / less), like DataCondition's True/False outputs,
// - Number: the number at the path,
// - Text: the data at the path as text (a string tag's text, else its SNBT).
// Its value type follows "Returns", so it only fits holes of that type (the editor pops it out of a hole that no
// longer takes it). Nothing at the path (Number/Text): no value, so the setting uses its menu value.
@ApiStatus.Internal
public final class DataValue extends ValueBlock<Object> {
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

    public Returns returns;
    public DataCondition.Target target;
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

    public boolean isValid() {
        return DataCondition.isValid(path, returns == Returns.LOGIC, check, value);
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.DATA_VALUE;
    }

    @Override
    protected void write(ValueOutput output) {
        output.store("returns", Returns.CODEC, returns);
        if (target != DataCondition.Target.NPC) {
            output.store("target", DataCondition.Target.CODEC, target);
        }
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
        return new DataValue(id,
                input.read("returns", Returns.CODEC).orElse(Returns.NUMBER),
                input.read("target", DataCondition.Target.CODEC).orElse(DataCondition.Target.NPC),
                input.getStringOr("path", ""),
                input.read("check", DataCondition.Check.CODEC).orElse(DataCondition.Check.EXISTS),
                input.getStringOr("value", ""));
    }

    @Override
    public DataValue copy() {
        return new DataValue(id, returns, target, path, check, value);
    }
}
