package net.to0pa.npc_assembler.client.impl.editor;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.client.api.BlockEditor;
import net.to0pa.npc_assembler.client.api.BlockEditors;
import net.to0pa.npc_assembler.client.api.BlockPanel;
import net.to0pa.npc_assembler.impl.block.BlockKinds;
import net.to0pa.npc_assembler.impl.block.GetVariable;
import net.to0pa.npc_assembler.impl.block.SetVariable;
import net.to0pa.npc_assembler.impl.block.Variables;
import net.to0pa.npc_assembler.impl.block.Wait;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// Editors of the variable blocks (see Variables for the type lock).
// Skins: block_set_variable.png = To0pa's orange action block (Edit data's shape); block_get_variable*.png = To0pa's
// orange value block whose left strip has the colour of the type the variable is locked to (like Entity data):
// no suffix Number (To0pa's mockup), _logic (pointy), _text, _item, _block, _time_unit, _any (grey, not locked yet).
@ApiStatus.Internal
final class VariableEditors {
    private static final int NAME_SHOWN = 18;

    private VariableEditors() {}

    private static @Nullable NpcProgram editedProgram() {
        return Minecraft.getInstance().screen instanceof EditorScreen editor ? editor.program() : null;
    }

    private static String shown(String name) {
        if (name.isEmpty()) {
            return "?";
        }
        return name.length() > NAME_SHOWN ? name.substring(0, NAME_SHOWN - 1) + "…" : name;
    }

    private static Component typeName(ValueType<?> type) {
        return type == ValueType.ANY ? Component.translatable("npc_assembler.editor.variable_any") : type.displayName();
    }

    // Get global variable: any name (another NPC, a command or a mod may set it), Returns while this program does not
    // lock its type
    private static void globalPanel(BlockPanel panel, GetVariable block) {
        panel.label(Component.translatable("npc_assembler.editor.get_global_variable_help"));
        panel.external(SetVariable.NAME_SETTING.key());
        panel.textField("npc_assembler.editor.variable_name", block.name, Variables.MAX_NAME_LENGTH,
                value -> block.name = Variables.cleanName(value));
        if (block.hasExternalName() || block.type == ValueType.ANY) {
            panel.choice("npc_assembler.editor.get_variable_returns", List.of(GetVariable.Returns.values()), block.returns,
                    value -> Component.translatable(value.translationKey()), value -> {
                        block.returns = value;
                        panel.rebuild();
                    });
        } else {
            panel.label(Component.translatable("npc_assembler.editor.variable_locked", typeName(block.type)));
        }
    }

