package net.to0pa.npc_assembler.client.impl.editor;

import com.macuguita.assembler_core.client.api.ImGuiScaling;
import com.macuguita.assembler_core.client.api.widget.ImGuiTextBox;
import com.macuguita.imgui.ImGui;
import com.macuguita.imgui.type.ImString;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One line text fields drawn like the dialog block's text box: the same ImGuiTextBox (frame, Minecraft's text
 * renderer, colors, cursor), in place of ImGui's own input. Used like ImGuiWidgets.textField: the width comes from
 * ImGui.setNextItemWidth, the text lives in an ImString.
 */
@ApiStatus.Internal
public final class TextFields {
    private static final float FIELD_H = 16.0F;
    private static final Map<Integer, ImGuiTextBox> FIELDS = new HashMap<>();
    private static int nextColor = -1;
    private static boolean focusNext;
    private static boolean lastFocused;
    private static boolean lastEnter;

    private TextFields() {}

    /**
     * The text color of the next field (rgb), instead of the dialog box's white.
     */
    public static void nextColor(int rgb) {
        nextColor = rgb & 0xFFFFFF;
    }

    /**
     * Focuses the next field (like ImGui.setKeyboardFocusHere).
     */
    public static void focusNext() {
        focusNext = true;
    }

    /**
     * Whether the last field submitted has the keyboard.
     */
    public static boolean lastFocused() {
        return lastFocused;
    }

    /**
     * Whether Enter was pressed in the last field submitted.
     */
    public static boolean lastEnter() {
        return lastEnter;
    }

    public static boolean field(String id, ImString value) {
        return field(id, null, value);
    }

    public static boolean field(String id, @Nullable String hint, ImString value) {
        float unit = ImGuiScaling.guiPixel();
        float width = Math.max(1.0F, ImGui.calcItemWidth());
        float height = FIELD_H * unit;
        ImGuiTextBox input = FIELDS.computeIfAbsent(ImGui.getID(id), key -> {
            ImGuiTextBox made = new ImGuiTextBox(false, ImGuiTextBox.Palette.PLAIN, List.of());
            made.setSingleLine(true);
            return made;
        });
        input.setCharacterLimit(Math.max(1, value.getBufferSize() - 1));
        input.setPlaceholder(hint == null ? Component.empty() : Component.literal(hint));
        input.setTextColor(nextColor);
        nextColor = -1;
        if (!input.isFocused() && !input.text().equals(value.get())) {
            input.setText(value.get());
        }
        if (focusNext) {
            focusNext = false;
            input.focus();
        }
        boolean changed = input.submit(id.replace("#", ""), width, height);
        if (changed) {
            value.set(input.text());
        }
        lastFocused = input.isFocused();
        lastEnter = input.consumeEnter();
        return changed;
    }
}
