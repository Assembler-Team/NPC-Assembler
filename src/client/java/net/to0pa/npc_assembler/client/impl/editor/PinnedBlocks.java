package net.to0pa.npc_assembler.client.impl.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.impl.block.Unknown;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

// What is pinned from the editor's right-click menu, in pinning order, shown in the palette's "Pinned" category
// (only while something is pinned), shared by every NPC and kept between games in npc_assembler/pinned_blocks.json.
// Two kinds of pins:
// - a block type ("Pin"): saved as its id, dragging it out makes a new block like the rest of the palette;
// - blocks with their settings ("Pin with data", one block or a multi-selection as one group): saved as the blocks'
//   JSON with the name typed for them, dragging it out makes a copy of them.
// The file is a JSON list of type ids (strings) and {"name": ..., "blocks": [...]} objects; a pin of a block type from a
// removed addon is skipped (its saved blocks would come back as unknown blocks, so such a pin is skipped too).
@ApiStatus.Internal
public final class PinnedBlocks {
    private static final Codec<List<Program>> BLOCKS_CODEC = Program.CODEC.listOf();
    private static final List<Pin> PINS = new ArrayList<>();
    private static boolean loaded;

    // A pinned block type (kind set, json null) or pinned blocks with their data (json set, kind null).
    public static final class Pin {
        private final @Nullable String typeId;
        private final @Nullable JsonElement json;
        private String name;
        private @Nullable List<Program> cached;

        private Pin(@Nullable String typeId, @Nullable JsonElement json, String name) {
            this.typeId = typeId;
            this.json = json;
            this.name = name;
        }

        // the name typed when the blocks were pinned with their data (empty: none, the palette shows a default one)
        public String name() {
            return name;
        }

        public boolean hasData() {
            return json != null;
        }

        // the pinned type, or null for blocks with data (and for a type that is no longer registered)
        public @Nullable BlockKind kind() {
            return typeId == null ? null : BlockKind.byKey(typeId);
        }

        // The pinned blocks as saved (shared: draw them, never put them on the canvas), empty for a type pin.
        public List<Program> blocks() {
            if (json == null) {
                return List.of();
            }
            if (cached == null) {
                cached = BLOCKS_CODEC.parse(JsonOps.INSTANCE, json).resultOrPartial(NpcAssembler.LOGGER::warn).orElse(List.of());
            }
            return cached;
        }

        // A fresh copy of the pinned blocks (new ids) to put on the canvas.
        public List<Program> copy() {
            List<Program> copy = new ArrayList<>();
            for (Program block : blocks()) {
                copy.add(block.duplicate());
            }
            return copy;
        }

        boolean valid() {
            if (json == null) {
                return kind() != null;
            }
            List<Program> blocks = blocks();
            if (blocks.isEmpty()) {
                return false;
            }
            for (Program block : blocks) {
                if (block instanceof Unknown) {
                    return false;
                }
            }
            return true;
        }

        JsonElement write() {
            if (json != null) {
                JsonObject object = new JsonObject();
                if (!name.isEmpty()) {
                    object.addProperty("name", name);
                }
                object.add("blocks", json);
                return object;
            }
            return new com.google.gson.JsonPrimitive(typeId);
        }

        // the type id of a type pin, null for blocks with data
        @Nullable String typeId() {
            return typeId;
        }

        // The saved blocks without their ids (they are random), to tell whether two pins hold the same blocks.
        @Nullable JsonElement plainBlocks() {
            return json == null ? null : withoutIds(json);
        }

        // the same blocks under another name
        Pin renamed(String name) {
            return new Pin(typeId, json, name);
        }

        // A pin from its saved form (a type id, or {"name": ..., "blocks": [...]}), null when it is neither.
        static @Nullable Pin read(JsonElement element) {
            if (element.isJsonPrimitive()) {
                return new Pin(element.getAsString(), null, "");
            }
            if (element instanceof JsonObject object && object.get("blocks") instanceof JsonArray blocks) {
                String name = object.get("name") != null && object.get("name").isJsonPrimitive() ? object.get("name").getAsString() : "";
                return new Pin(null, blocks, name);
            }
            return null;
        }

        static Pin ofType(String typeId) {
            return new Pin(typeId, null, "");
        }

        static Pin ofData(JsonElement blocks, String name) {
            return new Pin(null, blocks, name);
        }
    }

    private PinnedBlocks() {}

