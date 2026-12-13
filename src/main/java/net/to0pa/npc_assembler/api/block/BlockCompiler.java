package net.to0pa.npc_assembler.api.block;

import net.to0pa.npc_assembler.api.function.ProgramFunction;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.minecraft.core.Direction;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

/**
 * Turns a block into the program that runs on the server, when an NPC is saved. A block writes what it does with
 * this in {@link Program#compile}: the code runs in the order of the calls, later, without the block being there.
 * So everything the block needs at run time goes into a {@link ProgramFunction}'s arguments.
 *
 * <pre>{@code
 * @Override
 * public void compile(BlockCompiler compiler) {
 *     ProgramValue healed = compiler.call(HEAL, compiler.setting(AMOUNT, amount));
 *     compiler.when(healed, () -> compiler.runOutput(0));
 * }
 * }</pre>
 * A {@link ValueBlock} gets one too, in {@link ValueBlock#compileValue}.
 */
@ApiStatus.NonExtendable
public interface BlockCompiler {
    /**
     * The value of a setting of this block: from the value block in its hole when it is external, else {@code own}.
     * The setting's type must hold numbers, texts, true/false, items or blocks, or be made with
     * {@link ValueType#saved}.
     *
     * @param setting the external setting to read
     * @param own the fallback value when the hole is empty or yields no value
     * @return the compiled value
     */
    <T> ProgramValue setting(ExternalSetting<T> setting, T own);

    /**
     * The value of a setting of this block from the value block in its hole, or no value ({@code null} in a
     * {@link ProgramFunction}) when the hole is empty or yields none. Use this for runtime-only {@link ValueType}s
     * (such as {@link ValueType#ENTITY} or an unsaved addon host type) that have no serialized default value.
     *
     * @param setting the external setting to read
     * @return the compiled value, or no value when unset
     */
    ProgramValue setting(ExternalSetting<?> setting);

    ProgramValue number(double number);

    ProgramValue text(String text);

    ProgramValue flag(boolean flag);

    /**
     * The player in the dialog, for an {@link ValueType#ENTITY} parameter.
     */
    ProgramValue player();

    /**
     * The NPC, for an {@link ValueType#ENTITY} parameter. No value when the program runs without one.
     */
    ProgramValue npc();

    /**
     * Runs a function and gives its result, one argument per parameter it was registered with.
     */
    ProgramValue call(ProgramFunction function, ProgramValue... arguments);

    /**
     * Runs the blocks in output {@code index}, then goes on.
     */
    void runOutput(int index);

    /**
     * Runs the blocks in the output whose number the value is, then goes on. A value that is no output of this
     * block (or no value at all) runs none.
     */
    void runOutput(ProgramValue index);

    /**
     * Runs what {@code body} compiles only when the value is there and not false.
     */
    void when(ProgramValue condition, Runnable body);

    /**
     * Goes on at the Dialog block with id {@code dialogId}. Ends the dialog when there is none.
     */
    void jumpTo(String dialogId);

    /**
     * Ends the dialog.
     */
    void end();

    /**
     * For a value block in the hole of one coordinate of a position (or in a value block that is in one): the
     * coordinate asked for. Null otherwise.
     */
    Direction.@Nullable Axis axis();
}
