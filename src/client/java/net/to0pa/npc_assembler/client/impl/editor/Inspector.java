package net.to0pa.npc_assembler.client.impl.editor;

import net.to0pa.npc_assembler.api.value.ItemSpec;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.block.ValueBlock;
import net.to0pa.npc_assembler.client.api.BlockEditors;
import net.to0pa.npc_assembler.client.api.BlockPanel;
import net.to0pa.npc_assembler.client.impl.ClientParticles;
import net.to0pa.npc_assembler.client.impl.GuiUtil;
import net.to0pa.npc_assembler.client.impl.SoundPackAudio;
import net.to0pa.npc_assembler.impl.backport.mannequin.Mannequin;
import net.to0pa.npc_assembler.impl.block.*;
import net.to0pa.npc_assembler.impl.server.SoundPacks;
import net.to0pa.npc_assembler.impl.theme.Theme;
import net.to0pa.npc_assembler.impl.theme.Themes;
import org.jetbrains.annotations.ApiStatus;

import java.util.*;
import java.util.function.*;

@ApiStatus.Internal
public final class Inspector implements BlockPanel {
    static final Object BASE = new Object();
    static final int WIDTH = 214;
    // a value block's settings are a single small field: its panel is a narrow popup above the block
    static final int POPUP_WIDTH = 120;
    // a popup grows wider (up to this) so its title, captions, choices and toggles show their whole text
    static final int POPUP_MAX_WIDTH = 240;
    private static final int PAD = 8;
    // Room for the panel title left of the close button. Longer names scroll (EditorSkin.drawScrollingTitle).
    private static final int TITLE_MARGIN = PAD * 2 + 16 + 4;
    private static final int FIELD_H = 16;
    private static final int GAP = 4;
    // room a choice button needs around its text, and a toggle next to its name (switch + gap)
    private static final int CHOICE_TEXT_MARGIN = 10;
    private static final int TOGGLE_ROOM = 28;
    private static final int ANSWER_LENGTH = 64;
    private static final int CATEGORY_MARGIN = 5;
    private static final int MENU_BUTTON_H = 24;
    private static final int BACK_W = 16 + 2;

    private record Label(Component text, int x, int y, int color) {
    }

    final Object target;
    private final EditorScreen screen;
    private final List<AbstractWidget> widgets = new ArrayList<>();
    private final List<Label> labels = new ArrayList<>();
    private int x;
    final boolean popup;
    private int width;
    // while building a popup: the width its content needs to show all its text (see need / fitPopupWidth)
    private int needed;
    private int y;
    private int height;
    private int cursorY;
    private int contentTop;
    int page;
    private Consumer<GuiGraphics> swatch = graphics -> {
    };
    private boolean removeArmed;
    // Folded category titles (translation keys), kept while the game runs.
    private static final Set<String> COLLAPSED = new HashSet<>();
    // While inside a folded category: where its content started, to drop it at the next category.
    private int foldedFrom = -1;
    private int foldedLabels;
    private Consumer<GuiGraphics> foldedSwatch;
    // set by external(key): the next setting built gets the external coin (see takeExternal)
    private ExternalSetting<?> pendingExternal;
    // set by row(...): the next widgets share one row (see slot / endSlot)
    private float[] row;
    private int rowIndex;
    private int rowX;
    private int rowHeight;
    private boolean rowCoin;
    private String rowCoinLine;

    private enum BaseMenu {MAIN, CHAT, ENTITY}

    private BaseMenu baseMenu = BaseMenu.MAIN;

    // SHRINKING: a value block's popup going back into its block, the opening played backwards
    private enum Motion {STILL, OPENING, CLOSING, SHRINKING}

    private Motion motion = Motion.STILL;
    private long motionStart;
    private int fromX;
    private int fromY;
    private int fromW;
    private int fromH;
    private final Map<AbstractWidget, int[]> home = new HashMap<>();
    private int maxHeight = Integer.MAX_VALUE;
    private double scroll;
    private double targetScroll;
    private long lastFrame;

    Inspector(EditorScreen screen, Object target) {
        this.screen = screen;
        this.target = target;
        this.popup = isPopup(target);
        this.width = popup ? POPUP_WIDTH : WIDTH;
    }

    // Value blocks open a small popup above themselves instead of the full settings panel.
    static boolean isPopup(Object target) {
        return target instanceof ValueBlock<?>;
    }

    int width() {
        return width;
    }

    @Override
    public boolean narrator() {
        return screen.isNarrator();
    }

    // A popup's content needs this much width to show its text (ignored for the docked panel).
    private void need(int w) {
        needed = Math.max(needed, w);
    }

    // After a build: widens or narrows a popup to what its content needed (POPUP_WIDTH to POPUP_MAX_WIDTH, and no
    // wider than maxWidth). True when the width changed, so the popup must be built again.
    boolean fitPopupWidth(int maxWidth) {
        if (!popup) {
            return false;
        }
        int fitted = Math.max(POPUP_WIDTH, Math.min(Math.min(POPUP_MAX_WIDTH, maxWidth), needed));
        if (fitted == width) {
            return false;
        }
        width = fitted;
        return true;
    }

    int height() {
        return height;
    }

    boolean contains(double mx, double my) {
        return mx >= x && mx < x + width && my >= y && my < y + shownHeight();
    }

    private int shownHeight() {
        return Math.min(height, maxHeight);
    }

    void setMaxHeight(int maxHeight) {
        this.maxHeight = Math.max(40, maxHeight);
        scrollBy(0);
    }

    void scrollBy(double amount) {
        int max = Math.max(0, height - shownHeight());
        targetScroll = Mth.clamp(targetScroll + amount, 0, max);
        scroll = Mth.clamp(scroll, 0, max);
    }

    private void animateScroll() {
        long now = System.nanoTime();
        double seconds = lastFrame == 0 ? 0 : Math.min(0.1, (now - lastFrame) / 1.0E9);
        lastFrame = now;
        scroll = EditorScreen.ease(scroll, targetScroll, seconds);
    }

    void build(int x, int y) {
        this.x = x;
        this.y = y;
        widgets.clear();
        labels.clear();
        swatch = graphics -> {
        };
        cursorY = y + PAD;
        needed = 0;
        foldedFrom = -1;
        pendingExternal = null;
        row = null;

        boolean submenu = target == BASE && baseMenu != BaseMenu.MAIN;
        Component title;
        if (target == BASE) {
            title = Component.translatable(baseTitleKey());
        } else {
            title = Component.translatable(((Program) target).kind().translationKey());
        }
        int titleY = cursorY - 2;
        int titleWidth = submenu ? (width - TITLE_MARGIN) - BACK_W : (width - TITLE_MARGIN);
        if (popup) {
            // the small popup: its name in the normal font (Minecraft Seven), bold, centred on the close button
            Component bold = title.copy().withStyle(ChatFormatting.BOLD);
            need(screen.font().width(bold) + TITLE_MARGIN);
            int textY = y + PAD + 1;
            swatch = swatch.andThen(graphics -> EditorSkin.drawScrolling(graphics, x + PAD, textY - 1, titleWidth, 10,
                    screen.font().width(bold), offset -> graphics.drawString(screen.font(), bold, x + PAD - offset, textY,
                            Theme.get().panelText, false)));
            cursorY += 13;
        } else {
            swatch = swatch.andThen(graphics -> EditorSkin.drawScrollingTitle(graphics, screen.font(), title, x + PAD, titleY,
                    titleWidth, Theme.get().panelText));
            cursorY += EditorSkin.TITLE_HEIGHT + 1;
        }
        if (submenu) {
            add(new EditorSkin.IconButton("left", x + width - PAD - 16 - BACK_W, y + PAD - 3, 16,
                    Component.translatable("npc_assembler.editor.settings_back"), value -> showBaseMenu(BaseMenu.MAIN)));
        }
        add(new EditorSkin.IconButton("close", x + width - PAD - 16, y + PAD - 3, 16,
                Component.translatable("npc_assembler.editor.close_panel"), value -> screen.closeInspector()));
        cursorY += 4;
        contentTop = cursorY;

        if (target == BASE) {
            buildBase(screen.program().info);
        } else {
            Program block = (Program) target;
            try {
                BlockEditors.of(block).buildPanel(this, block);
            } catch (RuntimeException error) {
                NpcAssembler.LOGGER.error("Settings panel of {} failed", block.kind(), error);
                warning(Component.literal(error.toString()));
            }
        }
        endCategory();
        height = cursorY - y + PAD - GAP;
        home.clear();
        for (AbstractWidget widget : widgets) {
            home.put(widget, new int[]{widget.getX(), widget.getY()});
        }
    }

    void remove() {
        detach();
        widgets.clear();
    }

    void detach() {
        widgets.forEach(screen::removePanelWidget);
    }

    void startOpening(int bx, int by, int bw, int bh) {
        fromW = Math.min(bw, 24);
        fromH = Math.min(bh, 12);
        fromX = bx + (bw - fromW) / 2;
        fromY = by + (bh - fromH) / 2;
        motion = Motion.OPENING;
        motionStart = Util.getMillis();
    }

    // The popup shrinks back into the block at (bx, by, bw, bh): the opening animation, reversed.
    void startShrinking(int bx, int by, int bw, int bh) {
        detach();
        fromW = Math.min(bw, 24);
        fromH = Math.min(bh, 12);
        fromX = bx + (bw - fromW) / 2;
        fromY = by + (bh - fromH) / 2;
        motion = Motion.SHRINKING;
        motionStart = Util.getMillis();
    }

    void startClosing() {
        detach();
        motion = Motion.CLOSING;
        motionStart = Util.getMillis();
    }

    boolean moving() {
        return motion != Motion.STILL;
    }

    boolean closed() {
        return motion == Motion.CLOSING && progress(Theme.get().panelCloseMs) >= 1.0F
                || motion == Motion.SHRINKING && progress(Theme.get().panelOpenMs) >= 1.0F;
    }

    private float progress(int duration) {
        return duration <= 0 ? 1.0F : Math.min(1.0F, (Util.getMillis() - motionStart) / (float) duration);
    }

