package net.to0pa.npc_assembler.client.impl.editor;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.client.api.EditorSkinScreen;
import net.to0pa.npc_assembler.client.impl.GuiUtil;
import net.to0pa.npc_assembler.client.impl.Slice;
import net.to0pa.npc_assembler.client.mixin.MultiLineEditBoxAccessor;
import net.to0pa.npc_assembler.impl.theme.Theme;
import org.jetbrains.annotations.ApiStatus;
import org.joml.Vector3f;

import java.util.List;
import java.util.Optional;
import java.util.function.*;

/**
 * Editor UI textures in textures/gui/editor/ui/, all replaceable. Each tiles per its .png.mcmeta like the block textures.
 */
@ApiStatus.Internal
public final class EditorSkin {
    public static final ResourceLocation BACKGROUND = tex("background");
    public static final ResourceLocation TOP_BAR = tex("top_bar");
    public static final ResourceLocation SIDE_BAR = tex("side_bar");
    public static final ResourceLocation BOTTOM_BAR = tex("bottom_bar");
    public static final ResourceLocation PANEL = tex("panel");
    /**
     * Sound pack cards: normal, mouse over, chosen.
     */
    public static final ResourceLocation PANEL_BLUE = tex("panel_blue");
    public static final ResourceLocation PANEL_HOVER = tex("panel_hover");
    public static final ResourceLocation PANEL_SELECTED = tex("panel_selected");
    /**
     * The preview (play) button of the sound packs: icon_right.png and its _hover version.
     */
    public static final ResourceLocation ICON_PLAY = tex("icon_right");
    public static final ResourceLocation ICON_PLAY_HOVER = tex("icon_right_hover");
    public static final ResourceLocation MENU = tex("menu");
    public static final ResourceLocation TEXT_FIELD = tex("text_field");
    public static final ResourceLocation TEXT_FIELD_FOCUSED = tex("text_field_focused");
    /**
     * An 18x18 item slot (trade items, item picker grid and tabs).
     */
    public static final ResourceLocation ITEM_SLOT = tex("item_slot");
    public static final ResourceLocation LOGO = tex("logo");
    /**
     * The trash blocks are dropped on to delete them (16x26: the lid on top, cut at {@code TRASH_LID_V}, the bin below).
     */
    public static final ResourceLocation TRASH = tex("trash");
    /**
     * The icon of the palette's "Pinned" category (5x9).
     */
    public static final ResourceLocation PIN = tex("pin");
    public static final int PIN_W = 5;
    public static final int PIN_H = 9;
    /**
     * The icon of the palette's Bundle category (8x8), in the category panel, its title and its entries.
     */
    public static final ResourceLocation BUNDLE = tex("category_bundle");
    public static final int BUNDLE_SIZE = 8;
    // the arrow in the middle of the palette's left strip (hover it for the category panel)
    public static final ResourceLocation CATEGORY_ARROW = tex("category_arrow");
    public static final int CATEGORY_ARROW_W = 4;
    public static final int CATEGORY_ARROW_H = 8;
    /**
     * A category's icon in the category panel (9x9): {@code <namespace>:textures/gui/editor/ui/category_<path>.png},
     * so addons can give their own categories one. Null when the category has no such texture.
     */
    public static final int CATEGORY_ICON_SIZE = 9;
    /**
     * The Discord logo at the bottom of the category panel (16x16).
     */
    public static final ResourceLocation DISCORD = tex("discord");
    public static final int DISCORD_SIZE = 16;
    private static final java.util.Map<ResourceLocation, Optional<ResourceLocation>> CATEGORY_ICONS = new java.util.HashMap<>();

