package net.to0pa.npc_assembler.impl.server;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import org.jetbrains.annotations.ApiStatus;

import java.io.Reader;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

// Program templates from data pack files, read on reload. Loading one replaces only the blocks.
@ApiStatus.Internal
public final class NpcTemplates {
    public static final String FOLDER = "npc_assembler/templates";

    private static volatile Map<ResourceLocation, TemplateEntry> templates = Map.of();

    private NpcTemplates() {}

    public record TemplateEntry(ResourceLocation id, String name, NpcProgram program) {
        public static final Codec<TemplateEntry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                ResourceLocation.CODEC.fieldOf("id").forGetter(TemplateEntry::id),
                Codec.STRING.fieldOf("name").forGetter(TemplateEntry::name),
                NpcProgram.CODEC.fieldOf("program").forGetter(TemplateEntry::program)
        ).apply(instance, TemplateEntry::new));
    }

    public static List<TemplateEntry> list() {
        return List.copyOf(templates.values());
    }

    // Called by the server reload listener. The only place the template map changes.
    public static void reload(ResourceManager resourceManager) {
        Map<ResourceLocation, Resource> found = new TreeMap<>(
                resourceManager.listResources(FOLDER, path -> path.getPath().endsWith(".json")));
        Map<ResourceLocation, TemplateEntry> loaded = new TreeMap<>();
        for (Map.Entry<ResourceLocation, Resource> entry : found.entrySet()) {
            ResourceLocation file = entry.getKey();
            try (Reader reader = entry.getValue().openAsReader()) {
                // the file is JSON only as the on-disk transport. Everything is read with codecs
                JsonElement json = JsonParser.parseReader(reader);
                NpcProgram program = NpcProgram.CODEC.parse(JsonOps.INSTANCE, json)
                        .resultOrPartial(NpcAssembler.LOGGER::warn).orElseThrow();
                String name = Codec.STRING.optionalFieldOf("name").codec().parse(JsonOps.INSTANCE, json)
                        .result().orElse(Optional.empty()).orElse(fallbackName(file));
                loaded.put(file, new TemplateEntry(file, name, program));
            } catch (Exception e) {
                NpcAssembler.LOGGER.warn("Could not read the NPC template {}", file, e);
            }
        }
        templates = Map.copyOf(loaded);
    }

    private static String fallbackName(ResourceLocation file) {
        String path = file.getPath();
        return path.substring(path.lastIndexOf('/') + 1, path.length() - ".json".length());
    }
}
