package net.to0pa.npc_assembler.client.impl;

import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jetbrains.annotations.ApiStatus;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Client-side key pictures backed by Assembler Core's dynamic KeyIcons font.
@ApiStatus.Internal
public final class KeyIcons {
    private static final Pattern TOKEN = Pattern.compile("\\[([a-z_]+)]");

    private KeyIcons() {}

    public static MutableComponent icon(String key) {
        return switch (key) {
            case "alt" -> com.macuguita.assembler_core.client.api.KeyIcons.alt();
            case "ctrl" -> com.macuguita.assembler_core.client.api.KeyIcons.control();
            case "cmd" -> com.macuguita.assembler_core.client.api.KeyIcons.command();
            case "opt" -> com.macuguita.assembler_core.client.api.KeyIcons.option();
            case "mouse_left" -> com.macuguita.assembler_core.client.api.KeyIcons.mouseLeft();
            case "mouse_right" -> com.macuguita.assembler_core.client.api.KeyIcons.mouseRight();
            case "mouse_middle" -> com.macuguita.assembler_core.client.api.KeyIcons.mouseMiddle();
            case "mouse_drag" -> com.macuguita.assembler_core.client.api.KeyIcons.mouseDrag();
            case "scroll" -> com.macuguita.assembler_core.client.api.KeyIcons.scroll();
            case "esc" -> com.macuguita.assembler_core.client.api.KeyIcons.of("Esc");
            case "shift" -> com.macuguita.assembler_core.client.api.KeyIcons.of("Shift");
            default -> com.macuguita.assembler_core.client.api.KeyIcons.of(key);
        };
    }

    public static MutableComponent icon(KeyMapping mapping) {
        return com.macuguita.assembler_core.client.api.KeyIcons.of(mapping);
    }

    public static MutableComponent translate(String translationKey, Object... args) {
        return replace(Component.translatable(translationKey, args).getString());
    }

    public static MutableComponent replace(String text) {
        MutableComponent result = Component.empty();
        Matcher matcher = TOKEN.matcher(text);
        int last = 0;
        while (matcher.find()) {
            result.append(text.substring(last, matcher.start()));
            result.append(icon(matcher.group(1)));
            last = matcher.end();
        }
        result.append(text.substring(last));
        return result;
    }
}
