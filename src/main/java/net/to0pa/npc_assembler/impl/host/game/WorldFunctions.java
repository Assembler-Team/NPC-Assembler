package net.to0pa.npc_assembler.impl.host.game;

import net.to0pa.npc_assembler.impl.block.DestroyBlock;
import net.to0pa.npc_assembler.impl.block.GetBlockValue;
import net.to0pa.npc_assembler.impl.block.PlaceBlock;
import net.to0pa.npc_assembler.impl.block.WorldBlock;
import net.to0pa.npc_assembler.impl.block.WorldInteraction;
import net.to0pa.npc_assembler.impl.host.ItemObject;
import net.to0pa.npc_assembler.impl.host.MinecraftHostContext;
import net.to0pa.npc_assembler.impl.host.Suspension;
import net.to0pa.npc_assembler.impl.vm.host.Effect;
import net.to0pa.npc_assembler.impl.vm.host.HostFunction;
import net.to0pa.npc_assembler.impl.vm.host.HostRegistry;
import net.to0pa.npc_assembler.impl.vm.host.HostResult;
import net.to0pa.npc_assembler.impl.vm.host.Type;
import org.jetbrains.annotations.ApiStatus;

import java.util.function.BooleanSupplier;

import static net.to0pa.npc_assembler.impl.host.game.Functions.function;
import java.util.Optional;
import net.to0pa.npc_assembler.api.value.ItemSpec;

/**
 * The NPC acting on a block. Each call ends with: whether the NPC turns and swings, whether it is all undone once
 * the dialog ends, and how many ticks after that.
 */
@ApiStatus.Internal
public final class WorldFunctions {
    private WorldFunctions() {}

    public static void register(HostRegistry<MinecraftHostContext> registry) {
        // what: an item, or the id of a block (for those without an item, like water)
        registry.register(shared(position("block.place")
                .description("The NPC places a block: an item, or the id of a block.")
                .param("what", Type.ANY).param("use_held_item", Type.BOOL).param("replace", Type.BOOL))
                .impl((context, args) -> {
                    ItemSpec what = args[3] instanceof ItemObject item ? item.spec(item.count())
                            : PlaceBlock.named((String) Type.STR.coerce(args[3]));
                    PlaceBlock.place(context.blockContext(), coordinates(args), options(args, 6),
                            new PlaceBlock.Placement(what, (Boolean) args[4], (Boolean) args[5]));
                    return HostResult.nil();
                }));
        registry.register(shared(position("block.destroy")
                .description("The NPC breaks a block, at once or as a player would, and waits until it is broken.")
                .param("instant", Type.BOOL).param("drops", Type.BOOL))
                .impl((context, args) -> {
                    DestroyBlock.Speed speed = (Boolean) args[3]
                            ? DestroyBlock.Speed.INSTANT : DestroyBlock.Speed.SURVIVAL;
                    Optional<BooleanSupplier> broken = DestroyBlock.destroy(context.blockContext(), coordinates(args),
                            options(args, 5), new DestroyBlock.Breaking(speed, (Boolean) args[4]));
                    if (broken.isEmpty()) {
                        return HostResult.nil();
                    }
                    context.hideDialog(true);
                    return HostResult.suspend(new Suspension.Until(broken.get()));
                }));
        registry.register(shared(position("block.interact")
                .description("The NPC clicks a block.").param("left_click", Type.BOOL))
                .impl((context, args) -> {
                    WorldInteraction.interact(context.blockContext(), coordinates(args), options(args, 4),
                            (Boolean) args[3] ? WorldInteraction.Click.LEFT : WorldInteraction.Click.RIGHT);
                    return HostResult.nil();
                }));
        registry.register(position("block.get", Effect.READ)
                .description("The id of the block at a position, nil when it is not loaded.").returns(Type.STR.orNil())
                .impl((context, args) -> GetBlockValue.blockAt(context.blockContext(), coordinates(args))
                        .map(HostResult::value)
                        .orElseGet(HostResult::nil)));
    }

    private static HostFunction.Builder<MinecraftHostContext> position(String name) {
        return position(name, Effect.WRITE);
    }

    private static HostFunction.Builder<MinecraftHostContext> position(String name, Effect effect) {
        return function(name, effect).param("x", Type.NUM).param("y", Type.NUM).param("z", Type.NUM);
    }

    private static HostFunction.Builder<MinecraftHostContext> shared(HostFunction.Builder<MinecraftHostContext> builder) {
        return builder.param("look_and_swing", Type.BOOL).param("restore", Type.BOOL).param("restore_delay", Type.INT);
    }

    private static WorldBlock.Position coordinates(Object[] args) {
        return new WorldBlock.Position((Double) args[0], (Double) args[1], (Double) args[2]);
    }

    private static WorldBlock.Options options(Object[] args, int first) {
        int delay = (int) Math.max(0, Math.min((Long) args[first + 2], Integer.MAX_VALUE));
        return new WorldBlock.Options((Boolean) args[first], (Boolean) args[first + 1], delay);
    }
}