    void render(GuiGraphics graphics, Font font, int screenW, int mouseX, int mouseY, float partialTick) {
        Theme theme = Theme.get();
        if (motion == Motion.OPENING || motion == Motion.SHRINKING) {
            float phase = progress(theme.panelOpenMs);
            if (motion == Motion.SHRINKING) {
                phase = 1.0F - phase; // the same path, backwards
            }
            // ease out (quint): leaves the block quickly, settles softly
            float eased = 1.0F - (float) Math.pow(1.0F - phase, 5);
            int rx = Math.round(fromX + (x - fromX) * eased);
            int ry = Math.round(fromY + (y - fromY) * eased);
            int rw = Math.round(fromW + (width - fromW) * eased);
            int rh = Math.round(fromH + (shownHeight() - fromH) * eased);
            GuiUtil.slicedShadowed(graphics, EditorSkin.PANEL, rx, ry, rw, rh);
            graphics.flush();
            // the content rides along with the frame's top-left corner and is revealed as it grows
            graphics.enableScissor(rx + 1, ry + 1, rx + rw - 1, ry + rh - 1);
            drawContent(graphics, font, rx - x, ry - y - (int) scroll, ry, ry + rh, mouseX, mouseY, partialTick);
            graphics.disableScissor();
            if (motion == Motion.OPENING && phase >= 1.0F) {
                motion = Motion.STILL;
            }
            return;
        }
        int dx = 0;
        if (motion == Motion.CLOSING) {
            float phase = progress(theme.panelCloseMs);
            float eased = phase * phase * phase; // ease in: starts gently, then leaves
            dx = Math.round((screenW - x + 4) * eased);
        }
        animateScroll();
        int shown = shownHeight();
        GuiUtil.slicedShadowed(graphics, EditorSkin.PANEL, x + dx, y, width, shown);
        graphics.flush();
        graphics.enableScissor(x + dx + 1, y + 1, x + dx + width - 1, y + shown - 1);
        drawContent(graphics, font, dx, -(int) scroll, y, y + shown, mouseX, mouseY, partialTick);
        graphics.disableScissor();
        if (height > shown) {
            // scroll bar: where the visible part sits in the whole panel
            int barH = Math.max(12, shown * (shown - 4) / height);
            int barY = y + 2 + (int) ((shown - 4 - barH) * scroll / (height - shown));
            int barX = x + dx + width - 5;
            graphics.fill(barX, barY, barX + 2, barY + barH, (theme.panelText & 0xFFFFFF) | 0xC0000000);
        }
    }

    private void drawContent(GuiGraphics graphics, Font font, int dx, int dy, int clipTop, int clipBottom,
                             int mouseX, int mouseY, float partialTick) {
        graphics.pose().pushPose();
        graphics.pose().translate(dx, dy, 0);
        for (Label label : labels) {
            graphics.drawString(font, label.text, label.x, label.y, label.color, false);
        }
        swatch.accept(graphics);
        graphics.pose().popPose();
        boolean still = motion == Motion.STILL;
        for (AbstractWidget widget : widgets) {
            int[] pos = home.get(widget);
            if (pos != null) {
                widget.setX(pos[0] + dx);
                widget.setY(pos[1] + dy);
            }
            // scrolled out of sight: hidden, so it can't be clicked under the bars
            widget.visible = widget.getY() + widget.getHeight() > clipTop && widget.getY() < clipBottom;
            // no hover effects while the panel is moving
            widget.render(graphics, still ? mouseX : -1000, still ? mouseY : -1000, partialTick);
        }
        graphics.flush();
    }

    private String baseTitleKey() {
        return switch (baseMenu) {
            case CHAT -> "npc_assembler.editor.chat_settings";
            case ENTITY -> "npc_assembler.editor.entity_settings";
            case MAIN -> narrator() ? "npc_assembler.editor.base_narrator" : "npc_assembler.editor.base";
        };
    }

    private void buildBase(NpcInfo info) {
        switch (baseMenu) {
            case CHAT -> buildChatSettings(info);
            case ENTITY -> buildEntitySettings(info);
            case MAIN -> buildBaseMenu();
        }
    }

    private void buildBaseMenu() {
        menuButton("menu_chat", "npc_assembler.editor.chat_settings_open",
                narrator() ? "npc_assembler.editor.chat_settings_hint_narrator" : "npc_assembler.editor.chat_settings_hint", BaseMenu.CHAT);
        if (narrator()) {
            // no entity: no entity settings, and narrators are deleted from the Narrators screen
            return;
        }
        menuButton("menu_entity", "npc_assembler.editor.entity_settings_open", "npc_assembler.editor.entity_settings_hint", BaseMenu.ENTITY);

        category("npc_assembler.editor.category.remove");
        // two clicks, so it is not removed by accident
        Button remove = new EditorSkin.SkinnedButton("button_danger", x + PAD, cursorY, width - PAD * 2, FIELD_H + 2, Component.translatable("npc_assembler.editor.remove_npc"), text -> {
            if (removeArmed) {
                screen.removeNpc();
            } else {
                removeArmed = true;
                text.setMessage(Component.translatable("npc_assembler.editor.remove_npc_confirm")
                        .withStyle(ChatFormatting.RED));
            }
        });
        add(remove);
        cursorY += FIELD_H + 2 + GAP;
    }

    private void menuButton(String icon, String key, String hintKey, BaseMenu menu) {
        add(new EditorSkin.IconTextButton(icon, x + PAD, cursorY, width - PAD * 2, MENU_BUTTON_H,
                Component.translatable(key), pressed -> showBaseMenu(menu)));
        cursorY += MENU_BUTTON_H + 3;
        label(Component.translatable(hintKey));
        cursorY += GAP + 4;
    }

    private void showBaseMenu(BaseMenu menu) {
        baseMenu = menu;
        removeArmed = false;
        scroll = 0;
        targetScroll = 0;
        screen.rebuildInspector();
    }

    // The conversation settings page: dialog box, voice, name tag, home.
    private void buildChatSettings(NpcInfo info) {
        Font font = screen.font();
        category("npc_assembler.editor.category.visuals");
        text("npc_assembler.editor.name", info.name, 64, value -> info.name = value);

        caption("npc_assembler.editor.name_color");
        EditBox color = new EditorSkin.Field(font, x + PAD, cursorY, 70, FIELD_H, Component.empty());
        color.setMaxLength(6);
        color.setValue(String.format("%06X", info.nameColor & 0xFFFFFF));
        color.setResponder(text -> {
            try {
                info.nameColor = Integer.parseInt(text, 16) & 0xFFFFFF;
                screen.markEdited();
            } catch (NumberFormatException ignored) {
                // keep the last valid color while typing
            }
        });
        add(color);
        add(new EditorSkin.ColorSwatch(x + PAD + 76, cursorY, FIELD_H, Component.translatable("npc_assembler.editor.color_picker_open"),
                () -> info.nameColor, () -> Minecraft.getInstance().setScreen(new ColorPickerScreen(screen, info.nameColor, picked -> {
            screen.pushUndo();
            info.nameColor = picked;
            screen.markEdited();
        }))));
        cursorY += FIELD_H + GAP;

        if (!narrator()) {
            buildModelOffset(info, font);
        }
        buildVoiceAndConversation(info, font);
        if (!narrator()) {
            buildHome(info, font);
        }
    }

    // where the NPC stands in the dialog box's portrait frame, and its size there
    private void buildModelOffset(NpcInfo info, Font font) {
        caption("npc_assembler.editor.model_offset");
        int third = (width - PAD * 4) / 3;
        EditBox ox = new EditorSkin.Field(font, x + PAD, cursorY, third, FIELD_H, Component.empty());
        ox.setValue(Integer.toString(info.modelOffsetX));
        ox.setResponder(text -> parseInt(text, newValue -> info.modelOffsetX = newValue));
        EditBox oy = new EditorSkin.Field(font, x + PAD * 2 + third, cursorY, third, FIELD_H, Component.empty());
        oy.setValue(Integer.toString(info.modelOffsetY));
        oy.setResponder(text -> parseInt(text, newValue -> info.modelOffsetY = newValue));
        EditBox size = new EditorSkin.Field(font, x + PAD * 3 + third * 2, cursorY, third, FIELD_H, Component.empty());
        size.setValue(Integer.toString(info.modelScale));
        size.setResponder(text -> parseInt(text, newValue -> info.modelScale = clamp(newValue, 10, 400)));
        add(ox);
        add(oy);
        add(size);
        cursorY += FIELD_H + GAP;
    }

