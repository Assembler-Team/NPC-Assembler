package net.to0pa.npc_assembler.impl.block;

import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// Block "Set variable": puts the value block in its hole into a variable of the chat session (a VM session
// variable, see Variables). The value hole is always there (no coin) and takes the type the variable is locked to, or
// any type while it is not locked. An empty hole empties the variable. The name can be external (a Text hole): the
// variable is then only known while the program runs, so the block locks nothing and its value hole takes any type.
@ApiStatus.Internal
public final class SetVariable extends Program {
    public static final String VALUE_KEY = "value";
    public static final ExternalSetting<String> NAME_SETTING =
            new ExternalSetting<>("variable", "npc_assembler.editor.line.variable_name", ValueType.TEXT);
    private static final String LINE_KEY = "npc_assembler.editor.line.variable_value";
    // one setting per type, so the hole takes the variable's type
    private static final Map<ValueType<?>, List<ExternalSetting<?>>> SETTINGS = new ConcurrentHashMap<>();
    private static final Map<ValueType<?>, ExternalSetting<?>> VALUE_SETTINGS = new ConcurrentHashMap<>();

    public String name;
    // a global variable ("Set / Get global variable"): kept in the world's command storage (GlobalVariables) and
    // shared by every NPC and chat, instead of a variable of the chat session
    public final boolean global;
    // the type the variable is locked to, ValueType.ANY while it is not (kept up to date by Variables.sync)
    public ValueType<?> type;
    // "Remember after the chat": the variable is kept in the NPC's memory of the player (NpcMemory, saved with the
    // NPC) instead of the chat session, so the next chat with that player starts with it. One Set block of a name
    // with it on makes every Set / Get of that name use the memory (see Variables.rememberedNames). Chat only.
    public boolean remember;

    public SetVariable(String id, String name, ValueType<?> type) {
        this(id, name, type, false);
    }

    public SetVariable(String id, String name, ValueType<?> type, boolean global) {
        super(id);
        this.name = Variables.cleanName(name);
        this.type = type;
        this.global = global;
        setExternal(VALUE_KEY, true);
    }

    public Variables.Scope scope() {
        return global ? Variables.Scope.GLOBAL : Variables.Scope.CHAT;
    }

    public static ExternalSetting<?> setting(ValueType<?> type) {
        return VALUE_SETTINGS.computeIfAbsent(type, added -> new ExternalSetting<>(VALUE_KEY, LINE_KEY, added));
    }

    public ExternalSetting<?> valueSetting() {
        return setting(hasExternalName() ? ValueType.ANY : type);
    }

    // whether the name comes from a hole
    public boolean hasExternalName() {
        return isExternal(NAME_SETTING.key());
    }

    // the name line first, then the value line
    @Override
    public List<ExternalSetting<?>> externalSettings() {
        return SETTINGS.computeIfAbsent(hasExternalName() ? ValueType.ANY : type,
                added -> List.of(NAME_SETTING, setting(added)));
    }

    @Override
    public @Nullable Object ownValue(ExternalSetting<?> setting) {
        return setting == NAME_SETTING ? name : null;
    }

    @Override
    public void setOwnValue(ExternalSetting<?> setting, Object value) {
        if (setting == NAME_SETTING && value instanceof String text) {
            name = Variables.cleanName(text);
        }
    }

    @Override
    public BlockKind kind() {
        return global ? BlockKinds.SET_GLOBAL_VARIABLE : BlockKinds.SET_VARIABLE;
    }

    @Override
    protected void write(ValueOutput output) {
        output.putString("variable", name);
        if (type != ValueType.ANY) {
            output.putString("variable_type", type.name());
        }
        if (remember && !global) {
            output.putBoolean("remember", true);
        }
    }

    static SetVariable read(String id, ValueInput input) {
        SetVariable set = new SetVariable(id, input.getStringOr("variable", ""), readType(input), false);
        set.remember = input.getBooleanOr("remember", false);
        return set;
    }

    static SetVariable readGlobal(String id, ValueInput input) {
        return new SetVariable(id, input.getStringOr("variable", ""), readType(input), true);
    }

    static ValueType<?> readType(ValueInput input) {
        ValueType<?> type = ValueType.byName(input.getStringOr("variable_type", ValueType.ANY.name()));
        return type != null && ValueType.ANY.accepts(type) ? type : ValueType.ANY;
    }

    @Override
    public SetVariable copy() {
        SetVariable copy = new SetVariable(id, name, type, global);
        copy.remember = remember;
        return copyExternals(copy);
    }

    public static SetVariable createDefault() {
        return new SetVariable(null, "variable", ValueType.ANY, false);
    }

    public static SetVariable createGlobal() {
        return new SetVariable(null, "global", ValueType.ANY, true);
    }
}
