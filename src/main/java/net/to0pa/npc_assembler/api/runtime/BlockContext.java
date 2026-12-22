package net.to0pa.npc_assembler.api.runtime;

import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import com.macuguita.assembler_core.api.text.RichText;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Everything a block needs while it runs on the server. One context exists per running dialog
 * (one player talking to one NPC).
 */
public interface BlockContext {
    /**
     * The player in the dialog.
     */
    ServerPlayer player();

    /**
     * The NPC, or null for a narrator or when tested from the editor without an entity.
     */
    @Nullable Entity npc();

    /**
     * The NPC, or the player when there is no NPC: where effects (sounds, particles, ...) come from.
     */
    default Entity source() {
        Entity npc = npc();
        return npc != null ? npc : player();
    }

    ServerLevel level();

    default MinecraftServer server() {
        return level().getServer();
    }

    /**
     * The program being run, as a detached read-only snapshot: changing it does not affect the running dialog.
     */
    NpcProgram program();

    /**
     * True when the program is tested from the editor.
     */
    boolean isTest();

    /**
     * True once the dialog has ended (for example a command ran /npc_assembler dialog end).
     */
    boolean isFinished();

    /**
     * Fills the variables of code typed in the editor (commands, NBT): {@code ${player}} is the player's name and
     * {@code ${self}} the NPC's UUID (the player's when tested without an NPC). {@code ${selfUuid}} is always the UUID
     * and {@code ${selfName}} always the NPC's name as typed in the editor. Values are not escaped.
     */
    String fill(String text);

    /**
     * Fills the {@code ${name}} variables of dialog text (see {@link RichText}): {@code ${player}} and the given
     * ones, plus {@code ${selfUuid}}. {@code ${self}} and {@code ${selfName}} are left for the client, which shows
     * the NPC's name in its own language. Values are escaped, so a name like {@code __bob__} shows as it is instead of underlined.
     */
    default String fillText(String text, Map<String, String> variables) {
        Map<String, String> all = new HashMap<>(variables);
        all.putIfAbsent("player", player().getName().getString());
        all.putIfAbsent("selfUuid", source().getStringUUID());
        return RichText.fill(text, all);
    }

    /**
     * {@link #fillText(String, Map)} with only {@code ${player}}.
     */
    default String fillText(String text) {
        return fillText(text, Map.of());
    }

    /**
     * Data kept for the rest of this dialog, made by {@code create} the first time a key is used.
     * Use a key with your mod id, like {@code "mymod:counter"}.
     */
    <T> T data(String key, Supplier<T> create);

    /**
     * What this NPC remembers about this player.
     */
    NpcMemory playerMemory();

    /**
     * What this NPC remembers for everyone.
     */
    NpcMemory sharedMemory();

    /**
     * Runs {@code action} once when the dialog ends, however it ends.
     */
    void onEnd(Runnable action);
}
