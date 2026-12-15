package net.to0pa.npc_assembler.api.value;

import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ValueBlock;
import com.mojang.serialization.Codec;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.to0pa.npc_assembler.impl.host.game.AddonFunctions;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * The kind of value an external setting takes and a {@link ValueBlock} gives (a number, true/false, ...).
 * A value block fits in a setting's hole only when both use the same type (compared by identity).
 * Addons make their own with {@code new ValueType<>("mymod:color")}, or with {@link #saved} when a setting should
 * be able to hold one.
 */
public final class ValueType<T> {
    // every type made, by name (the first one made with a name keeps it), see byName; declared first: the
    // built-in types below register into it
    private static final Map<String, ValueType<?>> BY_NAME = new ConcurrentHashMap<>();

    public static final ValueType<Double> NUMBER = new ValueType<>("number");
    public static final ValueType<Boolean> BOOLEAN = new ValueType<>("boolean");
    public static final ValueType<String> TEXT = new ValueType<>("text");

    /**
     * An item and an amount. A function gets it as an {@link net.minecraft.world.item.ItemStack}.
     */
    public static final ValueType<ItemSpec> ITEM = new ValueType<>("item");
    /**
     * A block, picked as its item.
     */
    public static final ValueType<ItemSpec> BLOCK = new ValueType<>("block");
    /**
     * An entity. It exists only while a program runs, so no setting can hold one.
     */
    public static final ValueType<Entity> ENTITY = new ValueType<>("entity");
    /**
     * For a setting only: its hole takes a value block of any type that a setting can hold (not {@link #ENTITY}),
     * like the hole of "Convert to text". No value block gives this type.
     */
    public static final ValueType<Object> ANY = new ValueType<>("any");

    private final String name;
    private final @Nullable Codec<T> codec;
    private @Nullable Function<T, ? extends ValueBlock<T>> blockMaker;
    private @Nullable BlockKind blockKind;

    public ValueType(String name) {
        this(name, null, true);
    }

    private ValueType(String name, @Nullable Codec<T> codec, boolean register) {
        this.name = Objects.requireNonNull(name, "name");
        this.codec = codec;
        if (register) {
            BY_NAME.putIfAbsent(name, this);
        }
    }

    /**
     * The type with this {@link #name()}, or null when none was made (yet). Used to read the type a variable
     * block was locked to.
     *
     * @param name the type name
     * @return the registered type, or null when none has that name
     */
    public static @Nullable ValueType<?> byName(String name) {
        Objects.requireNonNull(name, "name");

        return BY_NAME.get(name);
    }

    /**
     * A type of an addon whose values can be saved in a program, so a block's setting can hold one. Make it once,
     * during mod setup, and keep the name and what the codec reads as they are once programs use them. The codec
     * gets no registries.
     *
     * <pre>{@code
     * public static final ValueType<Region> REGION = ValueType.saved("mymod:region", Region.CODEC);
     * }</pre>
     *
     * @param name namespaced, like {@code mymod:region}
     * @param codec how values of this type are serialized
     * @return the newly registered saved value type
     * @throws IllegalArgumentException when the name is taken or has no namespace
     */
    public static <T> ValueType<T> saved(String name, Codec<T> codec) {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(codec, "codec");

        if (name.indexOf(':') < 0) {
            throw new IllegalArgumentException("A saved value type needs a namespaced name, not " + name);
        }
        if (BY_NAME.containsKey(name)) {
            throw new IllegalArgumentException("Value type name is already taken: " + name);
        }
        ValueType<T> type = new ValueType<>(name, codec, false);
        AddonFunctions.register(type);
        BY_NAME.putIfAbsent(name, type);
        return type;
    }

    /**
     * How values of this type are saved in a program, for types made with {@link #saved}.
     */
    public Optional<Codec<T>> codec() {
        return Optional.ofNullable(codec);
    }

    /**
     * The value block made when a setting of this type is turned external, holding the setting's value.
     */
    public void setValueBlock(Function<T, ? extends ValueBlock<T>> maker) {
        this.blockMaker = maker;
    }

    /**
     * Like {@link #setValueBlock(Function)}, and names {@code kind} as this type's value block, so an empty
     * hole of this type tells which block it takes (see {@link #displayName()}).
     */
    public void setValueBlock(BlockKind kind, Function<T, ? extends ValueBlock<T>> maker) {
        this.blockKind = kind;
        this.blockMaker = maker;
    }

    /**
     * The kind of value block that gives this type, or null when none was named in {@link #setValueBlock}.
     */
    public @Nullable BlockKind blockKind() {
        return blockKind;
    }

    /**
     * The name shown for this type (e.g. in an empty hole's tooltip): its value block's name, else the lang key
     * {@code npc_assembler.value_type.<name>} (with {@code :} turned into {@code .}), else the plain name.
     */
    public Component displayName() {
        if (blockKind != null && blockKind.id() != null) {
            return Component.translatable(blockKind.translationKey());
        }
        return Component.translatableWithFallback("npc_assembler.value_type." + name.replace(':', '.'), name);
    }

    /**
     * A value block holding {@code value}, or null when this type has none (see {@link #setValueBlock}).
     */
    public @Nullable ValueBlock<T> makeBlock(T value) {
        return blockMaker == null ? null : blockMaker.apply(value);
    }

    /**
     * Whether a value block giving {@code type} fits in a hole of this type: the same type, or any non-entity,
     * non-wildcard type for {@link #ANY}.
     *
     * @param type the value block's type
     * @return true when a value block of {@code type} fits in a hole of this type
     */
    public boolean accepts(ValueType<?> type) {
        Objects.requireNonNull(type, "type");

        return this == ANY ? type != ENTITY && type != ANY : this == type;
    }

    public String name() {
        return name;
    }

    @Override
    public String toString() {
        return name;
    }
}
