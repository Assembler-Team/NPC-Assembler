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

// Checks the player carries items (and can take them). Outputs: OK (given), not OK, already done.
@ApiStatus.Internal
public final class ItemRequest extends Program {
    public enum Output implements BlockOutput {
        OK, NOT_OK, DONE;

        @Override
        public int index() {
            return ordinal();
        }
    }

    private static final String[] LABELS = {"items_ok", "items_not_ok", "items_done"};
    private static final String[] KEYS = {"ok", "not_ok", "done"};

    public static final String DEFAULT_CONFIRM_TEXT = "Give ${amount} ${item}?";
    public static final String DEFAULT_CONFIRM_YES = "Yes";
    public static final String DEFAULT_CONFIRM_NO = "No";

    // the item and its amount share the "Item" line (an Item value block has no amount)
    public static final ExternalSetting<ItemSpec> ITEM_SETTING =
            new ExternalSetting<>("item", "npc_assembler.editor.line.request_item", ItemValue.TYPE);
    public static final ExternalSetting<Double> COUNT_SETTING =
            new ExternalSetting<>("item_count", "npc_assembler.editor.line.request_item", ValueType.NUMBER, "item");
    public static final ExternalSetting<Boolean> CONSUME_SETTING =
            new ExternalSetting<>("consume", "npc_assembler.editor.line.request_consume", ValueType.BOOLEAN);
    public static final ExternalSetting<String> CONFIRM_SETTING =
            new ExternalSetting<>("confirm_text", "npc_assembler.editor.line.request_confirm", ValueType.TEXT);
    public static final ExternalSetting<String> YES_SETTING =
            new ExternalSetting<>("confirm_yes", "npc_assembler.editor.line.request_yes", ValueType.TEXT);
    public static final ExternalSetting<String> NO_SETTING =
            new ExternalSetting<>("confirm_no", "npc_assembler.editor.line.request_no", ValueType.TEXT);
    public static final ExternalSetting<Double> LIMIT_SETTING =
            new ExternalSetting<>("limit", "npc_assembler.editor.line.limit_max", ValueType.NUMBER);
    private static final List<ExternalSetting<?>> EXTERNAL_SETTINGS = List.of(ITEM_SETTING, COUNT_SETTING,
            CONSUME_SETTING, CONFIRM_SETTING, YES_SETTING, NO_SETTING, LIMIT_SETTING);

    public ItemSpec item;
    public boolean consume;
    public UseLimit limit;
    public String confirmText;
    public String confirmYes;
    public String confirmNo;
    public final List<List<Program>> branches = new ArrayList<>(List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>()));

    public ItemRequest(String id, ItemSpec item, boolean consume, UseLimit limit) {
        super(id);
        this.item = item;
        this.consume = consume;
        this.limit = limit;
        this.confirmText = DEFAULT_CONFIRM_TEXT;
        this.confirmYes = DEFAULT_CONFIRM_YES;
        this.confirmNo = DEFAULT_CONFIRM_NO;
    }

    public static ItemRequest createDefault() {
        return new ItemRequest(null, new ItemSpec("minecraft:emerald", 5, null), true, new UseLimit(0, UseLimit.Scope.PER_PLAYER));
    }

    @Override
    public List<ExternalSetting<?>> externalSettings() {
        return EXTERNAL_SETTINGS;
    }

    @Override
    public Object ownValue(ExternalSetting<?> setting) {
        if (setting == CONSUME_SETTING) {
            return consume;
        } else if (setting == CONFIRM_SETTING) {
            return confirmText;
        } else if (setting == YES_SETTING) {
            return confirmYes;
        } else if (setting == NO_SETTING) {
            return confirmNo;
        }
        return Reward.itemOwnValue(setting, ITEM_SETTING, COUNT_SETTING, LIMIT_SETTING, item, limit);
    }

    @Override
    public void setOwnValue(ExternalSetting<?> setting, Object value) {
        if (setting == CONSUME_SETTING && value instanceof Boolean on) {
            consume = on;
        } else if (setting == CONFIRM_SETTING && value instanceof String text) {
            confirmText = text;
        } else if (setting == YES_SETTING && value instanceof String text) {
            confirmYes = text;
        } else if (setting == NO_SETTING && value instanceof String text) {
            confirmNo = text;
        } else {
            Reward.setItemOwnValue(setting, value, ITEM_SETTING, COUNT_SETTING, LIMIT_SETTING, item, limit);
        }
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.ITEM_REQUEST;
    }

    @Override
    protected boolean needsId() {
        // the use counters are stored under the block's id
        return limit.max > 0 || isExternal(LIMIT_SETTING.key());
    }

    @Override
    public int branchCount() {
        // a limit from a value block may be reached: show Already done
        return needsId() ? 3 : 2;
    }

    @Override
    protected int savedBranchCount() {
        return 3;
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
        if (consume) {
            output.putBoolean("consume", true);
        }
        limit.write(output);
        if (!confirmText.equals(DEFAULT_CONFIRM_TEXT)) {
            output.putString("confirm_text", confirmText);
        }
        if (!confirmYes.equals(DEFAULT_CONFIRM_YES)) {
            output.putString("confirm_yes", confirmYes);
        }
        if (!confirmNo.equals(DEFAULT_CONFIRM_NO)) {
            output.putString("confirm_no", confirmNo);
        }
        // all three outputs, also Already done while it is hidden
        writeBranches(output);
    }

    static ItemRequest read(String id, ValueInput input) {
        ItemRequest block = new ItemRequest(id, input.read("item", ItemSpec.CODEC).orElseGet(ItemSpec::createDefault),
                input.getBooleanOr("consume", false),
                UseLimit.read(input, 0));
        block.confirmText = input.getStringOr("confirm_text", block.confirmText);
        block.confirmYes = input.getStringOr("confirm_yes", block.confirmYes);
        block.confirmNo = input.getStringOr("confirm_no", block.confirmNo);
        block.readBranches(input);
        return block;
    }

    @Override
    public ItemRequest copy() {
        ItemRequest copy = copyExternals(new ItemRequest(id, item.copy(), consume, limit.copy()));
        copy.confirmText = confirmText;
        copy.confirmYes = confirmYes;
        copy.confirmNo = confirmNo;
        for (int i = 0; i < branches.size(); i++) {
            copy.branches.get(i).addAll(copyList(branches.get(i)));
        }
        return copy;
    }
}
