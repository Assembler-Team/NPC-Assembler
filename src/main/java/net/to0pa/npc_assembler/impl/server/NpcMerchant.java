package net.to0pa.npc_assembler.impl.server;

import net.minecraft.core.HolderLookup;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.to0pa.npc_assembler.impl.block.Trade;
import net.to0pa.npc_assembler.impl.registry.NpcAssemblerContent;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;

//? if >=1.21 {
import net.minecraft.core.component.DataComponentPredicate;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.trading.ItemCost;

import java.util.Map;
//?}

@ApiStatus.Internal
final class NpcMerchant implements Merchant {
    private final MerchantOffers offers = new MerchantOffers();
    private final Runnable onClose;
    private Player tradingPlayer;
    private boolean closed;

    NpcMerchant(List<Trade.Offer> trades, HolderLookup.Provider registries, Runnable onClose) {
        this.onClose = onClose;
        for (Trade.Offer trade : trades) {
            offer(trade, registries).ifPresent(offers::add);
        }
    }

    boolean hasOffers() {
        return !offers.isEmpty();
    }

    private static Optional<MerchantOffer> offer(Trade.Offer trade, HolderLookup.Provider registries) {
        ItemStack costA = trade.stack(Trade.Slot.COST_A, registries);
        ItemStack costB = trade.stack(Trade.Slot.COST_B, registries);
        ItemStack result = trade.stack(Trade.Slot.RESULT, registries);
        if (costA.isEmpty() || result.isEmpty()) {
            return Optional.empty();
        }
        int uses = Math.max(1, trade.maxUses);
        //? if >=1.21 {
        Optional<ItemCost> second = costB.isEmpty() ? Optional.empty() : Optional.of(cost(costB));
        return Optional.of(new MerchantOffer(cost(costA), second, result, uses, 0, 0f));
        //?} else {
        /*return Optional.of(new MerchantOffer(costA, costB, result, uses, 0, 0f));
         *///?}
    }

    //? if >=1.21 {

    // A price that needs the item and its custom data (other data on the player's item is allowed).
    private static ItemCost cost(ItemStack stack) {
        DataComponentPredicate.Builder predicate = DataComponentPredicate.builder();
        for (Map.Entry<DataComponentType<?>, Optional<?>> entry : stack.getComponentsPatch().entrySet()) {
            entry.getValue().ifPresent(value -> expect(predicate, entry.getKey(), value));
        }
        return new ItemCost(stack.getItemHolder(), stack.getCount(), predicate.build());
    }

    @SuppressWarnings("unchecked")
    private static <T> void expect(DataComponentPredicate.Builder predicate,
                                   DataComponentType<T> type, Object value) {
        predicate.expect(type, (T) value);
    }
    //?}

    @Override
    public void setTradingPlayer(Player player) {
        boolean wasTrading = tradingPlayer != null;
        tradingPlayer = player;
        if (player == null && wasTrading && !closed) {
            closed = true;
            onClose.run();
        }
    }

    @Override
    public @Nullable Player getTradingPlayer() {
        return tradingPlayer;
    }

    @Override
    public MerchantOffers getOffers() {
        return offers;
    }

    @Override
    public void overrideOffers(MerchantOffers offers) {}

    @Override
    public void notifyTrade(MerchantOffer offer) {
        offer.increaseUses();
    }

    @Override
    public void notifyTradeUpdated(ItemStack stack) {}

    @Override
    public int getVillagerXp() {
        return 0;
    }

    @Override
    public void overrideXp(int xp) {}

    @Override
    public boolean showProgressBar() {
        return false;
    }

    @Override
    public SoundEvent getNotifyTradeSound() {
        // not a villager sound: the NPC can be any entity
        return NpcAssemblerContent.SOUND_CONFIRM.get();
    }

    @Override
    public boolean isClientSide() {
        return false;
    }

    //? if >=1.21.2 {
    /*@Override
    public boolean stillValid(Player player) {
        // the default of older versions' merchant menu
        return tradingPlayer == player;
    }
    *///?}
}
