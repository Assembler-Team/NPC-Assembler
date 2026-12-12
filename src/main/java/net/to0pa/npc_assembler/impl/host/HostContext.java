package net.to0pa.npc_assembler.impl.host;

import net.to0pa.npc_assembler.api.runtime.NpcMemory;
import net.to0pa.npc_assembler.impl.vm.HostObject;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

/**
 * What the built-in host functions need from a running session. It has no Minecraft types, so the library can be
 * tested without the game; {@link MinecraftHostContext} is the real one.
 */
@ApiStatus.Internal
public interface HostContext {
    enum PopupKind {
        MISSING, HAS_ITEMS, GIFT
    }

    /**
     * @param key the answer's shortcut key: none, use, jump, sneak or alt
     */
    record Answer(String text, String key) {}

    HostObject player();

    /**
     * The NPC, or null when the program is tested without one.
     */
    @Nullable
    HostObject self();

    String fill(String text);

    /**
     * Fills the {@code ${name}} variables of text shown in a dialog: {@code ${player}} and the given ones.
     */
    String formatText(String text, Map<String, String> variables);

    RandomGenerator random();

    NpcMemory playerMemory();

    NpcMemory sharedMemory();

    ItemHandle item(String id, int count);

    String itemName(ItemHandle item);

    int countItems(ItemHandle item);

    /**
     * False when there is no such item.
     */
    boolean giveItems(ItemHandle item, int count);

    /**
     * Takes all of them or none.
     */
    boolean takeItems(ItemHandle item, int count);

    void showItemPopup(PopupKind kind, ItemHandle item, int count);

    /**
     * @param more whether something the player sees follows these pages
     */
    void showDialog(List<String> pages, List<Answer> answers, boolean more);

    /**
     * @param keepFocus the player stays in the dialog, frozen and looking at the NPC
     */
    void hideDialog(boolean keepFocus);
}
