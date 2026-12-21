package net.to0pa.npc_assembler.impl.util;

import com.macuguita.assembler_core.api.text.TextEffect;
import com.macuguita.assembler_core.api.text.TextEffectStyle;
import com.macuguita.assembler_core.api.text.TextEffects;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.*;
import java.util.function.Function;

// The markup of NPC dialog text, a small markdown: *italic*, **bold**, __underline__, ~~strikethrough~~,
// ||obfuscated||, [text](color_or_shader) for colored text and custom shader text effects (or comma-separated
// combinations), ${name} for a server-filled variable and $<key> for a client translation. A marker only counts
// with a partner and text on the right side. A backslash shows the next special character as typed.
@ApiStatus.Internal
public final class RichText {
    public static final String SPECIAL = "\\*_~|$[],>";
    private static final int MAX_DEPTH = 3;
    private static final int MAX_EFFECTS = 8;

    private static final Map<String, TextEffect> BUILTIN_EFFECTS = Map.of(
            "shake", TextEffects.SHAKE,
            "wave", TextEffects.WAVE,
            "grow", TextEffects.GROW,
            "rainbow", TextEffects.RAINBOW,
            "gradient", TextEffects.GRADIENT,
            "outline", TextEffects.OUTLINE,
            "glow", TextEffects.GLOW,
            "fade", TextEffects.FADE,
            "blink", TextEffects.BLINK,
            "vertical_shadow", TextEffects.VERTICAL_SHADOW
    );

    public enum Kind {TEXT, MARKUP, VARIABLE, TRANSLATION}

    // A piece of the typed text: start to end, kind, style, content, and the replacement's args.
    public record Token(int start, int end, Kind kind, Style style, String content, List<String> args) {
        public Token(int start, int end, Kind kind, Style style, String content) {
            this(start, end, kind, style, content, List.of());
        }
    }

    public record Resolver(Function<String, Optional<String>> variables,
                           Function<String, Optional<String>> translations) {
        public static final Resolver NONE = new Resolver(RichText::unknown, RichText::unknown);
    }

    private enum Lex {TEXT, ESCAPE, ITALIC, BOLD, UNDERLINE, STRIKETHROUGH, OBFUSCATED, STYLE_OPEN, STYLE_CLOSE, VARIABLE, TRANSLATION}

    private record BracketStyle(@Nullable Integer color, List<TextEffect> effects) {
        static final BracketStyle EMPTY = new BracketStyle(null, List.of());
    }

    private record Lexeme(Lex type, int start, int end, String content, BracketStyle bracket) {
        Lexeme(Lex type, int start, int end, String content) {
            this(type, start, end, content, BracketStyle.EMPTY);
        }

        boolean isEmphasis() {
            return type == Lex.ITALIC || type == Lex.BOLD || type == Lex.UNDERLINE || type == Lex.STRIKETHROUGH
                    || type == Lex.OBFUSCATED;
        }
    }

    private RichText() {}

    private static Optional<String> unknown(String name) {
        return Optional.empty();
    }

    // Splits text into tokens covering all of it, in order.
    public static List<Token> tokens(String text) {
        List<Lexeme> lexemes = lex(text);
        boolean[] active = new boolean[lexemes.size()];
        Map<Integer, Integer> stylePartners = new HashMap<>();
        pairEmphasis(text, lexemes, active);
        pairBrackets(lexemes, active, stylePartners);

        List<Token> tokens = new ArrayList<>();
        EnumMap<Lex, Boolean> flags = new EnumMap<>(Lex.class);
        Deque<BracketStyle> brackets = new ArrayDeque<>();
        for (int i = 0; i < lexemes.size(); i++) {
            Lexeme lexeme = lexemes.get(i);
            Style style = style(flags, brackets);
            switch (lexeme.type()) {
                case TEXT, ESCAPE ->
                        tokens.add(new Token(lexeme.start(), lexeme.end(), Kind.TEXT, style, lexeme.content()));
                case VARIABLE ->
                        tokens.add(new Token(lexeme.start(), lexeme.end(), Kind.VARIABLE, style, lexeme.content()));
                case TRANSLATION -> {
                    Translation translation = parseTranslation(lexeme.content());
                    tokens.add(new Token(lexeme.start(), lexeme.end(), Kind.TRANSLATION, style, translation.key(), translation.args()));
                }
                default -> {
                    if (!active[i]) {
                        tokens.add(new Token(lexeme.start(), lexeme.end(), Kind.TEXT, style, text.substring(lexeme.start(), lexeme.end())));
                        continue;
                    }
                    tokens.add(new Token(lexeme.start(), lexeme.end(), Kind.MARKUP, style, ""));
                    if (lexeme.isEmphasis()) {
                        flags.put(lexeme.type(), !flags.getOrDefault(lexeme.type(), false));
                    } else if (lexeme.type() == Lex.STYLE_OPEN) {
                        brackets.push(lexemes.get(stylePartners.get(i)).bracket());
                    } else {
                        brackets.pop();
                    }
                }
            }
        }
        return tokens;
    }

