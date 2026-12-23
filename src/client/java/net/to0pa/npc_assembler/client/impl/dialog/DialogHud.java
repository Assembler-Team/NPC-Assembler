package net.to0pa.npc_assembler.client.impl.dialog;

import com.macuguita.assembler_core.client.api.ImGuiScaling;
import com.macuguita.assembler_core.client.api.render.ImGuiEntityView;
import com.macuguita.assembler_core.client.api.render.ImGuiSprite;
import com.macuguita.assembler_core.client.api.render.ImGuiText;
import com.macuguita.imgui.ImDrawList;
import com.macuguita.imgui.ImGui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.LivingEntity;
import net.to0pa.npc_assembler.client.impl.editor.NpcImGui;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.client.impl.KeyIcons;
import net.to0pa.npc_assembler.impl.block.Dialog;
import net.to0pa.npc_assembler.impl.block.NpcInfo;
import net.to0pa.npc_assembler.impl.network.clientbound.AnswerView;
import net.to0pa.npc_assembler.impl.theme.Theme;
import net.to0pa.npc_assembler.impl.theme.Themes;
import com.macuguita.assembler_core.api.text.RichText;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@ApiStatus.Internal
public final class DialogHud {
    private DialogHud() {}

    public static void render(ImDrawList drawList, ClientDialog dialog, float partialTick) {
        if (dialog.isHidden()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        NpcInfo info = dialog.info();
        Theme theme = Themes.of(info);
        Style dialogStyle = NpcImGui.withFont(Style.EMPTY, theme.dialogFont);
        Style answerStyle = NpcImGui.withFont(Style.EMPTY, theme.answerFont);
        Style nameStyle = NpcImGui.withFont(Style.EMPTY, theme.nameFont);
        Style hintStyle = NpcImGui.withFont(Style.EMPTY, theme.hintFont);
        float scale = info.textScale / 100.0F;
        float unit = ImGuiScaling.guiPixel();
        float screenW = ImGui.getIO().getDisplaySizeX() / unit;
        float screenH = ImGui.getIO().getDisplaySizeY() / unit;
        float alpha = Mth.clamp((dialog.age() + partialTick) / 4.0F, 0.0F, 1.0F);
        if (alpha <= 0.0F) {
            return;
        }

        int boxW = Math.min(theme.dialogWidth, Math.max(40, (int) screenW - 16));
        boolean narrator = dialog.entityId() < 0;
        ResourceLocation boxTexture = narrator ? theme.narratorBox : theme.dialogBox;
        ImGuiSprite boxSprite = ImGuiSprite.ofTexture(boxTexture);
        int contentLeft = narrator ? theme.narratorContentLeft : theme.dialogContentLeft;
        int nameX = narrator ? theme.narratorNameX : theme.dialogNameX;
        int contentW = boxW - contentLeft - theme.dialogContentRight;
        int textW = Math.max(20, (int) (contentW / scale));
        int lineH = Mth.ceil(theme.dialogLineHeight * scale);

        // Wrap the whole page first, then reveal letters line by line so words never jump.
        List<FormattedText> lines = wrap(font, richText(dialog.pageText(), info), textW, dialogStyle);
        int total = 0;
        for (FormattedText line : lines) {
            total += line.getString().length();
        }
        dialog.setPageLength(total);

        boolean answers = dialog.showsAnswers();
        List<AnswerView> answerList = dialog.answers();
        int rowH = Mth.ceil(theme.answerLineHeight * scale);
        int textBlockH = Math.max(1, lines.size()) * lineH;
        int contentH = Math.max(info.boxHeight, cachedContentHeight(font, info, dialog.pages(), answerList.size(), contentW, theme));
        int spriteHeight = boxSprite.spriteHeight();
        int boxH = Math.max(spriteHeight, theme.dialogContentTop + contentH + theme.dialogContentBottom);

        float x = (screenW - boxW) / 2.0F;
        boolean anchorTop = "top".equals(theme.dialogAnchor);
        float y = anchorTop ? theme.dialogTopMargin : screenH - boxH - theme.dialogBottomMargin;
        float cx = x + contentLeft;
        float cy = y + theme.dialogContentTop;

        // Item popup slides out from behind the top edge of the box
        ItemPopup.render(drawList, theme, x * unit, y * unit, alpha);
        boxSprite.withAlpha(alpha).draw(drawList, x * unit, y * unit, boxW * unit, boxH * unit);
        drawPortrait(drawList, dialog, theme, x, y, boxH, spriteHeight, unit, alpha);

        String name = translate(info.name);
        if (!name.isEmpty() && theme.dialogNameInBox != 0) {
            String fitted = font.plainSubstrByWidth(name, (int) ((boxW - nameX - theme.dialogContentRight) / scale));
            ImGuiText.of(Component.literal(fitted).withStyle(nameStyle))
                    .withColor(info.nameColor & 0xFFFFFF)
                    .withAlpha(alpha)
                    .withScale(scale)
                    .draw(drawList, (x + nameX) * unit, (y + theme.dialogNameY) * unit);
        } else if (!name.isEmpty()) {
            float tabW = font.width(name) * scale + 14.0F;
            float tabH = 10.0F * scale + 8.0F;
            float tabY = anchorTop ? y + boxH - 3.0F : y - tabH + 3.0F;
            ImGuiSprite.ofTexture(theme.dialogNameTab)
                    .withAlpha(alpha)
                    .draw(drawList, (x + 6.0F) * unit, tabY * unit, tabW * unit, tabH * unit);
            ImGuiText.of(Component.literal(name).withStyle(nameStyle))
                    .withColor(info.nameColor & 0xFFFFFF)
                    .withAlpha(alpha)
                    .withScale(scale)
                    .withShadow()
                    .draw(drawList, (x + 13.0F) * unit, (tabY + 4.0F) * unit);
        }

        int remaining = dialog.shownCharacters();
        boolean typing = !dialog.isPageDone();
        float ty = cy;
        for (FormattedText line : lines) {
            if (remaining <= 0) {
                break;
            }
            FormattedText part = Reveal.first(line, remaining);
            remaining -= line.getString().length();
            ImGuiText text = ImGuiText.of(part)
                    .withColor(theme.dialogText & 0xFFFFFF)
                    .withAlpha(alpha)
                    .withScale(scale);
            if (theme.dialogTextShadow != 0) {
                text = text.withShadow();
            }
            if (typing) {
                text = text.redrawnEveryFrame();
            }
            text.draw(drawList, cx * unit, ty * unit);
            ty += lineH;
        }

        if (answers) {
            float ay = cy + textBlockH + 4.0F;
            ImGuiSprite selectedBg = ImGuiSprite.ofTexture(theme.dialogAnswerSelected).withAlpha(alpha);
            for (int i = 0; i < answerList.size(); i++) {
                AnswerView answer = answerList.get(i);
                boolean selected = i == dialog.selected();
                if (selected) {
                    selectedBg.draw(drawList, (cx - 3.0F) * unit, (ay - 1.0F) * unit, (contentW + 6.0F) * unit, rowH * unit);
                }
                Component label = Component.literal(selected ? "> " : "  ").withStyle(answerStyle).append(richText(answer.text(), info));
                FormattedText fitted = font.substrByWidth(label, (int) (contentW / scale));
                ImGuiText answerText = ImGuiText.of(fitted)
                        .withColor((selected ? theme.answerSelectedText : theme.answerText) & 0xFFFFFF)
                        .withAlpha(alpha)
                        .withScale(scale);
                if (theme.dialogTextShadow != 0) {
                    answerText = answerText.withShadow();
                }
                answerText.draw(drawList, cx * unit, (ay + 1.0F) * unit);
                ay += rowH;
            }
        }

        Optional<Component> hint = hint(dialog, mc);
        float hintRight = x + boxW - theme.dialogContentRight;
        int hintRoom = boxW - theme.dialogContentRight - 12;
        if (hint.isPresent() && font.width(hint.get()) > hintRoom && dialog.showsAnswers()) {
            hint = Optional.of(Component.translatable("npc_assembler.hint.choose_short", KeyIcons.icon(mc.options.keyUse)));
        }
        if (hint.isPresent() && dialog.canExit()) {
            hint = Optional.of(Component.empty().append(hint.get()).append("  ")
                    .append(Component.translatable("npc_assembler.hint.exit", KeyIcons.icon("esc"))));
        }
        if (hint.isPresent()) {
            Component hintText = hint.get().copy().withStyle(hintStyle);
            ImGuiText hintRender = ImGuiText.of(hintText)
                    .withColor(theme.dialogHint & 0xFFFFFF)
                    .withAlpha(alpha);
            hintRender.draw(drawList, hintRight * unit - hintRender.width(), (y + boxH - theme.dialogHintBottom) * unit);
        }
    }

    private static void drawPortrait(ImDrawList drawList, ClientDialog dialog, Theme theme, float x, float y,
                                     int boxH, int spriteHeight, float unit, float alpha) {
        Minecraft mc = Minecraft.getInstance();
        if (theme.dialogPortrait == 0 || mc.level == null || dialog.entityId() < 0) {
            return;
        }
        if (!(mc.level.getEntity(dialog.entityId()) instanceof LivingEntity npc)) {
            return;
        }
        float x1 = x + theme.dialogPortraitLeft;
        float y1 = y + theme.dialogPortraitTop;
        float x2 = x1 + theme.dialogPortraitWidth;
        float y2 = y + Math.min(boxH, spriteHeight) - theme.dialogPortraitBottom;
        if (x2 - x1 < 8.0F || y2 - y1 < 8.0F) {
            return;
        }
        float ox = dialog.info().modelOffsetX;
        float oy = dialog.info().modelOffsetY;
        float zoom = Math.max(0.05F, dialog.info().modelScale / 100.0F);
        float lookX = ((x1 + x2) / 2.0F + ox + 40.0F) * unit;
        float lookY = ((y1 + y2) / 2.0F + oy - 6.0F) * unit;
        ImGuiEntityView.of(npc)
                .withZoom(zoom)
                .withOffset(ox * unit, oy * unit)
                .lookingAt(lookX, lookY)
                .withAlpha(alpha)
                .draw(drawList, x1 * unit, y1 * unit, (x2 - x1) * unit, (y2 - y1) * unit);
    }

    private static Optional<Component> hint(ClientDialog dialog, Minecraft mc) {
        if (dialog.isWaiting() || !dialog.isPageDone()) {
            return Optional.empty();
        }
        if (dialog.showsAnswers()) {
            return Optional.of(Component.translatable("npc_assembler.hint.choose", KeyIcons.icon("mouse_middle"),
                    KeyIcons.icon(mc.options.keyUse)));
        }
        boolean closes = dialog.isLastPage() && !dialog.hasMore();
        return Optional.of(Component.translatable(closes ? "npc_assembler.hint.close" : "npc_assembler.hint.next",
                KeyIcons.icon(mc.options.keyUse)));
    }

    private static List<String> cachedPages;
    private static int cachedKey;
    private static int cachedHeight;

    private static int cachedContentHeight(Font font, NpcInfo info, List<String> pages, int answerCount, int contentW, Theme theme) {
        int key = Objects.hash(info.textScale, answerCount, contentW);
        if (pages != cachedPages || key != cachedKey) {
            cachedHeight = contentHeight(font, info, pages, answerCount, contentW, theme);
            cachedPages = pages;
            cachedKey = key;
        }
        return cachedHeight;
    }

    private static int contentHeight(Font font, NpcInfo info, List<String> pages, int answerCount, int contentW, Theme theme) {
        float scale = info.textScale / 100.0F;
        int textW = (int) (contentW / scale);
        int lineH = Mth.ceil(theme.dialogLineHeight * scale);
        int rowH = Mth.ceil(theme.answerLineHeight * scale);
        Style dialogStyle = NpcImGui.withFont(Style.EMPTY, theme.dialogFont);
        int max = 0;
        for (int i = 0; i < pages.size(); i++) {
            int h = Math.max(1, wrap(font, richText(pages.get(i), info), textW, dialogStyle).size()) * lineH;
            if (i == pages.size() - 1 && answerCount > 0) {
                h += 4 + answerCount * rowH;
            }
            max = Math.max(max, h);
        }
        return max;
    }

    public static int measure(NpcProgram program) {
        Theme theme = Themes.of(program.info);
        return measure(program, theme, theme.dialogContentLeft);
    }

    public static int measureNarrator(NpcProgram program) {
        Theme theme = Themes.of(program.info);
        return measure(program, theme, theme.narratorContentLeft);
    }

    private static int measure(NpcProgram program, Theme theme, int contentLeft) {
        int contentW = theme.dialogWidth - contentLeft - theme.dialogContentRight;
        return measure(Minecraft.getInstance().font, program.info, program.script, contentW, theme);
    }

    private static int measure(Font font, NpcInfo info, List<Program> blocks, int contentW, Theme theme) {
        int max = 0;
        for (Program block : blocks) {
            if (block instanceof Dialog dialog) {
                max = Math.max(max, contentHeight(font, info, dialog.pages, dialog.answers.size(), contentW, theme));
                for (Dialog.Answer answer : dialog.answers) {
                    max = Math.max(max, measure(font, info, answer.body, contentW, theme));
                }
            }
        }
        return max;
    }

    private static String translate(String text) {
        if (text.isEmpty() || !I18n.exists(text)) {
            return text;
        }
        String resolved = Language.getInstance().getOrDefault(text);
        LocalPlayer player = Minecraft.getInstance().player;
        return player == null ? resolved : resolved.replace("${player}", player.getName().getString());
    }

    public static Component richText(String text, NpcInfo info) {
        String source = !text.isEmpty() && I18n.exists(text) ? Language.getInstance().getOrDefault(text) : text;
        String self = translate(info.name);
        return RichText.toComponent(source, new RichText.Resolver(name -> clientVariable(name, self), DialogHud::clientTranslation));
    }

    private static Optional<String> clientVariable(String name, String self) {
        if (name.equals("self") || name.equals("selfName")) {
            return Optional.of(self);
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (!name.equals("player") || player == null) {
            return Optional.empty();
        }
        return Optional.of(player.getName().getString());
    }

    private static Optional<String> clientTranslation(String key) {
        return I18n.exists(key) ? Optional.of(Language.getInstance().getOrDefault(key)) : Optional.empty();
    }

    private static List<FormattedText> wrap(Font font, Component text, int width, Style baseStyle) {
        return font.getSplitter().splitLines(text, Math.max(20, width), baseStyle);
    }

    private static final class Reveal implements FormattedText.StyledContentConsumer<Unit> {
        private final List<FormattedText> parts = new ArrayList<>();
        private int left;

        private Reveal(int characters) {
            this.left = characters;
        }

        static FormattedText first(FormattedText line, int characters) {
            Reveal reveal = new Reveal(characters);
            line.visit(reveal, Style.EMPTY);
            return FormattedText.composite(reveal.parts);
        }

        @Override
        public Optional<Unit> accept(Style style, String text) {
            if (left <= 0) {
                return FormattedText.STOP_ITERATION;
            }
            parts.add(FormattedText.of(text.length() <= left ? text : text.substring(0, left), style));
            left -= text.length();
            return Optional.empty();
        }
    }
}
