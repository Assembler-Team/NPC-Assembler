//? if <1.21.6 {
package net.to0pa.npc_assembler.impl.backport.valueio;

import com.google.common.collect.AbstractIterator;
import com.google.common.collect.Streams;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import java.util.Iterator;
import java.util.List;
import java.util.ListIterator;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagType;
import org.jspecify.annotations.Nullable;

// Backport of vanilla's TagValueInput from newer Minecraft versions (26.x): a ValueInput reading from a CompoundTag.
public class TagValueInput implements ValueInput {
    private final ProblemReporter problemReporter;
    private final ValueInputContextHelper context;
    private final CompoundTag input;

    private TagValueInput(ProblemReporter problemReporter, ValueInputContextHelper context, CompoundTag input) {
        this.problemReporter = problemReporter;
        this.context = context;
        this.input = input;
    }

    public static ValueInput create(ProblemReporter problemReporter, HolderLookup.Provider holders, CompoundTag tag) {
        return new TagValueInput(problemReporter, new ValueInputContextHelper(holders, NbtOps.INSTANCE), tag);
    }

    public static ValueInput.ValueInputList create(ProblemReporter problemReporter, HolderLookup.Provider holders, List<CompoundTag> tags) {
        return new CompoundListWrapper(problemReporter, new ValueInputContextHelper(holders, NbtOps.INSTANCE), tags);
    }

    //? if >=1.21 {
    private static <T> Optional<DataResult.Error<T>> errorOf(DataResult<T> result) {
        return result.error();
    }

    private static <T> Optional<T> partialOf(DataResult<T> result) {
        return result.error().flatMap(DataResult.Error::partialValue);
    }
    //?} else {
    /*private static <T> Optional<DataResult.PartialResult<T>> errorOf(DataResult<T> result) {
        return result.error();
    }

    private static <T> Optional<T> partialOf(DataResult<T> result) {
        return result.resultOrPartial(message -> {
        });
    }
    *///?}

    @Override
    public <T> Optional<T> read(String name, Codec<T> codec) {
        Tag tag = this.input.get(name);
        if (tag == null) {
            return Optional.empty();
        }
        DataResult<T> result = codec.parse(this.context.ops(), tag);
        if (result.result().isPresent()) {
            return result.result();
        }
        errorOf(result).ifPresent(error -> this.problemReporter.report(new DecodeFromFieldFailedProblem(name, tag, error)));
        return partialOf(result);
    }

    @Override
    public <T> Optional<T> read(MapCodec<T> codec) {
        DynamicOps<Tag> ops = this.context.ops();
        DataResult<T> result = ops.getMap(this.input).flatMap(map -> codec.decode(ops, map));
        if (result.result().isPresent()) {
            return result.result();
        }
        errorOf(result).ifPresent(error -> this.problemReporter.report(new DecodeFromMapFailedProblem(error)));
        return partialOf(result);
    }

    @SuppressWarnings("unchecked")
    private <T extends Tag> @Nullable T getOptionalTypedTag(String name, TagType<T> expectedType) {
        Tag tag = this.input.get(name);
        if (tag == null) {
            return null;
        }
        TagType<?> actualType = tag.getType();
        if (actualType != expectedType) {
            this.problemReporter.report(new UnexpectedTypeProblem(name, expectedType, actualType));
            return null;
        }
        return (T) tag;
    }

    private @Nullable NumericTag getNumericTag(String name) {
        Tag tag = this.input.get(name);
        if (tag == null) {
            return null;
        }
        if (tag instanceof NumericTag numericTag) {
            return numericTag;
        }
        this.problemReporter.report(new UnexpectedNonNumberProblem(name, tag.getType()));
        return null;
    }

    @Override
    public Optional<ValueInput> child(String name) {
        CompoundTag compound = this.getOptionalTypedTag(name, CompoundTag.TYPE);
        return compound != null ? Optional.of(this.wrapChild(name, compound)) : Optional.empty();
    }

