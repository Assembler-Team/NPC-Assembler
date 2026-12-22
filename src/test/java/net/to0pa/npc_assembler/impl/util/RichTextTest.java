package net.to0pa.npc_assembler.impl.util;

import com.macuguita.assembler_core.api.text.RichText;

import com.macuguita.assembler_core.api.text.TextEffect;
import com.macuguita.assembler_core.api.text.TextEffects;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RichTextTest {
    @Test
    void parsesBuiltinAndCustomShaderIds() {
        assertEquals(Optional.of(TextEffects.WAVE), RichText.parseEffect("wave"));
        assertEquals(Optional.of(TextEffects.RAINBOW), RichText.parseEffect("assembler_core:rainbow"));
        assertEquals(Optional.of(TextEffects.VERTICAL_SHADOW), RichText.parseEffect("vertical_shadow"));
        Optional<TextEffect> custom = RichText.parseEffect("my_pack:fire/ember");
        assertTrue(custom.isPresent());
        assertEquals("my_pack:fire/ember", custom.get().id().toString());
        assertTrue(RichText.parseEffect("not_a_shader").isEmpty());
        assertTrue(RichText.parseEffect(":missing_ns").isEmpty());
        assertTrue(RichText.parseEffect("missing_path:").isEmpty());
        assertTrue(RichText.parseEffect("has space:foo").isEmpty());
    }

    @Test
    void shaderMarkupStripsCleanlyAndPreservesColors() {
        assertEquals("Hello world", RichText.plain("[Hello](assembler_core:wave) [world](my_pack:glow)"));
        assertEquals("Hello", RichText.plain("[Hello](wave)"));
        assertEquals("Hello", RichText.removeStyles("[[Hello](#ff5555)](assembler_core:wave)"));
        assertEquals("Hello", RichText.removeStyles("[Hello](#ff5555, assembler_core:wave, rainbow)"));
        assertEquals("[keep](not a shader)", RichText.plain("[keep](not a shader)"));

        List<RichText.Token> tokens = RichText.tokens("[Hello](#ff5555, assembler_core:wave)");
        assertEquals(3, tokens.size());
        assertEquals(RichText.Kind.MARKUP, tokens.get(0).kind());
        assertEquals(RichText.Kind.TEXT, tokens.get(1).kind());
        assertEquals("Hello", tokens.get(1).content());
        assertEquals(TextColor.fromRgb(0xFF5555), tokens.get(1).style().getColor());
        assertEquals(RichText.Kind.MARKUP, tokens.get(2).kind());

        Component nested = RichText.toComponent("[[Hello](assembler_core:wave)](#00ff88)", RichText.Resolver.NONE);
        assertEquals("Hello", nested.getString());
        assertEquals(TextColor.fromRgb(0x00FF88), nested.getSiblings().get(0).getStyle().getColor());
    }
}
