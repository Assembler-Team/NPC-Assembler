package net.to0pa.npc_assembler.impl.compiler;

import net.minecraft.world.entity.EquipmentSlot;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.value.ItemSpec;
import net.to0pa.npc_assembler.impl.block.*;
import com.macuguita.npcasm.Limits;
import com.macuguita.npcasm.Op;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static net.to0pa.npc_assembler.impl.compiler.ValueCompiler.setting;

/**
 * Compiles the blocks that do one thing and go on: each is a call to a host function.
 */
@ApiStatus.Internal
final class ActionCompiler {
    private ActionCompiler() {}

    static boolean isAction(Program block) {
        return block instanceof Trade || block instanceof Walk || block instanceof Wait || block instanceof Sound
                || block instanceof Particle || block instanceof Command || block instanceof EditEquipment
                || block instanceof EditData || block instanceof ScoreboardModify || block instanceof WorldBlock;
    }

    static void compile(Code code, Program block) {
        if (block instanceof Trade trade) {
            run(code, trade(trade));
        } else if (block instanceof Walk walk) {
            run(code, walk(walk));
        } else if (block instanceof Wait wait) {
            run(code, waiting(wait));
        } else if (block instanceof Sound sound) {
            run(code, sound(sound));
        } else if (block instanceof Particle particle) {
            run(code, particle(particle));
        } else if (block instanceof Command command) {
            command(code, command);
        } else if (block instanceof EditEquipment equipment) {
            run(code, equipment(equipment));
        } else if (block instanceof EditData data) {
            run(code, editData(data));
        } else if (block instanceof ScoreboardModify score) {
            run(code, score(score));
        } else if (block instanceof PlaceBlock place) {
            run(code, place(place));
        } else if (block instanceof DestroyBlock destroy) {
            run(code, destroy(destroy));
        } else if (block instanceof WorldInteraction interaction) {
            run(code, interact(interaction));
        } else {
            throw new IllegalArgumentException("Not an action: " + block.kind().key());
        }
    }

    private static void run(Code code, Expr call) {
        int register = code.allocate();
        call.into(code, register);
        code.release(register);
    }

    /**
     * An item setting with its separate amount.
     */
    static Expr item(Program block, ExternalSetting<ItemSpec> itemSetting, ExternalSetting<Double> countSetting,
                     ItemSpec own) {
        Expr item = setting(block, itemSetting, ValueCompiler.item(own));
        if (block.input(itemSetting.key()) == null && block.input(countSetting.key()) == null) {
            return item;
        }
        return Expr.host("npc_assembler:item.with_count", item, setting(block, countSetting, Expr.number(own.count)));
    }

    private static Expr trade(Trade block) {
        List<Expr> offers = new ArrayList<>();
        for (int i = 0; i < Math.min(block.trades.size(), Trade.MAX_TRADES); i++) {
            Trade.Offer offer = block.trades.get(i);
            List<Expr> parts = new ArrayList<>();
            for (Trade.Slot slot : Trade.Slot.values()) {
                parts.add(tradeItem(block, i, offer, slot));
            }
            parts.add(setting(block, Trade.usesSetting(i), Expr.number(offer.maxUses)));
            offers.add(Expr.list(parts));
        }
        return Expr.host("npc_assembler:trade.open", Expr.list(offers));
    }

    // nil for a slot with nothing in it
    private static Expr tradeItem(Trade block, int index, Trade.Offer offer, Trade.Slot slot) {
        ExternalSetting<ItemSpec> itemSetting = Trade.itemSetting(index, slot);
        ExternalSetting<Double> countSetting = Trade.countSetting(index, slot);
        boolean empty = offer.id(slot).isBlank();
        if (empty && block.input(itemSetting.key()) == null) {
            return Expr.constant(null);
        }
        ItemSpec own = new ItemSpec(offer.id(slot), offer.count(slot), offer.data[slot.ordinal()]);
        return item(block, itemSetting, countSetting, own);
    }

    private static Expr walk(Walk block) {
        return Expr.host("npc_assembler:npc.walk",
                setting(block, Walk.X_SETTING, Expr.number(block.x)),
                setting(block, Walk.Y_SETTING, Expr.number(block.y)),
                setting(block, Walk.Z_SETTING, Expr.number(block.z)),
                setting(block, Walk.FOLLOW_SETTING, Expr.constant(block.followPlayer)),
                setting(block, Walk.SPEED_SETTING, Expr.number(block.speed)),
                setting(block, Walk.TELEPORT_SETTING, Expr.constant(block.teleport)),
                setting(block, Walk.WAIT_SETTING, Expr.constant(block.waitArrival)),
                setting(block, Walk.RETURN_SETTING, Expr.constant(block.returnAfter)));
    }