    @Override
    public ValueInput childOrEmpty(String name) {
        CompoundTag compound = this.getOptionalTypedTag(name, CompoundTag.TYPE);
        return compound != null ? this.wrapChild(name, compound) : this.context.empty();
    }

    @Override
    public Optional<ValueInput.ValueInputList> childrenList(String name) {
        ListTag list = this.getOptionalTypedTag(name, ListTag.TYPE);
        return list != null ? Optional.of(this.wrapList(name, list)) : Optional.empty();
    }

    @Override
    public ValueInput.ValueInputList childrenListOrEmpty(String name) {
        ListTag list = this.getOptionalTypedTag(name, ListTag.TYPE);
        return list != null ? this.wrapList(name, list) : this.context.emptyList();
    }

    @Override
    public <T> Optional<ValueInput.TypedInputList<T>> list(String name, Codec<T> codec) {
        ListTag list = this.getOptionalTypedTag(name, ListTag.TYPE);
        return list != null ? Optional.of(this.wrapTypedList(name, list, codec)) : Optional.empty();
    }

    @Override
    public <T> ValueInput.TypedInputList<T> listOrEmpty(String name, Codec<T> codec) {
        ListTag list = this.getOptionalTypedTag(name, ListTag.TYPE);
        return list != null ? this.wrapTypedList(name, list, codec) : this.context.emptyTypedList();
    }

    @Override
    public boolean getBooleanOr(String name, boolean defaultValue) {
        NumericTag numericTag = this.getNumericTag(name);
        return numericTag != null ? numericTag.getAsByte() != 0 : defaultValue;
    }

    @Override
    public byte getByteOr(String name, byte defaultValue) {
        NumericTag numericTag = this.getNumericTag(name);
        return numericTag != null ? numericTag.getAsByte() : defaultValue;
    }

    @Override
    public int getShortOr(String name, short defaultValue) {
        NumericTag numericTag = this.getNumericTag(name);
        return numericTag != null ? numericTag.getAsShort() : defaultValue;
    }

    @Override
    public Optional<Integer> getInt(String name) {
        NumericTag numericTag = this.getNumericTag(name);
        return numericTag != null ? Optional.of(numericTag.getAsInt()) : Optional.empty();
    }

    @Override
    public int getIntOr(String name, int defaultValue) {
        NumericTag numericTag = this.getNumericTag(name);
        return numericTag != null ? numericTag.getAsInt() : defaultValue;
    }

    @Override
    public long getLongOr(String name, long defaultValue) {
        NumericTag numericTag = this.getNumericTag(name);
        return numericTag != null ? numericTag.getAsLong() : defaultValue;
    }

    @Override
    public Optional<Long> getLong(String name) {
        NumericTag numericTag = this.getNumericTag(name);
        return numericTag != null ? Optional.of(numericTag.getAsLong()) : Optional.empty();
    }

    @Override
    public float getFloatOr(String name, float defaultValue) {
        NumericTag numericTag = this.getNumericTag(name);
        return numericTag != null ? numericTag.getAsFloat() : defaultValue;
    }

    @Override
    public double getDoubleOr(String name, double defaultValue) {
        NumericTag numericTag = this.getNumericTag(name);
        return numericTag != null ? numericTag.getAsDouble() : defaultValue;
    }

    @Override
    public Optional<String> getString(String name) {
        StringTag tag = this.getOptionalTypedTag(name, StringTag.TYPE);
        return tag != null ? Optional.of(tag.getAsString()) : Optional.empty();
    }

    @Override
    public String getStringOr(String name, String defaultValue) {
        StringTag tag = this.getOptionalTypedTag(name, StringTag.TYPE);
        return tag != null ? tag.getAsString() : defaultValue;
    }

    @Override
    public Optional<int[]> getIntArray(String name) {
        IntArrayTag tag = this.getOptionalTypedTag(name, IntArrayTag.TYPE);
        return tag != null ? Optional.of(tag.getAsIntArray()) : Optional.empty();
    }