    private void buildVoiceAndConversation(NpcInfo info, Font font) {
        category("npc_assembler.editor.category.voice");
        caption("npc_assembler.editor.typing_speed");
        EditBox speed = new EditorSkin.Field(font, x + PAD, cursorY, width - PAD * 2, FIELD_H, Component.empty());
        speed.setValue(Float.toString(info.typingSpeed));
        speed.setResponder(text -> {
            try {
                info.typingSpeed = Mth.clamp(Float.parseFloat(text), 0.05F, 20F);
                screen.markEdited();
            } catch (NumberFormatException ignored) {
                // wait for a valid number
            }
        });
        add(speed);
        cursorY += FIELD_H + GAP;
        caption("npc_assembler.editor.sound_pack");
        SoundPacks.SoundPack pack = SoundPacks.of(info);
        int playW = FIELD_H + 2;
        add(new EditorSkin.SkinnedButton("button_blue", x + PAD, cursorY, width - PAD * 2 - playW - 4, FIELD_H + 2, pack.name(), value -> Minecraft.getInstance().setScreen(
                new SoundPackScreen(screen, info, id -> {
                    screen.pushUndo();
                    if (id.equals(SoundPacks.CUSTOM) && info.customSound.isEmpty()) {
                        // start the custom pack from the pack it replaces
                        SoundPacks.SoundPack from = SoundPacks.of(info);
                        info.customSound = from.sound().map(ResourceLocation::toString).orElse("");
                        info.customVolume = from.volume();
                        info.customPitch = from.pitch();
                        info.customPitchRange = from.pitchRange();
                        info.customEvery = from.every();
                    }
                    info.soundPack = id;
                    screen.markEdited();
                }))));
        add(new EditorSkin.IconButton("right", x + width - PAD - playW, cursorY, playW,
                Component.translatable("npc_assembler.sound_pack_picker.preview"),
                value -> previewTyping(SoundPacks.of(info), info.typingSpeed)));
        cursorY += FIELD_H + 2 + GAP;
        if (SoundPacks.CUSTOM.equals(info.soundPack)) {
            buildCustomSound(info);
        }
        caption("npc_assembler.editor.theme");
        Component themeName = Themes.all().stream().filter(entry -> entry.id().toString().equals(info.theme)).findFirst()
                .map(Themes::name).orElse(Component.literal(info.theme));
        add(new EditorSkin.SkinnedButton("button_blue", x + PAD, cursorY, width - PAD * 2, FIELD_H + 2, themeName,
                value -> Minecraft.getInstance().setScreen(
                        new ThemeScreen(screen, info, id -> {
                            screen.pushUndo();
                            info.theme = id;
                            screen.markEdited();
                        }))));
        cursorY += FIELD_H + 2 + GAP;

        if (!narrator()) {
            // the cooldown is per NPC entity
            number("npc_assembler.editor.cooldown", info.cooldownSeconds, value -> info.cooldownSeconds = Math.max(0, value));
        }
        category("npc_assembler.editor.category.conversation");
        toggle("npc_assembler.editor.freeze", info.freezePlayer, value -> info.freezePlayer = value);
        if (!narrator()) {
            toggle("npc_assembler.editor.lock_camera", info.lockCamera, value -> info.lockCamera = value);
        }
        toggle("npc_assembler.editor.allow_exit", info.allowExit, value -> info.allowExit = value);
        cursorY += GAP;
        if (narrator()) {
            return; // looking at the player and the name tag are the entity's
        }
        add(new EditorSkin.Choice<>(x + PAD, cursorY, width - PAD * 2, FIELD_H + 2, Component.translatable("npc_assembler.editor.look"),
                List.of(LookMode.values()), info.lookMode, mode -> Component.translatable(mode.translationKey()), newValue -> {
            info.lookMode = newValue;
            screen.markEdited();
        }));
        cursorY += FIELD_H + 2 + GAP;
        add(new EditorSkin.Choice<>(x + PAD, cursorY, width - PAD * 2, FIELD_H + 2, Component.translatable("npc_assembler.editor.name_display"),
                List.of(NameDisplay.values()), info.nameDisplay, display -> Component.translatable(display.translationKey()), newValue -> {
            info.nameDisplay = newValue;
            screen.markEdited();
        }));
        cursorY += FIELD_H + 2 + GAP;
    }

    private void buildHome(NpcInfo info, Font font) {
        category("npc_assembler.editor.category.home");
        caption("npc_assembler.editor.home_position");
        int homeW = (width - PAD * 4) / 3;
        int[] home = {info.homeX, info.homeY, info.homeZ};
        for (int i = 0; i < 3; i++) {
            int axis = i;
            EditBox field = new EditorSkin.Field(font, x + PAD + (homeW + PAD) * i, cursorY, homeW, FIELD_H, Component.empty());
            field.setMaxLength(9);
            field.setValue(info.hasHome ? Integer.toString(home[i]) : "");
            field.setResponder(text -> parseInt(text, newValue -> {
                info.hasHome = true;
                switch (axis) {
                    case 0 -> info.homeX = newValue;
                    case 1 -> info.homeY = newValue;
                    default -> info.homeZ = newValue;
                }
            }));
            add(field);
        }
        cursorY += FIELD_H + GAP;
        Entity npcEntity = screen.npcEntity();
        Button here = new EditorSkin.SkinnedButton("button", x + PAD, cursorY, width - PAD * 2, FIELD_H + 2, Component.translatable("npc_assembler.editor.home_here"), text -> {
            Entity entity = screen.npcEntity();
            if (entity == null) {
                return;
            }
            screen.pushUndo();
            info.setHome(entity.getBlockX(), entity.getBlockY(), entity.getBlockZ());
            screen.markEdited();
            screen.rebuildInspector();
        });
        here.active = npcEntity != null;
        add(here);
        cursorY += FIELD_H + 2 + GAP;
        // home is the space on top of the clicked block
        choosePositionButton(PositionPicker.Mode.WALK, clicked -> {
            BlockPos above = clicked.above();
            info.setHome(above.getX(), above.getY(), above.getZ());
        });
        toggle("npc_assembler.editor.return_home", info.returnHome, text -> info.returnHome = text);
        toggle("npc_assembler.editor.relative", info.relative, text -> setRelative(info, text));
        if (info.relative) {
            label(Component.translatable("npc_assembler.editor.relative_hint"));
        }
    }

    // The vanilla entity settings page: AI, damage, sounds, equipment.
    private void buildEntitySettings(NpcInfo info) {
        category("npc_assembler.editor.category.behavior");
        toggle("npc_assembler.editor.disable_ai", info.disableAi, value -> info.disableAi = value);
        toggle("npc_assembler.editor.invulnerable", info.invulnerable, value -> info.invulnerable = value);
        toggle("npc_assembler.editor.silent", info.silent, value -> info.silent = value);

        if (screen.npcEntity() instanceof Mannequin) {
            buildMannequin(info);
        }

        category("npc_assembler.editor.category.equipment");
        // shown as the NPC's defaults from now on, even when the entity had nothing to fill it with
        info.hasEquipment = true;
        label(Component.translatable("npc_assembler.editor.equipment_count", info.equipment.itemCount()));
        button(Component.translatable("npc_assembler.editor.equipment_edit"), () -> screen.openEquipmentEditor(info.equipment));
    }

    private void buildMannequin(NpcInfo info) {
        // shown as the NPC's own from now on, like the equipment
        info.hasMannequin = true;
        category("npc_assembler.editor.category.mannequin");
        text("npc_assembler.editor.mannequin_skin", info.mannequinSkin, 16, value -> info.mannequinSkin = value.trim());
        add(new EditorSkin.Choice<>(x + PAD, cursorY, width - PAD * 2, FIELD_H + 2, Component.translatable("npc_assembler.editor.mannequin_pose"),
                List.of(MannequinPose.values()), info.mannequinPose, pose -> Component.translatable(pose.translationKey()), newValue -> {
            info.mannequinPose = newValue;
            screen.markEdited();
        }));
        cursorY += FIELD_H + 2 + GAP;
    }

    void buildDialog(Dialog dialog) {
        Font font = screen.font();

        category("npc_assembler.editor.category.speech");
        page = Mth.clamp(page, 0, dialog.pages.size() - 1);
        Component pageLabel = Component.translatable("npc_assembler.editor.page", page + 1, dialog.pages.size());
        labels.add(new Label(pageLabel, x + PAD, cursorY + 4, Theme.get().panelText));
        int bx = x + width - PAD - 3 * 18 - 16;
        add(small(bx, "left", "npc_assembler.editor.page_previous", page > 0, () -> page--));
        add(small(bx + 18, "right", "npc_assembler.editor.page_next", page < dialog.pages.size() - 1, () -> page++));
        add(small(bx + 36, "plus", "npc_assembler.editor.page_add", dialog.pages.size() < Dialog.MAX_PAGES, () -> {
            screen.pushUndo();
            dialog.pages.add(page + 1, "");
            dialog.shiftPageExternals(page + 1, 1);
            page++;
        }));
        add(small(bx + 54, "minus", "npc_assembler.editor.page_remove", dialog.pages.size() > 1, () -> {
            screen.pushUndo();
            dialog.shiftPageExternals(page, -1);
            dialog.pages.remove(page);
            page = Math.max(0, page - 1);
        }));
        cursorY += 18;

        MultiLineEditBox text = new RichTextArea(font, x + PAD, cursorY, width - PAD * 2 - 20, 62,
                Component.translatable("npc_assembler.editor.text_hint"), Component.empty(), TextEditorScreen.PALETTE);
        text.setCharacterLimit(Dialog.MAX_PAGE_LENGTH);
        text.setValue(dialog.pages.get(page));
        int editedPage = page;
        text.setValueListener(newText -> {
            dialog.pages.set(editedPage, newText);
            screen.markEdited();
        });
        add(text);
        add(pen(x + width - PAD - 16, text::getValue, Dialog.MAX_PAGE_LENGTH, newText -> dialog.pages.set(editedPage, newText)));
        if (page < Dialog.MAX_PAGES) {
            // the page's coin, centred under its pen: the page's text can come from a Text value block
            int coinY = cursorY;
            cursorY += 20;
            externalButton(Dialog.pageSetting(page), text, ExternalButton.HEIGHT, x + width - PAD - 16 + (16 - ExternalButton.WIDTH) / 2);
            cursorY = coinY;
        }
        cursorY += 62 + GAP + 10;

        category("npc_assembler.editor.answers");
        if (dialog.answers.isEmpty()) {
            labels.add(new Label(Component.translatable("npc_assembler.editor.no_answers"), x + PAD, cursorY,
                    Theme.get().panelText));
            cursorY += 12;
        }
        for (int i = 0; i < dialog.answers.size(); i++) {
            Dialog.Answer answer = dialog.answers.get(i);
            int index = i;
            // the answer's coin at the far right, after its pen and remove buttons
            int coinRoom = i < Dialog.MAX_ANSWERS ? ExternalButton.SPACE : 0;
            int answerW = width - PAD * 2 - 40 - coinRoom;
            EditBox box = new EditorSkin.Field(font, x + PAD, cursorY, answerW, FIELD_H, Component.empty())
                    .withVariables(VariableCompleter.NAMES);
            if (i < Dialog.MAX_ANSWERS) {
                externalButton(Dialog.answerSetting(i), box, FIELD_H);
            }
            box.setMaxLength(ANSWER_LENGTH);
            box.setValue(answer.text);
            box.setResponder(newValue -> {
                answer.text = newValue;
                screen.markEdited();
            });
            add(box);
            add(pen(x + width - PAD - 36 - coinRoom, box::getValue, ANSWER_LENGTH, newText -> answer.text = newText));
            add(small(x + width - PAD - 16 - coinRoom, "close", "npc_assembler.editor.answer_remove", true, () -> {
                screen.pushUndo();
                dialog.removeAnswerExternal(index);
                dialog.answers.remove(index);
            }));
            cursorY += FIELD_H + 2;
        }
        cursorY += 2;
        Button addAnswer = new EditorSkin.SkinnedButton("button_blue", x + PAD, cursorY, width - PAD * 2, FIELD_H + 2, Component.translatable("npc_assembler.editor.add_answer"), value -> {
            screen.pushUndo();
            dialog.answers.add(new Dialog.Answer(
                    Component.translatable("npc_assembler.editor.new_answer").getString(), ShortcutKey.NONE, new ArrayList<>()));
            screen.rebuildInspector();
        });
        addAnswer.active = dialog.answers.size() < Dialog.MAX_ANSWERS;
        add(addAnswer);
        cursorY += FIELD_H + 2 + GAP;
    }

