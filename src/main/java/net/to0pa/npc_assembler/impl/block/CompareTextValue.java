package net.to0pa.npc_assembler.impl.block;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import com.macuguita.assembler_core.api.text.RichText;
import org.jetbrains.annotations.ApiStatus;

import java.util.List;
import java.util.Locale;

// Logic value block "Compare text": [text] = [text] (or !=, contains, starts with, ends with). The texts are compared
// without their formatting; an empty hole counts as no text.
@ApiStatus.Internal
public final class CompareTextValue extends InlineValue<Boolean> {
    public static final ExternalSetting<String> FIRST = new ExternalSetting<>("first", "npc_assembler.editor.line.first_text", ValueType.TEXT);
    public static final ExternalSetting<String> SECOND = new ExternalSetting<>("second", "npc_assembler.editor.line.second_text", ValueType.TEXT);
    private static final List<ExternalSetting<?>> SETTINGS = List.of(FIRST, SECOND);

    public enum Comparison implements StringRepresentable {
        EQUAL("="), NOT_EQUAL("!="), CONTAINS("contains"), STARTS_WITH("starts with"), ENDS_WITH("ends with");

        public static final Codec<Comparison> CODEC = StringRepresentable.fromEnum(Comparison::values);

        public final String symbol;

        Comparison(String symbol) {
            this.symbol = symbol;
        }

        boolean test(String a, String b) {
            return switch (this) {
                case EQUAL -> a.equals(b);
                case NOT_EQUAL -> !a.equals(b);
                case CONTAINS -> a.contains(b);
                case STARTS_WITH -> a.startsWith(b);
                case ENDS_WITH -> a.endsWith(b);
            };
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }

        public String translationKey() {
            return "npc_assembler.editor.text_comparison." + getSerializedName();
        }
    }

    public Comparison comparison;

    public CompareTextValue(String id, Comparison comparison) {
        super(id);
        this.comparison = comparison;
        openHoles();
    }

    @Override
    public List<ExternalSetting<?>> externalSettings() {
        return SETTINGS;
    }

    @Override
    public String symbol() {
        return comparison.symbol;
    }

    @Override
    public ValueType<Boolean> valueType() {
        return ValueType.BOOLEAN;
    }

    @Override
    public Boolean preview() {
        return comparison.test(RichText.plain(previewOf(FIRST, "")), RichText.plain(previewOf(SECOND, "")));
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.COMPARE_TEXT_VALUE;
    }

    @Override
    protected void write(ValueOutput output) {
        output.store("comparison", Comparison.CODEC, comparison);
    }

    static CompareTextValue read(String id, ValueInput input) {
        return new CompareTextValue(id, input.read("comparison", Comparison.CODEC).orElse(Comparison.EQUAL));
    }

    @Override
    public CompareTextValue copy() {
        return copyExternals(new CompareTextValue(id, comparison));
    }

    // "Text" = "Text", with a Text block in each hole
    public static CompareTextValue createDefault() {
        CompareTextValue block = new CompareTextValue(null, Comparison.EQUAL);
        block.setInput(FIRST.key(), TextValue.createDefault());
        block.setInput(SECOND.key(), TextValue.createDefault());
        return block;
    }
}
