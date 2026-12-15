package net.to0pa.npc_assembler.api.bytecode;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.to0pa.npc_assembler.impl.server.ModuleAccess;
import com.macuguita.npcasm.BytecodeModule;
import com.macuguita.npcasm.ModuleException;
import com.macuguita.npcasm.host.HostDescription;

import java.util.Optional;

/**
 * NPC programs as bytecode, for other ways of writing them than the block editor, like a text language. A module
 * needs the entry point {@link BytecodeModule#INTERACT} and may only import what {@link #hostApi} lists. Keep the
 * source in a custom section, like {@code source.mylang}: it is saved and copied with the NPC. Call these on the
 * server thread.
 *
 * <p>The editor cannot show such a program: it opens empty, keeps the code when only settings are saved, and
 * replaces it when blocks are added.
 */
public final class NpcModules {
    private NpcModules() {}

    /**
     * Reads the text form of a module (see {@code docs/BYTECODE.md}), the simplest way to make one.
     *
     * @throws ModuleException when the text is not a module
     */
    public static BytecodeModule assemble(String text) {
        return ModuleAccess.assemble(text);
    }

    /**
     * Makes the entity an NPC running the module, or gives an NPC this program in place of its own. It keeps the
     * NPC's settings. This does not check who asked: for a player, check {@link #mayInstall} first.
     *
     * @throws IllegalArgumentException when the entity cannot be an NPC, or the module is too big
     * @throws ModuleException when the module cannot run here
     */
    public static void install(Entity npc, BytecodeModule module) {
        ModuleAccess.install(npc, module);
    }

    /**
     * Whether the player may put this program on an NPC, by the same rules as in the editor. They are told when a
     * program that runs commands needs a higher permission level.
     *
     * @throws ModuleException when the module cannot run here
     */
    public static boolean mayInstall(ServerPlayer player, BytecodeModule module) {
        return ModuleAccess.mayInstall(player, module);
    }

    /**
     * The module of an NPC, or nothing when the entity is not one.
     */
    public static Optional<BytecodeModule> of(Entity npc) {
        return ModuleAccess.of(npc);
    }

    /**
     * Everything a module can use on this server: the functions with their parameters, result types and
     * effects, the globals and the host constant types. Ask once mods are loaded, so addon functions are in it.
     */
    public static HostDescription hostApi() {
        return ModuleAccess.hostApi();
    }
}
