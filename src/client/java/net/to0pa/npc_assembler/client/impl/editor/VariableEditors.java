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
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

// Editors of the variable blocks (see Variables for the type lock).
// Skins: block_set_variable.png = orange action block; block_get_variable*.png = orange value block whose left strip
// has the color of the type the variable is locked to: no suffix Number, _logic (pointy), _text, _item, _block,
// _any (grey, not locked yet).
@ApiStatus.Internal
final class VariableEditors {
    private static final int NAME_SHOWN = 18;
    private static final ResourceLocation LOCAL_ANY = getTex("variable_any");
    private static final ResourceLocation GLOBAL_ANY = getTex("global_variable_any");
    private static final Map<ValueType<?>, ResourceLocation> LOCAL_TEXTURES = Map.of(
            ValueType.NUMBER, getTex("variable"),
            ValueType.BOOLEAN, getTex("variable_logic"),
            ValueType.TEXT, getTex("variable_text"),
            ValueType.ITEM, getTex("variable_item"),
            ValueType.BLOCK, getTex("variable_block"));
    private static final Map<ValueType<?>, ResourceLocation> GLOBAL_TEXTURES = Map.of(
            ValueType.NUMBER, getTex("global_variable"),
            ValueType.BOOLEAN, getTex("global_variable_logic"),
            ValueType.TEXT, getTex("global_variable_text"),
            ValueType.ITEM, getTex("global_variable_item"),
            ValueType.BLOCK, getTex("global_variable_block"));

    // Skins of the variables locked to a type an addon made: <namespace>:textures/gui/editor/block_get_variable_<path>.png
    // (block_get_global_variable_<path>.png for the global ones), else the grey "any" skin
    private static final Map<String, ResourceLocation> ADDON_TEXTURES = new HashMap<>();

    private VariableEditors() {}

    private static ResourceLocation addonTexture(ValueType<?> type, boolean global, ResourceLocation fallback) {
        String cacheKey = (global ? "g:" : "l:") + type.name();
        ResourceLocation cached = ADDON_TEXTURES.get(cacheKey);
        if (cached != null) {
            return cached;
        }
        ResourceLocation found = fallback;
        ResourceLocation typeId = ResourceLocation.tryParse(type.name());
        if (typeId != null && !typeId.getNamespace().equals("minecraft")) {
            //? if >=1.21 {
            ResourceLocation candidate = ResourceLocation.fromNamespaceAndPath(typeId.getNamespace(),
                    "textures/gui/editor/block_get_" + (global ? "global_" : "") + "variable_" + typeId.getPath() + ".png");
            //?} else {
            /*ResourceLocation candidate = new ResourceLocation(typeId.getNamespace(),
                    "textures/gui/editor/block_get_" + (global ? "global_" : "") + "variable_" + typeId.getPath() + ".png");
             *///?}
            if (Minecraft.getInstance().getResourceManager().getResource(candidate).isPresent()) {
                found = candidate;
            }
        }
        ADDON_TEXTURES.put(cacheKey, found);
        return found;
    }

    private static ResourceLocation getTex(String name) {
        return NpcAssembler.id("textures/gui/editor/block_get_" + name + ".png");
    }

    private static Optional<NpcProgram> editedProgram() {
        return Minecraft.getInstance().screen instanceof EditorScreen editor
                ? Optional.of(editor.program()) : Optional.empty();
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
                panel.label(Component.translatable(block.global
                        ? "npc_assembler.editor.set_global_variable_help" : "npc_assembler.editor.set_variable_help"));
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
                if (!block.global) {
                    panel.toggle("npc_assembler.editor.variable_remember", block.remember, value -> {
                        block.remember = value;
                        panel.rebuild();
                    });
                    if (block.remember) {
                        panel.label(Component.translatable("npc_assembler.editor.variable_remember_help"));
                    } else if (!block.hasExternalName() && Variables.rememberedNames(panel.program().script).contains(block.name)) {
                        panel.label(Component.translatable("npc_assembler.editor.variable_remembered_elsewhere"));
                    }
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
                return kind == BlockKinds.GET_GLOBAL_VARIABLE ? GLOBAL_ANY : LOCAL_ANY;
            }

            @Override
            public ResourceLocation blockTexture(GetVariable block) {
                ValueType<?> type = block.valueType();
                Map<ValueType<?>, ResourceLocation> builtin = block.global ? GLOBAL_TEXTURES : LOCAL_TEXTURES;
                ResourceLocation known = builtin.get(type);
                if (known != null) {
                    return known;
                }
                return addonTexture(type, block.global, block.global ? GLOBAL_ANY : LOCAL_ANY);
            }

            @Override
            public String summary(GetVariable block, NpcProgram program) {
                return shown(block.name);
            }

            @Override
            public void onCreated(GetVariable block) {
                // taken from the palette: the first variable of the program, with its type so it fits its holes
                editedProgram().ifPresent(program -> {
                    List<String> names = Variables.names(program, block.scope());
                    if (block.name.isEmpty() && !names.isEmpty()) {
                        block.name = names.get(0);
                    }
                    if (!block.name.isEmpty()) {
                        block.type = Variables.savedLocks(program)
                                .getOrDefault(Variables.key(block.scope(), block.name), ValueType.ANY);
                    }
                });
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
                List<String> names = new ArrayList<>(Variables.names(panel.program(), Variables.Scope.CHAT));
                if (names.isEmpty()) {
                    panel.external(SetVariable.NAME_SETTING.key());
                    panel.textField("npc_assembler.editor.variable_name", block.name, Variables.MAX_NAME_LENGTH,
                            value -> block.name = Variables.cleanName(value));
                    panel.label(Component.translatable("npc_assembler.editor.get_variable_none"));
                    return;
                }
                boolean known = names.contains(block.name);
                if (!known) {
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
                if (Variables.rememberedNames(panel.program().script).contains(block.name)) {
                    panel.label(Component.translatable("npc_assembler.editor.variable_remembered"));
                }
                if (!known) {
                    panel.warning(Component.translatable("npc_assembler.editor.get_variable_unknown"));
                }
            }
        };
        BlockEditors.register(BlockKinds.GET_VARIABLE, getEditor);
        BlockEditors.register(BlockKinds.GET_GLOBAL_VARIABLE, getEditor);
    }
}
