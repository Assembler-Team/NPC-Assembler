package net.to0pa.npc_assembler.impl.block;

import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.BlockOutput;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.value.ItemSpec;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.minecraft.network.chat.Component;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.List;

// Gives items a limited number of times. Outputs: given, already claimed (hidden without a limit).
// Items that don't fit drop at the player's feet.
@ApiStatus.Internal
public final class Reward extends Program {
    public enum Output implements BlockOutput {
        GIVEN, CLAIMED;

        @Override
        public int index() {
            return ordinal();
        }
    }

    private static final String[] LABELS = {"reward_given", "reward_claimed"};
    private static final String[] KEYS = {"given", "claimed"};

    // the item and its amount share the "Item" line (an Item value block has no amount)
    public static final ExternalSetting<ItemSpec> ITEM_SETTING =
            new ExternalSetting<>("item", "npc_assembler.editor.line.reward_item", ItemValue.TYPE);
    public static final ExternalSetting<Double> COUNT_SETTING =
            new ExternalSetting<>("item_count", "npc_assembler.editor.line.reward_item", ValueType.NUMBER, "item");
    public static final ExternalSetting<Double> LIMIT_SETTING =
            new ExternalSetting<>("limit", "npc_assembler.editor.line.limit_max", ValueType.NUMBER);
    private static final List<ExternalSetting<?>> EXTERNAL_SETTINGS = List.of(ITEM_SETTING, COUNT_SETTING, LIMIT_SETTING);

    public ItemSpec item;
    public UseLimit limit;
    public final List<List<Program>> branches = new ArrayList<>(List.of(new ArrayList<>(), new ArrayList<>()));

    public Reward(String id, ItemSpec item, UseLimit limit) {
        super(id);
        this.item = item;
        this.limit = limit;
    }

    public static Reward createDefault() {
        return new Reward(null, new ItemSpec("minecraft:diamond", 0, null), new UseLimit(1, UseLimit.Scope.PER_PLAYER));
    }

    @Override
    public List<ExternalSetting<?>> externalSettings() {
        return EXTERNAL_SETTINGS;
    }

    @Override
    public Object ownValue(ExternalSetting<?> setting) {
        return itemOwnValue(setting, ITEM_SETTING, COUNT_SETTING, LIMIT_SETTING, item, limit);
    }

    @Override
    public void setOwnValue(ExternalSetting<?> setting, Object value) {
        setItemOwnValue(setting, value, ITEM_SETTING, COUNT_SETTING, LIMIT_SETTING, item, limit);
    }

    // Shared with Item request: an item setting without its amount, the amount, and the use limit.
    static Object itemOwnValue(ExternalSetting<?> setting, ExternalSetting<ItemSpec> itemSetting,
                               ExternalSetting<Double> countSetting, ExternalSetting<Double> limitSetting,
                               ItemSpec item, UseLimit limit) {
        if (setting == itemSetting) {
            return new ItemSpec(item.id, 1, item.data == null ? null : item.data.copy());
        } else if (setting == countSetting) {
            return (double) item.count;
        } else if (setting == limitSetting) {
            return (double) limit.max;
        }
        return null;
    }

    static void setItemOwnValue(ExternalSetting<?> setting, Object value, ExternalSetting<ItemSpec> itemSetting,
                                ExternalSetting<Double> countSetting, ExternalSetting<Double> limitSetting,
                                ItemSpec item, UseLimit limit) {
        if (setting == itemSetting && value instanceof ItemSpec newItem) {
            item.setId(newItem.id);
            item.data = newItem.data == null ? null : newItem.data.copy();
        } else if (setting == countSetting && value instanceof Double amount) {
            item.count = ItemSpec.clampCount((int) Math.round(amount));
        } else if (setting == limitSetting && value instanceof Double max) {
            limit.max = limit.withMax(max).max;
        }
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.REWARD;
    }

    @Override
    protected boolean needsId() {
        // the use counters are stored under the block's id
        return limit.max > 0 || isExternal(LIMIT_SETTING.key());
    }

    @Override
    public int branchCount() {
        // a limit from a value block may be reached: show Already claimed
        return needsId() ? 2 : 1;
    }

    @Override
    protected int savedBranchCount() {
        return 2;
    }

    @Override
    public List<Program> branch(int index) {
        return branches.get(index);
    }

    @Override
    public String branchKey(int index) {
        return KEYS[index];
    }

    @Override
    public Component branchLabel(int index) {
        return Component.translatable("npc_assembler.editor.branch." + LABELS[index]);
    }

    @Override
    protected void write(ValueOutput output) {
        output.store("item", ItemSpec.CODEC, item);
        limit.write(output);
        writeBranches(output);
    }

    static Reward read(String id, ValueInput input) {
        Reward block = new Reward(id, input.read("item", ItemSpec.CODEC).orElseGet(ItemSpec::createDefault),
                UseLimit.read(input, 0));
        block.readBranches(input);
        return block;
    }

    @Override
    public Reward copy() {
        Reward copy = copyExternals(new Reward(id, item.copy(), limit.copy()));
        for (int i = 0; i < branches.size(); i++) {
            copy.branches.get(i).addAll(copyList(branches.get(i)));
        }
        return copy;
    }
}
