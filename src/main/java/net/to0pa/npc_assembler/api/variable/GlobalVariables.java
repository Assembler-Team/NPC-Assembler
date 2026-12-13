package net.to0pa.npc_assembler.api.variable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.to0pa.npc_assembler.NpcAssembler;

import java.util.Optional;

/**
 * The global variables of NPC programs (the "Set global variable" and "Get global variable" blocks): values shared by
 * every NPC, player and chat on the server, saved with the world.
 * <p>
 * They live in vanilla command storage, so nothing here is needed to use them: commands and datapacks reach them with
 * {@code /data get storage npc_assembler:globals <name>} (or {@code modify}, {@code execute if data ...}), and other mods
 * with {@code server.getCommandStorage().get(GlobalVariables.STORAGE)}. Each variable is one entry of that compound,
 * by its name. The blocks store a Number as a double tag, Logic as a byte (0 / 1), Text and Block (its id) as a string
 * and an Item as a compound ({@code id}, {@code count}, and its data). When a program reads one, a byte gives Logic,
 * any other number tag a Number, a string Text or Block and a compound an Item; a value of another type than the block
 * expects gives no value.
 * <p>
 * This class only wraps the storage for mods that depend on NPC Assembler. Call it on the server thread.
 */
public final class GlobalVariables {
    /**
     * The command storage holding the variables: {@code npc_assembler:globals}.
     */
    public static final ResourceLocation STORAGE = NpcAssembler.id("globals");

    private GlobalVariables() {}

    /**
     * All the variables, as a copy: changing it changes nothing.
     */
    public static CompoundTag all(MinecraftServer server) {
        return server.getCommandStorage().get(STORAGE).copy();
    }

    /**
     * The value of a variable, as stored (a copy), or empty when it is not set.
     */
    public static Optional<Tag> get(MinecraftServer server, String name) {
        Tag value = server.getCommandStorage().get(STORAGE).get(name);
        return value == null ? Optional.empty() : Optional.of(value.copy());
    }

    /**
     * Sets a variable (a copy of {@code value} is kept), or empties it when {@code value} is null.
     */
    public static void set(MinecraftServer server, String name, Tag value) {
        CompoundTag all = server.getCommandStorage().get(STORAGE);
        if (value == null) {
            all.remove(name);
        } else {
            all.put(name, value.copy());
        }
        server.getCommandStorage().set(STORAGE, all);
    }

    /**
     * Empties a variable.
     */
    public static void remove(MinecraftServer server, String name) {
        set(server, name, null);
    }
}