    @Override
    public HolderLookup.Provider lookup() {
        return this.context.lookup();
    }

    private ValueInput wrapChild(String name, CompoundTag compoundTag) {
        return compoundTag.isEmpty()
                ? this.context.empty()
                : new TagValueInput(this.problemReporter.forChild(new ProblemReporter.FieldPathElement(name)), this.context, compoundTag);
    }

    private static ValueInput wrapChild(ProblemReporter problemReporter, ValueInputContextHelper context, CompoundTag compoundTag) {
        return compoundTag.isEmpty() ? context.empty() : new TagValueInput(problemReporter, context, compoundTag);
    }

    private ValueInput.ValueInputList wrapList(String name, ListTag list) {
        return list.isEmpty() ? this.context.emptyList() : new ListWrapper(this.problemReporter, name, this.context, list);
    }

    private <T> ValueInput.TypedInputList<T> wrapTypedList(String name, ListTag list, Codec<T> codec) {
        return list.isEmpty() ? this.context.emptyTypedList() : new TypedListWrapper<>(this.problemReporter, name, this.context, codec, list);
    }

    private record CompoundListWrapper(ProblemReporter problemReporter, ValueInputContextHelper context,
                                       List<CompoundTag> list) implements ValueInputList {

        private ValueInput wrapChild(int index, CompoundTag compoundTag) {
            return TagValueInput.wrapChild(this.problemReporter.forChild(new ProblemReporter.IndexedPathElement(index)), this.context, compoundTag);
        }

        @Override
        public boolean isEmpty() {
            return this.list.isEmpty();
        }

        @Override
        public Stream<ValueInput> stream() {
            return Streams.mapWithIndex(this.list.stream(), (value, index) -> this.wrapChild((int) index, value));
        }

        @Override
        public Iterator<ValueInput> iterator() {
            final ListIterator<CompoundTag> iterator = this.list.listIterator();
            return new AbstractIterator<ValueInput>() {
                protected @Nullable ValueInput computeNext() {
                    if (iterator.hasNext()) {
                        int index = iterator.nextIndex();
                        CompoundTag value = iterator.next();
                        return CompoundListWrapper.this.wrapChild(index, value);
                    }
                    return endOfData();
                }
            };
        }
    }

    //? if >=1.21 {
    public record DecodeFromFieldFailedProblem(String name, Tag tag,
                                               DataResult.Error<?> error) implements ProblemReporter.Problem {
        @Override
        public String description() {
            return "Failed to decode value '" + this.tag + "' from field '" + this.name + "': " + this.error.message();
        }
    }

    public record DecodeFromListFailedProblem(String name, int index, Tag tag,
                                              DataResult.Error<?> error) implements ProblemReporter.Problem {
        @Override
        public String description() {
            return "Failed to decode value '" + this.tag + "' from field '" + this.name + "' at index " + this.index + "': " + this.error.message();
        }
    }

    public record DecodeFromMapFailedProblem(DataResult.Error<?> error) implements ProblemReporter.Problem {
        @Override
        public String description() {
            return "Failed to decode from map: " + this.error.message();
        }
    }
    //?} else {
    /*public record DecodeFromFieldFailedProblem(String name, Tag tag, DataResult.PartialResult<?> error) implements ProblemReporter.Problem {
        @Override
        public String description() {
            return "Failed to decode value '" + this.tag + "' from field '" + this.name + "': " + this.error.message();
        }
    }

    public record DecodeFromListFailedProblem(String name, int index, Tag tag, DataResult.PartialResult<?> error) implements ProblemReporter.Problem {
        @Override
        public String description() {
            return "Failed to decode value '" + this.tag + "' from field '" + this.name + "' at index " + this.index + "': " + this.error.message();
        }
    }

    public record DecodeFromMapFailedProblem(DataResult.PartialResult<?> error) implements ProblemReporter.Problem {
        @Override
        public String description() {
            return "Failed to decode from map: " + this.error.message();
        }
    }
    *///?}