    // an amount of ticks (unit 1) or seconds (unit 20), in ticks, computed inside the VM
    private static Expr duration(Expr amount, Expr unit) {
        Expr clampedAmount = Expr.roundBounded(Expr.clampRange(amount, 0.0, Wait.MAX_AMOUNT, 0.0));
        Expr clampedUnit = Expr.clampRange(unit, 1.0, 20.0, 1.0);
        Optional<Long> staticAmount = Expr.staticInteger(clampedAmount);
        Optional<Double> staticUnit = Expr.staticNumber(clampedUnit);
        if (staticAmount.isPresent() && staticUnit.isPresent()) {
            return Expr.integer(staticAmount.get() * Math.round(staticUnit.get()));
        }
        return Expr.binary(Op.MUL, clampedAmount, clampedUnit);
    }

    // "ticks" (case-insensitive) is 1 tick a unit, anything else seconds (20), also computed inside the VM
    private static Expr unitTicks(Expr unit) {
        Optional<String> fixed = Expr.staticString(unit);
        if (fixed.isPresent()) {
            return Expr.integer(Wait.Unit.fromText(fixed.get()).ticks);
        }
        return (code, register) -> {
            unit.into(code, register);
            int word = code.allocate();
            code.load(word, "ticks");
            code.abc(Op.EQ, register, register, word);
            code.release(word);
            Code.Label ticks = code.label();
            Code.Label done = code.label();
            code.jumpIf(register, ticks);
            Expr.integer(Wait.Unit.SECONDS.ticks).into(code, register);
            code.jump(done);
            code.bind(ticks);
            Expr.integer(Wait.Unit.TICKS.ticks).into(code, register);
            code.bind(done);
        };
    }

    private static Expr waiting(Wait block) {
        Expr ticks = duration(setting(block, Wait.AMOUNT_SETTING, Expr.number(block.amount)),
                unitTicks(setting(block, Wait.UNIT_SETTING, Expr.constant(block.unit.getSerializedName()))));
        return Expr.host("npc_assembler:wait.ticks", ticks,
                setting(block, Wait.FOCUS_SETTING, Expr.constant(block.keepFocus)));
    }

    private static Expr sound(Sound block) {
        return Expr.host("npc_assembler:sound.play",
                setting(block, Sound.SOUND_SETTING, Expr.constant(block.sound)),
                setting(block, Sound.VOLUME_SETTING, Expr.number(block.volume)),
                setting(block, Sound.PITCH_SETTING, Expr.number(block.pitch)),
                Expr.constant(block.target == Sound.Target.EVERYONE));
    }

    private static Expr particle(Particle block) {
        return Expr.host("npc_assembler:particle.spawn",
                setting(block, Particle.PARTICLE_SETTING, Expr.constant(block.particle)),
                setting(block, Particle.X_SETTING, Expr.number(block.x)),
                setting(block, Particle.Y_SETTING, Expr.number(block.y)),
                setting(block, Particle.Z_SETTING, Expr.number(block.z)),
                setting(block, Particle.AMOUNT_SETTING, Expr.number(block.amount)),
                setting(block, Particle.RADIUS_SETTING, Expr.number(block.radius)),
                setting(block, Particle.SPEED_SETTING, Expr.number(block.speed)),
                setting(block, Particle.GRAVITY_SETTING,
                        block.hasGravity() ? Expr.number(block.gravity) : Expr.constant(null)));
    }

    private static void command(Code code, Command block) {
        Expr asPlayer = Expr.constant(block.runAs == Command.RunAs.PLAYER);
        if (block.input(Command.COMMANDS_SETTING.key()) != null) {
            Expr text = setting(block, Command.COMMANDS_SETTING, Expr.constant(String.join("\n", block.commands)));
            run(code, Expr.host("npc_assembler:command.run", text, asPlayer));
            return;
        }
        // batch non-blank lines into one host call when they fit within the string constant limit
        int limit = Limits.DEFAULT.maxStringLength();
        StringBuilder batch = new StringBuilder();
        for (String command : block.commands) {
            if (command.isBlank()) {
                continue;
            }
            if (!batch.isEmpty() && batch.length() + 1 + command.length() > limit) {
                run(code, Expr.host("npc_assembler:command.run", Expr.constant(batch.toString()), asPlayer));
                batch.setLength(0);
            }
            if (!batch.isEmpty()) {
                batch.append('\n');
            }
            batch.append(command);
        }
        if (!batch.isEmpty()) {
            run(code, Expr.host("npc_assembler:command.run", Expr.constant(batch.toString()), asPlayer));
        }
    }

