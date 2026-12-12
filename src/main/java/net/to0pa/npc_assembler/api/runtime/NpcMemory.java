package net.to0pa.npc_assembler.api.runtime;

import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

/**
 * Values an NPC remembers between dialogs, saved with it: one memory per player and one shared by all of them (see
 * {@link BlockContext#playerMemory()} and {@link BlockContext#sharedMemory()}). Programs reach the same values with
 * {@code memory.get} and friends. A key holds a number, a text or true/false. Testing from the editor uses an empty
 * memory that is thrown away.
 *
 * <p>Writing throws a {@link RuntimeException} when the key or text is too long, or the memory holds too many keys.
 * Use keys with your mod id, like {@code "mymod:visits"}.
 */
@ApiStatus.NonExtendable
public interface NpcMemory {
    /**
     * The number at the key, or null when there is no number there.
     */
    @Nullable Double number(String key);

    @Nullable String text(String key);

    @Nullable Boolean flag(String key);

    void set(String key, double number);

    void set(String key, String text);

    void set(String key, boolean flag);

    /**
     * Adds to the number at the key, which counts as 0 when nothing is there, and gives the new number.
     *
     * @throws RuntimeException also when the key holds a text or true/false
     */
    double add(String key, double amount);

    void forget(String key);
}
