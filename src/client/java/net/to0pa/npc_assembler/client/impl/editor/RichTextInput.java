package net.to0pa.npc_assembler.client.impl.editor;

import com.macuguita.assembler_core.client.api.ImGuiScaling;
import com.macuguita.assembler_core.client.api.ImGuiScreen;
import com.macuguita.assembler_core.client.api.anim.SmoothScroll;
import com.macuguita.assembler_core.client.api.render.ImGuiSprite;
import com.macuguita.assembler_core.client.api.render.ImGuiText;
import com.macuguita.imgui.ImDrawList;
import com.macuguita.imgui.ImGui;
import com.macuguita.imgui.ImGuiIO;
import com.macuguita.imgui.flag.ImGuiCol;
import com.macuguita.imgui.flag.ImGuiKey;
import com.macuguita.imgui.flag.ImGuiMouseButton;
import com.macuguita.imgui.flag.ImGuiMouseCursor;
import com.macuguita.imgui.flag.ImGuiWindowFlags;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.to0pa.npc_assembler.impl.util.RichText;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Wrapping multiline text editor built on Assembler Core primitives ({@link ImGuiText} + {@link ImGuiScreen#typedText()})
 * with live {@link RichText} syntax highlighting, undo/redo history and {@code ${...}} variable completion.
 */
@ApiStatus.Internal
public final class RichTextInput {
    public record Palette(int text, int markup, int variable, int translation, int cursor, int placeholder) {}

    public static final Palette DIALOG_PALETTE =
            new Palette(0xFFFFFF, 0x6E6E6E, 0x9CF0FF, 0xB8F28C, 0xFFD0D0D0, 0xA0A0A0);
    public static final Palette PLAIN_PALETTE =
            new Palette(0xFFFFFF, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF, 0xFFD0D0D0, 0xA0A0A0);
    public static final List<String> VARIABLE_NAMES = List.of("player", "self", "selfName", "selfUuid");

    private static final float LINE_HEIGHT = 9.0F;
    private static final float INSET = 4.0F;
    private static final float SINGLE_LINE_DROP = 2.0F;
    private static final float COMPLETION_ROW_H = 12.0F;
    private static final int MAX_UNDO = 100;
    private static final long UNDO_MERGE_MS = 1000L;
    private static final long BLINK_MS = 350L;

    private static WeakReference<RichTextInput> activeFocus = new WeakReference<>(null);

    private record LineRange(int start, int end) {}

    private final boolean richHighlight;
    private final Palette palette;
    private final List<String> variableNames;
    private final SmoothScroll scroll = SmoothScroll.create();
    private final Deque<String> undoStack = new ArrayDeque<>();
    private final Deque<String> redoStack = new ArrayDeque<>();

    private String text = "";
    private int cursor;
    private int selectAnchor;
    private int characterLimit = Integer.MAX_VALUE;
    private Component placeholder = Component.empty();
    private boolean readOnly;
    // drawn without its text field frame, on a background of its own (the Text editor window)
    private boolean frameless;
    // one line, no wrapping, scrolled sideways to the cursor; Enter doesn't add a line (see consumeEnter)
    private boolean singleLine;
    private boolean enterPressed;
    private float hScroll;
    // the text color instead of the palette's, -1 for the palette's (a warning red, a custom item's blue...)
    private int textColor = -1;
    private boolean dragging;
    private boolean focusRequested;
    private boolean cursorPlaced;
    private long focusTime = Util.getMillis();
    private long lastEditTime;
    private boolean newUndoStep = true;

    private @Nullable String parsedFor;
    private List<RichText.Token> tokens = List.of();
    private @Nullable String laidOutFor;
    private float laidOutWidth = -1.0F;
    private List<LineRange> lines = List.of(new LineRange(0, 0));

    private List<String> suggestions = List.of();
    private int suggestionStart;
    private int selectedSuggestion;
    private boolean scrollToCursor;

    public RichTextInput(boolean richHighlight, Palette palette, List<String> variableNames) {
        this.richHighlight = richHighlight;
        this.palette = Objects.requireNonNull(palette, "palette");
        this.variableNames = List.copyOf(variableNames);
    }

    public String text() {
        return text;
    }

    public void setCharacterLimit(int limit) {
        this.characterLimit = Math.max(1, limit);
    }

    public void setPlaceholder(Component placeholder) {
        this.placeholder = Objects.requireNonNull(placeholder, "placeholder");
    }

    public void setFrameless(boolean frameless) {
        this.frameless = frameless;
    }

    public void setSingleLine(boolean singleLine) {
        this.singleLine = singleLine;
    }

    public void setTextColor(int rgb) {
        this.textColor = rgb;
    }

    /**
     * Whether Enter was pressed in a single line field since the last call.
     */
    public boolean consumeEnter() {
        boolean pressed = enterPressed;
        enterPressed = false;
        return pressed;
    }

    public void setReadOnly(boolean readOnly) {
        this.readOnly = readOnly;
        if (readOnly && isFocused()) {
            activeFocus.clear();
            dragging = false;
        }
    }

    public static boolean anyFocused() {
        return activeFocus.get() != null;
    }

    public static void clearFocus() {
        activeFocus.clear();
    }

    public void setText(String value) {
        setTextInternal(value, value.length(), false);
        undoStack.clear();
        redoStack.clear();
        newUndoStep = true;
    }

    public void focus() {
        focusRequested = true;
        activeFocus = new WeakReference<>(this);
        focusTime = Util.getMillis();
    }

    public boolean isFocused() {
        return activeFocus.get() == this;
    }

    public boolean hasSelection() {
        return cursor != selectAnchor;
    }

    public boolean isCursorPlaced() {
        return cursorPlaced;
    }

    public boolean canUndo() {
        return !undoStack.isEmpty();
    }

    public boolean canRedo() {
        return !redoStack.isEmpty();
    }

    public boolean undo() {
        return stepHistory(undoStack, redoStack);
    }

    public boolean redo() {
        return stepHistory(redoStack, undoStack);
    }

    private boolean stepHistory(Deque<String> from, Deque<String> to) {
        if (from.isEmpty()) {
            return false;
        }
        String current = text;
        String next = from.pop();
        to.push(current);
        int sameEnd = 0;
        while (sameEnd < Math.min(next.length(), current.length())
                && next.charAt(next.length() - 1 - sameEnd) == current.charAt(current.length() - 1 - sameEnd)) {
            sameEnd++;
        }
        setTextInternal(next, next.length() - sameEnd, false);
        newUndoStep = true;
        focus();
        return true;
    }

    private void recordChange(String nextText, int nextCursor, boolean forceNewStep) {
        if (nextText.length() > characterLimit) {
            nextText = nextText.substring(0, characterLimit);
        }
        if (nextText.equals(text)) {
            cursor = clampIndex(nextCursor);
            selectAnchor = cursor;
            return;
        }
        long now = Util.getMillis();
        if (forceNewStep || newUndoStep || now - lastEditTime > UNDO_MERGE_MS) {
            undoStack.push(text);
            while (undoStack.size() > MAX_UNDO) {
                undoStack.removeLast();
            }
        }
        redoStack.clear();
        lastEditTime = now;
        newUndoStep = forceNewStep;
        setTextInternal(nextText, nextCursor, false);
    }

    private void setTextInternal(String nextText, int nextCursor, boolean keepAnchor) {
        this.text = nextText;
        this.cursor = clampIndex(nextCursor);
        if (!keepAnchor) {
            this.selectAnchor = this.cursor;
        } else {
            this.selectAnchor = clampIndex(this.selectAnchor);
        }
        this.scrollToCursor = true;
        this.focusTime = Util.getMillis();
    }

    private int clampIndex(int index) {
        return Math.max(0, Math.min(text.length(), index));
    }

    private int selStart() {
        return Math.min(cursor, selectAnchor);
    }

    private int selEnd() {
        return Math.max(cursor, selectAnchor);
    }

    public boolean selectWordAtCursor() {
        int len = text.length();
        int at = cursor < len && !Character.isWhitespace(text.charAt(cursor)) ? cursor
                : cursor > 0 && !Character.isWhitespace(text.charAt(cursor - 1)) ? cursor - 1 : -1;
        if (at < 0) {
            return false;
        }
        int start = at;
        while (start > 0 && isWordChar(text.charAt(start - 1))) {
            start--;
        }
        int end = at + 1;
        while (end < len && isWordChar(text.charAt(end))) {
            end++;
        }
        if (start == end) {
            return false;
        }
        selectAnchor = start;
        cursor = end;
        return true;
    }

    public boolean selectStyledWordAtCursor() {
        int len = text.length();
        int at = cursor < len && !Character.isWhitespace(text.charAt(cursor)) ? cursor
                : cursor > 0 && !Character.isWhitespace(text.charAt(cursor - 1)) ? cursor - 1 : -1;
        if (at < 0) {
            return false;
        }
        int start = at;
        while (start > 0 && !Character.isWhitespace(text.charAt(start - 1))) {
            start--;
        }
        int end = at + 1;
        while (end < len && !Character.isWhitespace(text.charAt(end))) {
            end++;
        }
        selectAnchor = start;
        cursor = end;
        return true;
    }

    private static boolean isWordChar(char c) {
        return !Character.isWhitespace(c) && RichText.SPECIAL.indexOf(c) < 0;
    }

    public void toggleWrap(String prefix, String suffix) {
        int from = selStart();
        int to = selEnd();
        if (from == to) {
            return;
        }
        String selected = text.substring(from, to);
        boolean wrappedOutside = from >= prefix.length()
                && to + suffix.length() <= text.length()
                && text.startsWith(prefix, from - prefix.length())
                && text.startsWith(suffix, to);
        if (wrappedOutside) {
            String next = text.substring(0, from - prefix.length()) + selected + text.substring(to + suffix.length());
            recordChange(next, from - prefix.length() + selected.length(), true);
            selectAnchor = from - prefix.length();
            cursor = selectAnchor + selected.length();
            return;
        }
        boolean wrappedInside = selected.length() > prefix.length() + suffix.length()
                && selected.startsWith(prefix) && selected.endsWith(suffix);
        if (wrappedInside) {
            String inner = selected.substring(prefix.length(), selected.length() - suffix.length());
            String next = text.substring(0, from) + inner + text.substring(to);
            recordChange(next, from + inner.length(), true);
            selectAnchor = from;
            cursor = from + inner.length();
            return;
        }
        String next = text.substring(0, from) + prefix + selected + suffix + text.substring(to);
        recordChange(next, from + prefix.length() + selected.length(), true);
        selectAnchor = from + prefix.length();
        cursor = selectAnchor + selected.length();
    }

    public void applyColor(String colorSpec) {
        int from = selStart();
        int to = selEnd();
        if (from == to) {
            return;
        }
        String selected = text.substring(from, to);
        String inserted = "[" + selected + "](" + colorSpec + ")";
        String next = text.substring(0, from) + inserted + text.substring(to);
        recordChange(next, from + inserted.length(), true);
        selectAnchor = from + 1;
        cursor = from + 1 + selected.length();
    }

    public void clearStyles() {
        int from = selStart();
        int to = selEnd();
        if (from == to) {
            return;
        }
        String cleaned = RichText.removeStyles(text.substring(from, to));
        String next = text.substring(0, from) + cleaned + text.substring(to);
        recordChange(next, from + cleaned.length(), true);
        selectAnchor = from;
        cursor = from + cleaned.length();
    }

    public void insertReplacement(String open, String close, String fallback) {
        int from = selStart();
        int to = selEnd();
        String body = from < to ? text.substring(from, to) : fallback;
        String inserted = open + body + close;
        String next = text.substring(0, from) + inserted + text.substring(to);
        recordChange(next, from + open.length() + body.length(), true);
        selectAnchor = from + open.length();
        cursor = selectAnchor + body.length();
        cursorPlaced = true;
    }

    /**
     * Submits the editor widget and returns whether its text changed during this frame.
     */
    public boolean submit(String id, float width, float height) {
        String before = text;
        float unit = ImGuiScaling.guiPixel();
        float x = ImGui.getCursorScreenPosX();
        float y = ImGui.getCursorScreenPosY();
        ImDrawList outerDrawList = ImGui.getWindowDrawList();

        boolean focused = !readOnly && isFocused();
        if (!frameless) {
            ImGuiSprite.of(focused ? NpcImGui.SPRITE_TEXT_FIELD_FOCUSED : NpcImGui.SPRITE_TEXT_FIELD)
                    .draw(outerDrawList, x, y, width, height);
        }

        float pad = INSET * unit;
        float innerW = Math.max(20.0F, (width - pad * 2.0F) / unit);
        ensureLayout(innerW);

        if (focused) {
            ImGui.getIO().setWantTextInput(true);
            handleKeyboard();
            ensureLayout(innerW);
            updateSuggestions();
        } else {
            suggestions = List.of();
        }

        // The child is inset in the frame: Dear ImGui ignores the padding of a child without a border.
        boolean overPadding = ImGui.isWindowHovered() && ImGui.isMouseHoveringRect(x, y, x + width, y + height);
        float viewW = Math.max(1.0F, width - pad * 2.0F);
        // a single line sits on whole pixels, in a frame a little below the middle like assembler_core's fields
        float spare = height / unit - LINE_HEIGHT;
        float drop = frameless ? 0.0F : SINGLE_LINE_DROP;
        float padY = singleLine ? Math.min((float) Math.floor(spare / 2.0F) + drop, spare) * unit : pad;
        float viewH = Math.max(1.0F, singleLine ? LINE_HEIGHT * unit : height - padY * 2.0F);
        float startX = ImGui.getCursorPosX();
        float startY = ImGui.getCursorPosY();
        if (singleLine) {
            // keep the cursor in view
            Font font = Minecraft.getInstance().font;
            float viewGui = viewW / unit;
            float cursorGui = font.width(text.substring(0, Math.min(cursor, text.length())));
            if (font.width(text) + 2.0F <= viewGui) {
                hScroll = 0.0F;
            } else if (cursorGui - hScroll > viewGui - 2.0F) {
                hScroll = cursorGui - viewGui + 2.0F;
            } else if (cursorGui < hScroll) {
                hScroll = cursorGui;
            }
            hScroll = Math.max(0.0F, hScroll);
        }
        ImGui.setCursorPos(startX + pad, startY + padY);
        ImGui.pushStyleColor(ImGuiCol.ChildBg, 0);
        if (ImGui.beginChild("##rich_" + id, viewW, viewH, false, ImGuiWindowFlags.NoScrollWithMouse)) {
            scroll.apply();
            float contentX = ImGui.getCursorScreenPosX();
            float contentY = ImGui.getCursorScreenPosY();
            float contentH = Math.max(viewH, lines.size() * LINE_HEIGHT * unit);
            float contentW = viewW;
            ImGui.invisibleButton("##hit_" + id, contentW, contentH);
            boolean hovered = ImGui.isItemHovered() || overPadding;

            if (hovered && !readOnly) {
                ImGui.setMouseCursor(ImGuiMouseCursor.TextInput);
            }
            if (ImGui.isMouseClicked(ImGuiMouseButton.Left)) {
                if (hovered && !readOnly) {
                    activeFocus = new WeakReference<>(this);
                    focusTime = Util.getMillis();
                    cursorPlaced = true;
                    int clickedIndex = indexAt(ImGui.getMousePosX() - contentX + hScroll * unit, ImGui.getMousePosY() - contentY, unit);
                    cursor = clickedIndex;
                    if (!ImGui.getIO().getKeyShift()) {
                        selectAnchor = clickedIndex;
                    }
                    dragging = true;
                } else if (isFocused() && !focusRequested) {
                    activeFocus.clear();
                    dragging = false;
                }
            }
            if (dragging) {
                if (ImGui.isMouseDown(ImGuiMouseButton.Left)) {
                    cursor = indexAt(ImGui.getMousePosX() - contentX + hScroll * unit, ImGui.getMousePosY() - contentY, unit);
                    focusTime = Util.getMillis();
                } else {
                    dragging = false;
                }
            }

            if (scrollToCursor) {
                int cursorLine = lineOf(cursor);
                float lineTop = cursorLine * LINE_HEIGHT * unit;
                float lineBottom = lineTop + LINE_HEIGHT * unit;
                float curScroll = ImGui.getScrollY();
                if (lineTop < curScroll) {
                    scroll.jumpTo(lineTop);
                    ImGui.setScrollY(lineTop);
                } else if (lineBottom > curScroll + viewH) {
                    float nextY = Math.max(0.0F, lineBottom - viewH);
                    scroll.jumpTo(nextY);
                    ImGui.setScrollY(nextY);
                }
                scrollToCursor = false;
            }

            ImDrawList drawList = ImGui.getWindowDrawList();
            drawContents(drawList, contentX - hScroll * unit, contentY, contentW, unit, isFocused());

            if (isFocused() && !suggestions.isEmpty()) {
                int cursorLine = lineOf(cursor);
                LineRange range = lines.get(cursorLine);
                float cursorX = contentX + Minecraft.getInstance().font.width(text.substring(range.start(), cursor)) * unit;
                float popupY = contentY + (cursorLine + 1) * LINE_HEIGHT * unit + unit;
                drawSuggestions(ImGui.getForegroundDrawList(), cursorX, popupY, unit);
            }
        }
        ImGui.endChild();
        ImGui.popStyleColor();
        // what follows goes below the whole frame
        ImGui.setCursorPos(startX, startY);
        ImGui.dummy(width, height);
        focusRequested = false;

        return !text.equals(before);
    }

    private void drawContents(ImDrawList drawList, float left, float top, float contentW, float unit, boolean focused) {
        Font font = Minecraft.getInstance().font;
        if (text.isEmpty() && !focused && !placeholder.getString().isEmpty()) {
            ImGuiText.of(placeholder)
                    .withColor(palette.placeholder() & 0xFFFFFF)
                    .wrapped(contentW)
                    .draw(drawList, left, top);
            return;
        }
        List<RichText.Token> lineTokens = richHighlight ? tokens() : List.of();
        int selA = selStart();
        int selB = selEnd();
        boolean blink = focused && ((Util.getMillis() - focusTime) / BLINK_MS) % 2L == 0L;

        for (int i = 0; i < lines.size(); i++) {
            LineRange line = lines.get(i);
            float y = top + i * LINE_HEIGHT * unit;
            // Selection highlight
            if (selA < selB && selB > line.start() && selA <= line.end()) {
                int from = Math.max(selA, line.start());
                int to = Math.min(selB, line.end());
                float sx1 = left + font.width(text.substring(line.start(), from)) * unit;
                float sx2 = selB > line.end()
                        ? left + font.width(text.substring(line.start(), line.end())) * unit + 4.0F * unit
                        : left + font.width(text.substring(line.start(), to)) * unit;
                drawList.addRectFilled(sx1, y, sx2, y + LINE_HEIGHT * unit, NpcImGui.colorU32(0x902A6CE0));
            }
            // Text
            if (line.end() > line.start()) {
                FormattedText styled = richHighlight
                        ? styledLine(lineTokens, line.start(), line.end())
                        : FormattedText.of(text.substring(line.start(), line.end()));
                ImGuiText.of(styled)
                        .withColor((textColor >= 0 ? textColor : palette.text()) & 0xFFFFFF)
                        .draw(drawList, left, y);
            }
            // Cursor
            if (blink && cursor >= line.start() && cursor <= line.end()) {
                float cx = left + font.width(text.substring(line.start(), cursor)) * unit;
                drawList.addRectFilled(cx, y - unit, cx + unit, y + LINE_HEIGHT * unit, NpcImGui.colorU32(palette.cursor()));
            }
        }
    }

    private void drawSuggestions(ImDrawList drawList, float x, float y, float unit) {
        Font font = Minecraft.getInstance().font;
        float maxW = 0.0F;
        for (String name : suggestions) {
            maxW = Math.max(maxW, font.width(name) * unit);
        }
        float boxW = maxW + 6.0F * unit;
        float boxH = suggestions.size() * COMPLETION_ROW_H * unit;
        drawList.addRectFilled(x, y, x + boxW, y + boxH, NpcImGui.colorU32(0xD8000000));
        for (int i = 0; i < suggestions.size(); i++) {
            int color = i == selectedSuggestion ? 0xFFFF00 : 0xAAAAAA;
            ImGuiText.of(Component.literal(suggestions.get(i)))
                    .withColor(color)
                    .withShadow()
                    .draw(drawList, x + 3.0F * unit, y + (i * COMPLETION_ROW_H + 2.0F) * unit);
        }
    }

    private void handleKeyboard() {
        ImGuiIO io = ImGui.getIO();
        boolean ctrl = io.getKeyCtrl() || io.getKeySuper();
        boolean shift = io.getKeyShift();

        // Autocomplete navigation first
        if (!suggestions.isEmpty()) {
            if (ImGui.isKeyPressed(ImGuiKey.UpArrow, true)) {
                selectedSuggestion = (selectedSuggestion + suggestions.size() - 1) % suggestions.size();
                return;
            }
            if (ImGui.isKeyPressed(ImGuiKey.DownArrow, true)) {
                selectedSuggestion = (selectedSuggestion + 1) % suggestions.size();
                return;
            }
            if (ImGui.isKeyPressed(ImGuiKey.Tab, false)
                    || ImGui.isKeyPressed(ImGuiKey.Enter, false)
                    || ImGui.isKeyPressed(ImGuiKey.KeypadEnter, false)) {
                applySuggestion();
                return;
            }
        }

        if (ctrl && !io.getKeyAlt()) {
            if (ImGui.isKeyPressed(ImGuiKey.A, false)) {
                selectAnchor = 0;
                cursor = text.length();
                cursorPlaced = true;
                return;
            }
            if (ImGui.isKeyPressed(ImGuiKey.C, false) && hasSelection()) {
                ImGui.setClipboardText(text.substring(selStart(), selEnd()));
                return;
            }
            if (ImGui.isKeyPressed(ImGuiKey.X, false) && hasSelection()) {
                ImGui.setClipboardText(text.substring(selStart(), selEnd()));
                replaceSelection("", true);
                return;
            }
            if (ImGui.isKeyPressed(ImGuiKey.V, false)) {
                String clip = ImGui.getClipboardText();
                if (clip != null && !clip.isEmpty()) {
                    String pasted = clip.replace("\r\n", "\n").replace('\r', '\n');
                    replaceSelection(singleLine ? pasted.replace('\n', ' ') : pasted, true);
                }
                return;
            }
            if (ImGui.isKeyPressed(ImGuiKey.Z, false)) {
                if (shift) {
                    redo();
                } else {
                    undo();
                }
                return;
            }
            if (ImGui.isKeyPressed(ImGuiKey.Y, false)) {
                redo();
                return;
            }
        }

        if (ImGui.isKeyPressed(ImGuiKey.LeftArrow, true)) {
            moveCursor(ctrl ? wordLeft(cursor) : Math.max(0, cursor - 1), shift);
        } else if (ImGui.isKeyPressed(ImGuiKey.RightArrow, true)) {
            moveCursor(ctrl ? wordRight(cursor) : Math.min(text.length(), cursor + 1), shift);
        } else if (ImGui.isKeyPressed(ImGuiKey.UpArrow, true)) {
            moveVertical(-1, shift);
        } else if (ImGui.isKeyPressed(ImGuiKey.DownArrow, true)) {
            moveVertical(1, shift);
        } else if (ImGui.isKeyPressed(ImGuiKey.Home, false)) {
            moveCursor(lines.get(lineOf(cursor)).start(), shift);
        } else if (ImGui.isKeyPressed(ImGuiKey.End, false)) {
            moveCursor(lines.get(lineOf(cursor)).end(), shift);
        } else if (ImGui.isKeyPressed(ImGuiKey.Backspace, true)) {
            if (hasSelection()) {
                replaceSelection("", false);
            } else if (cursor > 0) {
                int target = ctrl ? wordLeft(cursor) : cursor - 1;
                recordChange(text.substring(0, target) + text.substring(cursor), target, false);
            }
        } else if (ImGui.isKeyPressed(ImGuiKey.Delete, true)) {
            if (hasSelection()) {
                replaceSelection("", false);
            } else if (cursor < text.length()) {
                int target = ctrl ? wordRight(cursor) : cursor + 1;
                recordChange(text.substring(0, cursor) + text.substring(target), cursor, false);
            }
        } else if (ImGui.isKeyPressed(ImGuiKey.Enter, true) || ImGui.isKeyPressed(ImGuiKey.KeypadEnter, true)) {
            if (singleLine) {
                enterPressed = true;
            } else {
                replaceSelection("\n", true);
            }
        }

        String typed = ImGuiScreen.typedText();
        if (!typed.isEmpty()) {
            StringBuilder clean = new StringBuilder(typed.length());
            for (int i = 0; i < typed.length(); i++) {
                char c = typed.charAt(i);
                if (c >= 32 && c != 127) {
                    clean.append(c);
                }
            }
            if (!clean.isEmpty()) {
                replaceSelection(clean.toString(), false);
            }
        }
    }

    private void replaceSelection(String insertion, boolean forceNewStep) {
        cursorPlaced = true;
        int from = selStart();
        int to = selEnd();
        String next = text.substring(0, from) + insertion + text.substring(to);
        int nextCursor = Math.min(characterLimit, from + insertion.length());
        recordChange(next, nextCursor, forceNewStep);
    }

    private void moveCursor(int next, boolean selecting) {
        cursor = clampIndex(next);
        if (!selecting) {
            selectAnchor = cursor;
        }
        cursorPlaced = true;
        scrollToCursor = true;
        focusTime = Util.getMillis();
    }

    private void moveVertical(int delta, boolean selecting) {
        int line = lineOf(cursor);
        int nextLine = Math.max(0, Math.min(lines.size() - 1, line + delta));
        if (nextLine == line) {
            return;
        }
        Font font = Minecraft.getInstance().font;
        int xPx = font.width(text.substring(lines.get(line).start(), cursor));
        LineRange target = lines.get(nextLine);
        int offset = font.plainSubstrByWidth(text.substring(target.start(), target.end()), xPx).length();
        moveCursor(target.start() + offset, selecting);
    }

    private int wordLeft(int from) {
        int i = from;
        while (i > 0 && Character.isWhitespace(text.charAt(i - 1))) {
            i--;
        }
        while (i > 0 && !Character.isWhitespace(text.charAt(i - 1))) {
            i--;
        }
        return i;
    }

    private int wordRight(int from) {
        int i = from;
        while (i < text.length() && !Character.isWhitespace(text.charAt(i))) {
            i++;
        }
        while (i < text.length() && Character.isWhitespace(text.charAt(i))) {
            i++;
        }
        return i;
    }

    private void updateSuggestions() {
        if (variableNames.isEmpty()) {
            suggestions = List.of();
            return;
        }
        int start = cursor;
        while (start > 0 && isNameChar(text.charAt(start - 1))) {
            start--;
        }
        if (start < 2 || text.charAt(start - 1) != '{' || text.charAt(start - 2) != '$') {
            suggestions = List.of();
            return;
        }
        int backslashes = 0;
        for (int i = start - 3; i >= 0 && text.charAt(i) == '\\'; i--) {
            backslashes++;
        }
        if (backslashes % 2 != 0) {
            suggestions = List.of();
            return;
        }
        String typed = text.substring(start, cursor).toLowerCase(Locale.ROOT);
        boolean closed = cursor < text.length() && text.charAt(cursor) == '}';
        List<String> found = new ArrayList<>();
        for (String name : variableNames) {
            String lower = name.toLowerCase(Locale.ROOT);
            if (lower.startsWith(typed) && !(closed && lower.equals(typed))) {
                found.add(name);
            }
        }
        if (!found.equals(suggestions)) {
            suggestions = found;
            selectedSuggestion = 0;
        }
        suggestionStart = start;
    }

    private void applySuggestion() {
        String name = suggestions.get(selectedSuggestion);
        int end = cursor;
        while (end < text.length() && isNameChar(text.charAt(end))) {
            end++;
        }
        if (end < text.length() && text.charAt(end) == '}') {
            end++;
        }
        String inserted = name + "}";
        recordChange(text.substring(0, suggestionStart) + inserted + text.substring(end),
                suggestionStart + inserted.length(), true);
        suggestions = List.of();
    }

    private static boolean isNameChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }

    private void ensureLayout(float widthGuiUnits) {
        if (text.equals(laidOutFor) && Math.abs(widthGuiUnits - laidOutWidth) < 0.5F) {
            return;
        }
        laidOutFor = text;
        laidOutWidth = widthGuiUnits;
        List<LineRange> next = new ArrayList<>();
        if (singleLine) {
            next.add(new LineRange(0, text.length()));
        } else if (text.isEmpty()) {
            next.add(new LineRange(0, 0));
        } else {
            Minecraft.getInstance().font.getSplitter().splitLines(text, Math.max(10, (int) widthGuiUnits), Style.EMPTY, false,
                    (style, begin, end) -> next.add(new LineRange(begin, end)));
            if (text.charAt(text.length() - 1) == '\n') {
                next.add(new LineRange(text.length(), text.length()));
            }
        }
        lines = next;
    }

    private int lineOf(int index) {
        for (int i = 0; i < lines.size(); i++) {
            LineRange line = lines.get(i);
            if (index >= line.start() && index <= line.end()) {
                return i;
            }
        }
        return Math.max(0, lines.size() - 1);
    }

    private int indexAt(float localX, float localY, float unit) {
        int lineIndex = Math.max(0, Math.min(lines.size() - 1, (int) (localY / (LINE_HEIGHT * unit))));
        LineRange line = lines.get(lineIndex);
        int guiX = Math.max(0, Math.round(localX / unit));
        String slice = text.substring(line.start(), line.end());
        int offset = Minecraft.getInstance().font.plainSubstrByWidth(slice, guiX).length();
        return line.start() + offset;
    }

    private List<RichText.Token> tokens() {
        if (!text.equals(parsedFor)) {
            parsedFor = text;
            tokens = RichText.tokens(text);
        }
        return tokens;
    }

    private FormattedText styledLine(List<RichText.Token> lineTokens, int begin, int end) {
        List<FormattedText> parts = new ArrayList<>();
        Style markup = Style.EMPTY.withColor(TextColor.fromRgb(palette.markup()));
        for (RichText.Token token : lineTokens) {
            int from = Math.max(token.start(), begin);
            int to = Math.min(token.end(), end);
            if (from >= to) {
                continue;
            }
            String piece = text.substring(from, to);
            Style style = switch (token.kind()) {
                case VARIABLE -> token.style().withColor(TextColor.fromRgb(palette.variable()));
                case TRANSLATION -> token.style().withColor(TextColor.fromRgb(palette.translation()));
                default -> token.style();
            };
            switch (token.kind()) {
                case MARKUP -> parts.add(FormattedText.of(piece, markup));
                case VARIABLE, TRANSLATION -> parts.add(FormattedText.of(piece, style));
                case TEXT -> {
                    boolean escape = token.end() - token.start() == 2 && text.charAt(token.start()) == '\\'
                            && token.content().length() == 1;
                    if (escape && from == token.start()) {
                        parts.add(FormattedText.of("\\", markup));
                        piece = piece.substring(1);
                    }
                    if (!piece.isEmpty()) {
                        parts.add(FormattedText.of(piece, style));
                    }
                }
            }
        }
        return FormattedText.composite(parts);
    }
}
