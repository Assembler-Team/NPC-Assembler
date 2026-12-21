package net.to0pa.npc_assembler;

import net.minecraft.resources.ResourceLocation;
import net.to0pa.npc_assembler.impl.block.BlockKinds;
import net.to0pa.npc_assembler.impl.config.NpcConfig;
import net.to0pa.npc_assembler.impl.network.Packets;
import net.to0pa.npc_assembler.impl.npc.NpcHolder;
import net.to0pa.npc_assembler.impl.registry.NpcAssemblerContent;
import net.to0pa.npc_assembler.impl.server.NpcTemplates;
import net.to0pa.npc_assembler.impl.server.SoundPacks;
import net.to0pa.npc_assembler.impl.theme.Themes;
import org.jetbrains.annotations.ApiStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.MixinEnvironment;

//? if <1.21.9 {
import net.to0pa.npc_assembler.impl.backport.mannequin.Mannequins;
//?}

/**
 * Common entry point. Every loader entry class calls {@link #init()} once.
 */
@ApiStatus.Internal
public final class NpcAssembler {
    public static final String MOD_ID = "npc_assembler";
    public static final String MOD_NAME = "NPC Assembler";
    public static final String VERSION = /*$ mod_version*/"1.0.0";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_NAME);

    private NpcAssembler() {}

    public static void init() {
        NpcConfig.load(Platform.INSTANCE.configDir());
        BlockKinds.init(); // force the custom registries to be created and the built-in block types registered
        NpcAssemblerContent.init();
        //? if <1.21.9 {
        Mannequins.init(); // the backported mannequin entity. Vanilla's EntityType.MANNEQUIN on 1.21.9+
        //?}
        Packets.init();
        NpcHolder.init(); // create the entity attachment types before the registries freeze
        Platform.INSTANCE.registerServerDataReloadListener(NpcTemplates.class, NpcTemplates::reload);
        Platform.INSTANCE.registerServerDataReloadListener(SoundPacks.class, SoundPacks::reload);
        Platform.INSTANCE.registerServerDataReloadListener(Themes.class, Themes::reload);
        if (Platform.INSTANCE.isDevelopmentEnvironment()) {
            MixinEnvironment.getCurrentEnvironment().audit();
        }

        LOGGER.info("{} loaded", MOD_NAME);
    }

    @SuppressWarnings("removal")
    public static ResourceLocation id(String path) {
        //? if >=1.21 {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
        //?} else {
        /*return new ResourceLocation(MOD_ID, path);
         *///?}
    }
}
