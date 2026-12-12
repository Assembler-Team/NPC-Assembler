package net.to0pa.npc_assembler.impl.host;

import net.to0pa.npc_assembler.api.BlockContext;
import net.to0pa.npc_assembler.impl.block.ItemSpec;
import net.to0pa.npc_assembler.impl.block.Trade;
import net.to0pa.npc_assembler.impl.network.clientbound.ClientboundItemPopup;
import net.to0pa.npc_assembler.vm.HostObject;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;
import java.util.random.RandomGenerator;
import java.util.Optional;

/**
 * The {@link HostContext} of a dialog in the game, on top of the {@link BlockContext} the blocks use today. Showing
 * and hiding the dialog box is left to whoever owns the connection to the client.
 */
@ApiStatus.Internal
public abstract class MinecraftHostContext implements HostContext {
    private final BlockContext context;

    protected MinecraftHostContext(BlockContext context) {
        this.context = context;
    }

    public BlockContext blockContext() {
        return context;
    }

    /**
     * Opens the trading screen.
     *
     * @return tells when the player closed it, empty when it did not open (no valid trades)
     */
    public abstract Optional<BooleanSupplier> openTrades(List<Trade.Offer> offers);

    /**
     * Ends the dialog, and with it the program.
     */
    public abstract void end();

    @Override
    public String formatText(String text, Map<String, String> variables) {
        return context.fillText(text, variables);
    }

    @Override
    public HostObject player() {
        return new EntityObject(context.player());
    }

    @Override
    public @Nullable HostObject self() {
        return context.npc() == null ? null : new EntityObject(context.npc());
    }

    @Override
    public String fill(String text) {
        return context.fill(text);
    }

    @Override
    public RandomGenerator random() {
        return ThreadLocalRandom.current();
    }

    @Override
    public int usesByPlayer(String key) {
        return context.usesByPlayer(key);
    }

    @Override
    public int usesByEveryone(String key) {
        return context.usesByEveryone(key);
    }

    @Override
    public void addUse(String key) {
        context.addUse(key);
    }

    @Override
    public ItemHandle item(String id, int count) {
        return new ItemObject(new ItemSpec(id, count, null));
    }

    // every ItemHandle in the game is an ItemObject
    private static ItemSpec spec(ItemHandle item, int count) {
        return ((ItemObject) item).spec(count);
    }

    @Override
    public String itemName(ItemHandle item) {
        return spec(item, item.count()).name(context.level().registryAccess());
    }

    @Override
    public int countItems(ItemHandle item) {
        return spec(item, item.count()).countIn(context.player());
    }

    @Override
    public boolean giveItems(ItemHandle item, int count) {
        return spec(item, count).giveTo(context.player());
    }

    @Override
    public boolean takeItems(ItemHandle item, int count) {
        return spec(item, count).takeFrom(context.player());
    }

    @Override
    public void showItemPopup(PopupKind kind, ItemHandle item, int count) {
        ClientboundItemPopup.Kind shown = switch (kind) {
            case MISSING -> ClientboundItemPopup.Kind.MISSING;
            case HAS_ITEMS -> ClientboundItemPopup.Kind.HAS_ITEMS;
            case GIFT -> ClientboundItemPopup.Kind.GIFT;
        };
        ClientboundItemPopup.send(context.player(), shown, spec(item, count));
    }
}
