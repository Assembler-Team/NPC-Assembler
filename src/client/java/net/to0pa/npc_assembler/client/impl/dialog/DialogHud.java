package net.to0pa.npc_assembler.client.impl.dialog;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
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
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.client.impl.GuiUtil;
import net.to0pa.npc_assembler.client.impl.KeyIcons;
import net.to0pa.npc_assembler.client.impl.Slice;
import net.to0pa.npc_assembler.impl.block.Dialog;
import net.to0pa.npc_assembler.impl.block.NpcInfo;
import net.to0pa.npc_assembler.impl.network.clientbound.AnswerView;
import net.to0pa.npc_assembler.impl.theme.Theme;
import net.to0pa.npc_assembler.impl.theme.Themes;
import net.to0pa.npc_assembler.impl.util.RichText;
import org.jetbrains.annotations.ApiStatus;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@ApiStatus.Internal
public final class DialogHud {
    private DialogHud() {}

    public static void render(GuiGraphics graphics, ClientDialog dialog, float partialTick) {
        if (dialog.isHidden()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        NpcInfo info = dialog.info();
        // each NPC's dialog uses its own theme (colors, fonts, textures); each part of the box has its own font
        Theme theme = Themes.of(info);
        Style dialogStyle = Style.EMPTY.withFont(theme.dialogFont);
        Style answerStyle = Style.EMPTY.withFont(theme.answerFont);
        Style nameStyle = Style.EMPTY.withFont(theme.nameFont);
        Style hintStyle = Style.EMPTY.withFont(theme.hintFont);
        float scale = info.textScale / 100.0F;
        int screenW = graphics.guiWidth();
        int screenH = graphics.guiHeight();
        float alpha = Math.min(1.0F, (dialog.age() + partialTick) / 4.0F);

        int boxW = Math.min(theme.dialogWidth, screenW - 16);
        // a narrator has no entity: its box has no portrait frame, so the text starts further left
        boolean narrator = dialog.entityId() < 0;
        ResourceLocation boxTexture = narrator ? theme.narratorBox : theme.dialogBox;
        int contentLeft = narrator ? theme.narratorContentLeft : theme.dialogContentLeft;
        int nameX = narrator ? theme.narratorNameX : theme.dialogNameX;
        int contentW = boxW - contentLeft - theme.dialogContentRight;
        int textW = (int) (contentW / scale);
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
        // The box keeps one size for the whole conversation: the tallest page of the program
        // (measured by the editor), and at least the tallest page of this dialog with its answers.
        int contentH = Math.max(info.boxHeight, cachedContentHeight(font, info, dialog.pages(), answerList.size(), contentW, theme));
        // never smaller than the texture itself, so short pages show the box texture at its real size
        int boxH = Math.max(Slice.of(boxTexture).height, theme.dialogContentTop + contentH + theme.dialogContentBottom);

        int x = (screenW - boxW) / 2;
        boolean anchorTop = "top".equals(theme.dialogAnchor);
        int y = anchorTop ? theme.dialogTopMargin : screenH - boxH - theme.dialogBottomMargin;
        int cx = x + contentLeft;
        int cy = y + theme.dialogContentTop;

        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha);
        GuiUtil.sliced(graphics, boxTexture, x, y, boxW, boxH);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        drawPortrait(graphics, dialog, theme, x, y, boxH);
        ItemPopup.render(graphics, theme, x, y, partialTick, alpha);
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha);

