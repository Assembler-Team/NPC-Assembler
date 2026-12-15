package net.to0pa.npc_assembler.client.impl.editor;

import com.macuguita.mod_assembler.client.api.ImGuiScaling;
import com.macuguita.mod_assembler.client.api.ImGuiScreen;
import com.macuguita.mod_assembler.client.api.render.ImGuiText;
import com.macuguita.mod_assembler.client.api.theme.ImGuiTheme;
import com.macuguita.mod_assembler.client.api.widget.ImGuiButton;
import com.macuguita.mod_assembler.client.api.widget.ImGuiButtonStyle;
import com.macuguita.mod_assembler.client.api.widget.ImGuiIcon;
import com.macuguita.mod_assembler.client.api.widget.ImGuiPanel;
import com.macuguita.mod_assembler.client.api.widget.ImGuiWidgets;
import imgui.ImGui;
import imgui.ImGuiIO;
import imgui.flag.ImGuiCond;
import imgui.flag.ImGuiKey;
import imgui.flag.ImGuiWindowFlags;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.to0pa.npc_assembler.client.impl.KeyIcons;
import net.to0pa.npc_assembler.impl.theme.Theme;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

// A window for writing dialog text with RichText markup, undo/redo, style buttons, color picker and variable completion.
@ApiStatus.Internal
public final class TextEditorScreen extends ImGuiScreen implements NpcImGui.Backdrop {
    private static final float AREA_W = 310.0F;
    private static final float AREA_H = 124.0F;
    private static final float TOOL_H = 16.0F;
    private static final float DONE_W = 54.0F;
    private static final float DONE_H = 18.0F;

    private final EditorScreen parent;
    private final String original;
    private final Consumer<String> onSave;
    private final RichTextInput area;
    private int lastColor = 0xFFAA00;
    private @Nullable Runnable pendingAction;

    public TextEditorScreen(EditorScreen parent, String text, int characterLimit, Consumer<String> onSave) {
        super(Component.translatable("npc_assembler.editor.text_editor"));
        this.parent = parent;
        this.original = text;
        this.onSave = onSave;
        this.area = new RichTextInput(true, RichTextInput.DIALOG_PALETTE, RichTextInput.VARIABLE_NAMES);
        this.area.setCharacterLimit(characterLimit);
        this.area.setPlaceholder(Component.translatable("npc_assembler.editor.text_hint"));
        this.area.setText(text);
        this.area.focus();
    }

    @Override
    public ImGuiTheme theme() {
        return NpcImGui.THEME;
    }

    @Override
    public boolean drawsBackground() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderImGuiBackdrop() {
        renderPanel(false);
    }

    @Override
    public void renderImGui() {
        NpcImGui.renderBackdrop(parent);
        handleShortcuts();
        renderPanel(true);

        if (pendingAction != null) {
            Runnable action = pendingAction;
            pendingAction = null;
            action.run();
        }
    }

    private void handleShortcuts() {
        ImGuiIO io = ImGui.getIO();
        boolean ctrl = io.getKeyCtrl() || io.getKeySuper();
        if (!ctrl || io.getKeyAlt() || io.getKeyShift()) {
            return;
        }
        if (ImGui.isKeyPressed(ImGuiKey.B, false)) {
            applyStyle("**", "**");
        } else if (ImGui.isKeyPressed(ImGuiKey.I, false)) {
            applyStyle("*", "*");
        } else if (ImGui.isKeyPressed(ImGuiKey.U, false)) {
            applyStyle("__", "__");
        }
    }

    private void renderPanel(boolean interactive) {
        float unit = ImGuiScaling.guiPixel();
        float displayW = ImGui.getIO().getDisplaySizeX();
        float displayH = ImGui.getIO().getDisplaySizeY();
        ImGui.setNextWindowPos(displayW / 2.0F, displayH / 2.0F, ImGuiCond.Always, 0.5F, 0.5F);

        int flags = ImGuiWindowFlags.AlwaysAutoResize | ImGuiWindowFlags.NoMove;
        if (!interactive) {
            flags |= ImGuiWindowFlags.NoInputs;
        }
        if (ImGuiPanel.LIGHT.begin("##text_editor", flags)) {
            ImGuiText.of(title.copy().withStyle(ChatFormatting.BOLD))
                    .withColor(Theme.get().panelText & 0xFFFFFF)
                    .submit();
            renderToolbar(unit, interactive);
            area.submit("dialog_text", AREA_W * unit, AREA_H * unit);

            ImGui.dummy(1.0F, 3.0F * unit);
            float doneW = DONE_W * unit;
            ImGui.setCursorPosX(ImGui.getCursorPosX() + Math.max(0.0F, AREA_W * unit - doneW));
            if (ImGuiButton.of(Component.translatable("npc_assembler.editor.text_done"))
                    .withStyle(ImGuiButtonStyle.PRIMARY)
                    .withSize(doneW, DONE_H * unit)
                    .submit() && interactive) {
                pendingAction = this::onClose;
            }
            if (ImGui.isItemHovered()) {
                ImGuiWidgets.tooltip(Component.translatable("npc_assembler.editor.text_done.help"));
            }
        }
        ImGuiPanel.LIGHT.end();
    }

