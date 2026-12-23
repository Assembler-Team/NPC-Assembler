package net.to0pa.npc_assembler.impl.block;

import net.to0pa.npc_assembler.api.value.ItemSpec;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ProblemReporter;
import net.to0pa.npc_assembler.impl.backport.valueio.TagValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.TagValueOutput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

// Opens a villager trading screen. The program waits until the player closes it.
@ApiStatus.Internal
public final class Trade extends Program {
    public static final int MAX_TRADES = 16;
    public static final int MAX_COUNT = 64;
    public static final int MAX_USES = 999;

    public enum Slot {
        COST_A, COST_B, RESULT
    }

    public static final class Offer {
        public String costA;
        public int costACount;
        public String costB;
        public int costBCount;
        public String result;
        public int resultCount;
        public int maxUses;
        // The exact picked items per slot (null = plain item), indexed by Slot#ordinal().
        public final CompoundTag[] data = new CompoundTag[Slot.values().length];

        public Offer(String costA, int costACount, String costB, int costBCount, String result, int resultCount, int maxUses) {
            this.costA = costA;
            this.costACount = costACount;
            this.costB = costB;
            this.costBCount = costBCount;
            this.result = result;
            this.resultCount = resultCount;
            this.maxUses = maxUses;
        }

        public String id(Slot slot) {
            return switch (slot) {
                case COST_A -> costA;
                case COST_B -> costB;
                case RESULT -> result;
            };
        }

        public int count(Slot slot) {
            return switch (slot) {
                case COST_A -> costACount;
                case COST_B -> costBCount;
                case RESULT -> resultCount;
            };
        }

        public void setId(Slot slot, String id) {
            switch (slot) {
                case COST_A -> costA = id;
                case COST_B -> costB = id;
                case RESULT -> result = id;
            }
            // the exact item no longer matches the typed id
            if (data[slot.ordinal()] != null && !sameId(ItemData.itemId(data[slot.ordinal()]), id)) {
                data[slot.ordinal()] = null;
            }
        }

        public void setCount(Slot slot, int count) {
            count = clampCount(count);
            switch (slot) {
                case COST_A -> costACount = count;
                case COST_B -> costBCount = count;
                case RESULT -> resultCount = count;
            }
        }

        public ItemStack stack(Slot slot, HolderLookup.Provider registries) {
            ItemStack stack = ItemData.load(data[slot.ordinal()], registries);
            if (stack.isEmpty()) {
                stack = item(id(slot)).map(ItemStack::new).orElse(ItemStack.EMPTY);
            }
            if (!stack.isEmpty()) {
                stack.setCount(count(slot));
            }
            return stack;
        }

        public static Offer createDefault() {
            return new Offer("minecraft:emerald", 1, "", 1, "minecraft:bread", 6, 12);
        }

