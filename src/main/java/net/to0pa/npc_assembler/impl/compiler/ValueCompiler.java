package net.to0pa.npc_assembler.impl.compiler;

import net.to0pa.npc_assembler.api.value.ItemSpec;
import com.mojang.serialization.Codec;
import net.minecraft.core.Direction;
import net.minecraft.nbt.NbtOps;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.block.ProgramValue;
import net.to0pa.npc_assembler.api.block.ValueBlock;
import net.to0pa.npc_assembler.impl.block.*;
import net.to0pa.npc_assembler.impl.host.BuiltinHost;
import net.to0pa.npc_assembler.impl.host.ItemHandle;
import net.to0pa.npc_assembler.api.bytecode.HostConstant;
import net.to0pa.npc_assembler.impl.vm.Op;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.Locale;

/**
 * Compiles value blocks, and the settings of blocks that they can fill.
 */
@ApiStatus.Internal
final class ValueCompiler {
    private ValueCompiler() {}

    /**
     * A setting of a block: the value block in its hole when there is one of the right type, else {@code own}.
     */
    static Expr setting(Program block, ExternalSetting<?> setting, Expr own) {
        return setting(block, setting, null, own);
    }

    /**
     * @param outer the position hole {@code block} is in, when it is a value block in one
     */
    static Expr setting(Program block, ExternalSetting<?> setting, @Nullable ExternalSetting<?> outer, Expr own) {
        ValueBlock<?> value = block.input(setting.key());
        if (value == null || value.valueType() != setting.type()) {
            return own;
        }
        // like Program.valueOf: a value block in a value block in a position's x / y / z hole is read as in that hole
        ExternalSetting<?> hole = setting.axis() == null && block instanceof ValueBlock<?> && outer != null ? outer : setting;
        Expr compiled = value(value, hole);
        return mayBeNil(value) ? Expr.orElse(compiled, own) : compiled;
    }

    private static boolean mayBeNil(ValueBlock<?> value) {
        return !(value instanceof NumberValue || value instanceof BooleanValue || value instanceof TextValue
                || value instanceof ItemValue || value instanceof BlockValue || value instanceof TimeUnitValue
                || value instanceof RandomValue || value instanceof CalculationValue || value instanceof CompareValue
                || value instanceof NotValue || value instanceof MergeTextValue || value instanceof CompareTextValue
                || value instanceof CompareSlotValue);
    }

    private static Expr value(ValueBlock<?> block, ExternalSetting<?> hole) {
        @Nullable ExternalSetting<?> position = hole.axis() == null ? null : hole;
        if (block instanceof NumberValue number) {
            return Expr.number(number.number);
        }
        if (block instanceof BooleanValue bool) {
            return Expr.constant(bool.value);
        }
        if (block instanceof TextValue text) {
            return Expr.constant(text.text);
        }
        if (block instanceof TimeUnitValue time) {
            return Expr.integer(time.unit.ticks);
        }
        if (block instanceof ItemValue item) {
            return item(item.item);
        }
        if (block instanceof BlockValue named) {
            return Expr.constant(named.item.id);
        }
        if (block instanceof RandomValue random) {
            return Expr.host("std:random_between",
                    setting(random, RandomValue.MIN, position, Expr.number(random.min)),
                    setting(random, RandomValue.MAX, position, Expr.number(random.max)));
        }
        if (block instanceof CalculationValue calculation) {
            return calculation(calculation, position);
        }
        if (block instanceof CompareValue compare) {
            return Expr.host("std:compare_numbers",
                    setting(compare, TwoNumberValue.FIRST, position, Expr.number(0)),
                    setting(compare, TwoNumberValue.SECOND, position, Expr.number(0)),
                    Expr.constant(compare.comparison.symbol));
        }
        if (block instanceof NotValue not) {
            return Expr.unary(Op.NOT, setting(not, NotValue.INPUT, position, Expr.constant(false)));
        }
        if (block instanceof MergeTextValue merge) {
            Expr merged = Expr.concat(
                    setting(merge, MergeTextValue.FIRST, position, Expr.constant("")),
                    setting(merge, MergeTextValue.SECOND, position, Expr.constant("")));
            return Expr.host("std:truncate", merged, Expr.integer(TextValue.MAX_LENGTH));
        }
        if (block instanceof CompareTextValue compare) {
            return compareTexts(compare, position);
        }
        if (block instanceof CompareSlotValue compare) {
            return compareSlots(compare, position);
        }
        if (block instanceof ScoreboardValue score) {
            return score.isValid() ? Expr.host("npc_assembler:score.get", entity(score.target),
                    Expr.host("std:fill", Expr.constant(score.objective))) : Expr.constant(null);
        }
        if (block instanceof DataValue data) {
            return data(data);
        }
        if (block instanceof EntityPositionValue at) {
            Direction.Axis axis = at.axisIn(hole);
            if (axis == null) {
                return Expr.constant(null);
            }
            return Expr.host("npc_assembler:entity.coordinate", entity(at.target),
                    Expr.constant(axis.getName()), Expr.constant(hole.axis() == axis));
        }
        if (block instanceof GetBlockValue get) {
            return Expr.host("npc_assembler:block.get",
                    setting(get, GetBlockValue.X_SETTING, position, Expr.number(get.x)),
                    setting(get, GetBlockValue.Y_SETTING, position, Expr.number(get.y)),
                    setting(get, GetBlockValue.Z_SETTING, position, Expr.number(get.z)));
        }
        return addonValue(block, position);
    }