    // Everything pinned that can be shown, in pinning order.
    public static List<Pin> pins() {
        load();
        List<Pin> shown = new ArrayList<>();
        List<BlockKind> kinds = new ArrayList<>();
        for (Pin pin : PINS) {
            if (!pin.valid()) {
                continue;
            }
            BlockKind kind = pin.kind();
            if (kind != null) {
                if (kinds.contains(kind)) {
                    continue;
                }
                kinds.add(kind);
            }
            shown.add(pin);
        }
        return shown;
    }

    // The pinned types that are registered, in pinning order.
    public static List<BlockKind> kinds() {
        List<BlockKind> kinds = new ArrayList<>();
        for (Pin pin : pins()) {
            if (pin.kind() != null) {
                kinds.add(pin.kind());
            }
        }
        return kinds;
    }

    public static boolean isPinned(BlockKind kind) {
        load();
        String id = idOf(kind);
        return id != null && PINS.stream().anyMatch(pin -> id.equals(pin.typeId));
    }

    // Pins the type, or unpins it when it already is. Returns true when it is pinned now.
    public static boolean toggle(BlockKind kind) {
        load();
        String id = idOf(kind);
        if (id == null) {
            return false;
        }
        boolean pinned = !PINS.removeIf(pin -> id.equals(pin.typeId));
        if (pinned) {
            PINS.add(new Pin(id, null, ""));
        }
        save();
        return pinned;
    }

    // Pins these blocks with their settings as one entry named name (copied now, so later edits on the canvas don't
    // change it). Returns false when exactly the same blocks are pinned already (nothing changes then).
    public static boolean pinData(List<Program> blocks, String name) {
        load();
        JsonElement json = encode(blocks);
        if (json == null || isDataPinned(blocks)) {
            return false;
        }
        PINS.add(new Pin(null, json, name));
        save();
        return true;
    }

    // whether exactly these blocks (ids aside, they are random) are pinned with their data already
    public static boolean isDataPinned(List<Program> blocks) {
        load();
        JsonElement json = encode(blocks);
        if (json == null) {
            return false;
        }
        JsonElement plain = withoutIds(json);
        for (Pin pin : PINS) {
            if (pin.json != null && withoutIds(pin.json).equals(plain)) {
                return true;
            }
        }
        return false;
    }

    public static void rename(Pin pin, String name) {
        load();
        pin.name = name;
        save();
    }

    static @Nullable JsonElement encode(List<Program> blocks) {
        return BLOCKS_CODEC.encodeStart(JsonOps.INSTANCE, blocks).resultOrPartial(NpcAssembler.LOGGER::warn).orElse(null);
    }

    public static void unpin(Pin pin) {
        load();
        PINS.remove(pin);
        save();
    }

    static JsonElement withoutIds(JsonElement json) {
        JsonElement copy = json.deepCopy();
        stripIds(copy);
        return copy;
    }

    private static void stripIds(JsonElement json) {
        if (json instanceof JsonObject object) {
            object.remove("id");
            for (String key : object.keySet()) {
                stripIds(object.get(key));
            }
        } else if (json instanceof JsonArray array) {
            for (JsonElement element : array) {
                stripIds(element);
            }
        }
    }

    static String idOf(BlockKind kind) {
        ResourceLocation id = kind.id();
        return id == null ? null : id.toString();
    }

    private static Path file() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("npc_assembler").resolve("pinned_blocks.json");
    }

    private static void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        Path path = file();
        if (!Files.isRegularFile(path)) {
            // nothing saved yet: Dialog starts pinned (unpinning it saves the file, so it stays unpinned)
            PINS.add(new Pin(NpcAssembler.id("dialog").toString(), null, ""));
            return;
        }
        try {
            JsonElement root = JsonParser.parseString(Files.readString(path));
            if (!(root instanceof JsonArray array)) {
                return;
            }
            for (JsonElement element : array) {
                Pin pin = Pin.read(element);
                if (pin != null) {
                    PINS.add(pin);
                }
            }
        } catch (IOException | RuntimeException e) {
            NpcAssembler.LOGGER.warn("Could not read the pinned blocks", e);
        }
    }

    private static void save() {
        JsonArray json = new JsonArray();
        for (Pin pin : PINS) {
            json.add(pin.write());
        }
        try {
            Path path = file();
            Files.createDirectories(path.getParent());
            Files.writeString(path, json.toString());
        } catch (IOException e) {
            NpcAssembler.LOGGER.warn("Could not save the pinned blocks", e);
        }
    }
}