    public record UnexpectedListElementTypeProblem(String name, int index, TagType<?> expected,
                                                   TagType<?> actual) implements ProblemReporter.Problem {
        @Override
        public String description() {
            return "Expected list '" + this.name + "' to contain at index " + this.index + " value of type "
                    + this.expected.getName() + ", but got " + this.actual.getName();
        }
    }

    public record UnexpectedNonNumberProblem(String name, TagType<?> actual) implements ProblemReporter.Problem {
        @Override
        public String description() {
            return "Expected field '" + this.name + "' to contain number, but got " + this.actual.getName();
        }
    }

    public record UnexpectedTypeProblem(String name, TagType<?> expected,
                                        TagType<?> actual) implements ProblemReporter.Problem {
        @Override
        public String description() {
            return "Expected field '" + this.name + "' to contain value of type " + this.expected.getName() + ", but got " + this.actual.getName();
        }
    }

    private record ListWrapper(ProblemReporter problemReporter, String name, ValueInputContextHelper context,
                               ListTag list) implements ValueInputList {

        @Override
        public boolean isEmpty() {
            return this.list.isEmpty();
        }

        private ProblemReporter reporterForChild(int index) {
            return this.problemReporter.forChild(new ProblemReporter.IndexedFieldPathElement(this.name, index));
        }

        private void reportIndexUnwrapProblem(int index, Tag value) {
            this.problemReporter.report(new UnexpectedListElementTypeProblem(this.name, index, CompoundTag.TYPE, value.getType()));
        }

        @Override
        public Stream<ValueInput> stream() {
            return Streams.mapWithIndex(this.list.stream(), (value, index) -> {
                if (value instanceof CompoundTag compoundTag) {
                    return wrapChild(this.reporterForChild((int) index), this.context, compoundTag);
                }
                this.reportIndexUnwrapProblem((int) index, value);
                return null;
            }).filter(Objects::nonNull);
        }

        @Override
        public Iterator<ValueInput> iterator() {
            final Iterator<Tag> iterator = this.list.iterator();
            return new AbstractIterator<ValueInput>() {
                private int index;

                protected @Nullable ValueInput computeNext() {
                    while (iterator.hasNext()) {
                        Tag value = iterator.next();
                        int currentIndex = this.index++;
                        if (value instanceof CompoundTag compoundTag) {
                            return wrapChild(ListWrapper.this.reporterForChild(currentIndex), ListWrapper.this.context, compoundTag);
                        }
                        ListWrapper.this.reportIndexUnwrapProblem(currentIndex, value);
                    }
                    return endOfData();
                }
            };
        }
    }

    private record TypedListWrapper<T>(ProblemReporter problemReporter, String name, ValueInputContextHelper context,
                                       Codec<T> codec, ListTag list) implements TypedInputList<T> {

        @Override
        public boolean isEmpty() {
            return this.list.isEmpty();
        }

        private @Nullable T parseElement(int index, Tag value) {
            DataResult<T> result = this.codec.parse(this.context.ops(), value);
            if (result.result().isPresent()) {
                return result.result().get();
            }
            errorOf(result).ifPresent(error -> this.problemReporter.report(new DecodeFromListFailedProblem(this.name, index, value, error)));
            return partialOf(result).orElse(null);
        }

        @Override
        public Stream<T> stream() {
            return Streams.mapWithIndex(this.list.stream(), (value, index) -> this.parseElement((int) index, value)).filter(Objects::nonNull);
        }

        @Override
        public Iterator<T> iterator() {
            final ListIterator<Tag> iterator = this.list.listIterator();
            return new AbstractIterator<T>() {
                protected @Nullable T computeNext() {
                    while (iterator.hasNext()) {
                        int index = iterator.nextIndex();
                        Tag value = iterator.next();
                        T parsed = TypedListWrapper.this.parseElement(index, value);
                        if (parsed != null) {
                            return parsed;
                        }
                    }
                    return endOfData();
                }
            };
        }
    }
}
//?}
