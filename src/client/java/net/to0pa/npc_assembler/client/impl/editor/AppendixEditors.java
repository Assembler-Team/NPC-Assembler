package net.to0pa.npc_assembler.client.impl.editor;

import net.minecraft.network.chat.Component;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.client.api.BlockEditor;
import net.to0pa.npc_assembler.client.api.BlockEditors;
import net.to0pa.npc_assembler.client.api.BlockPanel;
import net.to0pa.npc_assembler.impl.block.AppendixStart;
import net.to0pa.npc_assembler.impl.block.BlockKinds;
import net.to0pa.npc_assembler.impl.block.GotoAppendix;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

// The Appendix start and Execute appendix blocks.
@ApiStatus.Internal
final class AppendixEditors {
    private AppendixEditors() {}

    static void register() {
        BlockEditors.register(BlockKinds.APPENDIX_START, new BlockEditor<AppendixStart>() {
            @Override
            public String summary(AppendixStart block, @Nullable NpcProgram program) {
                return block.name;
            }

            @Override
            public void buildPanel(BlockPanel panel, AppendixStart block) {
                panel.textField("npc_assembler.editor.appendix_name", block.name, AppendixStart.MAX_NAME_LENGTH,
                        value -> block.name = value);
                panel.label(Component.translatable("npc_assembler.editor.appendix_hint"));
            }
        });
        BlockEditors.register(BlockKinds.GOTO_APPENDIX, new BlockEditor<GotoAppendix>() {
            @Override
            public String summary(GotoAppendix block, @Nullable NpcProgram program) {
                return program == null ? "" : AppendixStart.find(program, block.target).map(appendix -> appendix.name)
                        .orElseGet(() -> Component.translatable("npc_assembler.editor.appendix_missing").getString());
            }

            @Override
            public boolean warning(GotoAppendix block, @Nullable NpcProgram program) {
                return program != null && AppendixStart.find(program, block.target).isEmpty();
            }

            @Override
            public void buildPanel(BlockPanel panel, GotoAppendix block) {
                buildTarget(panel, block);
            }
        });
    }

    private static void buildTarget(BlockPanel panel, GotoAppendix block) {
        List<AppendixStart> appendices = AppendixStart.all(panel.program());
        if (appendices.isEmpty()) {
            panel.warning(Component.translatable("npc_assembler.editor.appendix_none"));
            return;
        }
        AppendixStart target = appendices.stream().filter(appendix -> appendix.id.equals(block.target)).findFirst()
                .orElse(appendices.get(0));
        if (!target.id.equals(block.target)) {
            block.target = target.id;
            panel.changed();
        }
        panel.choice("npc_assembler.editor.appendix_target", appendices, target,
                appendix -> Component.literal(appendix.name), appendix -> block.target = appendix.id);
        panel.label(Component.translatable("npc_assembler.editor.appendix_help"));
    }

    /**
     * Names an appendix about to be added: "Appendix 1", or a copied one's name with the next free number.
     */
    static void makeUnique(NpcProgram program, AppendixStart added) {
        Set<String> used = AppendixStart.all(program).stream().map(appendix -> appendix.name).collect(Collectors.toSet());
        if (!added.name.isBlank() && !used.contains(added.name)) {
            return;
        }
        String base = added.name.isBlank() ? Component.translatable("npc_assembler.editor.appendix_default_name").getString()
                : added.name.replaceFirst(" \\d+$", "");
        int number = 1;
        String name;
        do {
            String suffix = " " + number++;
            name = base.substring(0, Math.min(base.length(), AppendixStart.MAX_NAME_LENGTH - suffix.length())) + suffix;
        } while (used.contains(name));
        added.name = name;
    }
}