    // a value block of an addon writes its own code
    private static Expr addonValue(ValueBlock<?> block, @Nullable ExternalSetting<?> position) {
        return (code, register) -> {
            int free = code.allocate();
            code.release(free);
            AddonCompiler compiler = AddonCompiler.forValue(code, block, position);
            ProgramValue value = block.compileValue(compiler);
            if (value == null) {
                code.load(register, null);
            } else {
                code.abc(Op.MOVE, register, compiler.register(value), 0);
            }
            code.release(free);
        };
    }

    private static Expr calculation(CalculationValue block, @Nullable ExternalSetting<?> position) {
        Expr first = setting(block, TwoNumberValue.FIRST, position, Expr.number(0));
        Expr second = setting(block, TwoNumberValue.SECOND, position, Expr.number(0));
        Expr result = switch (block.operator) {
            case ADD -> Expr.binary(Op.ADD, first, second);
            case SUBTRACT -> Expr.binary(Op.SUB, first, second);
            case MULTIPLY -> Expr.binary(Op.MUL, first, second);
            // these two give 0 when dividing by 0, and the remainder keeps the sign of the first number
            case DIVIDE -> Expr.host("std:divide", first, second);
            case REMAINDER -> Expr.host("std:remainder", first, second);
            case POWER -> Expr.host("std:power", first, second);
        };
        return Expr.host("std:clamp_number", result);
    }

    private static Expr compareTexts(CompareTextValue block, @Nullable ExternalSetting<?> position) {
        Expr first = Expr.host("npc_assembler:text.plain",
                setting(block, CompareTextValue.FIRST, position, Expr.constant("")));
        Expr second = Expr.host("npc_assembler:text.plain",
                setting(block, CompareTextValue.SECOND, position, Expr.constant("")));
        return switch (block.comparison) {
            case EQUAL -> Expr.binary(Op.EQ, first, second);
            case NOT_EQUAL -> Expr.unary(Op.NOT, Expr.binary(Op.EQ, first, second));
            case CONTAINS -> Expr.host("std:contains", first, second);
            case STARTS_WITH -> Expr.host("std:starts_with", first, second);
            case ENDS_WITH -> Expr.host("std:ends_with", first, second);
        };
    }

    private static Expr compareSlots(CompareSlotValue block, @Nullable ExternalSetting<?> position) {
        ExternalSetting<?> first = block.externalSettings().get(0);
        ExternalSetting<?> second = block.externalSettings().get(1);
        // an empty hole never matches
        Expr a = setting(block, first, position, Expr.constant(null));
        Expr b = setting(block, second, position, Expr.constant(null));
        return block.items
                ? Expr.host("npc_assembler:item.matches", a, b, Expr.constant(block.checkData))
                : Expr.host("npc_assembler:block.same", a, b);
    }

    private static Expr data(DataValue block) {
        Expr entity = entity(block.target);
        Expr path = Expr.constant(block.path);
        return switch (block.returns) {
            case LOGIC -> Expr.host("npc_assembler:data.test", entity, path,
                    Expr.constant(block.check.getSerializedName()), Expr.constant(block.value));
            case NUMBER -> Expr.host("npc_assembler:data.number", entity, path);
            case TEXT -> Expr.host("npc_assembler:data.text", entity, path);
        };
    }

    /**
     * The NPC (nil when a program is tested without one) or the player.
     */
    static Expr entity(DataCondition.Target target) {
        return target == DataCondition.Target.PLAYER ? player() : self();
    }

    static Expr player() {
        return Expr.global(BuiltinHost.PLAYER);
    }

    static Expr self() {
        return Expr.global(BuiltinHost.SELF);
    }

    static Expr item(ItemSpec item) {
        return Expr.constant(new HostConstant(ItemHandle.KIND, encode(ItemSpec.CODEC, item).toString()));
    }

    private static <T> Object encode(Codec<T> codec, T value) {
        return codec.encodeStart(NbtOps.INSTANCE, value).result().orElseThrow(
                () -> new IllegalStateException("Cannot save " + value.getClass().getSimpleName().toLowerCase(Locale.ROOT)));
    }
}
