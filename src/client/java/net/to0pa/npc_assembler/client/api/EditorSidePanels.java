package net.to0pa.npc_assembler.client.api;

import net.to0pa.npc_assembler.client.impl.editor.EditorScreen;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Panels docked at the bottom of the editor's palette side bar, under the block list, added by addons (for example
 * an assistant chat). The palette list gets shorter by their height. Each panel draws itself with ImGui inside its
 * own window, so it can hold buttons and text fields; the editor leaves clicks and scrolling over it to ImGui.
 * Register during client setup.
 */
public final class EditorSidePanels {
    public interface Panel {
        /**
         * The panel's height in GUI pixels for an editor of the given height (it can change, for example when the
         * panel folds). 0 hides it.
         */
        int height(EditorScreen editor, int editorHeight);

        /**
         * Draws the panel, in GUI pixels: call inside the ImGui window the editor opened for it, which covers
         * exactly this area. {@code active} is false while a popup or the opening animation runs.
         */
        void render(EditorScreen editor, float x, float y, float width, float height, boolean active);
    }

    private static final List<Panel> PANELS = new ArrayList<>();

    private EditorSidePanels() {}

    public static synchronized void register(Panel panel) {
        PANELS.add(Objects.requireNonNull(panel, "panel"));
    }

    public static synchronized List<Panel> all() {
        return List.copyOf(PANELS);
    }
}