        String name = translate(info.name);
        int nameColor = GuiUtil.withAlpha(0xFF000000 | info.nameColor, alpha);
        if (!name.isEmpty() && theme.dialogNameInBox != 0) {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            String fitted = font.plainSubstrByWidth(name, (int) ((boxW - nameX - theme.dialogContentRight) / scale));
            drawScaled(graphics, font, Component.literal(fitted).withStyle(nameStyle), x + nameX, y + theme.dialogNameY, scale, nameColor, false);
        } else if (!name.isEmpty()) {
            int tabW = (int) (font.width(name) * scale) + 14;
            int tabH = (int) (10 * scale) + 8;
            // the tab hangs off the box's outer edge: above it by default, below it when the box is at the top
            int tabY = anchorTop ? y + boxH - 3 : y - tabH + 3;
            GuiUtil.sliced(graphics, theme.dialogNameTab, x + 6, tabY, tabW, tabH);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            drawScaled(graphics, font, Component.literal(name).withStyle(nameStyle), x + 13, tabY + 4, scale, nameColor, true);
        }
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        int remaining = dialog.shownCharacters();
        int ty = cy;
        for (FormattedText line : lines) {
            if (remaining <= 0) {
                break;
            }
            FormattedText part = Reveal.first(line, remaining);
            remaining -= line.getString().length();
            drawScaled(graphics, font, part, cx, ty, scale,
                    GuiUtil.withAlpha(theme.dialogText, alpha), theme.dialogTextShadow != 0);
            ty += lineH;
        }