    void buildCommand(Command command) {
        // the coin at the box's top right: a Text value block can give the commands (one per line)
        MultiLineEditBox box = new EditorSkin.Area(screen.font(), x + PAD, cursorY, width - PAD * 2 - ExternalButton.SPACE, 70,
                Component.translatable("npc_assembler.editor.commands_hint"), Component.empty());
        externalButton(Command.COMMANDS_SETTING, box, FIELD_H);
        box.setCharacterLimit(4000);
        box.setValue(String.join("\n", command.commands));
        box.setValueListener(value -> {
            command.commands = new ArrayList<>(Arrays.asList(value.split("\n", -1)));
            screen.markEdited();
        });
        add(box);
        cursorY += 70 + GAP + 10; // room for the "12/4000" counter under the box
        add(new EditorSkin.Choice<>(x + PAD, cursorY, width - PAD * 2, FIELD_H + 2, Component.translatable("npc_assembler.editor.run_as"),
                List.of(Command.RunAs.values()), command.runAs, value -> Component.translatable(value.translationKey()), newValue -> {
            command.runAs = newValue;
            screen.markEdited();
        }));
        cursorY += FIELD_H + 2 + GAP;
    }

    void buildTrade(Trade block) {
        Font font = screen.font();
        Theme theme = Theme.get();
        if (block.trades.isEmpty()) {
            label(Component.translatable("npc_assembler.editor.no_trades"), theme.panelText);
        }
        for (int i = 0; i < block.trades.size(); i++) {
            Trade.Offer trade = block.trades.get(i);
            int index = i;
            if (i > 0) {
                int lineY = cursorY - 3;
                swatch = swatch.andThen(graphics -> graphics.fill(x + PAD, lineY, x + width - PAD, lineY + 1,
                        (Theme.get().panelText & 0xFFFFFF) | 0x40000000));
            }
            labels.add(new Label(Component.translatable("npc_assembler.editor.trade_number", i + 1), x + PAD, cursorY + 4,
                    theme.panelText));
            // each item row and the uses get a coin at the far right (an item and its amount turn external together)
            boolean coins = i < Trade.MAX_TRADES;
            int coinRoom = coins ? ExternalButton.SPACE : 0;
            add(small(x + width - PAD - 16, "close", "npc_assembler.editor.trade_remove", true, () -> {
                screen.pushUndo();
                block.removeTradeExternals(index);
                block.trades.remove(index);
            }));
            cursorY += 18;
            itemRow(font, trade, i, Trade.Slot.COST_A, "npc_assembler.editor.trade_cost");
            itemRow(font, trade, i, Trade.Slot.COST_B, "npc_assembler.editor.trade_cost_b");
            itemRow(font, trade, i, Trade.Slot.RESULT, "npc_assembler.editor.trade_result");
            labels.add(new Label(Component.translatable("npc_assembler.editor.trade_uses"), x + PAD, cursorY + 4,
                    theme.panelText));
            EditBox uses = new EditorSkin.Field(font, x + width - PAD - TRADE_COUNT_W - coinRoom, cursorY, TRADE_COUNT_W, FIELD_H,
                    Component.translatable("npc_assembler.editor.trade_uses"));
            uses.setMaxLength(3);
            uses.setValue(Integer.toString(trade.maxUses));
            uses.setResponder(text -> parseInt(text, newValue -> trade.maxUses = clamp(newValue, 1, Trade.MAX_USES)));
            if (coins) {
                externalButton(Trade.usesSetting(i), uses, FIELD_H);
            }
            add(uses);
            cursorY += FIELD_H + GAP + 6;
        }
        Button addTrade = new EditorSkin.SkinnedButton("button_blue", x + PAD, cursorY, width - PAD * 2, FIELD_H + 2, Component.translatable("npc_assembler.editor.add_trade"), text -> {
            screen.pushUndo();
            block.trades.add(Trade.Offer.createDefault());
            screen.markEdited();
            screen.rebuildInspector();
        });
        addTrade.active = block.trades.size() < Trade.MAX_TRADES;
        add(addTrade);
        cursorY += FIELD_H + 2 + GAP;
        labels.add(new Label(Component.translatable("npc_assembler.editor.trade_help"), x + PAD, cursorY, theme.panelText));
        cursorY += 12;
    }

    private static final int TRADE_COUNT_W = 28;

    // An item slot, id field and count field on one line. Picked items keep their custom data.
    private void itemRow(Font font, Trade.Offer trade, int index, Trade.Slot slot, String hintKey) {
        boolean coin = index < Trade.MAX_TRADES;
        int coinRoom = coin ? ExternalButton.SPACE : 0;
        int rowY = cursorY;
        int fieldX = x + PAD + 22;
        int fieldW = width - PAD * 2 - 22 - 4 - TRADE_COUNT_W - coinRoom;
        HolderLookup.Provider registries = screen.registries();
        ItemStack[] shown = {trade.stack(slot, registries)};
        EditorSkin.Field box = new EditorSkin.Field(font, fieldX, rowY, fieldW, FIELD_H, Component.translatable(hintKey));
        box.setMaxLength(100);
        box.setValue(trade.id(slot));
        box.setHint(Component.translatable(hintKey).withStyle(ChatFormatting.GRAY));
        Runnable recolor = () -> {
            Theme theme = Theme.get();
            String id = trade.id(slot);
            if (trade.data[slot.ordinal()] != null) {
                box.setTextColor(theme.fieldTextCustom);
            } else if (id.isBlank() || Trade.item(id).isPresent()) {
                box.setTextColor(theme.fieldText);
            } else {
                box.setTextColor(theme.colorWarning);
            }
        };
        recolor.run();
        box.setResponder(newValue -> {
            trade.setId(slot, newValue.trim());
            shown[0] = trade.stack(slot, registries);
            recolor.run();
            screen.markEdited();
        });
        add(box);
        EditBox amount = new EditorSkin.Field(font, x + width - PAD - TRADE_COUNT_W - coinRoom, rowY, TRADE_COUNT_W, FIELD_H,
                Component.translatable("npc_assembler.editor.trade_count_field"));
        amount.setMaxLength(2);
        amount.setValue(Integer.toString(trade.count(slot)));
        amount.setResponder(text -> parseInt(text, newValue -> {
            trade.setCount(slot, newValue);
            shown[0] = trade.stack(slot, registries);
        }));
        add(amount);
        EditorSkin.ItemSlot itemSlot = add(new EditorSkin.ItemSlot(x + PAD, rowY - 1, Component.translatable("npc_assembler.editor.trade_pick"),
                () -> shown[0].isEmpty() && !trade.id(slot).isBlank() ? new ItemStack(Items.BARRIER) : shown[0],
                () -> screen.openItemPicker(picked -> {
                    screen.pushUndo();
                    boolean fromInventory = ItemPickerScreen.lastPickFromInventory;
                    trade.data[slot.ordinal()] = null;
                    trade.setId(slot, ItemData.itemId(picked));
                    if (ItemData.isCustom(picked)) {
                        ItemStack one = picked.copyWithCount(1);
                        trade.data[slot.ordinal()] = ItemData.save(one, registries).orElse(null);
                    }
                    if (fromInventory) {
                        trade.setCount(slot, picked.getCount());
                    }
                    screen.markEdited();
                })));
        if (coin) {
            // the item from an Item value block, the amount from a Number value block
            externalButton(Trade.itemSetting(index, slot), box, FIELD_H);
            if (filled(Trade.itemSetting(index, slot))) {
                lock(itemSlot);
            }
            if (filled(Trade.countSetting(index, slot))) {
                lock(amount);
            }
        }
        cursorY += FIELD_H + 2;
    }

