package net.to0pa.npc_assembler.impl.compiler;

import net.minecraft.core.Direction;
import net.minecraft.nbt.NbtOps;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.block.ProgramValue;
import net.to0pa.npc_assembler.api.block.ValueBlock;
import com.macuguita.npcasm.HostConstant;
import net.to0pa.npc_assembler.api.value.ItemSpec;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.block.*;
import net.to0pa.npc_assembler.impl.host.BuiltinHost;
import net.to0pa.npc_assembler.impl.host.ItemHandle;
import com.macuguita.assembler_core.api.text.RichText;
import com.macuguita.npcasm.Op;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;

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
        if (value == null || !setting.type().accepts(value.valueType())) {
            return own;
        }
        // like Program.valueOf: a value block in a value block in a position's x / y / z hole is read as in that hole
        ExternalSetting<?> hole = setting.axis() == null && block instanceof ValueBlock<?> && outer != null ? outer : setting;
        Expr compiled = value(value, hole);
        return mayBeNil(value) ? Expr.orElse(compiled, own) : compiled;
    }

    private static boolean mayBeNil(ValueBlock<?> value) {
        return !(value instanceof NumberValue || value instanceof BooleanValue || value instanceof TextValue
                || value instanceof ItemValue || value instanceof BlockValue
                || value instanceof RandomValue || value instanceof CalculationValue || value instanceof MathValue || value instanceof CompareValue
                || value instanceof NotValue || value instanceof LogicGateValue || value instanceof IsEmptyValue || value instanceof MergeTextValue
                || value instanceof CompareTextValue || value instanceof CompareSlotValue
                || value instanceof ConvertTextValue);
    }

    private static Expr value(ValueBlock<?> block, ExternalSetting<?> hole) {
        ExternalSetting<?> position = hole.axis() == null ? null : hole;
        if (block instanceof NumberValue number) {
            return Expr.number(number.number);
        }
        if (block instanceof BooleanValue bool) {
            return Expr.constant(bool.value);
        }
        if (block instanceof TextValue text) {
            return Expr.constant(text.text);
        }
        if (block instanceof ItemValue item) {
            return item(item.item);
        }
        if (block instanceof BlockValue named) {
            return Expr.constant(named.item.id);
        }
        if (block instanceof RandomValue random) {
            return randomNumber(random, position);
        }
        if (block instanceof CalculationValue calculation) {
            return calculation(calculation, position);
        }
        if (block instanceof MathValue math) {
            return math(math, position);
        }
        if (block instanceof CompareValue compare) {
            return Expr.compareNumbers(compare.comparison,
                    setting(compare, TwoNumberValue.FIRST, position, Expr.number(0)),
                    setting(compare, TwoNumberValue.SECOND, position, Expr.number(0)));
        }
        if (block instanceof NotValue not) {
            Expr operand = setting(not, NotValue.INPUT, position, Expr.constant(false));
            return Expr.staticBoolean(operand)
                    .map(constant -> Expr.constant(!constant))
                    .orElseGet(() -> Expr.unary(Op.NOT, operand));
        }
        if (block instanceof LogicGateValue gate) {
            return Expr.logicGate(gate.and,
                    setting(gate, LogicGateValue.FIRST, position, Expr.constant(false)),
                    setting(gate, LogicGateValue.SECOND, position, Expr.constant(false)));
        }
        if (block instanceof IsEmptyValue empty) {
            return isEmpty(empty, position);
        }
        if (block instanceof ConvertTextValue convert) {
            return convertToText(convert, position);
        }
        if (block instanceof SlotNameValue name) {
            return Expr.host(name.items ? "npc_assembler:item.translated_name" : "npc_assembler:block.translated_name",
                    setting(name, name.input(), position, Expr.constant(null)));
        }
        if (block instanceof IdToSlotValue convert) {
            return Expr.host(convert.items ? "npc_assembler:item.by_id" : "npc_assembler:block.by_id",
                    setting(convert, IdToSlotValue.INPUT, position, Expr.constant(null)));
        }
        if (block instanceof GetVariable variable) {
            return getVariable(variable);
        }
        if (block instanceof EntityUuidValue uuid) {
            return Expr.host("npc_assembler:entity.uuid", uuid.player ? player() : self());
        }
        if (block instanceof MergeTextValue merge) {
            return mergeText(merge, position);
        }
        if (block instanceof CompareTextValue compare) {
            return compareTexts(compare, position);
        }
        if (block instanceof CompareSlotValue compare) {
            return compareSlots(compare, position);
        }
        if (block instanceof ScoreboardValue score) {
            if (!score.isValid()) {
                return Expr.constant(null);
            }
            Expr objective = filledText(setting(score, ScoreboardValue.OBJECTIVE_SETTING, Expr.constant(score.objective)));
            return Expr.host("npc_assembler:score.get", entity(score, score.target, score.uuid), objective);
        }
        if (block instanceof DataValue data) {
            return data(data);
        }
        if (block instanceof EntityPositionValue at) {
            Direction.Axis axis = at.axisIn(hole);
            if (axis == null) {
                return Expr.constant(null);
            }
            return Expr.host("npc_assembler:entity.coordinate", entity(at, at.target, at.uuid),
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
                int source = compiler.register(value);
                if (source != register) {
                    code.abc(Op.MOVE, register, source, 0);
                }
            }
            code.release(free);
        };
    }

    private static Expr getVariable(GetVariable variable) {
        if (variable.global) {
            // anyone can store anything under a global name: check its runtime type inside the VM
            return Expr.ofType(Expr.host("npc_assembler:global.get", variableName(variable)), variable.valueType());
        }
        return Expr.variable(variable.name, variableName(variable), variable.valueType());
    }

    // the name of a Set / Get variable block: the Text in its hole when external, else the name typed in it
    static Expr variableName(Program block) {
        String own = block instanceof SetVariable set ? set.name : ((GetVariable) block).name;
        return setting(block, SetVariable.NAME_SETTING, Expr.constant(own));
    }

    private static Expr randomNumber(RandomValue block, @Nullable ExternalSetting<?> position) {
        Expr min = Expr.roundBounded(Expr.clampNumber(setting(block, RandomValue.MIN, position, Expr.number(block.min))));
        Expr max = Expr.roundBounded(Expr.clampNumber(setting(block, RandomValue.MAX, position, Expr.number(block.max))));
        // std:random_int gives an int; adding 0.0 keeps Number blocks consistently Double
        return Expr.binary(Op.ADD, Expr.host("std:random_int", min, max), Expr.number(0.0));
    }

    private static Expr calculation(CalculationValue block, @Nullable ExternalSetting<?> position) {
        Expr first = setting(block, TwoNumberValue.FIRST, position, Expr.number(0));
        Expr second = setting(block, TwoNumberValue.SECOND, position, Expr.number(0));
        Optional<Double> leftStatic = Expr.staticNumber(first);
        Optional<Double> rightStatic = Expr.staticNumber(second);
        if (leftStatic.isPresent() && rightStatic.isPresent()) {
            double left = leftStatic.get();
            double right = rightStatic.get();
            double raw = switch (block.operator) {
                case ADD -> left + right;
                case SUBTRACT -> left - right;
                case MULTIPLY -> left * right;
                case DIVIDE -> right == 0 ? 0.0 : left / right;
                case REMAINDER -> right == 0 ? 0.0 : left % right;
                case POWER -> Math.pow(left, right);
            };
            return Expr.clampNumber(Expr.number(raw));
        }
        Expr result = switch (block.operator) {
            case ADD -> Expr.binary(Op.ADD, first, second);
            case SUBTRACT -> Expr.binary(Op.SUB, first, second);
            case MULTIPLY -> Expr.binary(Op.MUL, first, second);
            case DIVIDE -> Expr.safeDivide(first, second);
            case REMAINDER -> Expr.safeRemainder(first, second);
            case POWER -> Expr.binary(Op.POW, first, second);
        };
        return Expr.clampNumber(result);
    }

    private static Expr math(MathValue block, @Nullable ExternalSetting<?> position) {
        Expr input = setting(block, MathValue.INPUT, position, Expr.number(0));
        Optional<Double> constant = Expr.staticNumber(input);
        if (constant.isPresent()) {
            return Expr.number(NumberValue.clamp(block.function.apply(constant.get())));
        }
        // the number in the hole is already within the Number range, and none of these leave it
        return switch (block.function) {
            case SQUARE_ROOT -> Expr.host("std:sqrt", input);
            case ABSOLUTE -> Expr.host("std:abs", input);
            // std:floor / ceil / round give an int; adding 0.0 keeps Number blocks consistently Double
            case FLOOR -> Expr.binary(Op.ADD, Expr.host("std:floor", input), Expr.number(0.0));
            case CEIL -> Expr.binary(Op.ADD, Expr.host("std:ceil", input), Expr.number(0.0));
            case ROUND -> Expr.binary(Op.ADD, Expr.host("std:round", input), Expr.number(0.0));
        };
    }

    private static Expr mergeText(MergeTextValue merge, @Nullable ExternalSetting<?> position) {
        Expr first = setting(merge, MergeTextValue.FIRST, position, Expr.constant(""));
        Expr second = setting(merge, MergeTextValue.SECOND, position, Expr.constant(""));
        Optional<String> leftStatic = Expr.staticString(first);
        Optional<String> rightStatic = Expr.staticString(second);
        if (leftStatic.isPresent() && rightStatic.isPresent()) {
            String combined = leftStatic.get() + rightStatic.get();
            if (combined.length() > TextValue.MAX_LENGTH) {
                combined = combined.substring(0, TextValue.MAX_LENGTH);
            }
            return Expr.constant(combined);
        }
        return Expr.host("std:truncate", Expr.concat(first, second), Expr.integer(TextValue.MAX_LENGTH));
    }

    private static Expr isEmpty(IsEmptyValue block, @Nullable ExternalSetting<?> position) {
        ValueBlock<?> input = block.input(IsEmptyValue.INPUT.key());
        if (input == null || !IsEmptyValue.INPUT.type().accepts(input.valueType())) {
            return Expr.constant(true);
        }
        if (!mayBeNil(input)) {
            return Expr.constant(false);
        }
        Expr compiled = value(input, position == null ? IsEmptyValue.INPUT : position);
        return Expr.binary(Op.EQ, compiled, Expr.constant(null));
    }

    private static Expr convertToText(ConvertTextValue block, @Nullable ExternalSetting<?> position) {
        ValueBlock<?> input = block.input(ConvertTextValue.INPUT.key());
        if (input == null || !ConvertTextValue.INPUT.type().accepts(input.valueType())) {
            return Expr.constant("");
        }
        if (input instanceof ItemValue item) {
            return Expr.constant(item.item.id);
        }
        ValueType<?> inputType = input.valueType();
        Expr compiled = value(input, position == null ? ConvertTextValue.INPUT : position);
        if (inputType == ValueType.TEXT || inputType == ValueType.BLOCK) {
            return mayBeNil(input) ? Expr.orElse(compiled, Expr.constant("")) : compiled;
        }
        if (inputType == ValueType.NUMBER || inputType == ValueType.BOOLEAN) {
            if (!mayBeNil(input)) {
                return Expr.toText(compiled);
            }
            return (code, register) -> {
                compiled.into(code, register);
                int nil = code.allocate();
                code.load(nil, null);
                code.abc(Op.EQ, nil, register, nil);
                Code.Label present = code.label();
                Code.Label done = code.label();
                code.jumpUnless(nil, present);
                code.release(nil);
                code.load(register, "");
                code.jump(done);
                code.bind(present);
                code.abc(Op.CONCAT, register, register, 1);
                code.bind(done);
            };
        }
        if (inputType == ValueType.ITEM) {
            if (!mayBeNil(input)) {
                return Expr.host("npc_assembler:item.id", compiled);
            }
            return (code, register) -> {
                compiled.into(code, register);
                int nil = code.allocate();
                code.load(nil, null);
                code.abc(Op.EQ, nil, register, nil);
                Code.Label present = code.label();
                Code.Label done = code.label();
                code.jumpUnless(nil, present);
                code.release(nil);
                code.load(register, "");
                code.jump(done);
                code.bind(present);
                Expr.host("npc_assembler:item.id", Expr.register(register)).into(code, register);
                code.bind(done);
            };
        }
        if (inputType == ValueType.ANY) {
            return (code, register) -> {
                compiled.into(code, register);
                int kind = code.allocate();
                int check = code.allocate();
                code.abc(Op.TYPEOF, kind, register, 0);
                Code.Label done = code.label();
                Code.Label primitive = code.label();
                Code.Label notPrimitive = code.label();
                Code.Label notItem = code.label();
                code.load(check, "str");
                code.abc(Op.EQ, check, kind, check);
                code.jumpIf(check, done);
                for (String tag : List.of("num", "int", "bool")) {
                    code.load(check, tag);
                    code.abc(Op.EQ, check, kind, check);
                    code.jumpIf(check, primitive);
                }
                code.jump(notPrimitive);
                code.bind(primitive);
                code.abc(Op.CONCAT, register, register, 1);
                code.jump(done);
                code.bind(notPrimitive);
                code.load(check, ItemHandle.KIND);
                code.abc(Op.EQ, check, kind, check);
                code.jumpUnless(check, notItem);
                code.release(kind);
                Expr.host("npc_assembler:item.id", Expr.register(register)).into(code, register);
                code.jump(done);
                code.bind(notItem);
                code.load(register, "");
                code.bind(done);
                code.release(kind);
            };
        }
        return Expr.constant("");
    }

    private static Expr plainText(Expr text) {
        return Expr.staticString(text)
                .map(constant -> Expr.constant(RichText.plain(constant)))
                .orElseGet(() -> Expr.host("npc_assembler:text.plain", text));
    }

    private static Expr compareTexts(CompareTextValue block, @Nullable ExternalSetting<?> position) {
        Expr first = plainText(setting(block, CompareTextValue.FIRST, position, Expr.constant("")));
        Expr second = plainText(setting(block, CompareTextValue.SECOND, position, Expr.constant("")));
        Optional<String> leftStatic = Expr.staticString(first);
        Optional<String> rightStatic = Expr.staticString(second);
        if (leftStatic.isPresent() && rightStatic.isPresent()) {
            String left = leftStatic.get();
            String right = rightStatic.get();
            boolean result = switch (block.comparison) {
                case EQUAL -> left.equals(right);
                case NOT_EQUAL -> !left.equals(right);
                case CONTAINS -> left.contains(right);
                case STARTS_WITH -> left.startsWith(right);
                case ENDS_WITH -> left.endsWith(right);
            };
            return Expr.constant(result);
        }
        return switch (block.comparison) {
            case EQUAL -> Expr.binary(Op.EQ, first, second);
            case NOT_EQUAL -> Expr.unary(Op.NOT, Expr.binary(Op.EQ, first, second));
            case CONTAINS -> Expr.host("std:contains", first, second);
            case STARTS_WITH -> Expr.host("std:starts_with", first, second);
            case ENDS_WITH -> Expr.host("std:ends_with", first, second);
        };
    }

    private static Expr compareSlots(CompareSlotValue block, @Nullable ExternalSetting<?> position) {
        ExternalSetting<?> firstSetting = block.externalSettings().get(0);
        ExternalSetting<?> secondSetting = block.externalSettings().get(1);
        // an empty hole never matches
        Expr first = setting(block, firstSetting, position, Expr.constant(null));
        Expr second = setting(block, secondSetting, position, Expr.constant(null));
        return block.items
                ? Expr.host("npc_assembler:item.matches", first, second, Expr.constant(block.checkData))
                : Expr.host("npc_assembler:block.same", first, second);
    }

    private static Expr data(DataValue block) {
        Expr entity = entity(block, block.target, block.uuid);
        Expr path = setting(block, DataValue.PATH_SETTING, Expr.constant(block.path));
        return switch (block.returns) {
            case LOGIC -> Expr.host("npc_assembler:data.test", entity, path,
                    Expr.constant(block.check.getSerializedName()),
                    block.check.needsValue() ? setting(block, DataValue.VALUE_SETTING, Expr.constant(block.value)) : Expr.constant(""));
            case NUMBER -> Expr.host("npc_assembler:data.number", entity, path);
            case TEXT -> Expr.host("npc_assembler:data.text", entity, path);
        };
    }

    static Expr filledText(Expr text) {
        return Expr.isPlainText(text) ? text : Expr.host("std:fill", text);
    }

    /**
     * The entity a block with an Entity choice works on: the NPC (nil when a program is tested without one), the
     * player, or the entity with the custom UUID (nil when none is loaded). When the choice is external, the value
     * block in its hole decides: NPC UUID / Player UUID give the NPC / the player, any other Text value is a UUID.
     */
    static Expr entity(Program block, DataCondition.Target target, String uuid) {
        ValueBlock<?> value = block.input(DataCondition.ENTITY_SETTING.key());
        if (value instanceof EntityUuidValue entity) {
            return entity.player ? player() : self();
        }
        if (value != null && DataCondition.ENTITY_SETTING.type().accepts(value.valueType())) {
            // a Text value that finds nothing gives nil: no entity
            return Expr.host("npc_assembler:entity.by_uuid",
                    setting(block, DataCondition.ENTITY_SETTING, Expr.constant(null)));
        }
        return switch (target) {
            case NPC -> self();
            case PLAYER -> player();
            case UUID -> Expr.host("npc_assembler:entity.by_uuid", Expr.constant(uuid));
        };
    }

    static Expr player() {
        return Expr.global(BuiltinHost.PLAYER);
    }

    static Expr self() {
        return Expr.global(BuiltinHost.SELF);
    }

    static Expr item(ItemSpec item) {
        Object encoded = ItemSpec.CODEC.encodeStart(NbtOps.INSTANCE, item).result().orElseThrow(
                () -> new IllegalStateException("Cannot save host constant"));
        return Expr.constant(new HostConstant(ItemHandle.KIND, encoded.toString()));
    }
}
