package net.to0pa.npc_assembler.client.impl.editor;

import com.macuguita.assembler_core.client.api.ImGuiScaling;
import com.macuguita.assembler_core.client.api.ImGuiScreen;
import com.macuguita.assembler_core.client.api.render.ImGuiText;
import com.macuguita.assembler_core.client.api.theme.ImGuiTheme;
import com.macuguita.assembler_core.client.api.widget.ImGuiWidgets;
import com.macuguita.imgui.ImGui;
import com.macuguita.assembler_core.client.api.render.ImGuiSprite;
import com.macuguita.assembler_core.client.api.render.ImGuiTexture;
import com.macuguita.assembler_core.client.api.render.ImGuiTextures;
import com.macuguita.imgui.ImDrawList;
import com.macuguita.imgui.flag.ImGuiMouseButton;
import com.macuguita.imgui.flag.ImGuiStyleVar;
import net.minecraft.resources.ResourceLocation;
import net.to0pa.npc_assembler.NpcAssembler;
import com.macuguita.imgui.ImGuiIO;
import com.macuguita.imgui.flag.ImGuiCond;
import com.macuguita.imgui.flag.ImGuiKey;
import com.macuguita.imgui.flag.ImGuiWindowFlags;
import net.minecraft.network.chat.Component;
import net.to0pa.npc_assembler.client.impl.KeyIcons;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

// A window for writing dialog text with RichText markup, undo/redo, style buttons, color picker and variable completion.
// Same layout as before the ImGui rewrite: text_editor.png drawn 1:1, the toolbar of text_editor_buttons.png, the text
// box inside the frame's dark area and Done at the bottom right.
@ApiStatus.Internal
public final class TextEditorScreen extends ImGuiScreen implements NpcImGui.Backdrop {
    private static final ResourceLocation FRAME = NpcAssembler.id("textures/gui/editor/ui/text_editor.png");
    private static final ResourceLocation BUTTONS = NpcAssembler.id("textures/gui/editor/ui/text_editor_buttons.png");
    private static final int FRAME_W = 327;
    private static final int FRAME_H = 204;
    private static final int BUTTONS_W = 202;
    private static final int BUTTONS_H = 32;
    private static final int TITLE_X = 7;
    private static final int TITLE_Y = 6;
    private static final int TITLE_COLOR = 0x404040;

    private static final int TOOL_Y = 19;
    private static final int TOOL_SIZE = 16;
    // the text box, inside the dark area of the frame
    private static final int AREA_X = 8;
    private static final int AREA_Y = 41;
    private static final int AREA_W = 310;
    private static final int AREA_H = 124;
    private static final int DONE_X = 276;
    private static final int DONE_Y = 181;
    private static final int DONE_W = 44;
    private static final int DONE_H = 18;
    private static final int DONE_U = 176;
    private static final int DONE_SPRITE_W = 26;
    private static final int SPRITE_BORDER = 3;
    // a tool that can't be used now is drawn darker
    private static final int UNAVAILABLE_TINT = 0xFF999999;

    private enum Tool {
        UNDO(7, "undo", 'z'),
        REDO(25, "redo", 'y'),
        ITALIC(48, "italic", 'i'),
        BOLD(66, "bold", 'b'),
        UNDERLINE(84, "underline", 'u'),
        STRIKETHROUGH(102, "strikethrough", ' '),
        OBFUSCATED(120, "obfuscated", ' '),
        CLEAR(138, "clear", ' '),
        COLOR(161, "color", ' '),
        VARIABLE(285, "variable", ' '),
        TRANSLATION(303, "translation", ' ');

        final int x;
        final String key;
        final char shortcut;

        Tool(int x, String key, char shortcut) {
            this.x = x;
            this.key = key;
            this.shortcut = shortcut;
        }
    }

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
        this.area.setFrameless(true);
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
        // on whole GUI pixels, so the frame's pixels stay sharp
        float left = Math.round((displayW / unit - FRAME_W) / 2.0F) * unit;
        float top = Math.round((displayH / unit - FRAME_H) / 2.0F) * unit;
        ImGui.setNextWindowPos(left, top, ImGuiCond.Always);
        ImGui.setNextWindowSize(FRAME_W * unit, FRAME_H * unit, ImGuiCond.Always);