    void buildParticles(Particle block) {
        Font font = screen.font();
        Theme theme = Theme.get();
        caption("npc_assembler.editor.particle_id");
        int chooseW = 50;
        int iconW = 18;
        int fieldX = x + PAD + iconW + 4;
        int coinRoom = ExternalButton.SPACE; // a Text value block can give the particle id
        EditBox id = new EditorSkin.Field(font, fieldX, cursorY, x + width - PAD * 2 - chooseW - coinRoom - fieldX, FIELD_H, Component.empty());
        id.setMaxLength(200);
        id.setValue(block.particle);
        id.setCursorPosition(0);
        id.setHighlightPos(0);
        id.setTextColor(ClientParticles.options(block.particle).isPresent() ? theme.fieldText : theme.colorWarning);
        id.setResponder(text -> {
            block.particle = text.trim();
            id.setTextColor(ClientParticles.options(text).isPresent() ? theme.fieldText : theme.colorWarning);
            screen.markEdited();
        });
        add(id);
        int iconX = x + PAD;
        int iconY = cursorY - 2;
        swatch = swatch.andThen(graphics -> {
            EditorSkin.drawSlot(graphics, iconX, iconY);
            ParticlePickerScreen.drawParticle(graphics, block.particle, iconX + 1, iconY + 1, 16);
        });
        Button choose = add(new EditorSkin.SkinnedButton("button", x + width - PAD - chooseW - coinRoom, cursorY - 1, chooseW, FIELD_H + 2, Component.translatable("npc_assembler.editor.sound_choose"), value -> screen.openParticlePicker(picked -> {
            screen.pushUndo();
            block.particle = picked.getNamespace().equals("minecraft") ? picked.getPath() : picked.toString();
            screen.markEdited();
        })));
        externalButton(Particle.PARTICLE_SETTING, id, FIELD_H);
        if (filled(Particle.PARTICLE_SETTING)) {
            lock(choose);
        }
        cursorY += FIELD_H + GAP;

        // each setting on its own row with its coin (x, y and z share one, like their holes on the block)
        caption("npc_assembler.editor.particle_offset");
        row(1, 1, 1);
        external(Particle.X_SETTING.key());
        numberField(null, block.x, value -> block.x = Particle.clampOffset(value));
        external(Particle.Y_SETTING.key());
        numberField(null, block.y, value -> block.y = Particle.clampOffset(value));
        external(Particle.Z_SETTING.key());
        numberField(null, block.z, value -> block.z = Particle.clampOffset(value));
        external(Particle.AMOUNT_SETTING.key());
        intField("npc_assembler.editor.particle_amount", block.amount, value -> block.amount = Particle.clampAmount(value));
        external(Particle.RADIUS_SETTING.key());
        numberField("npc_assembler.editor.particle_radius", block.radius, value -> block.radius = Particle.clampRadius(value));
        external(Particle.SPEED_SETTING.key());
        numberField("npc_assembler.editor.particle_speed", block.speed, value -> block.speed = Particle.clampSpeed(value));
        // empty = the particle's own gravity
        external(Particle.GRAVITY_SETTING.key());
        EditBox gravity = field("npc_assembler.editor.particle_gravity", block.hasGravity() ? formatSpeed(block.gravity) : "", 5, text -> {
            if (text.isBlank()) {
                block.gravity = Double.NaN;
                screen.markEdited();
            } else {
                parseFloat(text, newValue -> block.gravity = Particle.clampGravity(newValue));
            }
        });
        gravity.setHint(Component.translatable("npc_assembler.editor.particle_gravity_default").withStyle(ChatFormatting.GRAY));
    }

    private static void previewTyping(SoundPacks.SoundPack pack, float speed) {
        PREVIEW = pack;
        previewShown = 0;
        previewSpeed = speed;
        SoundPackAudio.typed(pack, -1, 0);
    }

    private static SoundPacks.SoundPack PREVIEW;
    private static float previewShown;
    private static float previewSpeed;

    static void tickPreview() {
        if (PREVIEW != null) {
            int before = (int) previewShown;
            previewShown += previewSpeed;
            int after = (int) previewShown;
            if (after >= 28) {
                PREVIEW = null;
            } else {
                SoundPackAudio.typed(PREVIEW, before, after);
            }
        }
    }

    private void buildCustomSound(NpcInfo info) {
        Font font = screen.font();
        Theme theme = Theme.get();
        caption("npc_assembler.editor.sound_id");
        int chooseW = 50;
        EditBox id = new EditorSkin.Field(font, x + PAD, cursorY, width - PAD * 3 - chooseW, FIELD_H, Component.empty());
        id.setMaxLength(200);
        id.setValue(info.customSound);
        id.setCursorPosition(0);
        id.setHighlightPos(0);
        Predicate<String> known = value -> {
            ResourceLocation key = ResourceLocation.tryParse(value.trim().toLowerCase(Locale.ROOT));
            return value.isBlank() || key != null && Minecraft.getInstance().getSoundManager().getAvailableSounds().contains(key);
        };
        id.setTextColor(known.test(info.customSound) ? theme.fieldText : theme.colorWarning);
        id.setResponder(text -> {
            info.customSound = text.trim();
            id.setTextColor(known.test(text) ? theme.fieldText : theme.colorWarning);
            screen.markEdited();
        });
        add(id);
        add(new EditorSkin.SkinnedButton("button", x + width - PAD - chooseW, cursorY - 1, chooseW, FIELD_H + 2, Component.translatable("npc_assembler.editor.sound_choose"), value -> screen.openSoundPicker(picked -> {
            screen.pushUndo();
            info.customSound = picked.toString();
            screen.markEdited();
        })));
        cursorY += FIELD_H + GAP;
        int half = (width - PAD * 3) / 2;
        labels.add(new Label(Component.translatable("npc_assembler.editor.sound_volume"), x + PAD, cursorY, theme.panelText));
        labels.add(new Label(Component.translatable("npc_assembler.editor.sound_pitch"), x + PAD * 2 + half, cursorY, theme.panelText));
        cursorY += 12;
        EditBox volume = new EditorSkin.Field(font, x + PAD, cursorY, half, FIELD_H, Component.empty());
        volume.setMaxLength(5);
        volume.setValue(formatSpeed(info.customVolume));
        volume.setResponder(text -> parseFloat(text, newValue -> info.customVolume = Mth.clamp(newValue, 0, 1)));
        EditBox pitch = new EditorSkin.Field(font, x + PAD * 2 + half, cursorY, half, FIELD_H, Component.empty());
        pitch.setMaxLength(5);
        pitch.setValue(formatSpeed(info.customPitch));
        pitch.setResponder(text -> parseFloat(text, newValue -> info.customPitch = Mth.clamp(newValue, 0.5F, 2)));
        add(volume);
        add(pitch);
        cursorY += FIELD_H + GAP;
        labels.add(new Label(Component.translatable("npc_assembler.editor.sound_pitch_range"), x + PAD, cursorY, theme.panelText));
        labels.add(new Label(Component.translatable("npc_assembler.editor.sound_every"), x + PAD * 2 + half, cursorY, theme.panelText));
        cursorY += 12;
        EditBox range = new EditorSkin.Field(font, x + PAD, cursorY, half, FIELD_H, Component.empty());
        range.setMaxLength(5);
        range.setValue(formatSpeed(info.customPitchRange));
        range.setResponder(text -> parseFloat(text, newValue -> info.customPitchRange = Mth.clamp(newValue, 0, 1.5F)));
        EditBox every = new EditorSkin.Field(font, x + PAD * 2 + half, cursorY, half, FIELD_H, Component.empty());
        every.setMaxLength(2);
        every.setValue(Integer.toString(info.customEvery));
        every.setResponder(text -> parseInt(text, newValue -> info.customEvery = Mth.clamp(newValue, 1, 20)));
        add(range);
        add(every);
        cursorY += FIELD_H + GAP;
    }

    void buildSound(Sound block) {
        Font font = screen.font();
        Theme theme = Theme.get();
        caption("npc_assembler.editor.sound_id");
        int chooseW = 50;
        int coinRoom = ExternalButton.SPACE; // a Text value block can give the sound id
        EditBox id = new EditorSkin.Field(font, x + PAD, cursorY, width - PAD * 3 - chooseW - coinRoom, FIELD_H, Component.empty());
        id.setMaxLength(200);
        id.setValue(block.sound);
        id.setCursorPosition(0);
        id.setHighlightPos(0);
        Predicate<String> known = text -> {
            ResourceLocation key = ResourceLocation.tryParse(text.trim().toLowerCase(Locale.ROOT));
            return key != null && Minecraft.getInstance().getSoundManager().getAvailableSounds().contains(key);
        };
        id.setTextColor(known.test(block.sound) ? theme.fieldText : theme.colorWarning);
        id.setResponder(text -> {
            block.sound = text.trim();
            id.setTextColor(known.test(text) ? theme.fieldText : theme.colorWarning);
            screen.markEdited();
        });
        add(id);
        Button choose = add(new EditorSkin.SkinnedButton("button", x + width - PAD - chooseW - coinRoom, cursorY - 1, chooseW, FIELD_H + 2, Component.translatable("npc_assembler.editor.sound_choose"), value -> screen.openSoundPicker(picked -> {
            screen.pushUndo();
            block.sound = picked.getNamespace().equals("minecraft") ? picked.getPath() : picked.toString();
            screen.markEdited();
        })));
        externalButton(Sound.SOUND_SETTING, id, FIELD_H);
        if (filled(Sound.SOUND_SETTING)) {
            lock(choose);
        }
        cursorY += FIELD_H + GAP;

        // one per row, each with its coin
        external(Sound.VOLUME_SETTING.key());
        numberField("npc_assembler.editor.sound_volume", block.volume, value -> block.volume = Sound.clampVolume((float) value));
        external(Sound.PITCH_SETTING.key());
        numberField("npc_assembler.editor.sound_pitch", block.pitch, value -> block.pitch = Sound.clampPitch((float) value));

        caption("npc_assembler.editor.sound_heard_by");
        add(new EditorSkin.Choice<>(x + PAD, cursorY, width - PAD * 2, FIELD_H + 2, Component.empty(),
                List.of(Sound.Target.values()), block.target, text -> Component.translatable(text.translationKey()), newValue -> {
            block.target = newValue;
            screen.markEdited();
        }));
        cursorY += FIELD_H + 2 + GAP;
        add(new EditorSkin.SkinnedButton("button", x + PAD, cursorY, width - PAD * 2, FIELD_H + 2, Component.translatable("npc_assembler.editor.sound_preview"),
                text -> SoundPickerScreen.preview(block.sound, block.volume, block.pitch)));
        cursorY += FIELD_H + 2 + GAP;
    }

    private void parseFloat(String text, Consumer<Float> setter) {
        try {
            setter.accept(Float.parseFloat(text.trim().replace(',', '.')));
            screen.markEdited();
        } catch (NumberFormatException ignored) {
            // wait for a valid number
        }
    }

