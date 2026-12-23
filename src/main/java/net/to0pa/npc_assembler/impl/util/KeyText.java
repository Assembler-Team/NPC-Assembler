package net.to0pa.npc_assembler.impl.util;

import net.minecraft.Util;
import net.minecraft.network.chat.Component;
//? if >=1.21.9 {
/*import net.minecraft.network.chat.FontDescription;
*///?}
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Key pictures for [key] tokens in Assembler Core's assembler_core:keys font. Build texts with #translate.
@ApiStatus.Internal
public final class KeyText {
    public static final ResourceLocation FONT = Objects.requireNonNull(ResourceLocation.tryParse("assembler_core:keys"));
    //~ if >=1.21.9 '(FONT)' -> '(new FontDescription.Resource(FONT))'
    private static final Style STYLE = Style.EMPTY.withFont(FONT)
            .withColor(0xFFFFFF)
            .withBold(false)
            .withItalic(false)
            .withUnderlined(false)
            .withStrikethrough(false)
            .withObfuscated(false);
    // Static glyphs in assembler_core:keys that need no client font measurement, so they work on dedicated servers too.
    private static final Map<String, Integer> STATIC_GLYPHS = Map.of(
            "cmd", 0xE010,
            "opt", 0xE011,
            "mouse_left", 0xE012,
            "mouse_right", 0xE013,
            "mouse_middle", 0xE014,
            "mouse_drag", 0xE015,
            "scroll", 0xE016);
    private static final Pattern TOKEN = Pattern.compile("\\[([a-z_]+)]");
    // On macOS the Command and Option keys take the roles of Control and Alt.
    private static final Map<String, String> MAC_KEYS = Map.of("ctrl", "cmd", "alt", "opt");
    private static final boolean MAC = Util.getPlatform() == Util.OS.OSX;

    private static volatile @Nullable Function<String, MutableComponent> clientIconResolver;

    private KeyText() {}

    public static void setClientIconResolver(Function<String, MutableComponent> resolver) {
        clientIconResolver = Objects.requireNonNull(resolver, "resolver");
    }

    private static String resolve(String key) {
        return MAC ? MAC_KEYS.getOrDefault(key, key) : key;
    }

    public static MutableComponent icon(String key) {
        Integer codePoint = STATIC_GLYPHS.get(resolve(key));
        if (codePoint != null) {
            return Component.empty().append(Component.literal(Character.toString(codePoint)).withStyle(STYLE));
        }
        Function<String, MutableComponent> resolver = clientIconResolver;
        if (resolver != null) {
            return resolver.apply(key);
        }
        return Component.literal(key);
    }

    // Translates with [key] tokens as key pictures. Client only: a dedicated server has no mod lang files.
    public static MutableComponent translate(String translationKey, Object... args) {
        return replace(Component.translatable(translationKey, args).getString());
    }

    public static MutableComponent replace(String text) {
        MutableComponent result = Component.empty();
        Matcher matcher = TOKEN.matcher(text);
        int last = 0;
        while (matcher.find()) {
            String key = matcher.group(1);
            if (!STATIC_GLYPHS.containsKey(resolve(key)) && clientIconResolver == null) {
                continue;
            }
            result.append(text.substring(last, matcher.start()));
            result.append(icon(key));
            last = matcher.end();
        }
        result.append(text.substring(last));
        return result;
    }
}
