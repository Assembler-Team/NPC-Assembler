package net.to0pa.npc_assembler.client.impl.editor;

import net.minecraft.nbt.Tag;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.client.impl.ClientPacketDistributor;
import net.to0pa.npc_assembler.impl.block.BlockPin;
import net.to0pa.npc_assembler.impl.network.serverbound.ServerboundBundle;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

// The editor's copy of the server-wide Bundle (see impl.server.Bundle): what the palette's Bundle category shows.
// Changes are sent to the server, which sends the updated bundle back to every open editor (ClientboundSyncBundle).
@ApiStatus.Internal
public final class BundleBlocks {
    private static final List<BlockPin> ENTRIES = new ArrayList<>();

    private BundleBlocks() {}

    public static void reload(List<BlockPin> entries) {
        ENTRIES.clear();
        ENTRIES.addAll(entries);
    }

    public static void clear() {
        ENTRIES.clear();
    }

    // Everything in the bundle that can be shown here (types and blocks this client knows), in adding order.
    public static List<BlockPin> pins() {
        List<BlockPin> shown = new ArrayList<>();
        for (BlockPin pin : ENTRIES) {
            if (pin.valid()) {
                shown.add(pin);
            }
        }
        return shown;
    }

    public static boolean contains(BlockKind kind) {
        return BlockPin.ofKind(kind).map(BundleBlocks::contains).orElse(false);
    }

    public static boolean containsData(List<Program> blocks) {
        if (blocks.isEmpty()) {
            return false;
        }
        Tag canonical = BlockPin.canonicalBlocks(blocks);
        for (BlockPin pin : ENTRIES) {
            if (pin instanceof BlockPin.Data data && data.sameBlocks(canonical)) {
                return true;
            }
        }
        return false;
    }

    public static boolean contains(BlockPin target) {
        for (BlockPin pin : ENTRIES) {
            if (pin.sameContent(target)) {
                return true;
            }
        }
        return false;
    }

    public static void add(BlockKind kind) {
        Optional<BlockPin> pin = BlockPin.ofKind(kind);
        if (pin.isPresent() && !contains(pin.get())) {
            send(ServerboundBundle.Action.ADD, pin.get(), "");
        }
    }

    public static void addData(List<Program> blocks, String name) {
        if (blocks.isEmpty()) {
            return;
        }
        BlockPin pin = BlockPin.ofData(name, blocks);
        if (!contains(pin)) {
            send(ServerboundBundle.Action.ADD, pin, "");
        }
    }

    public static void add(BlockPin pin) {
        if (pin.valid() && !contains(pin)) {
            send(ServerboundBundle.Action.ADD, pin, "");
        }
    }

    public static void remove(BlockKind kind) {
        BlockPin.ofKind(kind).ifPresent(BundleBlocks::remove);
    }

    public static void remove(BlockPin pin) {
        if (contains(pin)) {
            send(ServerboundBundle.Action.REMOVE, pin, "");
        }
    }

    public static void rename(BlockPin pin, String name) {
        if (pin instanceof BlockPin.Data && contains(pin)) {
            send(ServerboundBundle.Action.RENAME, pin, BlockPin.cleanName(name));
        }
    }

    private static void send(ServerboundBundle.Action action, BlockPin entry, String name) {
        ClientPacketDistributor.sendToServer(new ServerboundBundle(action, entry, name));
    }
}
