package net.to0pa.npc_assembler.client.api;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.api.value.ItemSpec;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.Function;
import java.util.function.IntConsumer;

/**
 * The immediate-mode settings panel of a block, given to {@link BlockEditor#buildPanel} every frame inside an ImGui
 * window. Values are applied as they are edited and every change can be undone. Text arguments named {@code key} are
 * lang keys. Null = no caption.
 */
public interface BlockPanel {
    /**
     * True in a narrator's editor: a dialog with no entity. Leave out the options that are about the NPC's entity.
     *
     * @return true when editing a narrator
     */
    default boolean narrator() {
        return false;
    }

    /**
     * Adds vertical space in Minecraft GUI units.
     */
    void space(float guiUnits);

    /**
     * Submits a collapsible section heading. While collapsed, subsequent panel calls are skipped until the next
     * {@code category}.
     *
     * @return whether the section is currently expanded
     */
    boolean category(String key);

    void caption(String key);

    void label(Component text);

    void warning(Component text);

    void toggle(String key, boolean value, Consumer<Boolean> setter);

    /**
     * Gives the next setting ({@link #textField}, {@link #displayTextField}, {@link #intField}, {@link #numberField},
     * {@link #itemField}, {@link #choice} or {@link #toggle}) the coin button that turns it external: the block then
     * gets a line with a hole for a value block. {@code key} is one of the block's
     * {@link net.to0pa.npc_assembler.api.block.Program#externalSettings()} (its
     * {@link net.to0pa.npc_assembler.api.block.ExternalSetting#key()}). Read the setting with
     * {@link net.to0pa.npc_assembler.api.block.BlockCompiler#setting} when the block is compiled.
     */
    default void external(String key) {}

    /**
     * Puts the next {@code widths.length} settings (fields, choices, toggles) side by side on one row,
     * sized by the given proportions. Give them no caption ({@code key} null); put one {@link #caption} above.
     */
    default void row(float... widths) {}

    void textField(@Nullable String key, String value, int maxLength, Consumer<String> setter);

    /**
     * A text field for text shown to players (with the dialog markup), with a
     * pen button that opens the text editor. Use {@link #textField} for code such as commands.
     */
    void displayTextField(@Nullable String key, String value, int maxLength, Consumer<String> setter);

    /**
     * {@code setter} gets each valid integer typed.
     */
    void intField(@Nullable String key, int value, IntConsumer setter);

    /**
     * Shown rounded to 2 decimals. {@code setter} gets each valid number typed.
     */
    void numberField(@Nullable String key, double value, DoubleConsumer setter);

    /**
     * An item row like in trades: slot (click to pick), id, amount from 1 to {@link ItemSpec#MAX_COUNT}.
     */
    void itemField(@Nullable String key, ItemSpec item);

    <T> void choice(@Nullable String key, List<T> values, T value, Function<T, Component> name, Consumer<T> setter);

    /**
     * Call {@link #beforeChange()} first when the action changes the block.
     *
     * @return whether the button was clicked
     */
    boolean button(Component text, Runnable action);

    /**
     * Runs custom ImGui rendering inside the panel when the current section is expanded.
     */
    void custom(Runnable render);

    /**
     * Call before changing the block from a button or picker, so the change can be undone.
     */
    void beforeChange();

    /**
     * Call after changing the block yourself (fields built by this panel do it for you).
     */
    void changed();

    /**
     * Refreshes cached input buffers on the next frame, e.g. after a button changed values shown in fields.
     */
    void rebuild();

    /**
     * The whole program being edited (read only).
     */
    NpcProgram program();

    void chooseItem(Consumer<ItemStack> onPick);

    void chooseSound(Consumer<ResourceLocation> onPick);

    void chooseParticle(Consumer<ResourceLocation> onPick);
}
