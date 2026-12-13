package net.to0pa.npc_assembler.client.impl.editor;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.api.block.BlockKind;
import org.jetbrains.annotations.ApiStatus;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

// The block types pinned from the editor's right-click menu, in pinning order. They are shown in the palette's
// "Pinned" category (only while at least one is pinned), shared by every NPC and kept between games in
// npc_assembler/pinned_blocks.json (by block id, so a pin of a block from a removed addon is just skipped).
@ApiStatus.Internal
public final class PinnedBlocks {
    private static final Codec<List<String>> CODEC = Codec.STRING.listOf();
    private static final List<String> IDS = new ArrayList<>();
    private static boolean loaded;

    private PinnedBlocks() {}

    // The pinned types that are registered, in pinning order.
    public static List<BlockKind> kinds() {
        load();
        List<BlockKind> kinds = new ArrayList<>();
        for (String id : IDS) {
            BlockKind kind = BlockKind.byKey(id);
            if (kind != null && !kinds.contains(kind)) {
                kinds.add(kind);
            }
        }
        return kinds;
    }

    public static boolean isPinned(BlockKind kind) {
        load();
        String id = idOf(kind);
        return id != null && IDS.contains(id);
    }

    // Pins the type, or unpins it when it already is. Returns true when it is pinned now.
    public static boolean toggle(BlockKind kind) {
        load();
        String id = idOf(kind);
        if (id == null) {
            return false;
        }
        boolean pinned = !IDS.remove(id);
        if (pinned) {
            IDS.add(id);
        }
        save();
        return pinned;
    }

    private static String idOf(BlockKind kind) {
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
            return;
        }
        try {
            CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(path)))
                    .resultOrPartial(NpcAssembler.LOGGER::warn)
                    .ifPresent(IDS::addAll);
        } catch (IOException | RuntimeException e) {
            NpcAssembler.LOGGER.warn("Could not read the pinned blocks", e);
        }
    }

    private static void save() {
        CODEC.encodeStart(JsonOps.INSTANCE, IDS)
                .resultOrPartial(NpcAssembler.LOGGER::warn)
                .ifPresent(json -> {
                    try {
                        Path path = file();
                        Files.createDirectories(path.getParent());
                        Files.writeString(path, json.toString());
                    } catch (IOException e) {
                        NpcAssembler.LOGGER.warn("Could not save the pinned blocks", e);
                    }
                });
    }
}