    public static @org.jspecify.annotations.Nullable ResourceLocation categoryIcon(ResourceLocation categoryId) {
        return CATEGORY_ICONS.computeIfAbsent(categoryId, id -> {
            String path = "textures/gui/editor/ui/category_" + id.getPath() + ".png";
            //? if >=1.21 {
            ResourceLocation texture = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), path);
            //?} else {
            /*ResourceLocation texture = new ResourceLocation(id.getNamespace(), path);
             *///?}
            return Minecraft.getInstance().getResourceManager().getResource(texture).map(resource -> texture);
        }).orElse(null);
    }

    /**
     * Forgets which categories have an icon (resource packs may have changed).
     */
    public static void clearCategoryIcons() {
        CATEGORY_ICONS.clear();
    }
    /**
     * The font of the palette and settings panel titles: assets/npc_assembler/font/title.json (Minecraft Ten
     * from font/minecraft_ten.ttf, falling back to the normal font while that file is missing).
     */
    public static final ResourceLocation TITLE_FONT = NpcAssembler.id("title");

    /**
     * Titles are drawn this many times bigger than normal text.
     */
    public static final float TITLE_SCALE = 1.5F;
    /**
     * Height of a title line, in GUI pixels.
     */
    public static final int TITLE_HEIGHT = Math.round(9 * TITLE_SCALE);

    /**
     * Draws {@code text} as a title: in the title font, {@link #TITLE_SCALE} times bigger, top left at (x, y).
     */
    public static void drawTitle(GuiGraphics graphics, Font font, Component text, int x, int y, int color) {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(TITLE_SCALE, TITLE_SCALE, 1);
        graphics.drawString(font, title(text), 0, 0, color, false);
        graphics.pose().popPose();
    }

    /**
     * Like {@link #drawTitle}, but never wider than {@code maxWidth}: a longer title is cut off at that width and
     * slides slowly from its start to its end and back, so all of it can be read.
     */
    public static void drawScrollingTitle(GuiGraphics graphics, Font font, Component text, int x, int y, int maxWidth, int color) {
        int textWidth = Math.round(font.width(title(text)) * TITLE_SCALE);
        drawScrolling(graphics, x, y - 1, maxWidth, TITLE_HEIGHT + 2, textWidth,
                offset -> drawTitle(graphics, font, text, x - offset, y, color));
    }

    /**
     * Draws something {@code contentWidth} wide in a box {@code maxWidth} wide at (x, y): {@code draw} gets the offset
     * to shift it left by. Content that fits is drawn once with offset 0. Longer content is cut off at the box and
     * slides slowly from its start to its end and back, so all of it can be read.
     */
    public static void drawScrolling(GuiGraphics graphics, int x, int y, int maxWidth, int height, int contentWidth, IntConsumer draw) {
        if (contentWidth <= maxWidth) {
            draw.accept(0);
            return;
        }
        int overflow = contentWidth - maxWidth;
        // eases in and out at both ends, like vanilla's scrolling button labels. Longer overflows take longer
        double seconds = Util.getMillis() / 1000.0;
        double period = Math.max(overflow * 0.5, 3.0);
        double phase = Math.sin(Math.PI / 2 * Math.cos(Math.PI * 2 * seconds / period)) / 2 + 0.5;
        int offset = (int) Math.round(Mth.lerp(phase, overflow, 0));
        // the scissor box is in screen space, so place it where the current pose puts the box
        Vector3f topLeft = graphics.pose().last().pose().transformPosition(new Vector3f(x, y, 0));
        int left = Math.round(topLeft.x());
        int top = Math.round(topLeft.y());
        graphics.flush();
        graphics.enableScissor(left, top, left + maxWidth, top + height);
        draw.accept(offset);
        graphics.flush();
        graphics.disableScissor();
    }

    /**
     * {@code text} in the title font.
     */
    public static Component title(Component text) {
        return text.copy().withStyle(style -> style.withFont(TITLE_FONT));
    }

    private EditorSkin() {}

    private static ResourceLocation tex(String name) {
        return NpcAssembler.id("textures/gui/editor/ui/" + name + ".png");
    }

    /**
     * True while an editor window is open: any screen implementing {@link EditorSkinScreen} (all of this
     * package's screens do, and addon screens can too).
     */
    public static boolean active() {
        return Minecraft.getInstance().screen instanceof EditorSkinScreen;
    }

    /** The arrow of a category title: pointing down when open, sideways when folded. */
    public enum FoldArrow {
        EXPANDED("category_expanded"),
        COLLAPSED("category_collapsed");

        private final ResourceLocation texture;

        FoldArrow(String name) {
            this.texture = tex(name);
        }

        public static FoldArrow of(boolean collapsed) {
            return collapsed ? COLLAPSED : EXPANDED;
        }
    }

    /**
     * A category title row in the settings panel: an arrow (category_expanded / category_collapsed.png, 7x7) that
     * folds the category. The whole row is clickable; the title text itself is drawn by the panel.
     */
    public static final class FoldButton extends Button {
        public static final int ARROW_SIZE = 7;
        private final FoldArrow arrow;

        public FoldButton(int x, int y, int width, int height, Component title, FoldArrow arrow, OnPress onPress) {
            super(x, y, width, height, title, onPress, DEFAULT_NARRATION);
            this.arrow = arrow;
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            drawArrow(graphics, getX(), getY() + (getHeight() - ARROW_SIZE) / 2, arrow);
        }

        /** The fold arrow alone, also used by the block palette's category titles. */
        public static void drawArrow(GuiGraphics graphics, int x, int y, FoldArrow arrow) {
            RenderSystem.enableBlend();
            graphics.blit(arrow.texture, x, y, 0, 0, ARROW_SIZE, ARROW_SIZE, ARROW_SIZE, ARROW_SIZE);
            RenderSystem.disableBlend();
        }
    }

    /**
     * A square button whose look is one picture: icon_NAME.png, icon_NAME_hover.png, icon_NAME_disabled.png.
     */
    public static final class IconButton extends Button {
        private final ResourceLocation normal;
        private final ResourceLocation hover;
        private final ResourceLocation disabled;

        public IconButton(String icon, int x, int y, int size, Component name, OnPress onPress) {
            super(x, y, size, size, name, onPress, DEFAULT_NARRATION);
            this.normal = tex("icon_" + icon);
            this.hover = tex("icon_" + icon + "_hover");
            this.disabled = tex("icon_" + icon + "_disabled");
            setTooltip(Tooltip.create(name));
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            ResourceLocation tex = !active ? disabled : isHoveredOrFocused() ? hover : normal;
            Slice size = Slice.of(tex);
            GuiUtil.withShadow(graphics, () -> graphics.blit(tex, getX(), getY(), getWidth(), getHeight(), 0, 0, size.width, size.height, size.width, size.height));
        }
    }

    /**
     * A text button with its own textures: NAME.png, NAME_highlighted.png, NAME_disabled.png (e.g. button_danger).
     */
    public static final class SkinnedButton extends Button {
        private final ResourceLocation normal;
        private final ResourceLocation highlighted;
        private final ResourceLocation disabled;

        public SkinnedButton(String texture, int x, int y, int width, int height, Component message, OnPress onPress) {
            super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
            this.normal = tex(texture);
            this.highlighted = tex(texture + "_highlighted");
            this.disabled = tex(texture + "_disabled");
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            ResourceLocation tex = !active ? disabled : isHoveredOrFocused() ? highlighted : normal;
            GuiUtil.slicedShadowed(graphics, tex, getX(), getY(), getWidth(), getHeight());
            renderString(graphics, Minecraft.getInstance().font, active ? 0xFFFFFFFF : 0xFFA0A0A0);
        }
    }

    /**
     * A big button.png button with a 16x16 icon at its left (textures/gui/editor/ui/ICON.png), e.g. the NPC block's menu buttons.
     */
    public static final class IconTextButton extends Button {
        private static final ResourceLocation NORMAL = tex("button");
        private static final ResourceLocation HIGHLIGHTED = tex("button_highlighted");
        private static final ResourceLocation DISABLED = tex("button_disabled");
        private static final int ICON_SIZE = 16;

        private final ResourceLocation icon;

        public IconTextButton(String icon, int x, int y, int width, int height, Component message, OnPress onPress) {
            super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
            this.icon = tex(icon);
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            ResourceLocation tex = !active ? DISABLED : isHoveredOrFocused() ? HIGHLIGHTED : NORMAL;
            GuiUtil.slicedShadowed(graphics, tex, getX(), getY(), getWidth(), getHeight());
            int inset = (getHeight() - ICON_SIZE) / 2;
            RenderSystem.enableBlend();
            graphics.blit(icon, getX() + inset, getY() + inset, 0, 0, ICON_SIZE, ICON_SIZE, ICON_SIZE, ICON_SIZE);
            RenderSystem.disableBlend();
            renderString(graphics, Minecraft.getInstance().font, active ? 0xFFFFFFFF : 0xFFA0A0A0);
        }
    }

    /**
     * A button that cycles through {@code values} on click (backwards with shift), drawn like
     * {@link SkinnedButton} with button.png. Shows "label: value", or only the value when the label is empty.
     */
    public static final class Choice<T> extends Button {
        private static final ResourceLocation NORMAL = tex("button");
        private static final ResourceLocation HIGHLIGHTED = tex("button_highlighted");
        private static final ResourceLocation DISABLED = tex("button_disabled");

        private final Component label;
        private final List<T> values;
        private final Function<T, Component> name;
        private final Consumer<T> onChange;
        private int index;

        public Choice(int x, int y, int width, int height, Component label, List<T> values, T initial,
                      Function<T, Component> name, Consumer<T> onChange) {
            super(x, y, width, height, Component.empty(), Choice::ignorePress, DEFAULT_NARRATION);
            this.label = label;
            this.values = List.copyOf(values);
            this.name = name;
            this.onChange = onChange;
            this.index = Math.max(0, this.values.indexOf(initial));
            updateMessage();
        }

        private static void ignorePress(Button button) {
            // clicks are handled by onPress below
        }

        public T value() {
            return values.get(index);
        }

        @Override
        public void onPress() {
            int step = Screen.hasShiftDown() ? values.size() - 1 : 1;
            index = (index + step) % values.size();
            updateMessage();
            onChange.accept(value());
        }

        private void updateMessage() {
            Component shown = name.apply(value());
            setMessage(label.getString().isEmpty() ? shown : CommonComponents.optionNameValue(label, shown));
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            ResourceLocation tex = !active ? DISABLED : isHoveredOrFocused() ? HIGHLIGHTED : NORMAL;
            GuiUtil.slicedShadowed(graphics, tex, getX(), getY(), getWidth(), getHeight());
            renderString(graphics, Minecraft.getInstance().font, active ? 0xFFFFFFFF : 0xFFA0A0A0);
        }
    }

    /**
     * A setting name with a switch at the right. Clicking anywhere on the row flips it.
     */
    public static final class Toggle extends AbstractButton {
        public static final int HEIGHT = 14;
        private static final ResourceLocation ON = tex("toggle_on");
        private static final ResourceLocation OFF = tex("toggle_off");
        private final Consumer<Boolean> onChange;
        private boolean value;

        public Toggle(int x, int y, int width, Component name, boolean value, Consumer<Boolean> onChange) {
            super(x, y, width, HEIGHT, name);
            this.value = value;
            this.onChange = onChange;
        }

        @Override
        public void onPress() {
            value = !value;
            onChange.accept(value);
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            Font font = Minecraft.getInstance().font;
            int color = Theme.get().panelText;
            graphics.drawString(font, getMessage(), getX(), getY() + (HEIGHT - 8) / 2, color, false);
            ResourceLocation tex = value ? ON : OFF;
            Slice size = Slice.of(tex);
            int tx = getX() + getWidth() - size.width;
            int ty = getY() + (HEIGHT - size.height) / 2;
            GuiUtil.withShadow(graphics, () -> graphics.blit(tex, tx, ty, 0, 0, size.width, size.height, size.width, size.height));
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    public static void drawSlot(GuiGraphics graphics, int x, int y) {
        GuiUtil.withShadow(graphics, () -> graphics.blit(ITEM_SLOT, x, y, 0, 0, 18, 18, 18, 18));
    }

    /**
     * A clickable item slot (opens the item picker) with the item's tooltip on hover.
     */
    public static final class ItemSlot extends AbstractButton {
        private final Supplier<ItemStack> stack;
        private final Runnable action;

        public ItemSlot(int x, int y, Component name, Supplier<ItemStack> stack,
                        Runnable action) {
            super(x, y, 18, 18, name);
            this.stack = stack;
            this.action = action;
        }

        @Override
        public void onPress() {
            action.run();
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            drawSlot(graphics, getX(), getY());
            ItemStack item = stack.get();
            if (!item.isEmpty()) {
                // items are drawn 150 in front. Pull them back so menus and the bottom bar still cover them
                graphics.pose().pushPose();
                graphics.pose().translate(0, 0, -140); // keeps a block item's back half in front of the panel
                graphics.renderItem(item, getX() + 1, getY() + 1);
                graphics.pose().popPose();
            }
            if (isHovered()) {
                graphics.fill(getX() + 1, getY() + 1, getX() + 17, getY() + 17, 0x60FFFFFF);
                EditorScreen.showTooltip(item, getMessage());
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    /**
     * A clickable square filled with a color (e.g. the NPC name color). Opens a {@link ColorPickerScreen}.
     */
    public static final class ColorSwatch extends AbstractButton {
        private final IntSupplier color;
        private final Runnable action;

        public ColorSwatch(int x, int y, int size, Component name, IntSupplier color, Runnable action) {
            super(x, y, size, size, name);
            this.color = color;
            this.action = action;
            setTooltip(Tooltip.create(name));
        }

        @Override
        public void onPress() {
            action.run();
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            int x1 = getX();
            int y1 = getY();
            int x2 = x1 + getWidth();
            int y2 = y1 + getHeight();
            GuiUtil.withShadow(graphics, () -> graphics.fill(x1, y1, x2, y2, 0xFF000000));
            graphics.fill(x1 + 1, y1 + 1, x2 - 1, y2 - 1, 0xFF000000 | color.getAsInt());
            if (isHoveredOrFocused()) {
                graphics.renderOutline(x1, y1, getWidth(), getHeight(), 0xFFFFFFFF);
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    /**
     * A one-line text box drawn with text_field.png.
     */
    public static final class Field extends EditBox {
        private static final int INSET_X = 4;
        private final int insetY;
        private final int outerW;
        private final int outerH;
        private Optional<VariableCompleter> completer = Optional.empty();

        public Field(Font font, int x, int y, int width, int height, Component message) {
            super(font, x + INSET_X, y + (height - 8) / 2, width - INSET_X * 2, height - (height - 8) / 2, message);
            this.insetY = (height - 8) / 2;
            this.outerW = width;
            this.outerH = height;
            setBordered(false);
            setTextColor(Theme.get().fieldText);
        }

        /**
         * Suggests these variable names while {@code ${...}} is typed (see {@link VariableCompleter}).
         */
        public Field withVariables(List<String> names) {
            completer = Optional.of(new VariableCompleter(names));
            return this;
        }

        @Override
        public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            if (isVisible()) {
                GuiUtil.slicedShadowed(graphics, isFocused() ? TEXT_FIELD_FOCUSED : TEXT_FIELD, getX() - INSET_X, getY() - insetY, outerW, outerH);
            }
            super.renderWidget(graphics, mouseX, mouseY, partialTick);
            if (isVisible() && isFocused() && completer.isPresent()) {
                VariableCompleter suggestions = completer.get();
                suggestions.update(getValue(), getCursorPosition());
                suggestions.render(graphics, Minecraft.getInstance().font, getScreenX(getCursorPosition()), getY() - insetY + outerH);
            }
        }

        @Override
        public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
            if (isFocused() && completer.isPresent()) {
                VariableCompleter suggestions = completer.get();
                suggestions.update(getValue(), getCursorPosition());
                Optional<VariableCompleter.Completion> completion = suggestions.keyPressed(keyCode);
                if (completion.isPresent()) {
                    apply(completion.get());
                    return true;
                }
            }
            return super.keyPressed(keyCode, scanCode, modifiers);
        }

        private void apply(VariableCompleter.Completion completion) {
            if (completion.start() == completion.end() && completion.text().isEmpty()) {
                return;
            }
            String value = getValue();
            setValue(value.substring(0, completion.start()) + completion.text() + value.substring(completion.end()));
            int cursor = Math.min(completion.cursor(), getValue().length());
            setCursorPosition(cursor);
            setHighlightPos(cursor);
        }
    }

    /**
     * A multi-line box for commands, with variable suggestions (see {@link VariableCompleter}).
     */
    public static final class Area extends MultiLineEditBox {
        private final Font font;
        private final VariableCompleter completer = new VariableCompleter(VariableCompleter.NAMES);

        public Area(Font font, int x, int y, int width, int height, Component placeholder, Component message) {
            super(font, x, y, width, height, placeholder, message);
            this.font = font;
        }

        private MultilineTextField field() {
            return ((MultiLineEditBoxAccessor) (Object) this).npc_assembler$textField();
        }

        @Override
        public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            super.renderWidget(graphics, mouseX, mouseY, partialTick);
            if (!isFocused() || !visible) {
                return;
            }
            completer.update(getValue(), field().cursor());
            if (completer.active()) {
                VariableCompleter.CursorPoint point = VariableCompleter.cursorPoint(font, getValue(), field().cursor(), width - totalInnerPadding());
                completer.render(graphics, font, getX() + innerPadding() + point.x(),
                        getY() + innerPadding() + (point.line() + 1) * font.lineHeight - (int) scrollAmount() + 1);
            }
        }

        @Override
        public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
            if (isFocused()) {
                completer.update(getValue(), field().cursor());
                Optional<VariableCompleter.Completion> completion = completer.keyPressed(keyCode);
                if (completion.isPresent()) {
                    VariableCompleter.apply(field(), completion.get());
                    return true;
                }
            }
            return super.keyPressed(keyCode, scanCode, modifiers);
        }

        @Override
        protected void renderBackground(GuiGraphics graphics) {
            GuiUtil.slicedShadowed(graphics, isFocused() ? TEXT_FIELD_FOCUSED : TEXT_FIELD, getX(), getY(), getWidth(), getHeight());
        }

        /**
         * No scroll bar at the side: the mouse wheel and the cursor still scroll.
         */
        @Override
        protected boolean scrollbarVisible() {
            return false;
        }
    }
}
