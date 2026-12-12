package net.to0pa.npc_assembler.impl.server;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MemoryStoreTest {
    @Test
    void everyKindOfValueIsSaved() {
        UUID player = UUID.randomUUID();
        MemoryStore store = new MemoryStore();
        store.player(player, () -> {}).set("wins", 3);
        store.player(player, () -> {}).set("name", "Alex");
        store.shared(() -> {}).set("open", false);

        Tag saved = MemoryStore.CODEC.encodeStart(NbtOps.INSTANCE, store).result().orElseThrow();
        MemoryStore loaded = MemoryStore.CODEC.parse(NbtOps.INSTANCE, saved).result().orElseThrow();

        assertEquals(3.0, loaded.player(player, () -> {}).number("wins"));
        assertEquals("Alex", loaded.player(player, () -> {}).text("name"));
        assertEquals(false, loaded.shared(() -> {}).flag("open"));
        assertNull(loaded.player(UUID.randomUUID(), () -> {}).number("wins"));
        // and it can still be written to
        loaded.player(player, () -> {}).add("wins", 1);
        assertTrue(loaded.player(player, () -> {}).number("wins") == 4.0);
    }
}
