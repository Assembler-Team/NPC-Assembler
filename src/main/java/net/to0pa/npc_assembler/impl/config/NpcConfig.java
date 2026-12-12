package net.to0pa.npc_assembler.impl.config;

import folk.sisby.kaleido.api.WrappedConfig;
import folk.sisby.kaleido.lib.quiltconfig.api.annotations.Comment;
import folk.sisby.kaleido.lib.quiltconfig.api.annotations.IntegerRange;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.impl.vm.Limits;
import org.jetbrains.annotations.ApiStatus;

import java.nio.file.Path;

/**
 * {@code config/npc_assembler.toml}. Holds the defaults until {@link #load} read the file.
 */
@ApiStatus.Internal
public final class NpcConfig extends WrappedConfig {
    private static NpcConfig instance = new NpcConfig();

    @Comment("The permission level needed to save, test or copy a program that runs commands.")
    @IntegerRange(min = 0, max = 4)
    public int commandPermissionLevel = 4;

    @Comment("Limits for running NPC programs. They protect the server from runaway or hostile programs.")
    public Vm vm = new Vm();

    public static final class Vm implements Section {
        @Comment("Instructions a program may run without waiting for the player or for time to pass.")
        @IntegerRange(min = 1, max = Integer.MAX_VALUE)
        public int fuel = Limits.DEFAULT.fuel();

        @Comment("Instructions all running programs together may run in one server tick. The rest waits for the next.")
        @IntegerRange(min = 1, max = Integer.MAX_VALUE)
        public int fuelPerTick = 200_000;

        @Comment("Nested function calls.")
        @IntegerRange(min = 1, max = 1024)
        public int maxCallDepth = Limits.DEFAULT.maxDepth();

        @Comment("Characters in a text.")
        @IntegerRange(min = 1, max = 32_767)
        public int maxTextLength = Limits.DEFAULT.maxStringLength();

        @Comment("Elements in a list, counting those of lists inside it.")
        @IntegerRange(min = 1, max = 4096)
        public int maxListSize = Limits.DEFAULT.maxListSize();

        @Comment("Instructions in one function.")
        @IntegerRange(min = 1, max = 1 << 22)
        public int maxCodeSize = Limits.DEFAULT.maxCodeSize();

        @Comment("Constants in one program.")
        @IntegerRange(min = 1, max = 65_536)
        public int maxConstants = Limits.DEFAULT.maxConstants();

        @Comment("Functions in one program.")
        @IntegerRange(min = 1, max = 65_536)
        public int maxFunctions = Limits.DEFAULT.maxFunctions();

        @Comment("Variables of one program.")
        @IntegerRange(min = 1, max = 65_536)
        public int maxVariables = Limits.DEFAULT.maxVariables();

        @Comment("Size of one saved program in bytes.")
        @IntegerRange(min = 1, max = 1 << 26)
        public int maxProgramBytes = Limits.DEFAULT.maxModuleBytes();
    }

    public static void load(Path configDir) {
        instance = createToml(configDir, "", NpcAssembler.MOD_ID, NpcConfig.class);
    }

    public static NpcConfig get() {
        return instance;
    }

    public Limits vmLimits() {
        return Limits.builder()
                .fuel(vm.fuel)
                .maxDepth(vm.maxCallDepth)
                .maxStringLength(vm.maxTextLength)
                .maxListSize(vm.maxListSize)
                .maxCodeSize(vm.maxCodeSize)
                .maxConstants(vm.maxConstants)
                .maxFunctions(vm.maxFunctions)
                .maxVariables(vm.maxVariables)
                .maxModuleBytes(vm.maxProgramBytes)
                .build();
    }
}
