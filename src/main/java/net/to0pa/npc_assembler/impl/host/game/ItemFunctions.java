package net.to0pa.npc_assembler.impl.host.game;

import net.to0pa.npc_assembler.impl.block.CompareSlotValue;
import net.to0pa.npc_assembler.api.value.ItemSpec;
import net.to0pa.npc_assembler.impl.block.Trade;
import net.to0pa.npc_assembler.impl.host.ItemObject;
import net.to0pa.npc_assembler.impl.host.MinecraftHostContext;
import net.to0pa.npc_assembler.impl.host.Suspension;
import com.macuguita.npcasm.ValueList;
import com.macuguita.npcasm.VmFault;
import com.macuguita.npcasm.host.Effect;
import com.macuguita.npcasm.host.HostRegistry;
import com.macuguita.npcasm.host.HostResult;
import com.macuguita.npcasm.host.Type;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import static net.to0pa.npc_assembler.impl.host.game.Functions.ITEM;
import static net.to0pa.npc_assembler.impl.host.game.Functions.function;
import static net.to0pa.npc_assembler.impl.host.game.Functions.item;

@ApiStatus.Internal
public final class ItemFunctions {
    private ItemFunctions() {}

    public static void register(HostRegistry<MinecraftHostContext> registry) {
        registry.register(function("item.with_count", Effect.PURE)
                .description("The same item with another amount.")
                .param("item", ITEM).param("count", Type.NUM).returns(ITEM)
                .impl((context, args) -> {
                    ItemSpec item = item(args.raw(0)).orElseThrow();
                    double count = args.number(1);
                    if (!Double.isNaN(count)) {
                        item.count = ItemSpec.clampCount((int) Math.round(Math.min(count, ItemSpec.MAX_COUNT)));
                    }
                    return HostResult.value(new ItemObject(item));
                }));
        // nil (an empty slot) never matches
        registry.register(function("item.matches", Effect.READ)
                .description("Whether both are the same item; with check_data also the same data. An empty slot never matches.")
                .param("first", ITEM.orNil()).param("second", ITEM.orNil()).param("check_data", Type.BOOL)
                .returns(Type.BOOL)
                .impl((context, args) -> {
                    Optional<ItemSpec> first = item(args.raw(0));
                    Optional<ItemSpec> second = item(args.raw(1));
                    if (first.isEmpty() || second.isEmpty()) {
                        return HostResult.value(false);
                    }
                    return HostResult.value(args.bool(2)
                            ? CompareSlotValue.sameItemAndData(first.get(), second.get(), context.blockContext())
                            : Trade.sameId(first.get().id, second.get().id));
                }));
        registry.register(function("block.same", Effect.PURE)
                .description("Whether two block ids name the same block.")
                .param("first", Type.STR.orNil()).param("second", Type.STR.orNil()).returns(Type.BOOL)
                .impl((context, args) -> {
                    Optional<String> first = args.optionalString(0);
                    Optional<String> second = args.optionalString(1);
                    return HostResult.value(first.isPresent() && second.isPresent()
                            && Trade.sameId(first.get(), second.get()));
                }));
        // each trade is a list: cost, second cost or nil, result, uses
        registry.register(function("trade.open", Effect.WRITE)
                .description("Opens a trading screen and waits until it is closed. Each trade is a list of cost, second cost or nil, result and uses.")
                .param("trades", Type.listOf(Type.listOf(Type.ANY)))
                .impl((context, args) -> context.openTrades(offers(args.list(0)))
                        .map(closed -> HostResult.suspend(new Suspension.Until(closed)))
                        .orElseGet(HostResult::nil)));
    }

    private static List<Trade.Offer> offers(ValueList trades) {
        if (trades.size() > Trade.MAX_TRADES) {
            throw new VmFault("at most " + Trade.MAX_TRADES + " trades");
        }
        List<Trade.Offer> offers = new ArrayList<>(trades.size());
        for (int i = 0; i < trades.size(); i++) {
            ValueList trade = (ValueList) Objects.requireNonNull(trades.get(i));
            if (trade.size() != 4) {
                throw new VmFault("a trade is a list of cost, second cost, result and uses");
            }
            Optional<ItemSpec> cost = item(ITEM.orNil().coerce(trade.get(0)));
            Optional<ItemSpec> second = item(ITEM.orNil().coerce(trade.get(1)));
            Optional<ItemSpec> result = item(ITEM.orNil().coerce(trade.get(2)));
            double uses = Objects.requireNonNull(Type.NUM.coerce(trade.get(3)));
            Trade.Offer offer = new Trade.Offer(
                    cost.map(spec -> spec.id).orElse(""),
                    cost.map(spec -> Trade.clampCount(spec.count)).orElse(1),
                    second.map(spec -> spec.id).orElse(""),
                    second.map(spec -> Trade.clampCount(spec.count)).orElse(1),
                    result.map(spec -> spec.id).orElse(""),
                    result.map(spec -> Trade.clampCount(spec.count)).orElse(1),
                    (int) Math.round(Math.max(1, Math.min(uses, Trade.MAX_USES))));
            List<Optional<ItemSpec>> items = List.of(cost, second, result);
            for (Trade.Slot slot : Trade.Slot.values()) {
                offer.data[slot.ordinal()] = items.get(slot.ordinal()).map(item -> item.data).orElse(null);
            }
            offers.add(offer);
        }
        return offers;
    }
}