        // Saved like vanilla's data-driven villager trades (wants/gives/max_uses), to stay aligned with newer versions.
        public static final Codec<Offer> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                ItemObject.CODEC.fieldOf("wants").forGetter(trade -> trade.itemObject(Slot.COST_A)),
                ItemObject.CODEC.optionalFieldOf("additional_wants")
                        .forGetter(trade -> trade.costB.isEmpty() ? Optional.empty() : Optional.of(trade.itemObject(Slot.COST_B))),
                ItemObject.CODEC.fieldOf("gives").forGetter(trade -> trade.itemObject(Slot.RESULT)),
                Codec.INT.fieldOf("max_uses").forGetter(trade -> trade.maxUses)
        ).apply(instance, (wants, additionalWants, gives, maxUses) -> {
            Offer trade = new Offer(wants.id(), clampCount(wants.count()),
                    additionalWants.map(ItemObject::id).orElse(""),
                    additionalWants.map(ItemObject::count).map(Trade::clampCount).orElse(1),
                    gives.id(), clampCount(gives.count()),
                    Mth.clamp(maxUses, 1, MAX_USES));
            trade.data[Slot.COST_A.ordinal()] = wants.toSavedStack().orElse(null);
            trade.data[Slot.COST_B.ordinal()] = additionalWants.flatMap(ItemObject::toSavedStack).orElse(null);
            trade.data[Slot.RESULT.ordinal()] = gives.toSavedStack().orElse(null);
            return trade;
        }));

        private ItemObject itemObject(Slot slot) {
            return new ItemObject(id(slot), count(slot), customData(slot).orElse(null));
        }

        private Optional<CompoundTag> customData(Slot slot) {
            if (data[slot.ordinal()] == null) {
                return Optional.empty();
            }
            ValueInput input = TagValueInput.create(ProblemReporter.DISCARDING, HolderLookup.Provider.create(Stream.empty()), data[slot.ordinal()]);
            //? if >=1.21 {
            return input.read("components", ItemData.RAW_CODEC);
            //?} else {
            /*return input.read("tag", ItemData.RAW_CODEC);
             *///?}
        }

        public Offer copy() {
            Offer copy = new Offer(costA, costACount, costB, costBCount, result, resultCount, maxUses);
            for (Slot slot : Slot.values()) {
                copy.data[slot.ordinal()] = data[slot.ordinal()] == null ? null : data[slot.ordinal()].copy();
            }
            return copy;
        }
    }

    // A vanilla-style item object of a trade slot: id, count, plus custom components when exact.
    public record ItemObject(String id, int count, @Nullable CompoundTag custom) {
        public static final Codec<ItemObject> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("id").forGetter(ItemObject::id),
                Codec.INT.optionalFieldOf("count", 1).forGetter(ItemObject::count),
                //? if >=1.21 {
                ItemData.RAW_CODEC.optionalFieldOf("components").forGetter(item -> Optional.ofNullable(item.custom()))
                //?} else {
                /*ItemData.RAW_CODEC.optionalFieldOf("tag").forGetter(item -> Optional.ofNullable(item.custom()))
                 *///?}
        ).apply(instance, (id, count, custom) -> new ItemObject(id, count, custom.orElse(null))));

        Optional<CompoundTag> toSavedStack() {
            if (custom == null) {
                return Optional.empty();
            }
            TagValueOutput saved = TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
            saved.putString("id", id);
            //? if >=1.21 {
            saved.putInt("count", count);
            saved.store("components", ItemData.RAW_CODEC, custom);
            //?} else {
            /*saved.putByte("Count", (byte) count);
            saved.store("tag", ItemData.RAW_CODEC, custom);
            *///?}
            return Optional.of(saved.buildResult());
        }
    }

    // Each trade's items can be external, one line per item (its Item hole, then a Number hole for its amount:
    // "Trade N cost", "Trade N cost 2", "Trade N result"), and its uses ("Trade N uses").
    private static final List<List<ExternalSetting<ItemSpec>>> ITEM_SETTINGS = new ArrayList<>();
    private static final List<List<ExternalSetting<Double>>> COUNT_SETTINGS = new ArrayList<>();
    private static final List<ExternalSetting<Double>> USES_SETTINGS = new ArrayList<>();
    private static final List<ExternalSetting<?>> EXTERNAL_SETTINGS = new ArrayList<>();
    private static final String[] SLOT_LINES = {"trade_cost", "trade_cost_b", "trade_result"};

    static {
        for (int i = 0; i < MAX_TRADES; i++) {
            String number = Integer.toString(i + 1);
            List<ExternalSetting<ItemSpec>> items = new ArrayList<>();
            List<ExternalSetting<Double>> counts = new ArrayList<>();
            for (Slot slot : Slot.values()) {
                String key = "trade_" + i + "_" + slot.name().toLowerCase(Locale.ROOT);
                String label = "npc_assembler.editor.line." + SLOT_LINES[slot.ordinal()];
                items.add(new ExternalSetting<>(key, label, ItemValue.TYPE, key, number));
                counts.add(new ExternalSetting<>(key + "_count", label, ValueType.NUMBER, key, number));
                EXTERNAL_SETTINGS.add(items.get(slot.ordinal()));
                EXTERNAL_SETTINGS.add(counts.get(slot.ordinal()));
            }
            ITEM_SETTINGS.add(items);
            COUNT_SETTINGS.add(counts);
            USES_SETTINGS.add(new ExternalSetting<>("trade_" + i + "_uses", "npc_assembler.editor.line.trade_uses",
                    ValueType.NUMBER, "trade_" + i + "_uses", number));
            EXTERNAL_SETTINGS.add(USES_SETTINGS.get(i));
        }
    }

    public static ExternalSetting<ItemSpec> itemSetting(int trade, Slot slot) {
        return ITEM_SETTINGS.get(trade).get(slot.ordinal());
    }

    public static ExternalSetting<Double> countSetting(int trade, Slot slot) {
        return COUNT_SETTINGS.get(trade).get(slot.ordinal());
    }

    public static ExternalSetting<Double> usesSetting(int trade) {
        return USES_SETTINGS.get(trade);
    }

    public List<Offer> trades;

    public Trade(String id, List<Offer> trades) {
        super(id);
        // keep a mutable copy so the editor can edit it even if the list came from a codec
        this.trades = new ArrayList<>(trades);
    }

    public static Trade createDefault() {
        List<Offer> trades = new ArrayList<>();
        trades.add(Offer.createDefault());
        return new Trade(null, trades);
    }

    public static Optional<Item> item(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        ResourceLocation key = ResourceLocation.tryParse(id.trim().toLowerCase(Locale.ROOT));
        if (key == null || !BuiltInRegistries.ITEM.containsKey(key)) {
            return Optional.empty();
        }
        Item item = BuiltInRegistries.ITEM.get(key);
        return item == Items.AIR ? Optional.empty() : Optional.of(item);
    }

    public static boolean sameId(String firstId, String secondId) {
        ResourceLocation firstKey = firstId == null ? null : ResourceLocation.tryParse(firstId.trim().toLowerCase(Locale.ROOT));
        ResourceLocation secondKey = secondId == null ? null : ResourceLocation.tryParse(secondId.trim().toLowerCase(Locale.ROOT));
        return firstKey != null && firstKey.equals(secondKey);
    }

    public static int clampCount(int count) {
        return Mth.clamp(count, 1, MAX_COUNT);
    }

    @Override
    public List<ExternalSetting<?>> externalSettings() {
        return EXTERNAL_SETTINGS;
    }

    @Override
    public @Nullable Object ownValue(ExternalSetting<?> setting) {
        for (int i = 0; i < trades.size() && i < MAX_TRADES; i++) {
            Offer trade = trades.get(i);
            if (setting == USES_SETTINGS.get(i)) {
                return (double) trade.maxUses;
            }
            int slot = ITEM_SETTINGS.get(i).indexOf(setting);
            if (slot >= 0) {
                // the item only: its amount is a setting of its own
                CompoundTag data = trade.data[slot];
                return new ItemSpec(trade.id(Slot.values()[slot]), 1, data == null ? null : data.copy());
            }
            int count = COUNT_SETTINGS.get(i).indexOf(setting);
            if (count >= 0) {
                return (double) trade.count(Slot.values()[count]);
            }
        }
        return null;
    }

    @Override
    public void setOwnValue(ExternalSetting<?> setting, Object value) {
        for (int i = 0; i < trades.size() && i < MAX_TRADES; i++) {
            Offer trade = trades.get(i);
            if (setting == USES_SETTINGS.get(i) && value instanceof Double uses) {
                trade.maxUses = clampUses(uses);
            }
            int slot = ITEM_SETTINGS.get(i).indexOf(setting);
            if (slot >= 0 && value instanceof ItemSpec item) {
                trade.setId(Slot.values()[slot], item.id);
                trade.data[slot] = item.data == null ? null : item.data.copy();
            }
            int count = COUNT_SETTINGS.get(i).indexOf(setting);
            if (count >= 0 && value instanceof Double amount) {
                trade.setCount(Slot.values()[count], (int) Math.round(Math.max(1, Math.min(MAX_COUNT, amount))));
            }
        }
    }

    private static int clampUses(double uses) {
        return Mth.clamp((int) Math.round(uses), 1, MAX_USES);
    }

    // Before trade index is removed: its value blocks go, the next trades' move up with them.
    public void removeTradeExternals(int index) {
        for (ExternalSetting<?> setting : tradeSettings(index)) {
            setExternal(setting.key(), false);
        }
        for (int i = index; i + 1 < MAX_TRADES; i++) {
            List<ExternalSetting<?>> from = tradeSettings(i + 1);
            List<ExternalSetting<?>> to = tradeSettings(i);
            for (int k = 0; k < from.size(); k++) {
                moveExternal(from.get(k).key(), to.get(k).key());
            }
        }
    }

    private static List<ExternalSetting<?>> tradeSettings(int index) {
        List<ExternalSetting<?>> settings = new ArrayList<>(ITEM_SETTINGS.get(index));
        settings.addAll(COUNT_SETTINGS.get(index));
        settings.add(USES_SETTINGS.get(index));
        return settings;
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.TRADE;
    }

    @Override
    protected void write(ValueOutput output) {
        ValueOutput.TypedOutputList<Offer> list = output.list("trades", Offer.CODEC);
        for (Offer trade : trades) {
            list.add(trade);
        }
    }

    static Trade read(String id, ValueInput input) {
        List<Offer> trades = new ArrayList<>();
        for (Offer trade : input.listOrEmpty("trades", Offer.CODEC)) {
            if (trades.size() >= MAX_TRADES) {
                break;
            }
            trades.add(trade);
        }
        return new Trade(id, trades);
    }

    @Override
    public Trade copy() {
        List<Offer> copy = new ArrayList<>();
        for (Offer trade : trades) {
            copy.add(trade.copy());
        }
        return copyExternals(new Trade(id, copy));
    }
}
