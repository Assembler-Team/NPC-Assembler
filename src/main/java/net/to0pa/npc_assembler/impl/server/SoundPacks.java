package net.to0pa.npc_assembler.impl.server;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.impl.block.NpcInfo;
import org.jetbrains.annotations.ApiStatus;

import java.io.Reader;
import java.util.*;

//? if >=1.20.5 {
import net.minecraft.network.chat.ComponentSerialization;
//?} else {
/*import net.minecraft.network.chat.Component.Serializer;
import net.minecraft.network.chat.MutableComponent;
import com.mojang.serialization.DataResult;
*///?}

@ApiStatus.Internal
public final class SoundPacks {
    public static final String FOLDER = "npc_assembler/sound_packs";
    public static final String CLASSIC = "npc_assembler:classic";
    public static final String CUSTOM = "custom";

    public record SoundPack(ResourceLocation id, Component name, Item icon, Optional<ResourceLocation> sound,
                            float volume, float pitch, float pitchRange, int every, int order) {
        //? if >=1.20.5 {
        private static final Codec<Component> NAME_CODEC = ComponentSerialization.CODEC;
        //?} else {
        /*private static final Codec<Component> NAME_CODEC = Codec.STRING.comapFlatMap(
                json -> {
                    MutableComponent component = Serializer.fromJson(json);
                    return component != null ? DataResult.success(component) : DataResult.error(() -> "Invalid component: " + json);
                },
                Serializer::toJson);
        *///?}
        // an item, not a full stack: the icon is just a picture in the picker, and stacks can't be made while data loads since 26.1
        private static final Codec<Item> ICON_CODEC = ResourceLocation.CODEC.xmap(
                id -> BuiltInRegistries.ITEM.containsKey(id) ? BuiltInRegistries.ITEM.get(id) : Items.NOTE_BLOCK,
                BuiltInRegistries.ITEM::getKey);
        public static final Codec<SoundPack> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                ResourceLocation.CODEC.fieldOf("id").forGetter(SoundPack::id),
                NAME_CODEC.fieldOf("name").forGetter(SoundPack::name),
                ICON_CODEC.fieldOf("icon").forGetter(SoundPack::icon),
                ResourceLocation.CODEC.optionalFieldOf("sound").forGetter(SoundPack::sound),
                Codec.FLOAT.fieldOf("volume").forGetter(SoundPack::volume),
                Codec.FLOAT.fieldOf("pitch").forGetter(SoundPack::pitch),
                Codec.FLOAT.fieldOf("pitch_range").forGetter(SoundPack::pitchRange),
                Codec.INT.fieldOf("every").forGetter(SoundPack::every),
                Codec.INT.fieldOf("order").forGetter(SoundPack::order)
        ).apply(instance, SoundPack::new));
    }

    private static final SoundPack FALLBACK = new SoundPack(ResourceLocation.tryParse(CLASSIC),
            Component.translatable("npc_assembler.sound_pack.classic"), Items.NOTE_BLOCK,
            Optional.ofNullable(ResourceLocation.tryParse("npc_assembler:dialog.type")), 0.6F, 1.0F, 0.2F, 2, 0);

    private static volatile Map<ResourceLocation, SoundPack> packs = Map.of();

    private SoundPacks() {}

    public static List<SoundPack> all() {
        List<SoundPack> list = new ArrayList<>(packs.values());
        list.sort((value, element) -> value.order() != element.order() ? Integer.compare(value.order(), element.order()) : value.id().toString().compareTo(element.id().toString()));
        return list;
    }

    public static SoundPack of(NpcInfo info) {
        return CUSTOM.equals(info.soundPack) ? custom(info) : get(info.soundPack);
    }

    public static SoundPack custom(NpcInfo info) {
        String sound = info.customSound.trim().toLowerCase(Locale.ROOT);
        return new SoundPack(ResourceLocation.tryParse("npc_assembler:" + CUSTOM), Component.translatable("npc_assembler.sound_pack.custom"),
                Items.WRITABLE_BOOK, sound.isEmpty() ? Optional.empty() : Optional.ofNullable(ResourceLocation.tryParse(sound)),
                info.customVolume, info.customPitch, info.customPitchRange, Math.max(1, info.customEvery), Integer.MAX_VALUE);
    }

    public static SoundPack get(String id) {
        ResourceLocation key = id == null || id.isEmpty() ? null : ResourceLocation.tryParse(id);
        if (key == null) {
            return FALLBACK;
        }
        return packs.getOrDefault(key, FALLBACK);
    }

    // Called by the server data reload listener.
    public static void reload(ResourceManager resourceManager) {
        Map<ResourceLocation, SoundPack> loaded = new TreeMap<>();
        for (Map.Entry<ResourceLocation, Resource> entry : resourceManager.listResources(FOLDER, path -> path.getPath().endsWith(".json")).entrySet()) {
            ResourceLocation file = entry.getKey();
            String name = file.getPath().substring(FOLDER.length() + 1, file.getPath().length() - ".json".length());
            read(ResourceLocation.tryParse(file.getNamespace() + ":" + name), entry.getValue()).ifPresent(pack -> loaded.put(pack.id(), pack));
        }
        packs = Map.copyOf(loaded);
    }

    // Called on the client with the pack list synced¡.
    public static void reload(List<SoundPack> synced) {
        Map<ResourceLocation, SoundPack> loaded = new TreeMap<>();
        for (SoundPack pack : synced) {
            loaded.put(pack.id(), pack);
        }
        packs = Map.copyOf(loaded);
    }

    private record SoundPackFile(Optional<String> name, Optional<String> icon, Optional<String> sound,
                                 float volume, float pitch, float pitchRange, int every, int order) {
        private static final Codec<SoundPackFile> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.optionalFieldOf("name").forGetter(SoundPackFile::name),
                Codec.STRING.optionalFieldOf("icon").forGetter(SoundPackFile::icon),
                Codec.STRING.optionalFieldOf("sound").forGetter(SoundPackFile::sound),
                clampedFloat(0.0F, 1.0F).optionalFieldOf("volume", 0.6F).forGetter(SoundPackFile::volume),
                clampedFloat(0.5F, 2.0F).optionalFieldOf("pitch", 1.0F).forGetter(SoundPackFile::pitch),
                clampedFloat(0.0F, 1.5F).optionalFieldOf("pitch_range", 0.2F).forGetter(SoundPackFile::pitchRange),
                clampedInt(1, 20).optionalFieldOf("every", 2).forGetter(SoundPackFile::every),
                Codec.INT.optionalFieldOf("order", 100).forGetter(SoundPackFile::order)
        ).apply(instance, SoundPackFile::new));

        private SoundPack toPack(ResourceLocation id) {
            String name = this.name.orElse(id.getPath());
            Item icon = Items.NOTE_BLOCK;
            ResourceLocation iconId = this.icon.map(ResourceLocation::tryParse).orElse(null);
            if (iconId != null && BuiltInRegistries.ITEM.containsKey(iconId)) {
                icon = BuiltInRegistries.ITEM.get(iconId);
            }
            String sound = this.sound.map(String::trim).orElse("");
            return new SoundPack(id, Component.translatable(name), icon,
                    sound.isEmpty() ? Optional.empty() : Optional.ofNullable(ResourceLocation.tryParse(sound)),
                    volume, pitch, pitchRange, every, order);
        }
    }

    private static Codec<Float> clampedFloat(float min, float max) {
        return Codec.FLOAT.xmap(value -> Mth.clamp(value, min, max), value -> value);
    }

    private static Codec<Integer> clampedInt(int min, int max) {
        return Codec.INT.xmap(value -> Mth.clamp(value, min, max), value -> value);
    }

    private static Optional<SoundPack> read(ResourceLocation id, Resource resource) {
        try (Reader reader = resource.openAsReader()) {
            JsonElement json = JsonParser.parseReader(reader);
            return SoundPackFile.CODEC.parse(JsonOps.INSTANCE, json)
                    .resultOrPartial(error -> NpcAssembler.LOGGER.warn("Could not read the sound pack {}: {}", id, error))
                    .map(file -> file.toPack(id));
        } catch (Exception e) {
            NpcAssembler.LOGGER.warn("Could not read the sound pack {}", id, e);
            return Optional.empty();
        }
    }
}
