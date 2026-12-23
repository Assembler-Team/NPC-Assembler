package net.to0pa.npc_assembler.impl.fabric;

//? if fabric {
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.impl.item.WandMode;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * The NPC Tool's models: one per mode, and what picks between them by the mode's custom model data. That is an item model
 * definition since 1.21.4, and overrides in the tool's own model before.
 */
@ApiStatus.Internal
final class WandModelProvider implements DataProvider {
    private static final String WAND = "npc_wand";

    private final PackOutput.PathProvider models;
    //? if >=1.21.4 {
    /*private final PackOutput.PathProvider definitions;
    *///?}

    WandModelProvider(PackOutput output) {
        models = output.createPathProvider(PackOutput.Target.RESOURCE_PACK, "models/item");
        //? if >=1.21.4 {
        /*definitions = output.createPathProvider(PackOutput.Target.RESOURCE_PACK, "items");
        *///?}
    }

    @Override
    public CompletableFuture<?> run(CachedOutput cache) {
        List<CompletableFuture<?>> files = new ArrayList<>();
        for (WandMode mode : WandMode.values()) {
            files.add(DataProvider.saveStable(cache, model(mode), models.json(NpcAssembler.id(modelName(mode)))));
        }
        //? if >=1.21.4 {
        /*files.add(DataProvider.saveStable(cache, definition(), definitions.json(NpcAssembler.id(WAND))));
        *///?} else {
        files.add(DataProvider.saveStable(cache, modelWithOverrides(), models.json(NpcAssembler.id(WAND))));
        //?}
        return CompletableFuture.allOf(files.toArray(CompletableFuture[]::new));
    }

    @Override
    public String getName() {
        return "NPC Tool models";
    }

    private static String modelName(WandMode mode) {
        return switch (mode) {
            case EDIT -> "edit_npc";
            case SUMMON -> "summon_mannequin";
            case MOVE -> "move_npc";
            case COPY -> "copy_npc";
            case COPY_PROGRAM -> "copy_program";
            case REMOVE -> "remove_entity";
            case NARRATORS -> "narrators";
        };
    }

    private static String modelId(WandMode mode) {
        return NpcAssembler.id("item/" + modelName(mode)).toString();
    }

    private static JsonObject model(WandMode mode) {
        JsonObject textures = new JsonObject();
        textures.addProperty("layer0", modelId(mode)); // the texture has the model's name
        JsonObject model = new JsonObject();
        model.addProperty("parent", mode == WandMode.EDIT ? "minecraft:item/handheld" : "minecraft:item/generated");
        model.add("textures", textures);
        return model;
    }

    //? if >=1.21.4 {
    /*private static JsonObject definition() {
        JsonArray entries = new JsonArray();
        for (WandMode mode : WandMode.values()) {
            if (mode == WandMode.EDIT) {
                continue; // has no custom model data, so it is the fallback
            }
            JsonObject entry = new JsonObject();
            entry.addProperty("threshold", mode.modelData());
            entry.add("model", modelReference(mode));
            entries.add(entry);
        }
        JsonObject dispatch = new JsonObject();
        dispatch.addProperty("type", "minecraft:range_dispatch");
        dispatch.addProperty("property", "minecraft:custom_model_data");
        dispatch.add("entries", entries);
        dispatch.add("fallback", modelReference(WandMode.EDIT));
        JsonObject definition = new JsonObject();
        definition.add("model", dispatch);
        return definition;
    }

    private static JsonObject modelReference(WandMode mode) {
        JsonObject reference = new JsonObject();
        reference.addProperty("type", "minecraft:model");
        reference.addProperty("model", modelId(mode));
        return reference;
    }
    *///?} else {
    private static JsonObject modelWithOverrides() {
        JsonArray overrides = new JsonArray();
        for (WandMode mode : WandMode.values()) {
            if (mode == WandMode.EDIT) {
                continue; // has no custom model data, so it is the model itself
            }
            JsonObject predicate = new JsonObject();
            predicate.addProperty("custom_model_data", mode.modelData());
            JsonObject override = new JsonObject();
            override.add("predicate", predicate);
            override.addProperty("model", modelId(mode));
            overrides.add(override);
        }
        JsonObject model = model(WandMode.EDIT);
        model.add("overrides", overrides);
        return model;
    }
    //?}
}
//?}
