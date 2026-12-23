package net.to0pa.npc_assembler.impl.registry;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.Platform;
import net.to0pa.npc_assembler.impl.item.NpcWandItem;
import org.jetbrains.annotations.ApiStatus;

import java.util.function.Supplier;

//? if >=1.21.2 {
/*import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
*///?}

@ApiStatus.Internal
public final class NpcAssemblerContent {
    public static Supplier<NpcWandItem> NPC_WAND;
    public static Supplier<CreativeModeTab> TAB;

    public static Supplier<SoundEvent> SOUND_OPEN;
    public static Supplier<SoundEvent> SOUND_TYPE;
    public static Supplier<SoundEvent> SOUND_SELECT;
    public static Supplier<SoundEvent> SOUND_CONFIRM;
    public static Supplier<SoundEvent> SOUND_SNAP;

    private NpcAssemblerContent() {}

    public static void init() {
        NPC_WAND = Platform.INSTANCE.register(BuiltInRegistries.ITEM, "npc_wand",
                () -> new NpcWandItem(itemProperties("npc_wand").stacksTo(1).rarity(Rarity.EPIC)));

        SOUND_OPEN = sound("dialog.open");
        SOUND_TYPE = sound("dialog.type");
        SOUND_SELECT = sound("dialog.select");
        SOUND_CONFIRM = sound("dialog.confirm");
        SOUND_SNAP = sound("editor.snap");

        TAB = Platform.INSTANCE.register(BuiltInRegistries.CREATIVE_MODE_TAB, "main", () -> Platform.INSTANCE.creativeTabBuilder()
                .title(Component.translatable("itemGroup.npc_assembler"))
                .icon(() -> new ItemStack(NPC_WAND.get()))
                .displayItems((params, output) -> output.accept(NPC_WAND.get()))
                .build());
    }

    // Items know their own id since 1.21.2
    private static Item.Properties itemProperties(String name) {
        //? if >=1.21.2 {
        /*return new Item.Properties().setId(ResourceKey.create(Registries.ITEM, NpcAssembler.id(name)));
        *///?} else {
        return new Item.Properties();
        //?}
    }

    private static Supplier<SoundEvent> sound(String name) {
        return Platform.INSTANCE.register(BuiltInRegistries.SOUND_EVENT, name,
                () -> SoundEvent.createVariableRangeEvent(NpcAssembler.id(name)));
    }

}