    private static Style style(EnumMap<Lex, Boolean> flags, Deque<BracketStyle> brackets) {
        Style style = Style.EMPTY;
        if (flags.getOrDefault(Lex.BOLD, false)) {
            style = style.withBold(true);
        }
        if (flags.getOrDefault(Lex.ITALIC, false)) {
            style = style.withItalic(true);
        }
        if (flags.getOrDefault(Lex.UNDERLINE, false)) {
            style = style.withUnderlined(true);
        }
        if (flags.getOrDefault(Lex.STRIKETHROUGH, false)) {
            style = style.withStrikethrough(true);
        }
        if (flags.getOrDefault(Lex.OBFUSCATED, false)) {
            style = style.withObfuscated(true);
        }
        if (!brackets.isEmpty()) {
            for (BracketStyle bracket : brackets) {
                if (bracket.color() != null) {
                    style = style.withColor(TextColor.fromRgb(bracket.color()));
                    break;
                }
            }
            List<TextEffect> effects = null;
            for (Iterator<BracketStyle> it = brackets.descendingIterator(); it.hasNext(); ) {
                BracketStyle bracket = it.next();
                for (TextEffect effect : bracket.effects()) {
                    if (effects == null) {
                        effects = new ArrayList<>();
                    }
                    if (!effects.contains(effect) && effects.size() < MAX_EFFECTS) {
                        effects.add(effect);
                    }
                }
            }
            if (effects != null && !effects.isEmpty()) {
                style = applyEffects(style, effects);
            }
        }
        return style;
    }

    private static Style applyEffects(Style style, List<TextEffect> effects) {
        if (effects.isEmpty() || !(style instanceof TextEffectStyle)) {
            return style;
        }
        try {
            return TextEffect.apply(style, effects.toArray(TextEffect[]::new));
        } catch (ClassCastException | AbstractMethodError ignored) {
            // Mixins are not applied in headless unit tests even when Fabric interface injection is present.
            return style;
        }
    }

    private static Style mergeStyles(Style inner, Style base) {
        Style merged = inner.applyTo(base);
        if (merged instanceof TextEffectStyle) {
            try {
                List<TextEffect> baseEffects = TextEffect.effectsOf(base);
                List<TextEffect> innerEffects = TextEffect.effectsOf(inner);
                if (!baseEffects.isEmpty() && !innerEffects.isEmpty()) {
                    List<TextEffect> combined = new ArrayList<>(baseEffects);
                    for (TextEffect effect : innerEffects) {
                        if (!combined.contains(effect) && combined.size() < MAX_EFFECTS) {
                            combined.add(effect);
                        }
                    }
                    merged = applyEffects(merged, combined);
                }
            } catch (ClassCastException | AbstractMethodError ignored) {
                // Mixins are not applied in headless unit tests.
            }
        }
        return merged;
    }

    private static List<Lexeme> lex(String text) {
        List<Lexeme> lexemes = new ArrayList<>();
        int length = text.length();
        int textStart = -1;
        int i = 0;
        while (i < length) {
            Optional<Lexeme> special = special(text, i);
            if (special.isEmpty()) {
                if (textStart < 0) {
                    textStart = i;
                }
                i++;
                continue;
            }
            if (textStart >= 0) {
                lexemes.add(new Lexeme(Lex.TEXT, textStart, i, text.substring(textStart, i)));
                textStart = -1;
            }
            lexemes.add(special.get());
            i = special.get().end();
        }
        if (textStart >= 0) {
            lexemes.add(new Lexeme(Lex.TEXT, textStart, length, text.substring(textStart)));
        }
        return lexemes;
    }

