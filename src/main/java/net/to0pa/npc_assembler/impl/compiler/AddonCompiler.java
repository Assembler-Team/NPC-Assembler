package net.to0pa.npc_assembler.impl.compiler;

import com.mojang.serialization.Codec;
import net.minecraft.core.Direction;
import net.to0pa.npc_assembler.api.block.BlockCompiler;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.value.ItemSpec;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.function.ProgramFunction;
import net.to0pa.npc_assembler.api.block.ProgramValue;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.block.Wait;
import net.to0pa.npc_assembler.impl.host.game.AddonFunctions;
import net.to0pa.npc_assembler.api.bytecode.HostConstant;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * What one addon block gets to write its code with. Its values are registers, kept until the block is done.
 */
@ApiStatus.Internal
final class AddonCompiler implements BlockCompiler {
    private record Value(AddonCompiler owner, int register) implements ProgramValue {}

    private final Code code;
    private final Program block;
    // the position x / y / z hole a value block is in, null otherwise
    private final @Nullable ExternalSetting<?> position;
    // null for a value block: it only computes, so it has no outputs and cannot jump
    private final @Nullable Supplier<Flow> flow;

    /**
     * The parts of the program around a block that runs.
     */
    interface Flow {
        void output(int index);

        void outputAt(int register);

        Code.Label target(String id);
    }

    private AddonCompiler(Code code, Program block, @Nullable ExternalSetting<?> position, @Nullable Supplier<Flow> flow) {
        this.code = code;
        this.block = block;
        this.position = position;
        this.flow = flow;
    }

    static AddonCompiler forBlock(Code code, Program block, Flow flow) {
        return new AddonCompiler(code, block, null, () -> flow);
    }

    static AddonCompiler forValue(Code code, Program block, @Nullable ExternalSetting<?> position) {
        return new AddonCompiler(code, block, position, null);
    }

    int register(ProgramValue value) {
        if (!(value instanceof Value made) || made.owner() != this) {
            throw new IllegalArgumentException(block.kind() + " used a value that is not from this compiler");
        }
        return made.register();
    }

    private ProgramValue emit(Expr value) {
        int register = code.allocate();
        value.into(code, register);
        return new Value(this, register);
    }

    @Override
    public <T> ProgramValue setting(ExternalSetting<T> setting, T own) {
        Objects.requireNonNull(setting, "setting");

        return emit(ValueCompiler.setting(block, setting, position, constant(setting.type(), own)));
    }

    @Override
    public ProgramValue setting(ExternalSetting<?> setting) {
        Objects.requireNonNull(setting, "setting");

        return emit(ValueCompiler.setting(block, setting, position, Expr.constant(null)));
    }

    private <T> Expr constant(ValueType<T> type, T own) {
        Optional<Codec<T>> codec = type.codec();
        if (codec.isPresent()) {
            return Expr.constant(new HostConstant(type.name(), AddonFunctions.encode(codec.get(), own)));
        }
        if (own instanceof ItemSpec item) {
            return ValueCompiler.item(item);
        }
        if (own instanceof Number number) {
            return Expr.constant(number.doubleValue());
        }
        if (own instanceof Boolean || own instanceof String) {
            return Expr.constant(own);
        }
        if (own instanceof Wait.Unit unit) {
            return Expr.constant((long) unit.ticks);
        }
        throw new IllegalArgumentException(block.kind() + " has a setting of type " + type + " that cannot be saved");
    }

    @Override
    public ProgramValue player() {
        return emit(ValueCompiler.player());
    }

    @Override
    public ProgramValue npc() {
        return emit(ValueCompiler.self());
    }

    @Override
    public ProgramValue number(double number) {
        return emit(Expr.number(number));
    }

    @Override
    public ProgramValue text(String text) {
        return emit(Expr.constant(text));
    }

    @Override
    public ProgramValue flag(boolean flag) {
        return emit(Expr.constant(flag));
    }

    @Override
    public ProgramValue call(ProgramFunction function, ProgramValue... arguments) {
        if (arguments.length != function.params().size()) {
            throw new IllegalArgumentException(function.id() + " takes " + function.params().size() + " arguments");
        }
        Expr[] passed = new Expr[arguments.length];
        for (int i = 0; i < arguments.length; i++) {
            passed[i] = Expr.register(register(arguments[i]));
        }
        // optional: a server without the addon still runs the rest of the program
        return emit(Expr.optionalHost(function.id().toString(), passed));
    }

    private Flow flow() {
        if (flow == null) {
            throw new IllegalStateException(block.kind() + " is a value block: it has no outputs and cannot jump");
        }
        return flow.get();
    }

    @Override
    public void runOutput(int index) {
        if (index < 0 || index >= block.branchCount()) {
            throw new IllegalArgumentException(block.kind() + " has no output " + index);
        }
        flow().output(index);
    }

    @Override
    public void runOutput(ProgramValue index) {
        flow().outputAt(register(index));
    }

    @Override
    public void when(ProgramValue condition, Runnable body) {
        Code.Label skipped = code.label();
        code.jumpUnless(register(condition), skipped);
        body.run();
        code.bind(skipped);
    }

    @Override
    public void jumpTo(String dialogId) {
        code.jump(flow().target(dialogId));
    }

    @Override
    public void end() {
        flow();
        code.halt();
    }

    @Override
    public Direction.@Nullable Axis axis() {
        return position == null ? null : position.axis();
    }
}
