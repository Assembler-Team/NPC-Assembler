package net.to0pa.npc_assembler.impl.config;

import net.to0pa.npc_assembler.vm.Limits;
import org.jetbrains.annotations.ApiStatus;

import java.util.Objects;

/**
 * Every setting a server owner should be able to change. There is no config file yet: a config library plugs in by
 * implementing {@link Source} and calling {@link #use} once. Callers ask here each time and do not keep the value,
 * so that a reload takes effect.
 */
@ApiStatus.Internal
public final class NpcConfig {
    /**
     * Where the settings come from. Override what is configurable; the rest keeps its default.
     */
    public interface Source {
        default Limits vmLimits() {
            return Limits.DEFAULT;
        }

        /**
         * The permission level needed to edit a program that runs commands. Not enforced yet.
         */
        default int commandPermissionLevel() {
            return 4;
        }
    }

    private static final Source DEFAULTS = new Source() {};

    private static volatile Source source = DEFAULTS;

    private NpcConfig() {}

    public static void use(Source newSource) {
        source = Objects.requireNonNull(newSource);
    }

    public static Limits vmLimits() {
        return source.vmLimits();
    }

    public static int commandPermissionLevel() {
        return source.commandPermissionLevel();
    }
}