        if (answers) {
            int ay = cy + textBlockH + 4;
            for (int i = 0; i < answerList.size(); i++) {
                AnswerView answer = answerList.get(i);
                boolean selected = i == dialog.selected();
                if (selected) {
                    RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha);
                    GuiUtil.sliced(graphics, theme.dialogAnswerSelected, cx - 3, ay - 1, contentW + 6, rowH);
                    RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
                }
                Component label = Component.literal(selected ? "> " : "  ").withStyle(answerStyle).append(richText(answer.text(), info));
                drawScaled(graphics, font, font.substrByWidth(label, (int) (contentW / scale)), cx, ay + 1, scale,
                        GuiUtil.withAlpha(selected ? theme.answerSelectedText : theme.answerText, alpha),
                        theme.dialogTextShadow != 0);
                ay += rowH;
            }
        }

        Optional<Component> hint = hint(dialog, mc);
        int hintRight = x + boxW - theme.dialogContentRight;
        int hintRoom = boxW - theme.dialogContentRight - 12;
        if (hint.isPresent() && font.width(hint.get()) > hintRoom && dialog.showsAnswers()) {
            hint = Optional.of(Component.translatable("npc_assembler.hint.choose_short", KeyIcons.icon(mc.options.keyUse)));
        }
        if (hint.isPresent() && dialog.canExit()) {
            // the NPC allows leaving early: show the exit key next to the other hints
            hint = Optional.of(Component.empty().append(hint.get()).append("  ")
                    .append(Component.translatable("npc_assembler.hint.exit", KeyIcons.icon("esc"))));
        }
        if (hint.isPresent()) {
            Component hintText = hint.get().copy().withStyle(hintStyle);
            int hw = font.width(hintText);
            int color = GuiUtil.withAlpha(theme.dialogHint, alpha);
            graphics.drawString(font, hintText, hintRight - hw, y + boxH - theme.dialogHintBottom, color, false);
        }
        RenderSystem.disableBlend();
    }

    private static void drawPortrait(GuiGraphics graphics, ClientDialog dialog, Theme theme, int x, int y, int boxH) {
        Minecraft mc = Minecraft.getInstance();
        if (theme.dialogPortrait == 0 || mc.level == null || dialog.entityId() < 0) {
            return;
        }
        if (!(mc.level.getEntity(dialog.entityId()) instanceof LivingEntity npc)) {
            return;
        }
        int x1 = x + theme.dialogPortraitLeft;
        int y1 = y + theme.dialogPortraitTop;
        int x2 = x1 + theme.dialogPortraitWidth;
        // the frame keeps its size at the top of the box when the box grows, so the portrait does too
        int y2 = y + Math.min(boxH, Slice.of(theme.dialogBox).height) - theme.dialogPortraitBottom;
        if (x2 - x1 < 8 || y2 - y1 < 8) {
            return;
        }
        float height = Math.max(0.5F, npc.getBbHeight());
        float width = Math.max(0.3F, npc.getBbWidth());
        // leave a margin so arms and robes stay inside the frame, then apply the NPC's own size and offset
        int fit = (int) Math.min((y2 - y1) * 0.7F / height, (x2 - x1) * 0.6F / width);
        int scale = Math.max(2, fit * dialog.info().modelScale / 100);
        int ox = dialog.info().modelOffsetX;
        int oy = dialog.info().modelOffsetY;
        // HUD callbacks can run with depth testing off (Fabric's runs after vanilla turns it off), and
        // then armor and held items are drawn over or under the body in the wrong order. Draw the
        // NPC with depth testing on, on a cleared depth buffer so earlier HUD elements can't hide it.
        graphics.flush();
        boolean depthTestWasOn = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        GuiUtil.clearDepth();
        RenderSystem.enableDepthTest();
        //? if >=1.21 {
        // the NPC looks a bit to the right, towards the text
        // the clip area stays the frame. The entity is moved by drawing it in a shifted area and clipping to the frame
        graphics.enableScissor(x1, y1, x2, y2);
        InventoryScreen.renderEntityInInventoryFollowsMouse(graphics, x1 + ox, y1 + oy, x2 + ox, y2 + oy, scale, 0.0625F,
                (x1 + x2) / 2.0F + ox + 40.0F, (y1 + y2) / 2.0F + oy - 6.0F, npc);
        graphics.disableScissor();
        //?} else {
        /*graphics.enableScissor(x1, y1, x2, y2);
        int feetY = (int) ((y1 + y2) / 2.0F + height * scale / 2.0F) + oy;
        // the NPC looks a bit to the right, towards the text
        InventoryScreen.renderEntityInInventoryFollowsMouse(graphics, (x1 + x2) / 2 + ox, feetY, scale, -40.0F, 0.0F, npc);
        graphics.disableScissor();
        *///?}
        graphics.flush();
        if (!depthTestWasOn) {
            RenderSystem.disableDepthTest();
        }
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
        Style dialogStyle = Style.EMPTY.withFont(theme.dialogFont);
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

    // a narrator's box is wider inside (no portrait frame)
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

    // An NPC name that is a key in the client's current language is translated, so one program can talk in
    // every language. Anything else is literal text (a missing key would render as the key itself, so we
    // check existence first). ${player} in a translated value is filled with the local player's name.
    // Pages and answers go through #richText instead.
    private static String translate(String text) {
        if (text.isEmpty() || !I18n.exists(text)) {
            return text;
        }
        // the raw lang value: I18n.get would run it through String.format and return "Format error: ..."
        // on placeholders, which RichText then substitutes itself
        String resolved = Language.getInstance().getOrDefault(text);
        LocalPlayer player = Minecraft.getInstance().player;
        return player == null ? resolved : resolved.replace("${player}", player.getName().getString());
    }

    // Dialog text (a page or an answer) as shown: a lang key in the client's language is translated first, then the
    // RichText markup is applied. ${player} left in the text is the local player's name,
    // ${self} and ${selfName} the NPC's name (translated like the name tab), and
    // $<key> translations use the client's language.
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
        // the raw lang value, not I18n.get: that runs String.format on it and returns "Format error: ..."
        // when it has placeholders. The $<key, args> substitution of %s is done by RichText instead
        return I18n.exists(key) ? Optional.of(Language.getInstance().getOrDefault(key)) : Optional.empty();
    }

    private static List<FormattedText> wrap(Font font, Component text, int width, Style baseStyle) {
        return font.getSplitter().splitLines(text, Math.max(20, width), baseStyle);
    }

    private static void drawScaled(GuiGraphics graphics, Font font, Component text, int x, int y, float scale, int color, boolean shadow) {
        drawScaled(graphics, font, (FormattedText) text, x, y, scale, color, shadow);
    }

    private static void drawScaled(GuiGraphics graphics, Font font, FormattedText text, int x, int y, float scale, int color, boolean shadow) {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(scale, scale, 1.0F);
        graphics.drawString(font, Language.getInstance().getVisualOrder(text), 0, 0, color, shadow);
        graphics.pose().popPose();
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