    private void renderToolbar(float unit, boolean interactive) {
        float h = TOOL_H * unit;
        ImGui.beginDisabled(!area.canUndo());
        if (ImGuiWidgets.iconButton(ImGuiIcon.UNDO, tooltip("undo", 'z')) && interactive) {
            area.undo();
        }
        ImGui.endDisabled();
        ImGui.sameLine(0.0F, 2.0F * unit);
        ImGui.beginDisabled(!area.canRedo());
        if (ImGuiWidgets.iconButton(ImGuiIcon.REDO, tooltip("redo", 'y')) && interactive) {
            area.redo();
        }
        ImGui.endDisabled();

        ImGui.sameLine(0.0F, 6.0F * unit);
        styleToolButton("I", Component.literal("I").withStyle(ChatFormatting.ITALIC), "italic", 'i', h, unit, interactive,
                () -> applyStyle("*", "*"));
        styleToolButton("B", Component.literal("B").withStyle(ChatFormatting.BOLD), "bold", 'b', h, unit, interactive,
                () -> applyStyle("**", "**"));
        styleToolButton("U", Component.literal("U").withStyle(ChatFormatting.UNDERLINE), "underline", 'u', h, unit, interactive,
                () -> applyStyle("__", "__"));
        styleToolButton("S", Component.literal("S").withStyle(ChatFormatting.STRIKETHROUGH), "strikethrough", ' ', h, unit, interactive,
                () -> applyStyle("~~", "~~"));
        styleToolButton("?", Component.literal("?").withStyle(ChatFormatting.OBFUSCATED), "obfuscated", ' ', h, unit, interactive,
                () -> applyStyle("||", "||"));
        styleToolButton("clear", Component.literal("x"), "clear", ' ', h, unit, interactive, this::clearStyle);

        ImGui.sameLine(0.0F, 6.0F * unit);
        if (NpcImGui.colorSwatch("##text_color", h, lastColor, tooltip("color", ' ')) && interactive) {
            if (ensureSelection(false)) {
                pendingAction = () -> {
                    if (minecraft != null) {
                        minecraft.setScreen(new ColorPickerScreen(this, lastColor, this::pickColor));
                    }
                };
            }
        }

        ImGui.sameLine(0.0F, 6.0F * unit);
        if (ImGuiButton.of(Component.literal("${}")).withId("var").withSize(24.0F * unit, h).submit() && interactive) {
            area.insertReplacement("${", "}", "player");
            area.focus();
        }
        if (ImGui.isItemHovered()) {
            ImGuiWidgets.tooltip(tooltipLines("variable", ' '));
        }

        ImGui.sameLine(0.0F, 2.0F * unit);
        if (ImGuiButton.of(Component.literal("$<>")).withId("tr").withSize(24.0F * unit, h).submit() && interactive) {
            area.insertReplacement("$<", ">", "");
            area.focus();
        }
        if (ImGui.isItemHovered()) {
            ImGuiWidgets.tooltip(tooltipLines("translation", ' '));
        }
    }

    private void styleToolButton(String id, Component label, String key, char shortcut, float h, float unit,
                                 boolean interactive, Runnable action) {
        if (ImGuiButton.of(label).withId(id).withSize(h, h).submit() && interactive) {
            action.run();
        }
        if (ImGui.isItemHovered()) {
            ImGuiWidgets.tooltip(tooltipLines(key, shortcut));
        }
        ImGui.sameLine(0.0F, 2.0F * unit);
    }

    private boolean ensureSelection(boolean styledWord) {
        if (area.hasSelection()) {
            return true;
        }
        boolean found = area.isCursorPlaced()
                && (styledWord ? area.selectStyledWordAtCursor() : area.selectWordAtCursor());
        area.focus();
        return found;
    }

    private void applyStyle(String prefix, String suffix) {
        if (ensureSelection(false)) {
            area.toggleWrap(prefix, suffix);
            area.focus();
        }
    }

    private void clearStyle() {
        if (ensureSelection(true)) {
            area.clearStyles();
            area.focus();
        }
    }

    private void pickColor(int color) {
        lastColor = color;
        area.applyColor(String.format(Locale.ROOT, "#%06x", color));
        area.focus();
    }

    private static Component tooltip(String key, char shortcut) {
        MutableComponent out = Component.translatable("npc_assembler.editor.text." + key)
                .append("\n")
                .append(Component.translatable("npc_assembler.editor.text." + key + ".help")
                        .withStyle(style -> style.withColor(0xA0A0A0)));
        if (shortcut != ' ') {
            out.append("\n").append(KeyIcons.icon("ctrl")).append(" + ").append(KeyIcons.icon(String.valueOf(shortcut)));
        }
        return out;
    }

    private static List<Component> tooltipLines(String key, char shortcut) {
        Component titleLine = Component.translatable("npc_assembler.editor.text." + key);
        Component helpLine = Component.translatable("npc_assembler.editor.text." + key + ".help")
                .withStyle(style -> style.withColor(0xA0A0A0));
        if (shortcut != ' ') {
            Component shortcutLine = Component.empty().append(KeyIcons.icon("ctrl")).append(" + ")
                    .append(KeyIcons.icon(String.valueOf(shortcut)));
            return List.of(titleLine, helpLine, shortcutLine);
        }
        return List.of(titleLine, helpLine);
    }

    @Override
    public void onClose() {
        String text = area.text();
        if (!text.equals(original)) {
            parent.pushUndo();
            onSave.accept(text);
            parent.markEdited();
        }
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
        parent.rebuildInspector();
    }
}
