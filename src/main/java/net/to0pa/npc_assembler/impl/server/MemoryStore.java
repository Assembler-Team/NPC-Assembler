package net.to0pa.npc_assembler.impl.server;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.to0pa.npc_assembler.api.runtime.NpcMemory;
import net.to0pa.npc_assembler.impl.vm.VmFault;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;

// Everything one NPC remembers, as it is saved on the entity.
@ApiStatus.Internal
public final class MemoryStore {
    // they keep programs from bloating the world save
    static final int MAX_KEYS = 256;
    static final int MAX_KEY_LENGTH = 128;
    static final int MAX_TEXT_LENGTH = 1024;

    // exactly one of the three is there
    private record Value(Optional<Double> number, Optional<String> text, Optional<Boolean> flag) {
        static final Codec<Value> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.optionalFieldOf("number").forGetter(Value::number),
                Codec.STRING.optionalFieldOf("text").forGetter(Value::text),
                Codec.BOOL.optionalFieldOf("flag").forGetter(Value::flag)
        ).apply(instance, Value::new));
    }

    private static final Codec<UUID> UUID_CODEC = Codec.STRING.comapFlatMap(
            text -> {
                try {
                    return DataResult.success(UUID.fromString(text));
                } catch (IllegalArgumentException e) {
                    return DataResult.error(() -> "Not a UUID: " + text);
                }
            },
            UUID::toString);

    private static final Codec<Map<String, Value>> VALUES = Codec.unboundedMap(Codec.STRING, Value.CODEC);

    public static final Codec<MemoryStore> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            VALUES.fieldOf("shared").forGetter(store -> store.shared),
            Codec.unboundedMap(UUID_CODEC, VALUES).fieldOf("players").forGetter(store -> store.players)
    ).apply(instance, MemoryStore::new));

    private final Map<String, Value> shared;
    private final Map<UUID, Map<String, Value>> players;

    public MemoryStore() {
        this(Map.of(), Map.of());
    }

    private MemoryStore(Map<String, Value> shared, Map<UUID, Map<String, Value>> players) {
        // the codec decodes to immutable maps, but the values are changed in place
        this.shared = new HashMap<>(shared);
        this.players = new HashMap<>();
        players.forEach((player, values) -> this.players.put(player, new HashMap<>(values)));
    }

    /**
     * @param changed run after every write, to save the store
     */
    public NpcMemory shared(Runnable changed) {
        return new Scope(() -> shared, () -> shared, changed);
    }

    public NpcMemory player(UUID player, Runnable changed) {
        return new Scope(() -> players.getOrDefault(player, Map.of()),
                () -> players.computeIfAbsent(player, added -> new HashMap<>()), changed);
    }

    // reading a player's memory must not add one for them
    private record Scope(Supplier<Map<String, Value>> read, Supplier<Map<String, Value>> write,
                         Runnable changed) implements NpcMemory {
        private <T> @Nullable T find(String key, Function<Value, Optional<T>> part) {
            Value value = read.get().get(key);
            return value == null ? null : part.apply(value).orElse(null);
        }

        @Override
        public @Nullable Double number(String key) {
            return find(key, Value::number);
        }

        @Override
        public @Nullable String text(String key) {
            return find(key, Value::text);
        }

        @Override
        public @Nullable Boolean flag(String key) {
            return find(key, Value::flag);
        }

        @Override
        public void set(String key, double number) {
            put(key, new Value(Optional.of(number), Optional.empty(), Optional.empty()));
        }

        @Override
        public void set(String key, String text) {
            if (text.length() > MAX_TEXT_LENGTH) {
                throw new VmFault("a remembered text can be at most " + MAX_TEXT_LENGTH + " characters");
            }
            put(key, new Value(Optional.empty(), Optional.of(text), Optional.empty()));
        }

        @Override
        public void set(String key, boolean flag) {
            put(key, new Value(Optional.empty(), Optional.empty(), Optional.of(flag)));
        }

        @Override
        public double add(String key, double amount) {
            if (text(key) != null || flag(key) != null) {
                throw new VmFault(key + " is not a number");
            }
            Double old = number(key);
            double sum = (old == null ? 0 : old) + amount;
            set(key, sum);
            return sum;
        }

        @Override
        public void forget(String key) {
            if (read.get().containsKey(key)) {
                write.get().remove(key);
                changed.run();
            }
        }

        private void put(String key, Value value) {
            if (key.length() > MAX_KEY_LENGTH) {
                throw new VmFault("a memory key can be at most " + MAX_KEY_LENGTH + " characters");
            }
            if (!read.get().containsKey(key) && read.get().size() >= MAX_KEYS) {
                throw new VmFault("an NPC remembers at most " + MAX_KEYS + " keys per player");
            }
            write.get().put(key, value);
            changed.run();
        }
    }
}
