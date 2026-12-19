package net.to0pa.npc_assembler.client.api;

import net.minecraft.resources.ResourceLocation;
import net.to0pa.npc_assembler.impl.block.NpcInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;

/**
 * Extra pages of the NPC (Core) block's settings panel, added by addons. Each page gets a big button on the
 * panel's first page, under "Edit chat settings" and "Edit entity settings", that opens it like those menus
 * (with a back arrow in the title bar). Keep what a page edits in {@link NpcInfo#addonSettings}, so it is saved,
 * copied and undone with the NPC.
 *
 * <pre>{@code
 * BaseMenuPages.register(new BaseMenuPages.Page(
 *         ResourceLocation.fromNamespaceAndPath("mymod", "textures/gui/editor/ui/menu_thing.png"),
 *         "mymod.editor.thing_open", "mymod.editor.thing_hint", "mymod.editor.thing", false,
 *         (panel, info) -> panel.displayTextField("mymod.editor.thing_text", info.addonSetting("mymod:thing", ""),
 *                 2000, value -> info.setAddonSetting("mymod:thing", value))));
 * }</pre>
 * Register during client setup.
 */
public final class BaseMenuPages {
    /**
     * One page.
     *
     * @param icon       a 16x16 texture drawn at the left of the button
     * @param buttonKey  the button's text
     * @param hintKey    the line under the button
     * @param titleKey   the panel title while the page is open
     * @param narrators  whether narrators (dialogs without an entity) show the page too
     * @param build      fills the page; the panel's setters already push undo and mark the NPC edited
     */
    public record Page(ResourceLocation icon, String buttonKey, String hintKey, String titleKey, boolean narrators,
                       BiConsumer<BlockPanel, NpcInfo> build) {
        public Page {
            Objects.requireNonNull(icon, "icon");
            Objects.requireNonNull(buttonKey, "buttonKey");
            Objects.requireNonNull(hintKey, "hintKey");
            Objects.requireNonNull(titleKey, "titleKey");
            Objects.requireNonNull(build, "build");
        }
    }

    private static final List<Page> PAGES = new ArrayList<>();

    private BaseMenuPages() {}

    public static synchronized void register(Page page) {
        PAGES.add(Objects.requireNonNull(page, "page"));
    }

    /**
     * Every registered page, in registration order.
     */
    public static synchronized List<Page> all() {
        return List.copyOf(PAGES);
    }
}
