package net.to0pa.npc_assembler.client.impl.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.Tag;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.impl.block.BlockPin;
import org.jetbrains.annotations.ApiStatus;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

// What is pinned from the editor's right-click menu, in pinning order, shown in the palette's "Pinned" category
// (only while something is pinned), shared by every NPC and kept between games in npc_assembler/pinned_blocks.json.
// Serialized with Mojang's BlockPin.LIST_CODEC.
@ApiStatus.Internal
public final class PinnedBlocks {
    private static final List<BlockPin> PINS = new ArrayList<>();
    private static volatile boolean loaded;

    private PinnedBlocks() {}

    // Everything pinned that can be shown, in pinning order.
    public static List<BlockPin> pins() {
        load();
        List<BlockPin> shown = new ArrayList<>();
        Set<BlockKind> seenKinds = new HashSet<>();
        for (BlockPin pin : PINS) {
            if (!pin.valid()) {
                continue;
            }
            Optional<BlockKind> kind = pin.kind();
            if (kind.isPresent() && !seenKinds.add(kind.get())) {
                continue;
            }
            shown.add(pin);
        }
        return shown;
    }

    public static boolean isPinned(BlockKind kind) {
        load();
        return BlockPin.ofKind(kind)
                .map(target -> PINS.stream().anyMatch(pin -> pin.sameContent(target)))
                .orElse(false);
    }

    // Pins the type, or unpins it when it already is. Returns true when it is pinned now.
    public static boolean toggle(BlockKind kind) {
        load();
        Optional<BlockPin> target = BlockPin.ofKind(kind);
        if (target.isEmpty()) {
            return false;
        }
        boolean pinned = !PINS.removeIf(pin -> pin.sameContent(target.get()));
        if (pinned) {
            PINS.add(target.get());
        }
        save();
        return pinned;
    }

    // Pins these blocks with their settings as one entry named name (copied now, so later edits on the canvas don't
    // change it). Returns false when exactly the same blocks are pinned already (nothing changes then).
    public static boolean pinData(List<Program> blocks, String name) {
        load();
        if (blocks.isEmpty()) {
            return false;
        }
        BlockPin pin = BlockPin.ofData(name, blocks);
        if (containsPin(pin)) {
            return false;
        }
        PINS.add(pin);
        save();
        return true;
    }

    // Whether exactly these blocks (random block ids aside) are pinned with their data already.
    public static boolean isDataPinned(List<Program> blocks) {
        load();
        if (blocks.isEmpty()) {
            return false;
        }
        Tag canonical = BlockPin.canonicalBlocks(blocks);
        for (BlockPin pin : PINS) {
            if (pin instanceof BlockPin.Data data && data.sameBlocks(canonical)) {
                return true;
            }
        }
        return false;
    }

    public static void rename(BlockPin pin, String name) {
        load();
        for (int i = 0; i < PINS.size(); i++) {
            if (PINS.get(i) instanceof BlockPin.Data data && data.sameContent(pin)) {
                PINS.set(i, data.withName(name));
                save();
                return;
            }
        }
    }

    public static void unpin(BlockPin pin) {
        load();
        if (PINS.removeIf(existing -> existing.sameContent(pin))) {
            save();
        }
    }

    private static boolean containsPin(BlockPin target) {
        for (BlockPin pin : PINS) {
            if (pin.sameContent(target)) {
                return true;
            }
        }
        return false;
    }

    private static Path file() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("npc_assembler").resolve("pinned_blocks.json");
    }

    static boolean isLoaded() {
        return loaded;
    }

    static List<BlockPin> readFromDisk() {
        List<BlockPin> pins = new ArrayList<>();
        Path path = file();
        if (!Files.isRegularFile(path)) {
            // nothing saved yet: Dialog starts pinned (unpinning it saves the file, so it stays unpinned)
            pins.add(BlockPin.ofTypeId(NpcAssembler.id("dialog").toString()));
            return pins;
        }
        try {
            JsonElement root = JsonParser.parseString(Files.readString(path));
            BlockPin.LIST_CODEC.parse(JsonOps.INSTANCE, root)
                    .resultOrPartial(NpcAssembler.LOGGER::warn)
                    .ifPresent(pins::addAll);
        } catch (IOException | RuntimeException e) {
            NpcAssembler.LOGGER.warn("Could not read the pinned blocks", e);
        }
        return pins;
    }

    static void applyPreloaded(List<BlockPin> preloaded) {
        if (loaded) {
            return;
        }
        loaded = true;
        PINS.addAll(preloaded);
    }

    private static void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        PINS.addAll(readFromDisk());
    }

    private static void save() {
        Optional<JsonElement> encoded = BlockPin.LIST_CODEC.encodeStart(JsonOps.INSTANCE, PINS)
                .resultOrPartial(NpcAssembler.LOGGER::warn);
        if (encoded.isEmpty()) {
            return;
        }
        try {
            Path path = file();
            Files.createDirectories(path.getParent());
            Files.writeString(path, encoded.get().toString());
        } catch (IOException e) {
            NpcAssembler.LOGGER.warn("Could not save the pinned blocks", e);
        }
    }
}