        int flags = ImGuiWindowFlags.NoTitleBar | ImGuiWindowFlags.NoResize | ImGuiWindowFlags.NoMove
                | ImGuiWindowFlags.NoCollapse | ImGuiWindowFlags.NoSavedSettings | ImGuiWindowFlags.NoScrollbar
                | ImGuiWindowFlags.NoScrollWithMouse | ImGuiWindowFlags.NoBackground;
        if (!interactive) {
            flags |= ImGuiWindowFlags.NoInputs;
        }
        ImGui.pushStyleVar(ImGuiStyleVar.WindowPadding, 0.0F, 0.0F);
        ImGui.pushStyleVar(ImGuiStyleVar.WindowBorderSize, 0.0F);
        ImGui.pushStyleVar(ImGuiStyleVar.ItemSpacing, 0.0F, 0.0F);
        if (ImGui.begin("##text_editor", flags)) {
            ImDrawList dl = ImGui.getWindowDrawList();
            // the frame's shadow falls on the dark layer around it, outside the window's own rectangle
            dl.pushClipRectFullScreen();
            NpcImGui.drawShadowed(dl, ImGuiSprite.ofTexture(FRAME), left, top, FRAME_W * unit, FRAME_H * unit);
            dl.popClipRect();
            ImGuiText.of(title).withColor(TITLE_COLOR).draw(dl, left + TITLE_X * unit, top + TITLE_Y * unit);

            for (Tool tool : Tool.values()) {
                ImGui.setCursorPos(tool.x * unit, TOOL_Y * unit);
                if (toolButton(dl, tool, unit) && interactive) {
                    use(tool);
                }
            }

            ImGui.setCursorPos(AREA_X * unit, AREA_Y * unit);
            area.submit("dialog_text", AREA_W * unit, AREA_H * unit);

            ImGui.setCursorPos(DONE_X * unit, DONE_Y * unit);
            if (doneButton(dl, unit) && interactive) {
                pendingAction = this::onClose;
            }

            // a click outside the window saves and closes it, as before
            if (interactive && pendingAction == null && ImGui.isMouseClicked(ImGuiMouseButton.Left)
                    && !ImGui.isMouseHoveringRect(left, top, left + FRAME_W * unit, top + FRAME_H * unit, false)) {
                pendingAction = this::onClose;
            }
        }
        ImGui.end();
        ImGui.popStyleVar(3);
    }

    private boolean available(Tool tool) {
        return switch (tool) {
            case UNDO -> area.canUndo();
            case REDO -> area.canRedo();
            default -> true;
        };
    }

    // One toolbar button: its picture from text_editor_buttons.png (the row below when hovered).
    private boolean toolButton(ImDrawList dl, Tool tool, float unit) {
        float x = ImGui.getCursorScreenPosX();
        float y = ImGui.getCursorScreenPosY();
        float size = TOOL_SIZE * unit;
        boolean clicked = ImGui.invisibleButton("##tool_" + tool.key, size, size);
        boolean hovered = ImGui.isItemHovered();
        boolean available = available(tool);
        int v = hovered && available ? TOOL_SIZE : 0;
        int u = tool.ordinal() * TOOL_SIZE;
        region(u, v, TOOL_SIZE, TOOL_SIZE).draw(dl, x, y, size, size, available ? 0xFFFFFFFF : UNAVAILABLE_TINT);
        if (hovered) {
            ImGuiWidgets.tooltip(tooltipLines(tool.key, tool.shortcut));
        }
        return clicked && available;
    }

    // Done: the 26 px wide button picture stretched to 44 x 18 by its 3 px border, with its label.
    private boolean doneButton(ImDrawList dl, float unit) {
        float x = ImGui.getCursorScreenPosX();
        float y = ImGui.getCursorScreenPosY();
        boolean clicked = ImGui.invisibleButton("##text_done", DONE_W * unit, DONE_H * unit);
        boolean hovered = ImGui.isItemHovered();
        int v = hovered ? TOOL_SIZE : 0;
        int b = SPRITE_BORDER;
        int[] xs = {0, b, DONE_W - b};
        int[] ws = {b, DONE_W - 2 * b, b};
        int[] us = {DONE_U, DONE_U + b, DONE_U + DONE_SPRITE_W - b};
        int[] uws = {b, DONE_SPRITE_W - 2 * b, b};
        int[] ys = {0, b, DONE_H - b};
        int[] hs = {b, DONE_H - 2 * b, b};
        int[] vs = {v, v + b, v + TOOL_SIZE - b};
        int[] vhs = {b, TOOL_SIZE - 2 * b, b};
        for (int column = 0; column < 3; column++) {
            for (int row = 0; row < 3; row++) {
                region(us[column], vs[row], uws[column], vhs[row])
                        .draw(dl, x + xs[column] * unit, y + ys[row] * unit, ws[column] * unit, hs[row] * unit);
            }
        }
        ImGuiText label = ImGuiText.of(Component.translatable("npc_assembler.editor.text_done")).withColor(0xFFFFFF).withShadow();
        label.draw(dl, x + (DONE_W * unit - label.width()) / 2.0F, y + (DONE_H - 8) / 2.0F * unit);
        if (hovered) {
            ImGuiWidgets.tooltip(Component.translatable("npc_assembler.editor.text_done.help"));
        }
        return clicked;
    }

    private static ImGuiTexture region(int u, int v, int w, int h) {
        return ImGuiTextures.region(BUTTONS, (float) u / BUTTONS_W, (float) v / BUTTONS_H,
                (float) (u + w) / BUTTONS_W, (float) (v + h) / BUTTONS_H);
    }

    private void use(Tool tool) {
        switch (tool) {
            case UNDO -> {
                area.undo();
                area.focus();
            }
            case REDO -> {
                area.redo();
                area.focus();
            }
            case ITALIC -> applyStyle("*", "*");
            case BOLD -> applyStyle("**", "**");
            case UNDERLINE -> applyStyle("__", "__");
            case STRIKETHROUGH -> applyStyle("~~", "~~");
            case OBFUSCATED -> applyStyle("||", "||");
            case CLEAR -> clearStyle();
            case COLOR -> {
                if (ensureSelection(false)) {
                    pendingAction = () -> {
                        if (minecraft != null) {
                            minecraft.setScreen(new ColorPickerScreen(this, lastColor, this::pickColor));
                        }
                    };
                }
            }
            case VARIABLE -> {
                area.insertReplacement("${", "}", "player");
                area.focus();
            }
            case TRANSLATION -> {
                area.insertReplacement("$<", ">", "");
                area.focus();
            }
        }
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
