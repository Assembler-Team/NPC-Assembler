package net.to0pa.npc_assembler.impl.fabric;

//? if fabric {
import dev.kikugie.fletching_table.fabric.Entrypoint;
import net.fabricmc.fabric.api.datagen.v1.DataGeneratorEntrypoint;
import net.fabricmc.fabric.api.datagen.v1.FabricDataGenerator;
import org.jetbrains.annotations.ApiStatus;

/**
 * Generates the JSON files that differ between Minecraft versions. The other loaders use the files generated here too.
 */
@ApiStatus.Internal
@Entrypoint("fabric-datagen")
public final class NpcAssemblerDataGenerator implements DataGeneratorEntrypoint {
    @Override
    public void onInitializeDataGenerator(FabricDataGenerator generator) {
        generator.createPack().addProvider((FabricDataGenerator.Pack.Factory<WandModelProvider>) WandModelProvider::new);
    }
}
//?}
