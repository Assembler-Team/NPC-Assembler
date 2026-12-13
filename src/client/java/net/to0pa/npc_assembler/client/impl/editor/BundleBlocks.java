package net.to0pa.npc_assembler.client.impl.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.client.impl.ClientPacketDistributor;
import net.to0pa.npc_assembler.impl.network.serverbound.ServerboundBundle;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// The editor's copy of the server-wide Bundle (see the server's Bundle): what the palette's Bundle category shows.
// Entries are pins like PinnedBlocks' (a block type, or blocks with their settings and a name), but kept on the server
// with the world, so every editor on the server sees the same bundle. Changes are sent to the server, which sends the
// new bundle back to every open editor (ClientboundSyncBundle -> reload).
@ApiStatus.Internal
public final class BundleBlocks {
    private record Entry(String text, PinnedBlocks.Pin pin) {
    }

    private static final List<Entry> ENTRIES = new ArrayList<>();

    private BundleBlocks() {}

    // the bundle as the server sent it (JSON text per entry, see the server's Bundle)
    public static void reload(List<String> entries) {
        ENTRIES.clear();
        for (String text : entries) {
            try {
                PinnedBlocks.Pin pin = PinnedBlocks.Pin.read(JsonParser.parseString(text));
                if (pin != null) {
                    ENTRIES.add(new Entry(text, pin));
                }
            } catch (RuntimeException ignored) {
                // not something this editor can read: left out
            }
        }
    }

    // Everything in the bundle that can be shown here (types and blocks this client knows), in adding order.
    public static List<PinnedBlocks.Pin> pins() {
        List<PinnedBlocks.Pin> shown = new ArrayList<>();
        for (Entry entry : ENTRIES) {
            if (entry.pin().valid()) {
                shown.add(entry.pin());
            }
        }
        return shown;
    }

    public static boolean contains(BlockKind kind) {
        String id = PinnedBlocks.idOf(kind);
        return id != null && ENTRIES.stream().anyMatch(entry -> id.equals(entry.pin().typeId()));
    }

    // whether exactly these blocks (ids aside) are in the bundle with their data already
    public static boolean containsData(List<Program> blocks) {
        JsonElement json = PinnedBlocks.encode(blocks);
        if (json == null) {
            return false;
        }
        JsonElement plain = PinnedBlocks.withoutIds(json);
        return ENTRIES.stream().anyMatch(entry -> plain.equals(entry.pin().plainBlocks()));
    }

    public static void add(BlockKind kind) {
        String id = PinnedBlocks.idOf(kind);
        if (id != null && !contains(kind)) {
            send(ServerboundBundle.Action.ADD, PinnedBlocks.Pin.ofType(id).write().toString(), "");
        }
    }

    public static void addData(List<Program> blocks, String name) {
        JsonElement json = PinnedBlocks.encode(blocks);
        if (json != null && !containsData(blocks)) {
            send(ServerboundBundle.Action.ADD, PinnedBlocks.Pin.ofData(json, name).write().toString(), "");
        }
    }

    // Adds what a pin holds (a pinned type or pinned blocks with their data) to the bundle.
    public static void add(PinnedBlocks.Pin pin) {
        if (pin.hasData()) {
            addData(pin.blocks(), pin.name());
        } else if (pin.kind() != null) {
            add(pin.kind());
        }
    }

    public static boolean contains(PinnedBlocks.Pin pin) {
        return pin.hasData() ? containsData(pin.blocks()) : pin.kind() != null && contains(pin.kind());
    }

    public static void remove(BlockKind kind) {
        String id = PinnedBlocks.idOf(kind);
        for (Entry entry : ENTRIES) {
            if (id != null && id.equals(entry.pin().typeId())) {
                send(ServerboundBundle.Action.REMOVE, entry.text(), "");
                return;
            }
        }
    }

    public static void remove(PinnedBlocks.Pin pin) {
        Entry entry = entryOf(pin);
        if (entry != null) {
            send(ServerboundBundle.Action.REMOVE, entry.text(), "");
        }
    }

    public static void rename(PinnedBlocks.Pin pin, String name) {
        Entry entry = entryOf(pin);
        if (entry != null) {
            send(ServerboundBundle.Action.REPLACE, entry.text(), pin.renamed(name).write().toString());
        }
    }

    public static boolean isBundled(PinnedBlocks.Pin pin) {
        return entryOf(pin) != null;
    }

    private static @Nullable Entry entryOf(PinnedBlocks.Pin pin) {
        for (Entry entry : ENTRIES) {
            if (entry.pin() == pin) {
                return entry;
            }
        }
        return null;
    }

    private static void send(ServerboundBundle.Action action, String entry, String replacement) {
        ClientPacketDistributor.sendToServer(new ServerboundBundle(action, entry, replacement));
    }
}