    private static Optional<Lexeme> special(String text, int i) {
        char character = text.charAt(i);
        char next = i + 1 < text.length() ? text.charAt(i + 1) : '\0';
        switch (character) {
            case '\\' -> {
                if (next != '\0' && SPECIAL.indexOf(next) >= 0) {
                    return Optional.of(new Lexeme(Lex.ESCAPE, i, i + 2, Character.toString(next)));
                }
            }
            case '*' -> {
                return Optional.of(next == '*' ? new Lexeme(Lex.BOLD, i, i + 2, "") : new Lexeme(Lex.ITALIC, i, i + 1, ""));
            }
            case '_' -> {
                if (next == '_') {
                    return Optional.of(new Lexeme(Lex.UNDERLINE, i, i + 2, ""));
                }
            }
            case '~' -> {
                if (next == '~') {
                    return Optional.of(new Lexeme(Lex.STRIKETHROUGH, i, i + 2, ""));
                }
            }
            case '|' -> {
                if (next == '|') {
                    return Optional.of(new Lexeme(Lex.OBFUSCATED, i, i + 2, ""));
                }
            }
            case '$' -> {
                return replacement(text, i, next);
            }
            case '[' -> {
                return Optional.of(new Lexeme(Lex.STYLE_OPEN, i, i + 1, ""));
            }
            case ']' -> {
                if (next == '(') {
                    int close = closing(text, i + 2, ')');
                    if (close > 0) {
                        Optional<BracketStyle> parsed = parseBracketStyle(text.substring(i + 2, close));
                        if (parsed.isPresent()) {
                            return Optional.of(new Lexeme(Lex.STYLE_CLOSE, i, close + 1, "", parsed.get()));
                        }
                    }
                }
            }
            default -> {
                return Optional.empty();
            }
        }
        return Optional.empty();
    }

    private static Optional<Lexeme> replacement(String text, int i, char bracket) {
        Lex type;
        char closer;
        switch (bracket) {
            case '{' -> {
                type = Lex.VARIABLE;
                closer = '}';
            }
            case '<' -> {
                type = Lex.TRANSLATION;
                closer = '>';
            }
            default -> {
                return Optional.empty();
            }
        }
        int close = type == Lex.TRANSLATION ? translationClose(text, i + 2) : closing(text, i + 2, closer);
        if (close < 0) {
            return Optional.empty();
        }
        return Optional.of(new Lexeme(type, i, close + 1, text.substring(i + 2, close)));
    }

    // Whether the character at i is an escaped special character (both chars are skipped).
    private static boolean escaped(String text, int i) {
        return text.charAt(i) == '\\' && i + 1 < text.length() && SPECIAL.indexOf(text.charAt(i + 1)) >= 0;
    }

    // Index of the > closing a $<...> opened before from, or -1. Nested $<...> count.
    private static int translationClose(String text, int from) {
        int depth = 1;
        for (int i = from; i < text.length(); i++) {
            char character = text.charAt(i);
            if (character == '\n') {
                return -1;
            }
            if (escaped(text, i)) {
                i++;
            } else if (character == '$' && i + 1 < text.length() && text.charAt(i + 1) == '<') {
                depth++;
                i++;
            } else if (character == '>') {
                depth--;
                if (depth == 0) {
                    return i;
                }
            }
        }
        return -1;
    }

    private static int closing(String text, int from, char closer) {
        for (int i = from; i < text.length(); i++) {
            char character = text.charAt(i);
            if (character == closer) {
                return i;
            }
            if (character == '\n') {
                return -1;
            }
        }
        return -1;
    }

    // Splits a translation's content into key and arguments at the top-level commas.
    private static Translation parseTranslation(String content) {
        int depth = 0;
        int keyEnd = -1;
        for (int i = 0; i < content.length(); i++) {
            char character = content.charAt(i);
            if (escaped(content, i)) {
                i++;
            } else if (character == '$' && i + 1 < content.length() && content.charAt(i + 1) == '<') {
                depth++;
                i++;
            } else if (character == '>') {
                depth = Math.max(0, depth - 1);
            } else if (character == ',' && depth == 0) {
                if (keyEnd < 0) {
                    keyEnd = i;
                }
            }
        }
        if (keyEnd < 0) {
            return new Translation(content.trim(), List.of());
        }
        List<String> args = new ArrayList<>();
        int start = keyEnd + 1;
        depth = 0;
        for (int i = keyEnd + 1; i <= content.length(); i++) {
            if (i == content.length() || (content.charAt(i) == ',' && depth == 0)) {
                args.add(content.substring(start, i).trim());
                start = i + 1;
                continue;
            }
            char character = content.charAt(i);
            if (escaped(content, i)) {
                i++;
            } else if (character == '$' && i + 1 < content.length() && content.charAt(i + 1) == '<') {
                depth++;
                i++;
            } else if (character == '>') {
                depth = Math.max(0, depth - 1);
            }
        }
        return new Translation(content.substring(0, keyEnd).trim(), List.copyOf(args));
    }

    private record Translation(String key, List<String> args) {
    }