    static void register() {
        BlockEditor<SetVariable> setEditor = new BlockEditor<>() {
            @Override
            public String summary(SetVariable block, NpcProgram program) {
                return shown(block.name);
            }

            @Override
            public boolean warning(SetVariable block, NpcProgram program) {
                return block.name.isEmpty() && !block.hasExternalName();
            }

            @Override
            public void buildPanel(BlockPanel panel, SetVariable block) {
                panel.label(Component.translatable(block.global ? "npc_assembler.editor.set_global_variable_help" : "npc_assembler.editor.set_variable_help"));
                // renaming re-syncs the locks (EditorScreen.markEdited): a value of another type pops out
                panel.external(SetVariable.NAME_SETTING.key());
                panel.textField("npc_assembler.editor.variable_name", block.name, Variables.MAX_NAME_LENGTH,
                        value -> block.name = Variables.cleanName(value));
                if (block.hasExternalName()) {
                    panel.label(Component.translatable("npc_assembler.editor.set_variable_external_name"));
                } else {
                    panel.label(Component.translatable(block.type == ValueType.ANY
                            ? "npc_assembler.editor.variable_unlocked" : "npc_assembler.editor.variable_locked", typeName(block.type)));
                }
                if (block.name.isEmpty() && !block.hasExternalName()) {
                    panel.warning(Component.translatable("npc_assembler.editor.variable_no_name"));
                }
            }
        };
        BlockEditors.register(BlockKinds.SET_VARIABLE, setEditor);
        BlockEditors.register(BlockKinds.SET_GLOBAL_VARIABLE, setEditor);

        BlockEditor<GetVariable> getEditor = new BlockEditor<>() {
            @Override
            public ResourceLocation texture(BlockKind kind) {
                // the palette shows a variable not locked yet
                return NpcAssembler.id(kind == BlockKinds.GET_GLOBAL_VARIABLE
                        ? "textures/gui/editor/block_get_global_variable_any.png" : "textures/gui/editor/block_get_variable_any.png");
            }

            @Override
            public ResourceLocation blockTexture(GetVariable block) {
                ValueType<?> type = block.valueType();
                String suffix;
                if (type == ValueType.NUMBER) {
                    suffix = "";
                } else if (type == ValueType.BOOLEAN) {
                    suffix = "_logic";
                } else if (type == ValueType.TEXT) {
                    suffix = "_text";
                } else if (type == ValueType.ITEM) {
                    suffix = "_item";
                } else if (type == ValueType.BLOCK) {
                    suffix = "_block";
                } else if (type == Wait.UNIT_VALUE) {
                    suffix = "_time_unit";
                } else {
                    suffix = "_any"; // not locked, or a type of an addon
                }
                return NpcAssembler.id("textures/gui/editor/block_get_" + (block.global ? "global_" : "") + "variable" + suffix + ".png");
            }

            @Override
            public String summary(GetVariable block, NpcProgram program) {
                return shown(block.name);
            }

            @Override
            public boolean warning(GetVariable block, NpcProgram program) {
                NpcProgram shownIn = program != null ? program : editedProgram();
                // (a global variable can be set by another NPC, a command or a mod)
                return !block.hasExternalName() && !block.global && shownIn != null && !Variables.names(shownIn, false).contains(block.name);
            }

            @Override
            public void onCreated(GetVariable block) {
                // taken from the palette: the first variable of the program, with its type so it fits its holes
                NpcProgram program = editedProgram();
                List<String> names = Variables.names(program, block.global);
                if (block.name.isEmpty() && !names.isEmpty()) {
                    block.name = names.get(0);
                }
                if (program != null) {
                    block.type = Variables.savedLocks(program).getOrDefault(Variables.key(block.global, block.name), ValueType.ANY);
                }
            }

            @Override
            public void buildPanel(BlockPanel panel, GetVariable block) {
                if (block.global) {
                    globalPanel(panel, block);
                    return;
                }
                if (block.hasExternalName()) {
                    // the variable is only known while the program runs: it says which type it gives
                    panel.external(SetVariable.NAME_SETTING.key());
                    panel.textField("npc_assembler.editor.variable_name", block.name, Variables.MAX_NAME_LENGTH,
                            value -> block.name = Variables.cleanName(value));
                    panel.choice("npc_assembler.editor.get_variable_returns", List.of(GetVariable.Returns.values()), block.returns,
                            value -> Component.translatable(value.translationKey()), value -> {
                                block.returns = value;
                                panel.rebuild();
                            });
                    panel.label(Component.translatable("npc_assembler.editor.get_variable_external_name"));
                    return;
                }
                List<String> names = new ArrayList<>(Variables.names(panel.program(), false));
                if (names.isEmpty()) {
                    panel.external(SetVariable.NAME_SETTING.key());
                    panel.textField("npc_assembler.editor.variable_name", block.name, Variables.MAX_NAME_LENGTH,
                            value -> block.name = Variables.cleanName(value));
                    panel.label(Component.translatable("npc_assembler.editor.get_variable_none"));
                    return;
                }
                if (!names.contains(block.name)) {
                    names.add(0, block.name); // a name no Set variable uses (any more): shown, with a warning
                }
                // a new name re-syncs its type (EditorScreen.markEdited): it pops out of a hole of another type
                panel.external(SetVariable.NAME_SETTING.key());
                panel.choice("npc_assembler.editor.variable_name", names, block.name,
                        value -> Component.literal(value.isEmpty() ? "?" : value), value -> {
                            block.name = value;
                            panel.rebuild();
                        });
                panel.label(Component.translatable(block.type == ValueType.ANY
                        ? "npc_assembler.editor.variable_unlocked" : "npc_assembler.editor.variable_locked", typeName(block.type)));
                if (!Variables.names(panel.program(), false).contains(block.name)) {
                    panel.warning(Component.translatable("npc_assembler.editor.get_variable_unknown"));
                }
            }
        };
        BlockEditors.register(BlockKinds.GET_VARIABLE, getEditor);
        BlockEditors.register(BlockKinds.GET_GLOBAL_VARIABLE, getEditor);
    }
}
