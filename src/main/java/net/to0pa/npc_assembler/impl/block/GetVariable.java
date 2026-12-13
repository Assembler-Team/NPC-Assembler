package net.to0pa.npc_assembler.impl.block;

import com.mojang.serialization.Codec;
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

// Value block "Get variable": the value of a variable of the chat session (see Variables). It gives the type its
// variable is locked to, so it only fits holes of that type; while the variable is not locked it fits none. A
// variable not set yet in this chat session gives no value, so the setting uses its menu value.
// The name can be external (a Text hole inside the block: "variable [name]"). The variable is then only known while
// the program runs, so "Returns" picks the type it gives; a value of another type gives no value.
@ApiStatus.Internal
public final class GetVariable extends InlineValue<Object> {
    public enum Returns implements StringRepresentable {
        NUMBER(ValueType.NUMBER), LOGIC(ValueType.BOOLEAN), TEXT(ValueType.TEXT), ITEM(ValueType.ITEM), BLOCK(ValueType.BLOCK);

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
            return "npc_assembler.editor.get_variable_returns." + getSerializedName();
        }
    }

    private static final List<ExternalSetting<?>> SETTINGS = List.of(SetVariable.NAME_SETTING);

    public String name;
    // a global variable ("Set / Get global variable"): kept in the world's command storage (GlobalVariables) and
    // shared by every NPC and chat, instead of a variable of the chat session
    public final boolean global;
    // the type the variable is locked to, ValueType.ANY while it is not (kept up to date by Variables.sync)
    public ValueType<?> type;
    // the type given while the name is external, or for a global variable not locked by this program
    public Returns returns = Returns.NUMBER;

    public GetVariable(String id, String name, ValueType<?> type) {
        this(id, name, type, false);
    }

    public GetVariable(String id, String name, ValueType<?> type, boolean global) {
        super(id);
        this.name = Variables.cleanName(name);
        this.type = type;
        this.global = global;
    }

    public Variables.Scope scope() {
        return global ? Variables.Scope.GLOBAL : Variables.Scope.CHAT;
    }

    public boolean hasExternalName() {
        return isExternal(SetVariable.NAME_SETTING.key());
    }

    @Override
    @SuppressWarnings("unchecked")
    public ValueType<Object> valueType() {
        // a global variable no block of this program sets can be set elsewhere: Returns says its type
        return (ValueType<Object>) (hasExternalName() || global && type == ValueType.ANY ? returns.type : type);
    }

    @Override
    public List<ExternalSetting<?>> externalSettings() {
        return SETTINGS;
    }

    // "variable [name]" while the name is external, else a plain value block showing the name
    @Override
    public List<ExternalSetting<?>> holes() {
        return hasExternalName() ? SETTINGS : List.of();
    }

    @Override
    public String prefixKey() {
        return "npc_assembler.editor.get_variable_prefix";
    }

    @Override
    public @Nullable Object ownValue(ExternalSetting<?> setting) {
        return setting == SetVariable.NAME_SETTING ? name : null;
    }

    @Override
    public void setOwnValue(ExternalSetting<?> setting, Object value) {
        if (setting == SetVariable.NAME_SETTING && value instanceof String text) {
            name = Variables.cleanName(text);
        }
    }

    @Override
    public BlockKind kind() {
        return global ? BlockKinds.GET_GLOBAL_VARIABLE : BlockKinds.GET_VARIABLE;
    }

    @Override
    protected void write(ValueOutput output) {
        output.putString("variable", name);
        if (type != ValueType.ANY) {
            output.putString("variable_type", type.name());
        }
        if (returns != Returns.NUMBER) {
            output.store("returns", Returns.CODEC, returns);
        }
    }

    static GetVariable read(String id, ValueInput input) {
        GetVariable get = new GetVariable(id, input.getStringOr("variable", ""), SetVariable.readType(input), false);
        get.returns = input.read("returns", Returns.CODEC).orElse(Returns.NUMBER);
        return get;
    }

    static GetVariable readGlobal(String id, ValueInput input) {
        GetVariable get = new GetVariable(id, input.getStringOr("variable", ""), SetVariable.readType(input), true);
        get.returns = input.read("returns", Returns.CODEC).orElse(Returns.NUMBER);
        return get;
    }

    @Override
    public GetVariable copy() {
        GetVariable copy = new GetVariable(id, name, type, global);
        copy.returns = returns;
        return copyExternals(copy);
    }

    public static GetVariable createDefault() {
        return new GetVariable(null, "", ValueType.ANY, false);
    }

    public static GetVariable createGlobal() {
        return new GetVariable(null, "", ValueType.ANY, true);
    }
}