    private static Expr equipment(EditEquipment block) {
        List<Expr> arguments = new ArrayList<>();
        for (EquipmentSlot slot : Equipment.SLOTS) {
            ExternalSetting<ItemSpec> itemSetting = EditEquipment.slotSetting(slot);
            ItemSpec own = block.equipment.get(slot);
            arguments.add(Equipment.isEmpty(own) && block.input(itemSetting.key()) == null
                    ? Expr.constant(null)
                    : item(block, itemSetting, EditEquipment.countSetting(slot), own));
        }
        arguments.add(setting(block, EditEquipment.RESTORE_SETTING, Expr.constant(block.restoreAtEnd)));
        return Expr.host("npc_assembler:npc.equip", arguments.toArray(Expr[]::new));
    }

    private static Expr editData(EditData block) {
        if (block.mode == EditData.Mode.MERGE) {
            return Expr.host("npc_assembler:data.merge", ValueCompiler.self(), Expr.constant(block.data));
        }
        return Expr.host("npc_assembler:data.modify", ValueCompiler.self(), Expr.constant(block.path),
                Expr.constant(block.operation.getSerializedName()), Expr.constant(block.data),
                Expr.integer(block.index));
    }

    private static Expr score(ScoreboardModify block) {
        Expr objective = ValueCompiler.filledText(
                setting(block, ScoreboardModify.OBJECTIVE_SETTING, Expr.constant(block.objective)));
        return Expr.host("npc_assembler:score.change", ValueCompiler.entity(block, block.target, block.uuid), objective,
                Expr.constant(block.operation.getSerializedName()),
                setting(block, ScoreboardModify.AMOUNT_SETTING, Expr.number(block.amount)));
    }

    // the arguments every World block call starts with
    private static List<Expr> position(WorldBlock block) {
        return new ArrayList<>(List.of(
                setting(block, WorldBlock.X_SETTING, Expr.number(block.x)),
                setting(block, WorldBlock.Y_SETTING, Expr.number(block.y)),
                setting(block, WorldBlock.Z_SETTING, Expr.number(block.z))));
    }

    // ...and the ones it ends with
    private static Expr worldCall(String function, WorldBlock block, List<Expr> arguments) {
        Expr restore = setting(block, WorldBlock.RESTORE_SETTING, Expr.constant(block.restore));
        arguments.add(setting(block, WorldBlock.LOOK_SETTING, Expr.constant(block.lookAndSwing)));
        arguments.add(restore);
        Expr delay = Expr.staticBoolean(restore).filter(flag -> !flag).isPresent()
                ? Expr.integer(0)
                : duration(setting(block, WorldBlock.DELAY_SETTING, Expr.number(block.restoreDelay)),
                        unitTicks(setting(block, WorldBlock.UNIT_SETTING, Expr.constant(block.restoreUnit.getSerializedName()))));
        arguments.add(delay);
        return Expr.host(function, arguments.toArray(Expr[]::new));
    }

    private static Expr place(PlaceBlock block) {
        List<Expr> arguments = position(block);
        arguments.add(setting(block, PlaceBlock.BLOCK_SETTING, ValueCompiler.item(block.block)));
        arguments.add(setting(block, PlaceBlock.HELD_SETTING, Expr.constant(block.useHeldItem)));
        arguments.add(setting(block, PlaceBlock.REPLACE_SETTING, Expr.constant(block.replace)));
        return worldCall("npc_assembler:block.place", block, arguments);
    }

    private static Expr destroy(DestroyBlock block) {
        List<Expr> arguments = position(block);
        arguments.add(Expr.constant(block.speed == DestroyBlock.Speed.INSTANT));
        arguments.add(setting(block, DestroyBlock.DROPS_SETTING, Expr.constant(block.drops)));
        return worldCall("npc_assembler:block.destroy", block, arguments);
    }

    private static Expr interact(WorldInteraction block) {
        List<Expr> arguments = position(block);
        arguments.add(Expr.constant(block.click == WorldInteraction.Click.LEFT));
        return worldCall("npc_assembler:block.interact", block, arguments);
    }
}