    // Parses #rgb, #rrggbb or a vanilla color name.
    public static Optional<Integer> parseColor(String spec) {
        String trimmed = spec.trim().toLowerCase(Locale.ROOT);
        if (trimmed.startsWith("#")) {
            String hex = trimmed.substring(1);
            if (!hex.chars().allMatch(digit -> Character.digit(digit, 16) >= 0)) {
                return Optional.empty();
            }
            if (hex.length() == 6) {
                return Optional.of(Integer.parseInt(hex, 16));
            }
            if (hex.length() == 3) {
                int red = Character.digit(hex.charAt(0), 16) * 17;
                int green = Character.digit(hex.charAt(1), 16) * 17;
                int blue = Character.digit(hex.charAt(2), 16) * 17;
                return Optional.of(red << 16 | green << 8 | blue);
            }
            return Optional.empty();
        }
        ChatFormatting formatting = ChatFormatting.getByName(trimmed);
        if (formatting == null || !formatting.isColor()) {
            return Optional.empty();
        }
        return Optional.ofNullable(formatting.getColor());
    }

    // Parses a shader text effect id (namespace:path) or a built-in Assembler Core effect name (e.g. wave, rainbow).
    public static Optional<TextEffect> parseEffect(String spec) {
        String trimmed = spec.trim().toLowerCase(Locale.ROOT);
        if (trimmed.isEmpty()) {
            return Optional.empty();
        }
        TextEffect builtin = BUILTIN_EFFECTS.get(trimmed);
        if (builtin != null) {
            return Optional.of(builtin);
        }
        int colon = trimmed.indexOf(':');
        if (colon <= 0 || colon >= trimmed.length() - 1) {
            return Optional.empty();
        }
        ResourceLocation id = ResourceLocation.tryParse(trimmed);
        return id != null ? Optional.of(TextEffect.of(id)) : Optional.empty();
    }

    // Parses the inside of [text](...) as a color, a shader text effect id, or a comma-separated combination of both.
    private static Optional<BracketStyle> parseBracketStyle(String spec) {
        if (spec.isBlank()) {
            return Optional.empty();
        }
        String[] parts = spec.split(",", -1);
        Integer color = null;
        List<TextEffect> effects = null;
        for (String raw : parts) {
            String part = raw.trim();
            if (part.isEmpty()) {
                return Optional.empty();
            }
            Optional<Integer> parsedColor = parseColor(part);
            if (parsedColor.isPresent()) {
                color = parsedColor.get();
                continue;
            }
            Optional<TextEffect> parsedEffect = parseEffect(part);
            if (parsedEffect.isPresent()) {
                if (effects == null) {
                    effects = new ArrayList<>();
                }
                if (!effects.contains(parsedEffect.get()) && effects.size() < MAX_EFFECTS) {
                    effects.add(parsedEffect.get());
                }
                continue;
            }
            return Optional.empty();
        }
        return Optional.of(new BracketStyle(color, effects == null ? List.of() : List.copyOf(effects)));
    }

    // Pairs each kind's style markers, opener then closer. Unpaired markers stay as typed.
    private static void pairEmphasis(String text, List<Lexeme> lexemes, boolean[] active) {
        EnumMap<Lex, Integer> openAt = new EnumMap<>(Lex.class);
        for (int i = 0; i < lexemes.size(); i++) {
            Lexeme lexeme = lexemes.get(i);
            if (!lexeme.isEmphasis()) {
                continue;
            }
            boolean canOpen = lexeme.end() < text.length() && !Character.isWhitespace(text.charAt(lexeme.end()));
            boolean canClose = lexeme.start() > 0 && !Character.isWhitespace(text.charAt(lexeme.start() - 1));
            Integer opener = openAt.get(lexeme.type());
            if (opener != null && canClose) {
                active[opener] = true;
                active[i] = true;
                openAt.remove(lexeme.type());
            } else if (opener == null && canOpen) {
                openAt.put(lexeme.type(), i);
            }
        }
    }

    private static void pairBrackets(List<Lexeme> lexemes, boolean[] active, Map<Integer, Integer> partners) {
        Deque<Integer> open = new ArrayDeque<>();
        for (int i = 0; i < lexemes.size(); i++) {
            Lex type = lexemes.get(i).type();
            if (type == Lex.STYLE_OPEN) {
                open.push(i);
            } else if (type == Lex.STYLE_CLOSE && !open.isEmpty()) {
                int opener = open.pop();
                active[opener] = true;
                active[i] = true;
                partners.put(opener, i);
            }
        }
    }

    public static MutableComponent toComponent(String text, Resolver resolver) {
        return toComponent(text, resolver, Style.EMPTY, 0);
    }