    // Toggles relative positions, converting Walk positions so they keep pointing at the same blocks.
    private void setRelative(NpcInfo info, boolean relative) {
        if (relative == info.relative) {
            return;
        }
        if (!info.hasHome) {
            Entity entity = screen.npcEntity();
            BlockPos pos = entity != null ? entity.blockPosition() : Minecraft.getInstance().player.blockPosition();
            info.setHome(pos.getX(), pos.getY(), pos.getZ());
        }
        int sign = relative ? -1 : 1;
        screen.program().forEachBlock(block -> {
            if (block instanceof Walk walk) {
                walk.x += sign * info.homeX;
                walk.y += sign * info.homeY;
                walk.z += sign * info.homeZ;
            } else if (block instanceof WorldBlock worldBlock) {
                worldBlock.x += sign * info.homeX;
                worldBlock.y += sign * info.homeY;
                worldBlock.z += sign * info.homeZ;
            }
            shiftGetBlockValues(block, sign, info);
        });
        info.relative = relative;
        screen.rebuildInspector();
    }

    // The Get block at value blocks in a block's holes (and in theirs), moved like the World blocks' positions.
    private static void shiftGetBlockValues(Program block, int sign, NpcInfo info) {
        for (ExternalSetting<?> setting : block.externalSettings()) {
            ValueBlock<?> value = block.input(setting.key());
            if (value == null) {
                continue;
            }
            if (value instanceof GetBlockValue get) {
                get.x += sign * info.homeX;
                get.y += sign * info.homeY;
                get.z += sign * info.homeZ;
            }
            shiftGetBlockValues(value, sign, info);
        }
    }

    // Get block at (in its popup): X Y Z with one coin (their holes are inside the block), and the button to click the
    // block instead.
    void buildGetBlock(GetBlockValue block) {
        caption(screen.program().info.relative ? "npc_assembler.editor.walk_offset" : "npc_assembler.editor.walk_position");
        row(1, 1, 1);
        external(GetBlockValue.X_SETTING.key());
        intField(null, block.x, value -> block.x = value);
        external(GetBlockValue.Y_SETTING.key());
        intField(null, block.y, value -> block.y = value);
        external(GetBlockValue.Z_SETTING.key());
        intField(null, block.z, value -> block.z = value);
        choosePositionButton(PositionPicker.Mode.BLOCK, clicked -> {
            BlockPos here = walkPosition(screen.program(), clicked);
            block.x = here.getX();
            block.y = here.getY();
            block.z = here.getZ();
        });
    }

    static BlockPos walkPosition(NpcProgram program, BlockPos here) {
        NpcInfo info = program.info;
        return info.relative && info.hasHome ? here.offset(-info.homeX, -info.homeY, -info.homeZ) : here;
    }

    void buildWalk(Walk walk) {
        category("npc_assembler.editor.category.destination");
        caption(screen.program().info.relative ? "npc_assembler.editor.walk_offset" : "npc_assembler.editor.walk_position");
        // x, y and z on one row with one coin, like their holes on one block line
        row(1, 1, 1);
        external(Walk.X_SETTING.key());
        intField(null, walk.x, value -> walk.x = value);
        external(Walk.Y_SETTING.key());
        intField(null, walk.y, value -> walk.y = value);
        external(Walk.Z_SETTING.key());
        intField(null, walk.z, value -> walk.z = value);
        // the NPC walks to the space on top of the clicked block
        choosePositionButton(PositionPicker.Mode.WALK, clicked -> {
            BlockPos here = walkPosition(screen.program(), clicked.above());
            walk.x = here.getX();
            walk.y = here.getY();
            walk.z = here.getZ();
        });
        category("npc_assembler.editor.category.options");
        external(Walk.TELEPORT_SETTING.key());
        toggle("npc_assembler.editor.walk_teleport", walk.teleport, text -> {
            walk.teleport = text;
            screen.rebuildInspector();
        });
        // a teleport has no speed and nothing to wait for, unless a value block decides whether it teleports
        boolean walks = !walk.teleport || walk.isExternal(Walk.TELEPORT_SETTING.key());
        if (walks) {
            external(Walk.SPEED_SETTING.key());
            numberField("npc_assembler.editor.walk_speed", walk.speed, value -> walk.speed = Walk.clampSpeed(value));
        }
        external(Walk.FOLLOW_SETTING.key());
        toggle("npc_assembler.editor.walk_follow", walk.followPlayer, value -> walk.followPlayer = value);
        if (walks) {
            external(Walk.WAIT_SETTING.key());
            toggle("npc_assembler.editor.walk_wait", walk.waitArrival, value -> walk.waitArrival = value);
        }
        external(Walk.RETURN_SETTING.key());
        toggle("npc_assembler.editor.walk_return", walk.returnAfter, value -> walk.returnAfter = value);
    }

    void buildRandomOutput(RandomOutput block) {
        label(Component.translatable("npc_assembler.editor.random_output_help"));
        Component countLabel = Component.translatable("npc_assembler.editor.random_output_count", block.branchCount(), RandomOutput.MAX_OUTPUTS);
        labels.add(new Label(countLabel, x + PAD, cursorY + 4, Theme.get().panelText));
        int buttonX = x + width - PAD - 2 * 18 + 2;
        add(small(buttonX, "plus", "npc_assembler.editor.random_output_add", block.canAddOutput(), () -> {
            screen.pushUndo();
            block.addOutput();
        }));
        add(small(buttonX + 18, "minus", "npc_assembler.editor.random_output_remove", block.canRemoveOutput(), () -> {
            screen.pushUndo();
            block.removeOutput();
        }));
        cursorY += 18 + GAP;
    }

    // If: how many "Else if" outputs (+ adds one above Else, - removes the last one).
    void buildIf(IfCondition block) {
        label(Component.translatable("npc_assembler.editor.if_help"));
        Component countLabel = Component.translatable("npc_assembler.editor.if_count", block.conditionCount() - 1, IfCondition.MAX_CONDITIONS - 1);
        labels.add(new Label(countLabel, x + PAD, cursorY + 4, Theme.get().panelText));
        int buttonX = x + width - PAD - 2 * 18 + 2;
        add(small(buttonX, "plus", "npc_assembler.editor.if_add", block.canAddCondition(), () -> {
            screen.pushUndo();
            block.addCondition();
        }));
        add(small(buttonX + 18, "minus", "npc_assembler.editor.if_remove", block.canRemoveCondition(), () -> {
            screen.pushUndo();
            block.removeCondition();
        }));
        cursorY += 18 + GAP;
    }

    // Loop: how it works, then how many times (a coin makes the count a hole on the Repeat bar).
    void buildLoop(Loop block) {
        label(Component.translatable("npc_assembler.editor.loop_help", Loop.MAX_TIMES));
        external(Loop.TIMES_SETTING.key());
        intField("npc_assembler.editor.loop_count", block.times, value -> block.times = Loop.clampTimes(value));
    }

    // The X Y Z fields of a World block, with a button to click the block instead.
    void buildWorldPosition(WorldBlock block) {
        category("npc_assembler.editor.category.target_block");
        caption(screen.program().info.relative ? "npc_assembler.editor.walk_offset" : "npc_assembler.editor.walk_position");
        // x, y and z on one row with one coin, like their holes on one block line (as in Walk)
        row(1, 1, 1);
        external(WorldBlock.X_SETTING.key());
        intField(null, block.x, value -> block.x = value);
        external(WorldBlock.Y_SETTING.key());
        intField(null, block.y, value -> block.y = value);
        external(WorldBlock.Z_SETTING.key());
        intField(null, block.z, value -> block.z = value);
        choosePositionButton(PositionPicker.Mode.BLOCK, clicked -> {
            BlockPos here = walkPosition(screen.program(), clicked);
            block.x = here.getX();
            block.y = here.getY();
            block.z = here.getZ();
        });
    }

    // Closes the editor until a block is clicked, then applies it as one undo step.
    private void choosePositionButton(PositionPicker.Mode mode, Consumer<BlockPos> setter) {
        add(new EditorSkin.SkinnedButton("button_blue", x + PAD, cursorY, width - PAD * 2, FIELD_H + 2,
                Component.translatable("npc_assembler.editor.walk_choose"), button ->
                PositionPicker.start(screen, mode, clicked -> {
                    screen.pushUndo();
                    setter.accept(clicked);
                    screen.markEdited();
                })));
        cursorY += FIELD_H + 2 + GAP;
    }

    static final double LOOK_REACH = 64.0;

