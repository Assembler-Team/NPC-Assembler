package net.to0pa.npc_assembler.impl.config;

import com.macuguita.assembler_core.api.config.AssemblerConfigs;
import com.macuguita.assembler_core.api.config.ConfigComment;
import com.macuguita.assembler_core.api.config.ConfigRange;
import net.to0pa.npc_assembler.NpcAssembler;
import com.macuguita.npcasm.Limits;
import org.jetbrains.annotations.ApiStatus;

import java.nio.file.Path;

/**
 * {@code config/npc_assembler.toml}. Holds the defaults until {@link #load} read the file.
 */
@ApiStatus.Internal
public final class NpcConfig {
    private static NpcConfig instance = new NpcConfig();

    @ConfigComment("The permission level needed to save, test or copy a program that runs commands.")
    @ConfigRange(min = 0, max = 4)
    public int commandPermissionLevel = 4;

    @ConfigComment("Limits for running NPC programs. They protect the server from runaway or hostile programs.")
    public Vm vm = new Vm();

    public static final class Vm {
        @ConfigComment("Instructions a program may run without waiting for the player or for time to pass.")
        @ConfigRange(min = 1, max = Integer.MAX_VALUE)
        public int fuel = Limits.DEFAULT.fuel();

        @ConfigComment("Instructions all running programs together may run in one server tick. The rest waits for the next.")
        @ConfigRange(min = 1, max = Integer.MAX_VALUE)
        public int fuelPerTick = 200_000;

        @ConfigComment("Nested function calls.")
        @ConfigRange(min = 1, max = 1024)
        public int maxCallDepth = Limits.DEFAULT.maxDepth();

        @ConfigComment("Characters in a text.")
        @ConfigRange(min = 1, max = 32_767)
        public int maxTextLength = Limits.DEFAULT.maxStringLength();

        @ConfigComment("Elements in a list, counting those of lists inside it.")
        @ConfigRange(min = 1, max = 4096)
        public int maxListSize = Limits.DEFAULT.maxListSize();

        @ConfigComment("Instructions in one function.")
        @ConfigRange(min = 1, max = 1 << 22)
        public int maxCodeSize = Limits.DEFAULT.maxCodeSize();

        @ConfigComment("Constants in one program.")
        @ConfigRange(min = 1, max = 65_536)
        public int maxConstants = Limits.DEFAULT.maxConstants();

        @ConfigComment("Functions in one program.")
        @ConfigRange(min = 1, max = 65_536)
        public int maxFunctions = Limits.DEFAULT.maxFunctions();

        @ConfigComment("Variables of one program.")
        @ConfigRange(min = 1, max = 65_536)
        public int maxVariables = Limits.DEFAULT.maxVariables();

        @ConfigComment("Size of one saved program in bytes.")
        @ConfigRange(min = 1, max = 1 << 26)
        public int maxProgramBytes = Limits.DEFAULT.maxModuleBytes();
    }

    public static void load(Path configDir) {
        instance = AssemblerConfigs.register(configDir, NpcAssembler.MOD_ID, NpcConfig::new).get();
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