    private static Optional<String> resolveTranslation(Token token, Resolver resolver) {
        return resolver.translations().apply(token.content()).map(format -> substitute(format, token.args()));
    }

    private static MutableComponent toComponent(String text, Resolver resolver, Style base, int depth) {
        MutableComponent result = Component.empty();
        StringBuilder run = new StringBuilder();
        Style runStyle = base;
        for (Token token : tokens(text)) {
            Style style = mergeStyles(token.style(), base);
            Optional<String> shown = switch (token.kind()) {
                case TEXT -> Optional.of(token.content());
                case MARKUP -> Optional.of("");
                case VARIABLE -> resolver.variables().apply(token.content());
                case TRANSLATION -> depth < MAX_DEPTH ? resolveTranslation(token, resolver) : Optional.empty();
            };
            if (token.kind() == Kind.TRANSLATION && shown.isPresent()) {
                flush(result, run, runStyle);
                result.append(toComponent(shown.get(), resolver, style, depth + 1));
                continue;
            }
            String piece = shown.orElse(text.substring(token.start(), token.end()));
            if (piece.isEmpty()) {
                continue;
            }
            if (!style.equals(runStyle)) {
                flush(result, run, runStyle);
                runStyle = style;
            }
            run.append(piece);
        }
        flush(result, run, runStyle);
        return result;
    }

    private static void flush(MutableComponent result, StringBuilder run, Style style) {
        if (!run.isEmpty()) {
            result.append(Component.literal(run.toString()).withStyle(style));
            run.setLength(0);
        }
    }

    // Puts arguments into a translation's %s/%d placeholders. The result is parsed as rich text again.
    private static String substitute(String format, List<String> args) {
        StringBuilder substituted = new StringBuilder(format.length());
        int next = 0;
        for (int i = 0; i < format.length(); i++) {
            char character = format.charAt(i);
            if (character != '%') {
                substituted.append(character);
                continue;
            }
            if (i + 1 < format.length() && format.charAt(i + 1) == '%') {
                substituted.append('%');
                i++;
                continue;
            }
            int end = i + 1;
            while (end < format.length() && Character.isDigit(format.charAt(end))) {
                end++;
            }
            int index = -1;
            if (end < format.length() && format.charAt(end) == '$' && end + 1 < format.length()) {
                try {
                    index = Integer.parseInt(format.substring(i + 1, end)) - 1;
                    end++;
                } catch (NumberFormatException e) {
                    // no valid index (e.g. %$s or an out-of-range number): left as typed below
                }
            }
            if (end < format.length() && (format.charAt(end) == 's' || format.charAt(end) == 'd')) {
                int argIndex = index >= 0 ? index : next++;
                substituted.append(argIndex >= 0 && argIndex < args.size() ? args.get(argIndex) : format.substring(i, end + 1));
                i = end;
            } else {
                substituted.append(character);
            }
        }
        return substituted.toString();
    }

    public static String plain(String text) {
        return toComponent(text, Resolver.NONE).getString();
    }

    public static String escape(String value) {
        StringBuilder escaped = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            if (SPECIAL.indexOf(character) >= 0) {
                escaped.append('\\');
            }
            escaped.append(character);
        }
        return escaped.toString();
    }

    // Fills the known ${name} variables, escaping their values. The rest stays as typed.
    public static String fill(String text, Function<String, Optional<String>> variables) {
        StringBuilder filled = new StringBuilder(text.length());
        for (Token token : tokens(text)) {
            if (token.kind() == Kind.TRANSLATION && !token.args().isEmpty()) {
                StringBuilder rebuilt = new StringBuilder("$<").append(token.content());
                for (String arg : token.args()) {
                    rebuilt.append(", ").append(fill(arg, variables));
                }
                filled.append(rebuilt.append('>'));
                continue;
            }
            Optional<String> value = token.kind() == Kind.VARIABLE ? variables.apply(token.content()) : Optional.empty();
            filled.append(value.map(RichText::escape).orElse(text.substring(token.start(), token.end())));
        }
        return filled.toString();
    }

    public static String fill(String text, Map<String, String> variables) {
        return fill(text, name -> Optional.ofNullable(variables.get(name)));
    }

    // The text without its style markup. Escapes and replacements stay as typed.
    public static String removeStyles(String text) {
        StringBuilder kept = new StringBuilder(text.length());
        for (Token token : tokens(text)) {
            if (token.kind() != Kind.MARKUP) {
                kept.append(text, token.start(), token.end());
            }
        }
        return kept.toString();
    }
}