    // Get block at, made from the palette: the block under the player's crosshair, like the World blocks.
    static void setToLookedAtBlock(NpcProgram program, GetBlockValue block) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        BlockPos here = player.blockPosition();
        if (player.pick(LOOK_REACH, 1.0F, false) instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            here = hit.getBlockPos();
        }
        here = walkPosition(program, here);
        block.x = here.getX();
        block.y = here.getY();
        block.z = here.getZ();
    }

    // The block under the player's crosshair (entities ignored, up to 64 blocks), else the player's position.
    static void setToLookedAtBlock(NpcProgram program, WorldBlock block) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }

        BlockPos here = player.blockPosition();
        if (player.pick(LOOK_REACH, 1.0F, false) instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            here = hit.getBlockPos();
        }

        here = walkPosition(program, here);
        block.x = here.getX();
        block.y = here.getY();
        block.z = here.getZ();
    }

    static String formatSpeed(double speed) {
        double rounded = Math.round(speed * 100) / 100.0;
        return rounded == Math.rint(rounded) ? Integer.toString((int) rounded) : Double.toString(rounded);
    }

    void buildGoto(Goto jump) {
        List<Dialog> dialogs = screen.program().dialogs();
        if (dialogs.isEmpty()) {
            label(Component.translatable("npc_assembler.editor.goto_none"), Theme.get().colorWarning);
            return;
        }
        List<String> ids = new ArrayList<>();
        for (Dialog dialog : dialogs) {
            ids.add(dialog.id);
        }
        String initial = ids.contains(jump.target) ? jump.target : ids.get(0);
        if (!initial.equals(jump.target)) {
            jump.target = initial;
            screen.markEdited();
        }
        caption("npc_assembler.editor.goto_target");
        add(new EditorSkin.Choice<>(x + PAD, cursorY, width - PAD * 2, FIELD_H + 2, Component.empty(), ids, initial, id ->
                Component.literal(BlockPainter.findDialog(screen.program(), id).map(Dialog::displayName).orElse(id)), newValue -> {
            jump.target = newValue;
            screen.markEdited();
        }));
        cursorY += FIELD_H + 2 + GAP;
        labels.add(new Label(Component.translatable("npc_assembler.editor.goto_help"), x + PAD, cursorY,
                Theme.get().panelText));
        cursorY += 12;
    }

    @Override
    public Font font() {
        return screen.font();
    }

    @Override
    public int left() {
        return x + PAD;
    }

    @Override
    public int contentWidth() {
        return width - PAD * 2;
    }

    @Override
    public int cursorY() {
        return cursorY;
    }

    @Override
    public void space(int pixels) {
        cursorY += pixels;
    }

    @Override
    public void label(Component text) {
        wrapped(text, Theme.get().panelText);
    }

    @Override
    public void warning(Component text) {
        wrapped(text, Theme.get().colorWarning);
    }

    private void wrapped(Component text, int color) {
        need(screen.font().width(text) + PAD * 2); // wraps only past the popup's widest
        for (FormattedCharSequence line : screen.font().split(text, width - PAD * 2)) {
            int ly = cursorY;
            swatch = swatch.andThen(graphics -> graphics.drawString(screen.font(), line, x + PAD, ly, color, false));
            cursorY += 10;
        }
        cursorY += 2;
    }

    @Override
    public EditBox textField(String key, String value, int maxLength, Consumer<String> setter) {
        return field(key, value, maxLength, newValue -> {
            setter.accept(newValue);
            screen.markEdited();
        }).withVariables(VariableCompleter.NAMES);
    }

    @Override
    public EditBox displayTextField(String key, String value, int maxLength, Consumer<String> setter) {
        ExternalSetting<?> external = pendingExternal; // taken by field(): the coin goes at the far right, after the pen
        EditBox box = field(key, value, maxLength, width - PAD * 2 - 20, newValue -> {
            setter.accept(newValue);
            screen.markEdited();
        }).withVariables(VariableCompleter.NAMES);
        int penX = x + width - PAD - 16 - (external != null ? ExternalButton.SPACE : 0);
        // the box's own y is its text's (inset inside the frame): the pen lines up with the frame
        AbstractWidget pen = add(new EditorSkin.IconButton("pen", penX, box.getY() - (FIELD_H - 8) / 2, 16,
                Component.translatable("npc_assembler.editor.open_text_editor"), button -> openTextEditor(box.getValue(), maxLength, setter)));
        if (external != null && filled(external)) {
            lock(pen);
        }
        return box;
    }

    @Override
    public EditBox intField(String key, int value, IntConsumer setter) {
        return field(key, Integer.toString(value), 11, text -> parseInt(text, setter::accept));
    }

    @Override
    public EditBox numberField(String key, double value, DoubleConsumer setter) {
        return field(key, formatSpeed(value), 12, text -> parseFloat(text, setter::accept));
    }

    private EditorSkin.Field field(String key, String value, int maxLength, Consumer<String> responder) {
        return field(key, value, maxLength, width - PAD * 2, responder);
    }

    private EditorSkin.Field field(String key, String value, int maxLength, int width, Consumer<String> responder) {
        if (key != null) {
            caption(key);
        }
        ExternalSetting<?> external = takeExternal();
        int[] slot = slot(external, width);
        // in a row, as tall as the choice buttons next to it
        int fieldH = row != null ? FIELD_H + 2 : FIELD_H;
        EditorSkin.Field box = new EditorSkin.Field(screen.font(), slot[0], cursorY, slot[1], fieldH,
                key != null ? Component.translatable(key) : Component.empty());
        if (external != null) {
            externalButton(external, box, fieldH);
        }
        box.setMaxLength(maxLength);
        box.setValue(value);
        box.setCursorPosition(0);
        box.setHighlightPos(0);
        box.setResponder(responder);
        add(box);
        endSlot(fieldH + GAP);
        return box;
    }

    @Override
    public void itemField(String key, ItemSpec item) {
        itemField(key, item, false, true);
    }

    // An item field that only takes blocks (the Block value block): no amount, and the picker lists only blocks.
    void blockField(String key, ItemSpec item) {
        itemField(key, item, true, false);
    }

    // An item field without the amount (the Item value block: amounts come from Number value blocks).
    void itemOnlyField(String key, ItemSpec item) {
        itemField(key, item, false, false);
    }

    // A widget made read-only: a value block gives its value.
    private static void lock(AbstractWidget widget) {
        widget.active = false;
        if (widget instanceof EditBox box) {
            box.setEditable(false);
        }
        widget.setTooltip(Tooltip.create(Component.translatable("npc_assembler.editor.external_filled")));
    }

    private static boolean isBlock(String id) {
        return BlockIcons.isBlock(id);
    }

    private void itemField(String key, ItemSpec item, boolean blocksOnly, boolean withAmount) {
        if (key != null) {
            caption(key);
        }
        ExternalSetting<?> external = takeExternal();
        Font font = screen.font();
        int countW = withAmount ? 40 : 0;
        int coinRoom = external != null ? ExternalButton.SPACE : 0;
        int rowY = cursorY;
        int fieldX = x + PAD + 22;
        int fieldW = width - PAD * 2 - 22 - (withAmount ? 4 : 0) - countW - coinRoom;
        HolderLookup.Provider registries = screen.registries();
        // a block value holds a block id (water and fire have no item), shown by its item or a stand-in
        Supplier<ItemStack> icon = blocksOnly ? () -> BlockIcons.icon(item.id) : () -> item.stack(registries);
        ItemStack[] shown = {icon.get()};
        EditorSkin.Field box = new EditorSkin.Field(font, fieldX, rowY, fieldW, FIELD_H, Component.translatable("npc_assembler.editor.item_id"));
        box.setMaxLength(100);
        box.setValue(item.id);
        box.setCursorPosition(0);
        box.setHighlightPos(0);
        Runnable recolor = () -> {
            Theme theme = Theme.get();
            String typed = box.getValue().trim();
            boolean valid = blocksOnly ? isBlock(typed) : Trade.item(typed).isPresent();
            if (!valid) {
                box.setTextColor(theme.colorWarning);
            } else if (item.data != null) {
                box.setTextColor(theme.fieldTextCustom);
            } else {
                box.setTextColor(theme.fieldText);
            }
        };
        recolor.run();
        box.setResponder(newValue -> {
            // a Block value only ever holds a block: other ids are shown in red and not kept
            if (!blocksOnly || isBlock(newValue.trim())) {
                item.setId(newValue.trim());
                shown[0] = icon.get();
                screen.markEdited();
            }
            recolor.run();
        });
        add(box);
        EditBox amount = null;
        if (withAmount) {
            amount = new EditorSkin.Field(font, x + width - PAD - countW - coinRoom, rowY, countW, FIELD_H,
                    Component.translatable("npc_assembler.editor.trade_count_field"));
            amount.setMaxLength(4);
            amount.setValue(Integer.toString(item.count));
            amount.setResponder(text -> parseInt(text, newValue -> item.count = ItemSpec.clampCount(newValue)));
            add(amount);
        }
        EditorSkin.ItemSlot slot = add(new EditorSkin.ItemSlot(x + PAD, rowY - 1, Component.translatable("npc_assembler.editor.trade_pick"),
                () -> shown[0].isEmpty() && !item.id.isBlank() ? new ItemStack(Items.BARRIER) : shown[0],
                () -> pickItem(blocksOnly, picked -> {
                    screen.pushUndo();
                    if (blocksOnly) {
                        Block block = ItemPickerScreen.lastPickedBlock;
                        if (block != null) {
                            item.data = null;
                            item.setId(BlockIcons.id(block));
                        }
                        screen.markEdited();
                        return;
                    }
                    boolean fromInventory = ItemPickerScreen.lastPickFromInventory;
                    item.data = null;
                    item.setId(ItemData.itemId(picked));
                    if (ItemData.isCustom(picked)) {
                        item.data = ItemData.save(picked.copyWithCount(1), registries).orElse(null);
                    }
                    if (fromInventory && withAmount) {
                        item.count = ItemSpec.clampCount(picked.getCount());
                    }
                    screen.markEdited();
                })));
        if (external != null) {
            externalButton(external, box, FIELD_H);
            if (filled(external)) {
                lock(slot);
            }
            // the amount comes from a Number value block in the hole after the item's, on the same block line
            for (ExternalSetting<?> other : ((Program) target).externalSettings()) {
                if (amount != null && other != external && other.line().equals(external.line()) && filled(other)) {
                    lock(amount);
                }
            }
        }
        cursorY += FIELD_H + 2 + GAP;
    }

    @Override
    public <T> EditorSkin.Choice<T> choice(String key, List<T> values, T text, Function<T, Component> name,
                                           Consumer<T> setter) {
        if (key != null) {
            caption(key);
        }
        ExternalSetting<?> external = takeExternal();
        if (row == null) {
            // the longest option, with the button's text margins
            int longest = 0;
            for (T value : values) {
                longest = Math.max(longest, screen.font().width(name.apply(value)));
            }
            need(longest + CHOICE_TEXT_MARGIN + PAD * 2 + (external != null ? ExternalButton.SPACE : 0));
        }
        int[] slot = slot(external, width - PAD * 2);
        EditorSkin.Choice<T> button = add(new EditorSkin.Choice<>(slot[0], cursorY, slot[1], FIELD_H + 2, Component.empty(),
                values, text, name, newValue -> {
            setter.accept(newValue);
            screen.markEdited();
        }));
        if (external != null) {
            externalButton(external, button, FIELD_H + 2);
        }
        endSlot(FIELD_H + 2 + GAP);
        return button;
    }

    @Override
    public Button button(Component text, Runnable action) {
        Button button = add(new EditorSkin.SkinnedButton("button", x + PAD, cursorY, width - PAD * 2, FIELD_H + 2, text, pressed -> action.run()));
        cursorY += FIELD_H + 2 + GAP;
        return button;
    }

    @Override
    public <W extends AbstractWidget> W widget(W widget, int height) {
        add(widget);
        cursorY += height;
        return widget;
    }

    @Override
    public void draw(Consumer<GuiGraphics> drawer) {
        swatch = swatch.andThen(drawer);
    }

    @Override
    public void beforeChange() {
        screen.pushUndo();
    }

    @Override
    public void changed() {
        screen.markEdited();
    }

    @Override
    public void rebuild() {
        screen.rebuildInspector();
    }

    @Override
    public NpcProgram program() {
        return screen.program();
    }

    @Override
    public void chooseItem(Consumer<ItemStack> onPick) {
        screen.openItemPicker(onPick);
    }

    @Override
    public void chooseSound(Consumer<ResourceLocation> onPick) {
        screen.openSoundPicker(onPick);
    }

    @Override
    public void chooseParticle(Consumer<ResourceLocation> onPick) {
        screen.openParticlePicker(onPick);
    }

    private void label(Component text, int color) {
        labels.add(new Label(text, x + PAD, cursorY, color));
        cursorY += 12;
    }

    @Override
    public void toggle(String key, boolean text, Consumer<Boolean> setter) {
        ExternalSetting<?> external = takeExternal();
        if (row == null) {
            need(screen.font().width(Component.translatable(key)) + TOGGLE_ROOM + PAD * 2 + (external != null ? ExternalButton.SPACE : 0));
        }
        int[] slot = slot(external, width - PAD * 2);
        EditorSkin.Toggle toggle = add(new EditorSkin.Toggle(slot[0], cursorY, slot[1], Component.translatable(key), text, newValue -> {
            setter.accept(newValue);
            screen.markEdited();
        }));
        if (external != null) {
            externalButton(external, toggle, EditorSkin.Toggle.HEIGHT);
        }
        endSlot(EditorSkin.Toggle.HEIGHT + 2);
    }

    @Override
    public void external(String key) {
        pendingExternal = null;
        if (target instanceof Program block) {
            for (ExternalSetting<?> setting : block.externalSettings()) {
                if (setting.key().equals(key)) {
                    pendingExternal = setting;
                }
            }
        }
    }

    @Override
    public void row(float... widths) {
        row = widths.length > 1 ? widths.clone() : null;
        rowIndex = 0;
        rowHeight = 0;
        rowCoinLine = null;
    }

    // {x, width} of the next setting widget: the whole width (minus the coin's room when it has one), or its part of a row.
    private int[] slot(ExternalSetting<?> external, int width) {
        if (row == null) {
            return new int[]{x + PAD, width - (external != null ? ExternalButton.SPACE : 0)};
        }
        if (rowIndex == 0) {
            rowX = x + PAD;
            rowCoin = external != null;
        }
        int gaps = GAP * (row.length - 1);
        int room = this.width - PAD * 2 - (rowCoin ? ExternalButton.SPACE : 0) - gaps;
        int w;
        if (rowIndex == row.length - 1) {
            w = x + PAD + room + gaps - rowX; // the last one takes what is left
        } else {
            float total = 0;
            for (float part : row) {
                total += part;
            }
            w = Math.round(room * row[rowIndex] / total);
        }
        int[] result = {rowX, w};
        rowX += w + GAP;
        return result;
    }

    // Moves down after a setting widget: at once, or after the last widget of a row (by the tallest).
    private void endSlot(int height) {
        if (row == null) {
            cursorY += height;
            return;
        }
        rowHeight = Math.max(rowHeight, height);
        rowIndex++;
        if (rowIndex >= row.length) {
            row = null;
            cursorY += rowHeight;
        }
    }

    private void pickItem(boolean blocksOnly, Consumer<ItemStack> onPick) {
        if (blocksOnly) {
            screen.openBlockPicker(onPick);
        } else {
            screen.openItemPicker(onPick);
        }
    }

    // Whether a value block fills the setting's hole (its widgets are then locked).
    private boolean filled(ExternalSetting<?> setting) {
        return target instanceof Program block && block.input(setting.key()) != null;
    }

    private ExternalSetting<?> takeExternal() {
        ExternalSetting<?> setting = pendingExternal;
        pendingExternal = null;
        return setting;
    }

    // The coin at the right of a setting's widget (rowHeight tall). While a value block fills the setting's
    // hole, the widget is locked: the value comes from the block in the hole.
    private void externalButton(ExternalSetting<?> setting, AbstractWidget widget, int rowHeight) {
        externalButton(setting, widget, rowHeight, x + width - PAD - ExternalButton.WIDTH);
    }

    // A coin alone at (coinX, coinY): toggles every setting on the setting's block line.
    private void externalCoin(ExternalSetting<?> setting, int coinX, int coinY) {
        Program block = (Program) target;
        boolean external = block.isExternal(setting.key());
        List<String> keys = new ArrayList<>();
        for (ExternalSetting<?> other : block.externalSettings()) {
            if (other.line().equals(setting.line())) {
                keys.add(other.key());
            }
        }
        add(new ExternalButton(coinX, coinY, external, button -> screen.setExternal(block, keys, !external)));
    }

    private void externalButton(ExternalSetting<?> setting, AbstractWidget widget, int rowHeight, int coinX) {
        Program block = (Program) target;
        // one coin per block line: settings sharing a line (e.g. a time and its unit) turn external together
        boolean coin = row == null || !setting.line().equals(rowCoinLine);
        if (row != null) {
            rowCoinLine = setting.line();
        }
        if (coin) {
            externalCoin(setting, coinX, cursorY + (rowHeight - ExternalButton.HEIGHT) / 2);
        }
        if (block.input(setting.key()) != null) {
            widget.active = false;
            if (widget instanceof EditBox box) {
                box.setEditable(false);
            }
            widget.setTooltip(Tooltip.create(
                    Component.translatable("npc_assembler.editor.external_filled")));
        }
    }

    @Override
    public void category(String key) {
        endCategory();
        if (cursorY != contentTop) {
            cursorY += 4 + CATEGORY_MARGIN;
        }
        Component text = Component.translatable(key).withStyle(ChatFormatting.BOLD);
        int ty = cursorY;
        boolean collapsed = COLLAPSED.contains(key);
        // the arrow and the whole title row fold the category's content away
        add(new EditorSkin.FoldButton(x + PAD, ty - 1, width - PAD * 2, 10, text, EditorSkin.FoldArrow.of(collapsed), button -> {
            if (!COLLAPSED.remove(key)) {
                COLLAPSED.add(key);
            }
            screen.rebuildInspector();
        }));
        int textX = x + PAD + EditorSkin.FoldButton.ARROW_SIZE + 3;
        labels.add(new Label(text, textX, ty, Theme.get().panelText));
        int lineX = textX + screen.font().width(text) + 4;
        swatch = swatch.andThen(graphics -> graphics.fill(lineX, ty + 4, x + width - PAD, ty + 5, Theme.get().panelText));
        cursorY += 14;
        if (collapsed) {
            // until the next category, add() ignores widgets and endCategory takes back the labels
            foldedFrom = cursorY;
            foldedLabels = labels.size();
            foldedSwatch = swatch;
        }
    }

    // Drops the content of a folded category, once the builder has moved past it.
    private void endCategory() {
        if (foldedFrom < 0) {
            return;
        }
        while (labels.size() > foldedLabels) {
            labels.remove(labels.size() - 1);
        }
        swatch = foldedSwatch;
        cursorY = foldedFrom;
        foldedFrom = -1;
    }

    @Override
    public void caption(String key) {
        need(screen.font().width(Component.translatable(key)) + PAD * 2);
        labels.add(new Label(Component.translatable(key), x + PAD, cursorY, Theme.get().panelText));
        cursorY += 11;
    }

    private void text(String key, String text, int max, Consumer<String> setter) {
        caption(key);
        EditBox box = new EditorSkin.Field(screen.font(), x + PAD, cursorY, width - PAD * 2, FIELD_H, Component.translatable(key));
        box.setMaxLength(max);
        box.setValue(text);
        box.setResponder(newValue -> {
            setter.accept(newValue);
            screen.markEdited();
        });
        add(box);
        cursorY += FIELD_H + GAP;
    }

    private void number(String key, int value, Consumer<Integer> setter) {
        caption(key);
        EditBox box = new EditorSkin.Field(screen.font(), x + PAD, cursorY, width - PAD * 2, FIELD_H, Component.translatable(key));
        box.setMaxLength(6);
        box.setValue(Integer.toString(value));
        box.setResponder(text -> parseInt(text, setter));
        add(box);
        cursorY += FIELD_H + GAP;
    }

    private void parseInt(String text, Consumer<Integer> setter) {
        try {
            setter.accept(Integer.parseInt(text.trim()));
            screen.markEdited();
        } catch (NumberFormatException ignored) {
            // wait for a valid number
        }
    }

    private Button small(int bx, String icon, String nameKey, boolean active, Runnable action) {
        Button button = new EditorSkin.IconButton(icon, bx, cursorY, 16, Component.translatable(nameKey), text -> {
            action.run();
            screen.markEdited();
            screen.rebuildInspector();
        });
        button.active = active;
        return button;
    }

    private Button pen(int bx, Supplier<String> text, int characterLimit, Consumer<String> onSave) {
        return new EditorSkin.IconButton("pen", bx, cursorY, 16, Component.translatable("npc_assembler.editor.open_text_editor"),
                button -> openTextEditor(text.get(), characterLimit, onSave));
    }

    private void openTextEditor(String text, int characterLimit, Consumer<String> onSave) {
        Minecraft.getInstance().setScreen(new TextEditorScreen(screen, text, characterLimit, onSave));
    }

    <W extends AbstractWidget> W add(W widget) {
        if (foldedFrom >= 0) {
            return widget; // inside a folded category
        }

        widgets.add(widget);
        screen.addPanelWidget(widget);
        return widget;
    }

    private static int clamp(int value, int min, int max) {
        return Mth.clamp(value, min, max);
    }
}
