package net.to0pa.npc_assembler.impl.block;

import net.minecraft.network.chat.Component;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.ValueBlock;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.List;

// A value block whose holes are inside it, side by side: [prefix] [hole] (symbol [hole]). Its holes (its external
// settings, one or two) are always there. Calculation and the comparisons have two holes and a symbol between them,
// Not has the word "not" then one hole.
@ApiStatus.Internal
public abstract class InlineValue<T> extends ValueBlock<T> {
    protected InlineValue(String id) {
        super(id);
    }

    // Makes the holes (call at the end of the constructor, once externalSettings() can answer).
    protected final void openHoles() {
        for (ExternalSetting<?> setting : externalSettings()) {
            setExternal(setting.key(), true);
        }
    }

    // The holes shown inside the block, in order: all its settings (Get block at: only while its position is external;
    // with none it is drawn as a plain value block showing its summary).
    public List<ExternalSetting<?>> holes() {
        return externalSettings();
    }

    // For a setting that is not external while the block shows its holes: the text shown in its place (its value),
    // or null when only external settings are shown (see holes()).
    public @Nullable String inlineText(ExternalSetting<?> setting) {
        return null;
    }

    // the translation key of the text before the first hole, or null for none
    public String prefixKey() {
        return null;
    }

    // the text before the first hole (default: the text of prefixKey()), or null for none
    public @Nullable Component prefix() {
        String key = prefixKey();
        return key == null ? null : Component.translatable(key);
    }

    // what is shown between the holes
    public String symbol() {
        return "";
    }

    // what is drawn between the holes (Random number: a translated "to")
    public Component symbolText() {
        return Component.literal(symbol());
    }

    // what is drawn before hole `index` (1 and up): symbolText() unless a block says otherwise (Entity data: "of" then
    // its check)
    public Component symbolText(int index) {
        return symbolText();
    }
}
