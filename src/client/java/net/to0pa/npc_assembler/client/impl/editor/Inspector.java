package net.to0pa.npc_assembler.client.impl.editor;

import com.macuguita.assembler_core.client.api.ImGuiScaling;
import com.macuguita.assembler_core.client.api.anim.Easing;
import com.macuguita.assembler_core.client.api.anim.SmoothScroll;
import com.macuguita.assembler_core.client.api.anim.Tween;
import com.macuguita.assembler_core.client.api.editor.TextEditorScreen;
import com.macuguita.assembler_core.client.api.picker.ColorPickerScreen;
import com.macuguita.assembler_core.client.api.render.ImGuiItems;
import com.macuguita.assembler_core.client.api.render.ImGuiSprite;
import com.macuguita.assembler_core.client.api.render.ImGuiText;
import com.macuguita.assembler_core.client.api.render.ImGuiTextures;
import com.macuguita.assembler_core.client.api.widget.ImGuiButton;
import com.macuguita.assembler_core.client.api.widget.ImGuiButtonStyle;
import com.macuguita.assembler_core.client.api.widget.ImGuiIcon;
import com.macuguita.assembler_core.client.api.widget.ImGuiPanel;
import com.macuguita.assembler_core.client.api.widget.ImGuiTextBox;
import com.macuguita.assembler_core.client.api.widget.ImGuiWidgets;
import com.macuguita.imgui.ImDrawList;
import com.macuguita.imgui.ImGui;
import com.macuguita.imgui.flag.ImGuiCol;
import com.macuguita.imgui.flag.ImGuiHoveredFlags;
import com.macuguita.imgui.flag.ImGuiStyleVar;
import com.macuguita.imgui.flag.ImGuiWindowFlags;
import com.macuguita.imgui.type.ImString;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.block.ValueBlock;
import net.to0pa.npc_assembler.api.value.ItemSpec;
import net.to0pa.npc_assembler.client.api.BlockEditors;
import net.to0pa.npc_assembler.client.api.BaseMenuPages;
import net.to0pa.npc_assembler.client.api.BlockPanel;
import net.to0pa.npc_assembler.client.impl.ClientParticles;
import net.to0pa.npc_assembler.client.impl.SoundPackAudio;
import net.to0pa.npc_assembler.impl.backport.mannequin.Mannequin;
import net.to0pa.npc_assembler.impl.block.*;
import net.to0pa.npc_assembler.impl.server.SoundPacks;
import net.to0pa.npc_assembler.impl.theme.Theme;
import net.to0pa.npc_assembler.impl.theme.Themes;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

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
    private static final int TITLE_MARGIN = PAD * 2 + 16 + 4;
    private static final int FIELD_H = 18;
    // the space between content and scrollbar
    private static final float SCROLL_GAP = 5.0F;
    private static final int ICON_BUTTON = 16;
    private static final int GAP = 4;
    private static final int CHOICE_TEXT_MARGIN = 14;
    private static final int TOGGLE_ROOM = 32;
    private static final int ANSWER_LENGTH = 64;
    private static final int MENU_BUTTON_H = 24;
    private static final int BACK_W = 18;
    private static final int COIN_W = 10;
    private static final int COIN_H = 9;
    private static final int COIN_SPACE = COIN_W + 4;
    private static final int TRADE_COUNT_W = 32;
    private static final Component LOCKED_TOOLTIP = Component.translatable("npc_assembler.editor.external_filled");

    private static int nextInstanceId;
    // Folded category titles (translation keys), kept while the game runs.
    private static final Set<String> COLLAPSED = new HashSet<>();

    private final int instanceId = nextInstanceId++;
    final Object target;
    private final EditorScreen screen;
    final boolean popup;

    private int x;
    private int y;
    private int width;
    private int height = 100;
    private int maxHeight = Integer.MAX_VALUE;
    private int needed;
    private boolean hasMeasured;
    int page;
    private boolean removeArmed;

    // whether the body scrolled in the last frame
    private boolean scrolling;
    private int measurePasses;
    private enum BaseMenu {MAIN, CHAT, ENTITY, ADDON}
    private BaseMenu baseMenu = BaseMenu.MAIN;
    // the addon page shown while baseMenu is ADDON (BaseMenuPages)
    private BaseMenuPages.@Nullable Page addonPage;

    private enum Motion {STILL, OPENING, CLOSING, SHRINKING}
    private Motion motion = Motion.STILL;
    private Tween openTween = Tween.of(0.0F, 1.0F, 0.22F, Easing.QUINT_OUT);
    private Tween closeTween = Tween.of(0.0F, 1.0F, 0.16F, Easing.CUBIC_IN);
    private int fromX;
    private int fromY;
    private int fromW;
    private int fromH;

    private final SmoothScroll smoothScroll = SmoothScroll.create();
    private final Map<String, ImString> textBuffers = new HashMap<>();
    private final Map<String, ImGuiTextBox> richEditors = new HashMap<>();
    private @Nullable String activeFieldId;
    private int seq;
    private boolean folded;
    private boolean hadCategory;

    // set by external(key): the next setting built gets the external coin
    private @Nullable ExternalSetting<?> pendingExternal;
    // set by row(...): the next widgets share one row
    private float @Nullable [] row;
    private int rowIndex;
    private float rowAvailWidth;
    private boolean rowHasCoin;
    private @Nullable ExternalSetting<?> rowPendingCoin;
    private @Nullable String rowCoinLine;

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

    int height() {
        return height;
    }

    int shownHeight() {
        return Math.min(height, maxHeight);
    }

    void setBounds(int x, int y, int maxHeight) {
        this.x = x;
        this.y = y;
        this.maxHeight = Math.max(40, maxHeight);
    }

    boolean contains(double mx, double my) {
        return mx >= x && mx < x + width && my >= y && my < y + shownHeight();
    }

    @Override
    public boolean narrator() {
        return screen.isNarrator();
    }

    private void need(int w) {
        needed = Math.max(needed, w);
    }

    void fitPopupWidth(int maxWidth) {
        if (!popup || !hasMeasured) {
            return;
        }
        width = Math.max(POPUP_WIDTH, Math.min(Math.min(POPUP_MAX_WIDTH, maxWidth), needed));
    }

    void resetBuffers() {
        textBuffers.clear();
        richEditors.clear();
        activeFieldId = null;
    }

    @Nullable String activeFieldId() {
        return activeFieldId;
    }

    boolean isTyping() {
        return activeFieldId != null || ImGuiTextBox.anyFocused();
    }

    void startOpening(int bx, int by, int bw, int bh) {
        fromW = Math.min(bw, 24);
        fromH = Math.min(bh, 12);
        fromX = bx + (bw - fromW) / 2;
        fromY = by + (bh - fromH) / 2;
        float duration = Math.max(0.001F, Theme.get().panelOpenMs / 1000.0F);
        openTween = Tween.of(0.0F, 1.0F, duration, Easing.QUINT_OUT);
        motion = Motion.OPENING;
    }

    void startShrinking(int bx, int by, int bw, int bh) {
        fromW = Math.min(bw, 24);
        fromH = Math.min(bh, 12);
        fromX = bx + (bw - fromW) / 2;
        fromY = by + (bh - fromH) / 2;
        float duration = Math.max(0.001F, Theme.get().panelOpenMs / 1000.0F);
        if (motion != Motion.OPENING) {
            openTween = Tween.of(0.0F, 1.0F, duration, Easing.QUINT_OUT);
            openTween.finish();
        }
        openTween.playBackward();
        motion = Motion.SHRINKING;
    }

    void startClosing() {
        float duration = Math.max(0.001F, Theme.get().panelCloseMs / 1000.0F);
        closeTween = Tween.of(0.0F, 1.0F, duration, Easing.CUBIC_IN);
        motion = Motion.CLOSING;
    }

    boolean closed() {
        return (motion == Motion.CLOSING && closeTween.isFinished())
                || (motion == Motion.SHRINKING && openTween.isFinished());
    }

    void render(int screenW, boolean interactive) {
        float unit = ImGuiScaling.guiPixel();
        int shown = shownHeight();
        float rx = x;
        float ry = y;
        float rw = width;
        float rh = shown;

        if (motion == Motion.OPENING || motion == Motion.SHRINKING) {
            float eased = openTween.update();
            rx = fromX + (x - fromX) * eased;
            ry = fromY + (y - fromY) * eased;
            rw = fromW + (width - fromW) * eased;
            rh = fromH + (shown - fromH) * eased;
            if (motion == Motion.OPENING && openTween.isFinished()) {
                motion = Motion.STILL;
            }
        } else if (motion == Motion.CLOSING) {
            float eased = closeTween.update();
            rx = x + (screenW - x + 4) * eased;
        }

        drawWindow("##inspector_" + instanceId, rx, ry, rw, rh, interactive, false);
    }

    // The size the panel will have once open, found by laying it out invisibly at its real width. While it opens the
    // visible window is still small (its text wraps differently), so measuring there gives a size the panel then jumps
    // from. Placing and animating towards this one keeps the opening smooth.
    void measure(int maxWidth) {
        measurePasses = 0;
        if (!hasMeasured || motion != Motion.STILL) {
            measurePass();
            if (popup) {
                int before = width;
                fitPopupWidth(maxWidth);
                if (width != before) {
                    measurePass();
                }
            }
            // a scrollbar takes width from the content, which can wrap it further: measure again with it
            boolean scrolls = height > maxHeight;
            if (scrolls != scrolling) {
                scrolling = scrolls;
                measurePass();
            }
        }
    }

    private void measurePass() {
        float scrollbar = scrolling ? SCROLL_GAP : 0.0F;
        // a window begun twice in a frame continues where it ended, so each pass has its own
        drawWindow("##inspector_measure_" + instanceId + "_" + measurePasses++, -20000.0F, -20000.0F, width - scrollbar,
                Math.min(4000, Math.max(40, maxHeight)), false, true);
    }

    private void drawWindow(String name, float rx, float ry, float rw, float rh, boolean interactive, boolean measuring) {
        float unit = ImGuiScaling.guiPixel();
        int flags = ImGuiWindowFlags.NoTitleBar
                | ImGuiWindowFlags.NoResize
                | ImGuiWindowFlags.NoMove
                | ImGuiWindowFlags.NoCollapse
                | ImGuiWindowFlags.NoSavedSettings
                | ImGuiWindowFlags.NoScrollbar
                | ImGuiWindowFlags.NoScrollWithMouse;
        if (!interactive || motion != Motion.STILL || measuring) {
            flags |= ImGuiWindowFlags.NoInputs;
        }

        ImGui.setNextWindowPos(rx * unit, ry * unit);
        float windowW = Math.max(24.0F, rw);
        float windowH = Math.max(24.0F, rh);
        ImGui.setNextWindowSize(windowW * unit, windowH * unit);
        if (!measuring) {
            // While the panel opens or shrinks it is smaller than its contents. ImGui then counts the window as
            // scrollable and the panel background leaves out a scrollbar strip on the right (even with NoScrollbar),
            // which showed as a missing right side. The body scrolls in its own child, so the window never has to.
            ImGui.setNextWindowContentSize(Math.max(1.0F, windowW - 2 * PAD) * unit,
                    Math.max(1.0F, windowH - 2 * PAD) * unit);
        }
        ImGui.pushStyleVar(ImGuiStyleVar.WindowPadding, PAD * unit, PAD * unit);
        ImGui.pushStyleVar(ImGuiStyleVar.ItemSpacing, GAP * unit, GAP * unit);
        if (ImGuiPanel.LIGHT.begin(name, flags)) {
            seq = 0;
            needed = 0;
            folded = false;
            hadCategory = false;
            pendingExternal = null;
            row = null;
            rowPendingCoin = null;
            rowCoinLine = null;

            renderHeader(unit);
            float headerEndY = ImGui.getCursorPosY();
            float bodyH = Math.max(1.0F, ImGui.getContentRegionAvailY());

            // With a scrollbar, the body reaches over the panel's left padding and has its own on both sides, so the
            // content keeps a gap to the scrollbar (the previous frame tells whether there is one).
            float scrollGap = scrolling ? SCROLL_GAP * unit : 0.0F;
            float bodyW = ImGui.getContentRegionAvailX() + scrollGap;
            ImGui.setCursorPosX(ImGui.getCursorPosX() - scrollGap);
            ImGui.pushStyleColor(ImGuiCol.ChildBg, 0);
            ImGui.pushStyleVar(ImGuiStyleVar.WindowPadding, scrollGap, 0.0F);
            // A border would clip the content, so the padding is forced instead
            ImGui.pushStyleVar(ImGuiStyleVar.ChildBorderSize, 0.0F);
            ImGui.pushStyleColor(ImGuiCol.Border, 0);
            int childFlags = ImGuiWindowFlags.NoScrollWithMouse | ImGuiWindowFlags.AlwaysUseWindowPadding;
            if ((popup && height <= maxHeight) || (motion != Motion.STILL && !scrolling)) {
                childFlags |= ImGuiWindowFlags.NoScrollbar;
            }
            // measuring: offscreen, where ImGui skips child windows, so the body is laid out in the window itself
            if (measuring || ImGui.beginChild("##inspector_body_" + instanceId, bodyW, bodyH, false, childFlags)) {
                if (!measuring) {
                    smoothScroll.apply();
                }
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
                // while the panel moves it is smaller than it will be, so it overflows: measure() decides then
                if (!measuring && motion == Motion.STILL) {
                    scrolling = ImGui.getScrollMaxY() > 0.0F;
                }
                float measuredBodyGui = (ImGui.getCursorPosY() - (measuring ? headerEndY : 0.0F)) / unit;
                if (measuring || motion == Motion.STILL || !hasMeasured) {
                    height = Math.max(40, Math.round(headerEndY / unit + measuredBodyGui + PAD));
                    hasMeasured = true;
                }
            }
            if (!measuring) {
                ImGui.endChild();
            }
            ImGui.popStyleVar(2);
            ImGui.popStyleColor(2);
        }
        ImGuiPanel.LIGHT.end();
        ImGui.popStyleVar(2);
    }

    private void renderHeader(float unit) {
        boolean submenu = target == BASE && baseMenu != BaseMenu.MAIN;
        Component title = target == BASE
                ? Component.translatable(baseTitleKey())
                : Component.translatable(((Program) target).kind().translationKey());
        float buttonsW = (submenu ? 16 + BACK_W : 16) * unit;
        float availW = ImGui.getContentRegionAvailX();
        float titleMaxW = Math.max(16.0F * unit, availW - buttonsW - 4.0F * unit);

        float rowTop = ImGui.getCursorPosY();
        if (popup) {
            Component bold = title.copy().withStyle(ChatFormatting.BOLD);
            need(Minecraft.getInstance().font.width(bold) + TITLE_MARGIN);
            ImGui.setCursorPosY(rowTop + 3.0F * unit);
            ImGuiText.of(bold).withColor(Theme.get().panelText).scrolling(titleMaxW).submit();
        } else {
            ImGuiWidgets.title(title, titleMaxW);
        }

        float rightEdge = PAD * unit + availW;
        if (submenu) {
            ImGui.setCursorPos(rightEdge - (16 + BACK_W) * unit, rowTop);
            if (ImGuiWidgets.iconButton(ImGuiIcon.LEFT, Component.translatable("npc_assembler.editor.settings_back"))) {
                showBaseMenu(BaseMenu.MAIN);
            }
        }
        ImGui.setCursorPos(rightEdge - 16.0F * unit, rowTop);
        if (ImGuiWidgets.iconButton(ImGuiIcon.CLOSE, Component.translatable("npc_assembler.editor.close_panel"))) {
            screen.closeInspector();
        }
        float headerH = (popup ? 18.0F : 20.0F) * unit;
        ImGui.setCursorPosY(Math.max(ImGui.getCursorPosY(), rowTop + headerH));
        ImGui.dummy(0.0F, 2.0F * unit);
    }

    private String baseTitleKey() {
        return switch (baseMenu) {
            case ADDON -> addonPage != null ? addonPage.titleKey() : "npc_assembler.editor.base";
            case CHAT -> "npc_assembler.editor.chat_settings";
            case ENTITY -> "npc_assembler.editor.entity_settings";
            case MAIN -> narrator() ? "npc_assembler.editor.base_narrator" : "npc_assembler.editor.base";
        };
    }

    private void buildBase(NpcInfo info) {
        switch (baseMenu) {
            case CHAT -> buildChatSettings(info);
            case ENTITY -> buildEntitySettings(info);
            case ADDON -> {
                if (addonPage != null) {
                    addonPage.build().accept(this, info);
                }
            }
            case MAIN -> buildBaseMenu();
        }
    }

    private void buildBaseMenu() {
        menuButton(NpcImGui.TEX_MENU_CHAT, "npc_assembler.editor.chat_settings_open",
                narrator() ? "npc_assembler.editor.chat_settings_hint_narrator" : "npc_assembler.editor.chat_settings_hint", BaseMenu.CHAT);
        if (!narrator()) {
            menuButton(NpcImGui.TEX_MENU_ENTITY, "npc_assembler.editor.entity_settings_open",
                    "npc_assembler.editor.entity_settings_hint", BaseMenu.ENTITY);
        }
        // pages added by addons (BaseMenuPages)
        List<BaseMenuPages.Page> pages = BaseMenuPages.all();
        for (int i = 0; i < pages.size(); i++) {
            BaseMenuPages.Page page = pages.get(i);
            if (narrator() && !page.narrators()) {
                continue;
            }
            if (menuButton(page.icon(), page.buttonKey(), page.hintKey(), "addon_" + i)) {
                addonPage = page;
                showBaseMenu(BaseMenu.ADDON);
            }
        }
        if (narrator()) {
            return;
        }

        // what starts the chat: this block's trigger, and a button for more (Trigger blocks on the canvas)
        if (category("npc_assembler.editor.category.triggers")) {
            TriggerEditors.build(this, screen.program(), screen.program().info.trigger);
            space(2);
            boolean allUsed = TriggerEditors.unused(screen.program(), null).isEmpty();
            if (allUsed) {
                ImGui.beginDisabled();
            }
            button(Component.translatable("npc_assembler.editor.add_trigger"), screen::addTrigger);
            if (allUsed) {
                ImGui.endDisabled();
            }
            label(Component.translatable(allUsed ? "npc_assembler.editor.all_triggers_used" : "npc_assembler.editor.add_trigger_hint"));
        }

        if (category("npc_assembler.editor.category.remove")) {
            Component label = removeArmed
                    ? Component.translatable("npc_assembler.editor.remove_npc_confirm")
                    : Component.translatable("npc_assembler.editor.remove_npc");
            if (ImGuiButton.of(label).withStyle(ImGuiButtonStyle.DANGER).filled().withId("remove_npc").submit()) {
                if (removeArmed) {
                    screen.removeNpc();
                } else {
                    removeArmed = true;
                }
            }
        }
    }

    private void menuButton(ResourceLocation iconTex, String key, String hintKey, BaseMenu menu) {
        if (menuButton(iconTex, key, hintKey, menu.name())) {
            showBaseMenu(menu);
        }
    }

    // a big button with an icon and a hint line under it; true when clicked
    private boolean menuButton(ResourceLocation iconTex, String key, String hintKey, String id) {
        float unit = ImGuiScaling.guiPixel();
        float x0 = ImGui.getCursorScreenPosX();
        float y0 = ImGui.getCursorScreenPosY();
        // never a width of 0 or less (first frame of an auto-resizing window)
        float w = Math.max(unit, ImGui.getContentRegionAvailX());
        float h = MENU_BUTTON_H * unit;
        boolean clicked = ImGuiButton.of(Component.translatable(key)).withSize(w, h).withId("menu_" + id).submit();
        float inset = (h - 16.0F * unit) * 0.5F;
        ImGuiTextures.of(iconTex).draw(ImGui.getWindowDrawList(), x0 + inset, y0 + inset, 16.0F * unit, 16.0F * unit);
        label(Component.translatable(hintKey));
        space(4);
        return clicked;
    }

    private void showBaseMenu(BaseMenu menu) {
        baseMenu = menu;
        removeArmed = false;
        resetBuffers();
    }

    // The conversation settings page: dialog box, voice, name tag, home.
    private void buildChatSettings(NpcInfo info) {
        category("npc_assembler.editor.category.visuals");
        if (!folded) {
            plainText("npc_assembler.editor.name", info.name, 64, value -> info.name = value);

            caption("npc_assembler.editor.name_color");
            float unit = ImGuiScaling.guiPixel();
            String hexId = nextId("name_color");
            ImString hexBuf = buffer(hexId, String.format("%06X", info.nameColor & 0xFFFFFF), 6);
            ImGui.setNextItemWidth(70.0F * unit);
            boolean hexChanged = fieldRow("##" + hexId, hexBuf);
            trackActive(hexId);
            if (hexChanged) {
                String trimmed = hexBuf.get().trim();
                if (trimmed.length() > 6) {
                    trimmed = trimmed.substring(0, 6);
                    hexBuf.set(trimmed);
                }
                try {
                    info.nameColor = Integer.parseInt(trimmed, 16) & 0xFFFFFF;
                    screen.markEdited(hexId);
                } catch (NumberFormatException ignored) {
                    // keep last valid color while typing
                }
            }
            ImGui.sameLine(0.0F, 6.0F * unit);
            if (NpcImGui.colorSwatch("##name_color_swatch", FIELD_H * unit, info.nameColor,
                    Component.translatable("npc_assembler.editor.color_picker_open"))) {
                screen.defer(() -> Minecraft.getInstance().setScreen(new ColorPickerScreen(screen, info.nameColor, picked -> {
                    screen.pushUndo();
                    info.nameColor = picked;
                    screen.markEdited(null);
                    resetBuffers();
                    screen.rebuildInspector();
                })));
            }

            if (!narrator()) {
                buildModelOffset(info);
            }
        }
        buildVoiceAndConversation(info);
        if (!narrator()) {
            buildHome(info);
        }
    }

    private void buildModelOffset(NpcInfo info) {
        caption("npc_assembler.editor.model_offset");
        row(1, 1, 1);
        intField(null, info.modelOffsetX, value -> info.modelOffsetX = value);
        intField(null, info.modelOffsetY, value -> info.modelOffsetY = value);
        intField(null, info.modelScale, value -> info.modelScale = clamp(value, 10, 400));
    }

    private void buildVoiceAndConversation(NpcInfo info) {
        category("npc_assembler.editor.category.voice");
        if (!folded) {
            float unit = ImGuiScaling.guiPixel();
            caption("npc_assembler.editor.typing_speed");
            String speedId = nextId("typing_speed");
            ImString speedBuf = buffer(speedId, Float.toString(info.typingSpeed), 8);
            ImGui.setNextItemWidth(ImGui.getContentRegionAvailX());
            boolean speedChanged = fieldRow("##" + speedId, speedBuf);
            trackActive(speedId);
            if (speedChanged) {
                try {
                    info.typingSpeed = Mth.clamp(Float.parseFloat(speedBuf.get().trim().replace(',', '.')), 0.05F, 20F);
                    screen.markEdited(speedId);
                } catch (NumberFormatException ignored) {
                }
            }

            caption("npc_assembler.editor.sound_pack");
            SoundPacks.SoundPack pack = SoundPacks.of(info);
            float avail = ImGui.getContentRegionAvailX();
            float playW = 16.0F * unit;
            float btnW = Math.max(24.0F * unit, avail - playW - GAP * unit);
            if (ImGuiButton.of(pack.name()).withStyle(ImGuiButtonStyle.PRIMARY)
                    .withSize(btnW, FIELD_H * unit).withId("sound_pack").submit()) {
                screen.defer(() -> Minecraft.getInstance().setScreen(
                        new SoundPackScreen(screen, info, id -> {
                            screen.pushUndo();
                            if (id.equals(SoundPacks.CUSTOM) && info.customSound.isEmpty()) {
                                SoundPacks.SoundPack from = SoundPacks.of(info);
                                info.customSound = from.sound().map(ResourceLocation::toString).orElse("");
                                info.customVolume = from.volume();
                                info.customPitch = from.pitch();
                                info.customPitchRange = from.pitchRange();
                                info.customEvery = from.every();
                            }
                            info.soundPack = id;
                            screen.markEdited(null);
                            resetBuffers();
                        })));
            }
            ImGui.sameLine(0.0F, GAP * unit);
            if (ImGuiWidgets.iconButton(ImGuiIcon.RIGHT, Component.translatable("npc_assembler.sound_pack_picker.preview"))) {
                previewTyping(SoundPacks.of(info), info.typingSpeed);
            }

            if (SoundPacks.CUSTOM.equals(info.soundPack)) {
                buildCustomSound(info);
            }

            caption("npc_assembler.editor.theme");
            Component themeName = Themes.all().stream()
                    .filter(entry -> entry.id().toString().equals(info.theme))
                    .findFirst()
                    .map(Themes::name)
                    .orElse(Component.literal(info.theme));
            if (ImGuiButton.of(themeName).withStyle(ImGuiButtonStyle.PRIMARY).filled().withId("theme").submit()) {
                screen.defer(() -> Minecraft.getInstance().setScreen(
                        new ThemeScreen(screen, info, id -> {
                            screen.pushUndo();
                            info.theme = id;
                            screen.markEdited(null);
                        })));
            }

            if (!narrator()) {
                intField("npc_assembler.editor.cooldown", info.cooldownSeconds,
                        value -> info.cooldownSeconds = Math.max(0, value));
            }
        }

        category("npc_assembler.editor.category.conversation");
        if (!folded) {
            toggle("npc_assembler.editor.freeze", info.freezePlayer, value -> info.freezePlayer = value);
            if (!narrator()) {
                toggle("npc_assembler.editor.lock_camera", info.lockCamera, value -> info.lockCamera = value);
            }
            toggle("npc_assembler.editor.allow_exit", info.allowExit, value -> info.allowExit = value);
            if (narrator()) {
                return;
            }
            labeledChoice("npc_assembler.editor.look", List.of(LookMode.values()), info.lookMode,
                    mode -> Component.translatable(mode.translationKey()), value -> info.lookMode = value);
            labeledChoice("npc_assembler.editor.name_display", List.of(NameDisplay.values()), info.nameDisplay,
                    display -> Component.translatable(display.translationKey()), value -> info.nameDisplay = value);
        }
    }

    private void buildHome(NpcInfo info) {
        category("npc_assembler.editor.category.home");
        if (folded) {
            return;
        }
        caption("npc_assembler.editor.home_position");
        float unit = ImGuiScaling.guiPixel();
        float avail = ImGui.getContentRegionAvailX();
        float axisW = (avail - GAP * 2.0F * unit) / 3.0F;
        int[] home = {info.homeX, info.homeY, info.homeZ};
        for (int i = 0; i < 3; i++) {
            if (i > 0) {
                ImGui.sameLine(0.0F, GAP * unit);
            }
            int axis = i;
            String id = nextId("home_" + i);
            ImString buf = buffer(id, info.hasHome ? Integer.toString(home[i]) : "", 9);
            ImGui.setNextItemWidth(axisW);
            boolean changed = fieldRow("##" + id, buf);
            trackActive(id);
            if (changed) {
                parseInt(buf.get(), id, newValue -> {
                    info.hasHome = true;
                    switch (axis) {
                        case 0 -> info.homeX = newValue;
                        case 1 -> info.homeY = newValue;
                        default -> info.homeZ = newValue;
                    }
                });
            }
        }

        Entity npcEntity = screen.npcEntity();
        if (npcEntity == null) {
            ImGui.beginDisabled();
        }
        if (ImGuiButton.of(Component.translatable("npc_assembler.editor.home_here")).filled().withId("home_here").submit()
                && npcEntity != null) {
            screen.pushUndo();
            info.setHome(npcEntity.getBlockX(), npcEntity.getBlockY(), npcEntity.getBlockZ());
            screen.markEdited(null);
            resetBuffers();
        }
        if (npcEntity == null) {
            ImGui.endDisabled();
        }

        choosePositionButton(PositionPicker.Mode.WALK, clicked -> {
            BlockPos above = clicked.above();
            info.setHome(above.getX(), above.getY(), above.getZ());
        });
        toggle("npc_assembler.editor.return_home", info.returnHome, value -> info.returnHome = value);
        toggle("npc_assembler.editor.relative", info.relative, value -> setRelative(info, value));
        if (info.relative) {
            label(Component.translatable("npc_assembler.editor.relative_hint"));
        }
    }

    private void buildEntitySettings(NpcInfo info) {
        category("npc_assembler.editor.category.behavior");
        if (!folded) {
            toggle("npc_assembler.editor.disable_ai", info.disableAi, value -> info.disableAi = value);
            toggle("npc_assembler.editor.invulnerable", info.invulnerable, value -> info.invulnerable = value);
            toggle("npc_assembler.editor.silent", info.silent, value -> info.silent = value);
        }

        if (screen.npcEntity() instanceof Mannequin) {
            buildMannequin(info);
        }

        category("npc_assembler.editor.category.equipment");
        if (!folded) {
            info.hasEquipment = true;
            label(Component.translatable("npc_assembler.editor.equipment_count", info.equipment.itemCount()));
            button(Component.translatable("npc_assembler.editor.equipment_edit"), () -> screen.openEquipmentEditor(info.equipment));
        }
    }

    private void buildMannequin(NpcInfo info) {
        info.hasMannequin = true;
        category("npc_assembler.editor.category.mannequin");
        if (!folded) {
            labeledChoice("npc_assembler.editor.mannequin_skin_source", List.of(false, true), info.mannequinUseTexture,
                    texture -> Component.translatable(texture ? "npc_assembler.editor.mannequin_skin_source.texture"
                            : "npc_assembler.editor.mannequin_skin_source.player"),
                    value -> info.mannequinUseTexture = value);
            if (info.mannequinUseTexture) {
                // a base64 texture value, a whole /data merge command, a skin URL or its hash (see MannequinSettings)
                textFieldWithHint("npc_assembler.editor.mannequin_texture", info.mannequinTexture,
                        Component.translatable("npc_assembler.editor.mannequin_texture.hint").getString(), 8192,
                        (value, id) -> {
                            info.mannequinTexture = value.trim();
                            screen.markEdited(id);
                        });
            } else {
                plainText("npc_assembler.editor.mannequin_skin", info.mannequinSkin, 16, value -> info.mannequinSkin = value.trim());
            }
            labeledChoice("npc_assembler.editor.mannequin_pose", List.of(MannequinPose.values()), info.mannequinPose,
                    pose -> Component.translatable(pose.translationKey()), value -> info.mannequinPose = value);
        }
    }

    void buildDialog(Dialog dialog) {
        float unit = ImGuiScaling.guiPixel();

        category("npc_assembler.editor.category.speech");
        if (!folded) {
            page = Mth.clamp(page, 0, dialog.pages.size() - 1);
            float avail = ImGui.getContentRegionAvailX();
            float rowTop = ImGui.getCursorPosY();
            ImGui.setCursorPosY(rowTop + 4.0F * unit);
            ImGuiText.of(Component.translatable("npc_assembler.editor.page", page + 1, dialog.pages.size()))
                    .withColor(Theme.get().panelText).submit();
            float buttonsX = ImGui.getCursorPosX() + avail - (4 * 16 + 3 * 2) * unit;
            ImGui.setCursorPos(buttonsX, rowTop);
            if (smallIcon(ImGuiIcon.LEFT, "npc_assembler.editor.page_previous", page > 0)) {
                page--;
                resetBuffers();
            }
            ImGui.sameLine(0.0F, 2.0F * unit);
            if (smallIcon(ImGuiIcon.RIGHT, "npc_assembler.editor.page_next", page < dialog.pages.size() - 1)) {
                page++;
                resetBuffers();
            }
            ImGui.sameLine(0.0F, 2.0F * unit);
            if (smallIcon(ImGuiIcon.PLUS, "npc_assembler.editor.page_add", dialog.pages.size() < Dialog.MAX_PAGES)) {
                screen.pushUndo();
                dialog.pages.add(page + 1, "");
                dialog.shiftPageExternals(page + 1, 1);
                page++;
                screen.markEdited(null);
                resetBuffers();
            }
            ImGui.sameLine(0.0F, 2.0F * unit);
            if (smallIcon(ImGuiIcon.MINUS, "npc_assembler.editor.page_remove", dialog.pages.size() > 1)) {
                screen.pushUndo();
                dialog.shiftPageExternals(page, -1);
                dialog.pages.remove(page);
                page = Math.max(0, page - 1);
                screen.markEdited(null);
                resetBuffers();
            }

            ExternalSetting<?> pageSetting = page < Dialog.MAX_PAGES ? Dialog.pageSetting(page) : null;
            boolean pageLocked = pageSetting != null && filled(pageSetting);
            int editedPage = page;
            String pageKey = "dialog_page_" + editedPage;
            ImGuiTextBox area = richEditors.computeIfAbsent(pageKey, k -> {
                ImGuiTextBox input = new ImGuiTextBox(true, ImGuiTextBox.Palette.DIALOG, NpcImGui.DIALOG_VARIABLES);
                input.setCharacterLimit(Dialog.MAX_PAGE_LENGTH);
                input.setPlaceholder(Component.translatable("npc_assembler.editor.text_hint"));
                input.setText(dialog.pages.get(editedPage));
                return input;
            });
            if (!area.isFocused() && !area.text().equals(dialog.pages.get(editedPage))) {
                area.setText(dialog.pages.get(editedPage));
            }
            area.setReadOnly(pageLocked);

            float areaW = Math.max(40.0F * unit, avail - 20.0F * unit);
            float areaH = 62.0F * unit;
            float areaTopY = ImGui.getCursorPosY();
            if (area.submit(pageKey, areaW, areaH)) {
                dialog.pages.set(editedPage, area.text());
                screen.markEdited(pageKey);
            }
            if (pageLocked && ImGui.isItemHovered()) {
                ImGuiWidgets.tooltip(LOCKED_TOOLTIP);
            }

            float rightX = ImGui.getCursorPosX() + areaW + 4.0F * unit;
            ImGui.setCursorPos(rightX, areaTopY);
            if (smallIcon(ImGuiIcon.PEN, "npc_assembler.editor.open_text_editor", !pageLocked)) {
                openTextEditor(dialog.pages.get(editedPage), Dialog.MAX_PAGE_LENGTH, newText -> {
                    dialog.pages.set(editedPage, newText);
                    resetBuffers();
                });
            }
            if (pageLocked && ImGui.isItemHovered()) {
                ImGuiWidgets.tooltip(LOCKED_TOOLTIP);
            }
            if (pageSetting != null) {
                ImGui.setCursorPos(rightX + (16.0F - COIN_W) * 0.5F * unit, areaTopY + 20.0F * unit);
                drawExternalCoin(pageSetting, COIN_H * unit);
            }
            ImGui.setCursorPosY(areaTopY + areaH + 2.0F * unit);
            String counter = dialog.pages.get(editedPage).length() + "/" + Dialog.MAX_PAGE_LENGTH;
            ImGuiText.of(Component.literal(counter)).withColor(Theme.get().panelText).submit();
        }

        category("npc_assembler.editor.answers");
        if (!folded) {
            if (dialog.answers.isEmpty()) {
                wrappedText(Component.translatable("npc_assembler.editor.no_answers"), Theme.get().panelText);
            }
            float avail = ImGui.getContentRegionAvailX();
            int removeIndex = -1;
            for (int i = 0; i < dialog.answers.size(); i++) {
                Dialog.Answer answer = dialog.answers.get(i);
                ExternalSetting<?> setting = i < Dialog.MAX_ANSWERS ? Dialog.answerSetting(i) : null;
                boolean locked = setting != null && filled(setting);
                float coinRoom = setting != null ? COIN_SPACE * unit : 0.0F;
                float answerW = Math.max(24.0F * unit, avail - 38.0F * unit - coinRoom);
                String fieldId = "answer_" + i;

                ImGui.pushID(i);
                if (locked) {
                    lockedTextField(fieldId, answer.text, answerW);
                } else {
                    ImString buf = buffer(fieldId, answer.text, ANSWER_LENGTH);
                    ImGui.setNextItemWidth(answerW);
                    boolean changed = fieldRow("##" + fieldId, buf);
                    trackActive(fieldId);
                    if (changed) {
                        answer.text = clampLength(buf, ANSWER_LENGTH);
                        screen.markEdited(fieldId);
                    }
                }
                ImGui.sameLine(0.0F, 3.0F * unit);
                if (smallIcon(ImGuiIcon.PEN, "npc_assembler.editor.open_text_editor", !locked)) {
                    openTextEditor(answer.text, ANSWER_LENGTH, newText -> {
                        answer.text = newText;
                        resetBuffers();
                    });
                }
                if (locked && ImGui.isItemHovered()) {
                    ImGuiWidgets.tooltip(LOCKED_TOOLTIP);
                }
                ImGui.sameLine(0.0F, 2.0F * unit);
                if (ImGuiWidgets.iconButton(ImGuiIcon.CLOSE, Component.translatable("npc_assembler.editor.answer_remove"))) {
                    removeIndex = i;
                }
                if (setting != null) {
                    ImGui.sameLine(0.0F, 4.0F * unit);
                    drawExternalCoin(setting, FIELD_H * unit);
                }
                ImGui.popID();
            }
            if (removeIndex >= 0) {
                screen.pushUndo();
                dialog.removeAnswerExternal(removeIndex);
                dialog.answers.remove(removeIndex);
                screen.markEdited(null);
                resetBuffers();
            }

            boolean canAdd = dialog.answers.size() < Dialog.MAX_ANSWERS;
            if (!canAdd) {
                ImGui.beginDisabled();
            }
            if (ImGuiButton.of(Component.translatable("npc_assembler.editor.add_answer"))
                    .withStyle(ImGuiButtonStyle.PRIMARY).filled().withId("add_answer").submit() && canAdd) {
                screen.pushUndo();
                dialog.answers.add(new Dialog.Answer(
                        Component.translatable("npc_assembler.editor.new_answer").getString(), ShortcutKey.NONE, new ArrayList<>()));
                screen.markEdited(null);
                resetBuffers();
            }
            if (!canAdd) {
                ImGui.endDisabled();
            }
        }
    }

    void buildCommand(Command command) {
        float unit = ImGuiScaling.guiPixel();
        float avail = ImGui.getContentRegionAvailX();
        boolean locked = filled(Command.COMMANDS_SETTING);
        String joined = String.join("\n", command.commands);
        String key = "cmd_area";
        ImGuiTextBox area = richEditors.computeIfAbsent(key, k -> {
            ImGuiTextBox input = new ImGuiTextBox(false, ImGuiTextBox.Palette.PLAIN, NpcImGui.DIALOG_VARIABLES);
            input.setCharacterLimit(4000);
            input.setPlaceholder(Component.translatable("npc_assembler.editor.commands_hint"));
            input.setText(joined);
            return input;
        });
        if (!area.isFocused() && !area.text().equals(joined)) {
            area.setText(joined);
        }
        area.setReadOnly(locked);

        float areaW = Math.max(40.0F * unit, avail - COIN_SPACE * unit);
        float areaH = 70.0F * unit;
        float topY = ImGui.getCursorPosY();
        if (area.submit(key, areaW, areaH)) {
            command.commands = new ArrayList<>(Arrays.asList(area.text().split("\n", -1)));
            screen.markEdited(key);
        }
        if (locked && ImGui.isItemHovered()) {
            ImGuiWidgets.tooltip(LOCKED_TOOLTIP);
        }
        ImGui.setCursorPos(ImGui.getCursorPosX() + areaW + 4.0F * unit, topY + (FIELD_H - COIN_H) * 0.5F * unit);
        drawExternalCoin(Command.COMMANDS_SETTING, COIN_H * unit);
        ImGui.setCursorPosY(topY + areaH + 2.0F * unit);
        ImGuiText.of(Component.literal(joined.length() + "/4000")).withColor(Theme.get().panelText).submit();

        labeledChoice("npc_assembler.editor.run_as", List.of(Command.RunAs.values()), command.runAs,
                value -> Component.translatable(value.translationKey()), value -> command.runAs = value);
    }

    void buildTrade(Trade block) {
        float unit = ImGuiScaling.guiPixel();
        Theme theme = Theme.get();
        if (block.trades.isEmpty()) {
            label(Component.translatable("npc_assembler.editor.no_trades"));
        }
        int removeIndex = -1;
        for (int i = 0; i < block.trades.size(); i++) {
            Trade.Offer trade = block.trades.get(i);
            ImGui.pushID(i);
            if (i > 0) {
                ImGuiWidgets.separator();
            }
            float avail = ImGui.getContentRegionAvailX();
            float rowTop = ImGui.getCursorPosY();
            ImGui.setCursorPosY(rowTop + 4.0F * unit);
            ImGuiText.of(Component.translatable("npc_assembler.editor.trade_number", i + 1))
                    .withColor(theme.panelText).submit();
            ImGui.setCursorPos(ImGui.getCursorPosX() + avail - 16.0F * unit, rowTop);
            if (ImGuiWidgets.iconButton(ImGuiIcon.CLOSE, Component.translatable("npc_assembler.editor.trade_remove"))) {
                removeIndex = i;
            }
            ImGui.setCursorPosY(Math.max(ImGui.getCursorPosY(), rowTop + 18.0F * unit));

            tradeItemRow(trade, i, Trade.Slot.COST_A, "npc_assembler.editor.trade_cost");
            tradeItemRow(trade, i, Trade.Slot.COST_B, "npc_assembler.editor.trade_cost_b");
            tradeItemRow(trade, i, Trade.Slot.RESULT, "npc_assembler.editor.trade_result");

            boolean coins = i < Trade.MAX_TRADES;
            ExternalSetting<?> usesSetting = coins ? Trade.usesSetting(i) : null;
            boolean usesLocked = usesSetting != null && filled(usesSetting);
            float coinRoom = coins ? COIN_SPACE * unit : 0.0F;
            float usesTop = ImGui.getCursorPosY();
            ImGui.setCursorPosY(usesTop + 4.0F * unit);
            ImGuiText.of(Component.translatable("npc_assembler.editor.trade_uses")).withColor(theme.panelText).submit();
            ImGui.setCursorPos(ImGui.getCursorPosX() + avail - TRADE_COUNT_W * unit - coinRoom, usesTop);
            String usesId = "trade_uses_" + i;
            if (usesLocked) {
                lockedTextField(usesId, Integer.toString(trade.maxUses), TRADE_COUNT_W * unit);
            } else {
                ImString usesBuf = buffer(usesId, Integer.toString(trade.maxUses), 3);
                ImGui.setNextItemWidth(TRADE_COUNT_W * unit);
                boolean changed = fieldRow("##" + usesId, usesBuf);
                trackActive(usesId);
                if (changed) {
                    parseInt(usesBuf.get(), usesId, newValue -> trade.maxUses = clamp(newValue, 1, Trade.MAX_USES));
                }
            }
            if (coins) {
                ImGui.sameLine(0.0F, 4.0F * unit);
                drawExternalCoin(usesSetting, FIELD_H * unit);
            }
            ImGui.popID();
            space(2);
        }
        if (removeIndex >= 0) {
            screen.pushUndo();
            block.removeTradeExternals(removeIndex);
            block.trades.remove(removeIndex);
            screen.markEdited(null);
            resetBuffers();
        }

        boolean canAdd = block.trades.size() < Trade.MAX_TRADES;
        if (!canAdd) {
            ImGui.beginDisabled();
        }
        if (ImGuiButton.of(Component.translatable("npc_assembler.editor.add_trade"))
                .withStyle(ImGuiButtonStyle.PRIMARY).filled().withId("add_trade").submit() && canAdd) {
            screen.pushUndo();
            block.trades.add(Trade.Offer.createDefault());
            screen.markEdited(null);
            resetBuffers();
        }
        if (!canAdd) {
            ImGui.endDisabled();
        }
        label(Component.translatable("npc_assembler.editor.trade_help"));
    }

    private void tradeItemRow(Trade.Offer trade, int index, Trade.Slot slot, String hintKey) {
        float unit = ImGuiScaling.guiPixel();
        Theme theme = Theme.get();
        boolean coin = index < Trade.MAX_TRADES;
        ExternalSetting<?> itemSetting = coin ? Trade.itemSetting(index, slot) : null;
        ExternalSetting<?> countSetting = coin ? Trade.countSetting(index, slot) : null;
        boolean itemLocked = itemSetting != null && filled(itemSetting);
        boolean countLocked = countSetting != null && filled(countSetting);

        HolderLookup.Provider registries = screen.registries();
        ItemStack stack = trade.stack(slot, registries);
        ItemStack display = stack.isEmpty() && !trade.id(slot).isBlank() ? new ItemStack(Items.BARRIER) : stack;

        float avail = ImGui.getContentRegionAvailX();
        float coinRoom = coin ? COIN_SPACE * unit : 0.0F;
        float slotSize = 18.0F * unit;
        float countW = TRADE_COUNT_W * unit;
        float fieldW = Math.max(24.0F * unit, avail - slotSize - 4.0F * unit - countW - 4.0F * unit - coinRoom);

        String slotId = "trade_slot_" + index + "_" + slot.ordinal();
        if (itemLocked) {
            lockedItemSlot(slotId, display);
        } else if (ImGuiWidgets.itemSlot(slotId, display)) {
            screen.openItemPicker(picked -> {
                screen.pushUndo();
                boolean fromInventory = EditorScreen.lastPickFromInventory;
                trade.data[slot.ordinal()] = null;
                trade.setId(slot, ItemData.itemId(picked));
                if (ItemData.isCustom(picked)) {
                    ItemStack one = picked.copyWithCount(1);
                    trade.data[slot.ordinal()] = ItemData.save(one, registries).orElse(null);
                }
                if (fromInventory) {
                    trade.setCount(slot, picked.getCount());
                }
                screen.markEdited(null);
                resetBuffers();
            });
        }
        if (!itemLocked && ImGui.isItemHovered() && display.isEmpty()) {
            ImGuiWidgets.tooltip(Component.translatable("npc_assembler.editor.trade_pick"));
        }

        ImGui.sameLine(0.0F, 4.0F * unit);
        String idField = "trade_id_" + index + "_" + slot.ordinal();
        if (itemLocked) {
            lockedTextField(idField, trade.id(slot), fieldW);
        } else {
            ImString buf = buffer(idField, trade.id(slot), 100);
            String curId = buf.get().trim();
            int textColor = trade.data[slot.ordinal()] != null
                    ? theme.fieldTextCustom
                    : (curId.isBlank() || Trade.item(curId).isPresent() ? theme.fieldText : theme.colorWarning);
            TextFields.nextColor(textColor);
            ImGui.setNextItemWidth(fieldW);
            boolean changed = fieldRow("##" + idField, Component.translatable(hintKey).getString(), buf);
            trackActive(idField);
            if (changed) {
                trade.setId(slot, clampLength(buf, 100).trim());
                screen.markEdited(idField);
            }
        }

        ImGui.sameLine(0.0F, 4.0F * unit);
        String amtField = "trade_cnt_" + index + "_" + slot.ordinal();
        if (countLocked) {
            lockedTextField(amtField, Integer.toString(trade.count(slot)), countW);
        } else {
            ImString amtBuf = buffer(amtField, Integer.toString(trade.count(slot)), 2);
            ImGui.setNextItemWidth(countW);
            boolean changed = fieldRow("##" + amtField, amtBuf);
            trackActive(amtField);
            if (changed) {
                parseInt(amtBuf.get(), amtField, newValue -> trade.setCount(slot, newValue));
            }
        }

        if (coin) {
            ImGui.sameLine(0.0F, 4.0F * unit);
            drawExternalCoin(itemSetting, FIELD_H * unit);
        }
    }

    void buildParticles(Particle block) {
        float unit = ImGuiScaling.guiPixel();
        Theme theme = Theme.get();
        caption("npc_assembler.editor.particle_id");

        boolean idLocked = filled(Particle.PARTICLE_SETTING);
        float avail = ImGui.getContentRegionAvailX();
        float iconSize = 18.0F * unit;
        float chooseW = 50.0F * unit;
        float coinRoom = COIN_SPACE * unit;
        float fieldW = Math.max(24.0F * unit, avail - iconSize - chooseW - coinRoom - 8.0F * unit);

        float ix = ImGui.getCursorScreenPosX();
        float iy = ImGui.getCursorScreenPosY();
        ImGui.dummy(iconSize, iconSize);
        if (ImGui.isItemVisible()) {
            ImDrawList dl = ImGui.getWindowDrawList();
            ImGuiSprite.of(NpcImGui.SPRITE_ITEM_SLOT).draw(dl, ix, iy, iconSize, iconSize);
            NpcImGui.drawParticle(dl, block.particle, ix + unit, iy + unit, 16.0F * unit);
        }

        ImGui.sameLine(0.0F, 4.0F * unit);
        String idKey = nextId("particle_id");
        if (idLocked) {
            lockedTextField(idKey, block.particle, fieldW);
        } else {
            ImString buf = buffer(idKey, block.particle, 200);
            int color = ClientParticles.options(buf.get()).isPresent() ? theme.fieldText : theme.colorWarning;
            TextFields.nextColor(color);
            ImGui.setNextItemWidth(fieldW);
            boolean changed = fieldRow("##" + idKey, buf);
            trackActive(idKey);
            if (changed) {
                block.particle = clampLength(buf, 200).trim();
                screen.markEdited(idKey);
            }
        }

        ImGui.sameLine(0.0F, 4.0F * unit);
        if (idLocked) {
            ImGui.beginDisabled();
        }
        if (ImGuiButton.of(Component.translatable("npc_assembler.editor.sound_choose"))
                .withSize(chooseW, FIELD_H * unit).withId("particle_choose").submit() && !idLocked) {
            screen.openParticlePicker(picked -> {
                screen.pushUndo();
                block.particle = picked.getNamespace().equals("minecraft") ? picked.getPath() : picked.toString();
                screen.markEdited(null);
                resetBuffers();
            });
        }
        if (idLocked) {
            ImGui.endDisabled();
            if (ImGui.isItemHovered(ImGuiHoveredFlags.AllowWhenDisabled)) {
                ImGuiWidgets.tooltip(LOCKED_TOOLTIP);
            }
        }
        ImGui.sameLine(0.0F, 4.0F * unit);
        drawExternalCoin(Particle.PARTICLE_SETTING, FIELD_H * unit);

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
        external(Particle.GRAVITY_SETTING.key());
        String gravHint = Component.translatable("npc_assembler.editor.particle_gravity_default").getString();
        textFieldWithHint("npc_assembler.editor.particle_gravity",
                block.hasGravity() ? formatSpeed(block.gravity) : "", gravHint, 5, (text, id) -> {
                    if (text.isBlank()) {
                        block.gravity = Double.NaN;
                        screen.markEdited(id);
                    } else {
                        parseFloat(text, id, newValue -> block.gravity = Particle.clampGravity(newValue));
                    }
                });
    }

    private static void previewTyping(SoundPacks.SoundPack pack, float speed) {
        PREVIEW = pack;
        previewShown = 0;
        previewSpeed = speed;
        SoundPackAudio.typed(pack, -1, 0);
    }

    private static SoundPacks.@Nullable SoundPack PREVIEW;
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
        float unit = ImGuiScaling.guiPixel();
        Theme theme = Theme.get();
        caption("npc_assembler.editor.sound_id");
        float avail = ImGui.getContentRegionAvailX();
        float chooseW = 50.0F * unit;
        float fieldW = Math.max(24.0F * unit, avail - chooseW - GAP * unit);
        Predicate<String> known = value -> {
            ResourceLocation key = ResourceLocation.tryParse(value.trim().toLowerCase(Locale.ROOT));
            return value.isBlank() || (key != null && Minecraft.getInstance().getSoundManager().getAvailableSounds().contains(key));
        };
        String idKey = nextId("custom_sound_id");
        ImString idBuf = buffer(idKey, info.customSound, 200);
        int color = known.test(idBuf.get()) ? theme.fieldText : theme.colorWarning;
        TextFields.nextColor(color);
        ImGui.setNextItemWidth(fieldW);
        boolean changed = fieldRow("##" + idKey, idBuf);
        trackActive(idKey);
        if (changed) {
            info.customSound = clampLength(idBuf, 200).trim();
            screen.markEdited(idKey);
        }
        ImGui.sameLine(0.0F, GAP * unit);
        if (ImGuiButton.of(Component.translatable("npc_assembler.editor.sound_choose"))
                .withSize(chooseW, FIELD_H * unit).withId("custom_sound_choose").submit()) {
            screen.openSoundPicker(picked -> {
                screen.pushUndo();
                info.customSound = picked.toString();
                screen.markEdited(null);
                resetBuffers();
            });
        }

        float half = (avail - GAP * unit) * 0.5F;
        ImGuiText.of(Component.translatable("npc_assembler.editor.sound_volume")).withColor(theme.panelText).submit();
        ImGui.sameLine(half + (PAD + GAP) * unit);
        ImGuiText.of(Component.translatable("npc_assembler.editor.sound_pitch")).withColor(theme.panelText).submit();
        row(1, 1);
        numberField(null, info.customVolume, value -> info.customVolume = Mth.clamp((float) value, 0, 1));
        numberField(null, info.customPitch, value -> info.customPitch = Mth.clamp((float) value, 0.5F, 2));

        ImGuiText.of(Component.translatable("npc_assembler.editor.sound_pitch_range")).withColor(theme.panelText).submit();
        ImGui.sameLine(half + (PAD + GAP) * unit);
        ImGuiText.of(Component.translatable("npc_assembler.editor.sound_every")).withColor(theme.panelText).submit();
        row(1, 1);
        numberField(null, info.customPitchRange, value -> info.customPitchRange = Mth.clamp((float) value, 0, 1.5F));
        intField(null, info.customEvery, value -> info.customEvery = Mth.clamp(value, 1, 20));
    }

    void buildSound(Sound block) {
        float unit = ImGuiScaling.guiPixel();
        Theme theme = Theme.get();
        caption("npc_assembler.editor.sound_id");
        boolean idLocked = filled(Sound.SOUND_SETTING);
        float avail = ImGui.getContentRegionAvailX();
        float chooseW = 50.0F * unit;
        float coinRoom = COIN_SPACE * unit;
        float fieldW = Math.max(24.0F * unit, avail - chooseW - coinRoom - GAP * unit);
        Predicate<String> known = text -> {
            ResourceLocation key = ResourceLocation.tryParse(text.trim().toLowerCase(Locale.ROOT));
            return key != null && Minecraft.getInstance().getSoundManager().getAvailableSounds().contains(key);
        };
        String idKey = nextId("sound_id");
        if (idLocked) {
            lockedTextField(idKey, block.sound, fieldW);
        } else {
            ImString buf = buffer(idKey, block.sound, 200);
            int color = known.test(buf.get()) ? theme.fieldText : theme.colorWarning;
            TextFields.nextColor(color);
            ImGui.setNextItemWidth(fieldW);
            boolean changed = fieldRow("##" + idKey, buf);
            trackActive(idKey);
            if (changed) {
                block.sound = clampLength(buf, 200).trim();
                screen.markEdited(idKey);
            }
        }
        ImGui.sameLine(0.0F, GAP * unit);
        if (idLocked) {
            ImGui.beginDisabled();
        }
        if (ImGuiButton.of(Component.translatable("npc_assembler.editor.sound_choose"))
                .withSize(chooseW, FIELD_H * unit).withId("sound_choose").submit() && !idLocked) {
            screen.openSoundPicker(picked -> {
                screen.pushUndo();
                block.sound = picked.getNamespace().equals("minecraft") ? picked.getPath() : picked.toString();
                screen.markEdited(null);
                resetBuffers();
            });
        }
        if (idLocked) {
            ImGui.endDisabled();
            if (ImGui.isItemHovered(ImGuiHoveredFlags.AllowWhenDisabled)) {
                ImGuiWidgets.tooltip(LOCKED_TOOLTIP);
            }
        }
        ImGui.sameLine(0.0F, 4.0F * unit);
        drawExternalCoin(Sound.SOUND_SETTING, FIELD_H * unit);

        external(Sound.VOLUME_SETTING.key());
        numberField("npc_assembler.editor.sound_volume", block.volume, value -> block.volume = Sound.clampVolume((float) value));
        external(Sound.PITCH_SETTING.key());
        numberField("npc_assembler.editor.sound_pitch", block.pitch, value -> block.pitch = Sound.clampPitch((float) value));

        choice("npc_assembler.editor.sound_heard_by", List.of(Sound.Target.values()), block.target,
                value -> Component.translatable(value.translationKey()), value -> block.target = value);
        button(Component.translatable("npc_assembler.editor.sound_preview"),
                () -> NpcImGui.previewSound(block.sound, block.volume, block.pitch));
    }

    private void setRelative(NpcInfo info, boolean relative) {
        if (relative == info.relative) {
            return;
        }
        if (!info.hasHome) {
            Entity entity = screen.npcEntity();
            Entity fallback = Minecraft.getInstance().player;
            BlockPos pos = entity != null ? entity.blockPosition()
                    : fallback != null ? fallback.blockPosition() : BlockPos.ZERO;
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
        resetBuffers();
    }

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
        if (!folded) {
            caption(screen.program().info.relative ? "npc_assembler.editor.walk_offset" : "npc_assembler.editor.walk_position");
            row(1, 1, 1);
            external(Walk.X_SETTING.key());
            intField(null, walk.x, value -> walk.x = value);
            external(Walk.Y_SETTING.key());
            intField(null, walk.y, value -> walk.y = value);
            external(Walk.Z_SETTING.key());
            intField(null, walk.z, value -> walk.z = value);
            choosePositionButton(PositionPicker.Mode.WALK, clicked -> {
                BlockPos here = walkPosition(screen.program(), clicked.above());
                walk.x = here.getX();
                walk.y = here.getY();
                walk.z = here.getZ();
            });
        }
        category("npc_assembler.editor.category.options");
        if (!folded) {
            external(Walk.TELEPORT_SETTING.key());
            toggle("npc_assembler.editor.walk_teleport", walk.teleport, value -> walk.teleport = value);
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
    }

    void buildRandomOutput(RandomOutput block) {
        float unit = ImGuiScaling.guiPixel();
        label(Component.translatable("npc_assembler.editor.random_output_help"));
        float avail = ImGui.getContentRegionAvailX();
        float rowTop = ImGui.getCursorPosY();
        ImGui.setCursorPosY(rowTop + 4.0F * unit);
        ImGuiText.of(Component.translatable("npc_assembler.editor.random_output_count", block.branchCount(), RandomOutput.MAX_OUTPUTS))
                .withColor(Theme.get().panelText).submit();
        ImGui.setCursorPos(ImGui.getCursorPosX() + avail - 34.0F * unit, rowTop);
        if (smallIcon(ImGuiIcon.PLUS, "npc_assembler.editor.random_output_add", block.canAddOutput())) {
            screen.pushUndo();
            block.addOutput();
            screen.markEdited(null);
        }
        ImGui.sameLine(0.0F, 2.0F * unit);
        if (smallIcon(ImGuiIcon.MINUS, "npc_assembler.editor.random_output_remove", block.canRemoveOutput())) {
            screen.pushUndo();
            block.removeOutput();
            screen.markEdited(null);
        }
    }

    void buildIf(IfCondition block) {
        float unit = ImGuiScaling.guiPixel();
        label(Component.translatable("npc_assembler.editor.if_help"));
        float avail = ImGui.getContentRegionAvailX();
        float rowTop = ImGui.getCursorPosY();
        ImGui.setCursorPosY(rowTop + 4.0F * unit);
        ImGuiText.of(Component.translatable("npc_assembler.editor.if_count", block.conditionCount() - 1, IfCondition.MAX_CONDITIONS - 1))
                .withColor(Theme.get().panelText).submit();
        ImGui.setCursorPos(ImGui.getCursorPosX() + avail - 34.0F * unit, rowTop);
        if (smallIcon(ImGuiIcon.PLUS, "npc_assembler.editor.if_add", block.canAddCondition())) {
            screen.pushUndo();
            block.addCondition();
            screen.markEdited(null);
        }
        ImGui.sameLine(0.0F, 2.0F * unit);
        if (smallIcon(ImGuiIcon.MINUS, "npc_assembler.editor.if_remove", block.canRemoveCondition())) {
            screen.pushUndo();
            block.removeCondition();
            screen.markEdited(null);
        }
    }

    void buildLoop(Loop block) {
        label(Component.translatable("npc_assembler.editor.loop_help", Loop.MAX_TIMES));
        external(Loop.TIMES_SETTING.key());
        intField("npc_assembler.editor.loop_count", block.times, value -> block.times = Loop.clampTimes(value));
    }

    void buildWorldPosition(WorldBlock block) {
        category("npc_assembler.editor.category.target_block");
        if (folded) {
            return;
        }
        caption(screen.program().info.relative ? "npc_assembler.editor.walk_offset" : "npc_assembler.editor.walk_position");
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

    private void choosePositionButton(PositionPicker.Mode mode, Consumer<BlockPos> setter) {
        if (ImGuiButton.of(Component.translatable("npc_assembler.editor.walk_choose"))
                .withStyle(ImGuiButtonStyle.PRIMARY).filled().withId(nextId("choose_pos")).submit()) {
            screen.defer(() -> PositionPicker.start(screen, mode, clicked -> {
                screen.pushUndo();
                setter.accept(clicked);
                screen.markEdited(null);
                resetBuffers();
            }));
        }
    }

    static final double LOOK_REACH = 64.0;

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
            warning(Component.translatable("npc_assembler.editor.goto_none"));
            return;
        }
        List<String> ids = new ArrayList<>();
        for (Dialog dialog : dialogs) {
            ids.add(dialog.id);
        }
        String initial = ids.contains(jump.target) ? jump.target : ids.get(0);
        if (!initial.equals(jump.target)) {
            jump.target = initial;
            screen.markEdited(null);
        }
        choice("npc_assembler.editor.goto_target", ids, initial, id ->
                Component.literal(BlockPainter.findDialog(screen.program(), id).map(Dialog::displayName).orElse(id)),
                newValue -> jump.target = newValue);
        label(Component.translatable("npc_assembler.editor.goto_help"));
    }

    // ---- BlockPanel API implementation ----

    @Override
    public void space(float guiUnits) {
        if (folded || guiUnits <= 0.0F) {
            return;
        }
        ImGui.dummy(0.0F, guiUnits * ImGuiScaling.guiPixel());
    }

    @Override
    public boolean category(String key) {
        pendingExternal = null;
        row = null;
        rowPendingCoin = null;
        rowCoinLine = null;
        if (hadCategory) {
            ImGui.dummy(0.0F, 4.0F * ImGuiScaling.guiPixel());
        }
        hadCategory = true;
        boolean expanded = foldTitle(key, !COLLAPSED.contains(key));
        if (expanded) {
            COLLAPSED.remove(key);
        } else {
            COLLAPSED.add(key);
        }
        folded = !expanded;
        return expanded;
    }

    // A category title as before the ImGui rewrite: the textured fold arrow, the bold name and a line to the right
    // edge. The whole row folds and unfolds the category. Returns whether it is open.
    private boolean foldTitle(String key, boolean open) {
        float unit = ImGuiScaling.guiPixel();
        Theme theme = Theme.get();
        Component text = Component.translatable(key).withStyle(ChatFormatting.BOLD);
        ImGuiText title = ImGuiText.of(text).withColor(theme.panelText & 0xFFFFFF);
        float x = ImGui.getCursorScreenPosX();
        float y = ImGui.getCursorScreenPosY();
        float rowH = 9.0F * unit;
        float width = Math.max(1.0F, ImGui.getContentRegionAvailX());
        if (ImGui.invisibleButton("##fold_" + key, width, rowH)) {
            open = !open;
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
        if (ImGui.isItemVisible()) {
            ImDrawList dl = ImGui.getWindowDrawList();
            float arrow = NpcImGui.FOLD_ARROW_SIZE * unit;
            ImGuiTextures.of(open ? NpcImGui.TEX_FOLD_EXPANDED : NpcImGui.TEX_FOLD_COLLAPSED)
                    .draw(dl, x, y, arrow, arrow);
            float textX = x + (NpcImGui.FOLD_ARROW_SIZE + 3) * unit;
            title.draw(dl, textX, y);
            float lineX = textX + title.width() + 4.0F * unit;
            if (lineX < x + width) {
                dl.addRectFilled(lineX, y + 4.0F * unit, x + width, y + 5.0F * unit,
                        NpcImGui.colorU32(0xFF000000 | theme.panelText));
            }
        }
        return open;
    }

    @Override
    public void caption(String key) {
        if (folded) {
            return;
        }
        Component text = Component.translatable(key);
        need(Minecraft.getInstance().font.width(text) + PAD * 2);
        ImGuiText.of(text).withColor(Theme.get().panelText).submit();
    }

    @Override
    public void label(Component text) {
        if (folded) {
            return;
        }
        wrappedText(text, Theme.get().panelText);
    }

    @Override
    public void warning(Component text) {
        if (folded) {
            return;
        }
        wrappedText(text, Theme.get().colorWarning);
    }

    private void wrappedText(Component text, int color) {
        need(Minecraft.getInstance().font.width(text) + PAD * 2);
        float avail = Math.max(20.0F, ImGui.getContentRegionAvailX());
        ImGuiText.of(text).withColor(color).wrapped(avail).submit();
    }

    @Override
    public void toggle(String key, boolean value, Consumer<Boolean> setter) {
        ExternalSetting<?> external = takeExternal();
        if (folded) {
            finishSlot(null);
            return;
        }
        float unit = ImGuiScaling.guiPixel();
        Component text = Component.translatable(key);
        if (row == null) {
            need(Minecraft.getInstance().font.width(text) + TOGGLE_ROOM + PAD * 2 + (external != null ? COIN_SPACE : 0));
        }
        float slotW = beginSlot(external);
        boolean locked = external != null && filled(external);
        ImGui.pushID(nextId("toggle"));
        if (switchRow(text, value, slotW, locked)) {
            setter.accept(!value);
            screen.markEdited(null);
        }
        ImGui.popID();
        finishSlot(external);
    }

    @Override
    public void external(String key) {
        pendingExternal = null;
        if (target instanceof Program block) {
            for (ExternalSetting<?> setting : block.externalSettings()) {
                if (setting.key().equals(key)) {
                    pendingExternal = setting;
                    break;
                }
            }
        }
    }

    @Override
    public void row(float... widths) {
        row = widths.length > 1 ? widths.clone() : null;
        rowIndex = 0;
        rowHasCoin = false;
        rowPendingCoin = null;
        rowCoinLine = null;
    }

    @Override
    public void textField(@Nullable String key, String value, int maxLength, Consumer<String> setter) {
        textFieldWithHint(key, value, "", maxLength, (newVal, id) -> {
            setter.accept(newVal);
            screen.markEdited(id);
        });
    }

    private void plainText(String key, String value, int maxLength, Consumer<String> setter) {
        textField(key, value, maxLength, setter);
    }

    @Override
    public void displayTextField(@Nullable String key, String value, int maxLength, Consumer<String> setter) {
        ExternalSetting<?> external = takeExternal();
        if (folded) {
            finishSlot(null);
            return;
        }
        if (key != null) {
            caption(key);
        }
        float unit = ImGuiScaling.guiPixel();
        float avail = ImGui.getContentRegionAvailX();
        float coinRoom = external != null ? COIN_SPACE * unit : 0.0F;
        float penRoom = 20.0F * unit;
        float fieldW = Math.max(24.0F * unit, avail - penRoom - coinRoom);
        boolean locked = external != null && filled(external);
        String id = nextId("dtext");
        if (locked) {
            lockedTextField(id, value, fieldW);
        } else {
            ImString buf = buffer(id, value, maxLength);
            ImGui.setNextItemWidth(fieldW);
            boolean changed = fieldRow("##" + id, buf);
            trackActive(id);
            if (changed) {
                setter.accept(clampLength(buf, maxLength));
                screen.markEdited(id);
            }
        }
        ImGui.sameLine(0.0F, 4.0F * unit);
        ImGui.setCursorPosY(ImGui.getCursorPosY() + (FIELD_H - ICON_BUTTON) * 0.5F * unit);
        if (smallIcon(ImGuiIcon.PEN, "npc_assembler.editor.open_text_editor", !locked)) {
            openTextEditor(value, maxLength, newText -> {
                setter.accept(newText);
                screen.markEdited(null);
                resetBuffers();
            });
        }
        if (locked && ImGui.isItemHovered()) {
            ImGuiWidgets.tooltip(LOCKED_TOOLTIP);
        }
        if (external != null) {
            ImGui.sameLine(0.0F, 4.0F * unit);
            // back up to the row's top: the button above was moved down
            ImGui.setCursorPosY(ImGui.getCursorPosY() - (FIELD_H - ICON_BUTTON) * 0.5F * unit);
            drawExternalCoin(external, FIELD_H * unit);
        }
    }

    @Override
    public void intField(@Nullable String key, int value, IntConsumer setter) {
        textFieldWithHint(key, Integer.toString(value), "", 11, (text, id) -> parseInt(text, id, setter::accept));
    }

    @Override
    public void numberField(@Nullable String key, double value, DoubleConsumer setter) {
        textFieldWithHint(key, formatSpeed(value), "", 12, (text, id) -> parseFloat(text, id, setter::accept));
    }

    private void textFieldWithHint(@Nullable String key, String value, String hint, int maxLength,
                                   BiConsumer<String, String> onChange) {
        ExternalSetting<?> external = takeExternal();
        if (folded) {
            finishSlot(null);
            return;
        }
        if (key != null) {
            caption(key);
        }
        float slotW = beginSlot(external);
        boolean locked = external != null && filled(external);
        String id = nextId("fld");
        if (locked) {
            lockedTextField(id, value, slotW);
        } else {
            ImString buf = buffer(id, value, maxLength);
            ImGui.setNextItemWidth(slotW);
            boolean changed = fieldRow("##" + id, hint, buf);
            trackActive(id);
            if (changed) {
                onChange.accept(clampLength(buf, maxLength), id);
            }
        }
        finishSlot(external);
    }

    @Override
    public void itemField(@Nullable String key, ItemSpec item) {
        itemField(key, item, false, true);
    }

    void blockField(@Nullable String key, ItemSpec item) {
        itemField(key, item, true, false);
    }

    void itemOnlyField(@Nullable String key, ItemSpec item) {
        itemField(key, item, false, false);
    }

    private void itemField(@Nullable String key, ItemSpec item, boolean blocksOnly, boolean withAmount) {
        ExternalSetting<?> external = takeExternal();
        if (folded) {
            return;
        }
        if (key != null) {
            caption(key);
        }
        float unit = ImGuiScaling.guiPixel();
        Theme theme = Theme.get();
        HolderLookup.Provider registries = screen.registries();
        ItemStack shown = blocksOnly ? BlockIcons.icon(item.id) : item.stack(registries);
        ItemStack display = shown.isEmpty() && !item.id.isBlank() ? new ItemStack(Items.BARRIER) : shown;

        boolean itemLocked = external != null && filled(external);
        boolean countLocked = false;
        if (external != null && withAmount && target instanceof Program block) {
            for (ExternalSetting<?> other : block.externalSettings()) {
                if (other != external && other.line().equals(external.line()) && filled(other)) {
                    countLocked = true;
                    break;
                }
            }
        }

        float avail = ImGui.getContentRegionAvailX();
        float slotSize = 18.0F * unit;
        float countW = withAmount ? 40.0F * unit : 0.0F;
        float coinRoom = external != null ? COIN_SPACE * unit : 0.0F;
        float fieldW = Math.max(24.0F * unit, avail - slotSize - 4.0F * unit - (withAmount ? countW + 4.0F * unit : 0.0F) - coinRoom);

        String slotId = nextId("item_slot");
        if (itemLocked) {
            lockedItemSlot(slotId, display);
        } else if (ImGuiWidgets.itemSlot(slotId, display)) {
            pickItem(blocksOnly, picked -> {
                screen.pushUndo();
                if (blocksOnly) {
                    Block block = EditorScreen.lastPickedBlock;
                    if (block != null) {
                        item.data = null;
                        item.setId(BlockIcons.id(block));
                    }
                    screen.markEdited(null);
                    resetBuffers();
                    return;
                }
                boolean fromInventory = EditorScreen.lastPickFromInventory;
                item.data = null;
                item.setId(ItemData.itemId(picked));
                if (ItemData.isCustom(picked)) {
                    item.data = ItemData.save(picked.copyWithCount(1), registries).orElse(null);
                }
                if (fromInventory && withAmount) {
                    item.count = ItemSpec.clampCount(picked.getCount());
                }
                screen.markEdited(null);
                resetBuffers();
            });
        }
        if (!itemLocked && ImGui.isItemHovered() && display.isEmpty()) {
            ImGuiWidgets.tooltip(Component.translatable("npc_assembler.editor.trade_pick"));
        }

        ImGui.sameLine(0.0F, 4.0F * unit);
        String idKey = nextId("item_id");
        if (itemLocked) {
            lockedTextField(idKey, item.id, fieldW);
        } else {
            ImString buf = buffer(idKey, item.id, 100);
            String typed = buf.get().trim();
            boolean valid = blocksOnly ? BlockIcons.isBlock(typed) : Trade.item(typed).isPresent();
            int color = !valid ? theme.colorWarning : item.data != null ? theme.fieldTextCustom : theme.fieldText;
            TextFields.nextColor(color);
            ImGui.setNextItemWidth(fieldW);
            boolean changed = fieldRow("##" + idKey, buf);
            trackActive(idKey);
            if (changed) {
                String clean = clampLength(buf, 100).trim();
                if (!blocksOnly || BlockIcons.isBlock(clean)) {
                    item.setId(clean);
                    screen.markEdited(idKey);
                }
            }
        }

        if (withAmount) {
            ImGui.sameLine(0.0F, 4.0F * unit);
            String cntKey = nextId("item_cnt");
            if (countLocked) {
                lockedTextField(cntKey, Integer.toString(item.count), countW);
            } else {
                ImString amtBuf = buffer(cntKey, Integer.toString(item.count), 4);
                ImGui.setNextItemWidth(countW);
                boolean changed = fieldRow("##" + cntKey, amtBuf);
                trackActive(cntKey);
                if (changed) {
                    parseInt(amtBuf.get(), cntKey, newValue -> item.count = ItemSpec.clampCount(newValue));
                }
            }
        }

        if (external != null) {
            ImGui.sameLine(0.0F, 4.0F * unit);
            drawExternalCoin(external, FIELD_H * unit);
        }
    }

    @Override
    public <T> void choice(@Nullable String key, List<T> values, T current, Function<T, Component> name, Consumer<T> setter) {
        ExternalSetting<?> external = takeExternal();
        if (folded || values.isEmpty()) {
            finishSlot(null);
            return;
        }
        if (key != null) {
            caption(key);
        }
        if (row == null) {
            Font font = Minecraft.getInstance().font;
            int longest = 0;
            for (T value : values) {
                longest = Math.max(longest, font.width(name.apply(value)));
            }
            need(longest + CHOICE_TEXT_MARGIN + PAD * 2 + (external != null ? COIN_SPACE : 0));
        }
        submitChoiceButton(Component.empty(), values, current, name, setter, external);
    }

    private <T> void labeledChoice(String labelKey, List<T> values, T current, Function<T, Component> name, Consumer<T> setter) {
        if (folded || values.isEmpty()) {
            return;
        }
        submitChoiceButton(Component.translatable(labelKey), values, current, name, setter, null);
    }

    private <T> void submitChoiceButton(Component prefix, List<T> values, T current, Function<T, Component> name,
                                        Consumer<T> setter, @Nullable ExternalSetting<?> external) {
        float unit = ImGuiScaling.guiPixel();
        float slotW = beginSlot(external);
        boolean locked = external != null && filled(external);
        int idx = Math.max(0, values.indexOf(current));
        Component shown = prefix.getString().isEmpty()
                ? name.apply(values.get(idx))
                : Component.empty().append(prefix).append(": ").append(name.apply(values.get(idx)));
        String id = nextId("choice");
        if (locked) {
            ImGui.beginDisabled();
        }
        ImGui.setNextItemWidth(slotW);
        if (ImGuiWidgets.beginDropdown(id, shown)) {
            for (int i = 0; i < values.size(); i++) {
                // two values may share a name
                ImGui.pushID(i);
                if (ImGuiWidgets.dropdownOption(name.apply(values.get(i))) && i != idx && !locked) {
                    setter.accept(values.get(i));
                    screen.markEdited(null);
                }
                ImGui.popID();
            }
            ImGuiWidgets.endDropdown();
        }
        if (locked) {
            ImGui.endDisabled();
            if (ImGui.isItemHovered(ImGuiHoveredFlags.AllowWhenDisabled)) {
                ImGuiWidgets.tooltip(LOCKED_TOOLTIP);
            }
        }
        finishSlot(external);
    }

    @Override
    public boolean button(Component text, Runnable action) {
        if (folded) {
            return false;
        }
        if (ImGuiButton.of(text).filled().withId(nextId("btn")).submit()) {
            action.run();
            return true;
        }
        return false;
    }

    @Override
    public void custom(Runnable render) {
        if (!folded) {
            render.run();
        }
    }

    @Override
    public void beforeChange() {
        screen.pushUndo();
    }

    @Override
    public void changed() {
        screen.markEdited(null);
    }

    @Override
    public void rebuild() {
        resetBuffers();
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

    // ---- Row & external slot layout helpers ----

    private float beginSlot(@Nullable ExternalSetting<?> external) {
        float unit = ImGuiScaling.guiPixel();
        if (row == null) {
            float avail = ImGui.getContentRegionAvailX();
            return Math.max(20.0F * unit, avail - (external != null ? COIN_SPACE * unit : 0.0F));
        }
        if (rowIndex == 0) {
            rowAvailWidth = ImGui.getContentRegionAvailX();
            rowHasCoin = external != null;
            rowPendingCoin = null;
            rowCoinLine = null;
        } else {
            ImGui.sameLine(0.0F, GAP * unit);
        }
        if (external != null && !external.line().equals(rowCoinLine)) {
            rowCoinLine = external.line();
            rowPendingCoin = external;
        }
        float gaps = GAP * unit * (row.length - 1);
        float room = Math.max(20.0F * unit, rowAvailWidth - (rowHasCoin ? COIN_SPACE * unit : 0.0F) - gaps);
        float total = 0.0F;
        for (float part : row) {
            total += part;
        }
        return Math.max(16.0F * unit, room * row[rowIndex] / total);
    }

    private void finishSlot(@Nullable ExternalSetting<?> external) {
        float unit = ImGuiScaling.guiPixel();
        if (row == null) {
            if (external != null) {
                float rowHeight = Math.max(FIELD_H * unit, ImGui.getItemRectSizeY());
                ImGui.sameLine(0.0F, 4.0F * unit);
                drawExternalCoin(external, rowHeight);
            }
            return;
        }
        rowIndex++;
        if (rowIndex >= row.length) {
            if (rowPendingCoin != null) {
                ImGui.sameLine(0.0F, 4.0F * unit);
                drawExternalCoin(rowPendingCoin, FIELD_H * unit);
            }
            row = null;
            rowPendingCoin = null;
            rowCoinLine = null;
        }
    }

    private @Nullable ExternalSetting<?> takeExternal() {
        ExternalSetting<?> setting = pendingExternal;
        pendingExternal = null;
        return setting;
    }

    private boolean filled(ExternalSetting<?> setting) {
        return target instanceof Program block && block.input(setting.key()) != null;
    }

    private void drawExternalCoin(ExternalSetting<?> setting, float rowHeightPx) {
        if (!(target instanceof Program block)) {
            return;
        }
        float unit = ImGuiScaling.guiPixel();
        boolean external = block.isExternal(setting.key());
        float cw = COIN_W * unit;
        float ch = COIN_H * unit;
        // whole GUI pixels: a half-pixel offset wraps the texture's top row and draws a line under the coin
        float yOffset = Math.max(0.0F, (float) Math.floor((rowHeightPx - ch) * 0.5F / unit) * unit);
        float cx = ImGui.getCursorScreenPosX();
        float cy = ImGui.getCursorScreenPosY() + yOffset;
        ImGui.setCursorPosY(ImGui.getCursorPosY() + yOffset);
        boolean clicked = ImGui.invisibleButton("##coin_" + setting.key() + "_" + (seq++), cw, ch);
        boolean hovered = ImGui.isItemHovered();
        if (ImGui.isItemVisible()) {
            ResourceLocation tex = external ? NpcImGui.TEX_EXTERNAL_ON : NpcImGui.TEX_EXTERNAL_OFF;
            ImGuiSprite.ofTexture(tex).draw(ImGui.getWindowDrawList(), cx, cy, cw, ch);
        }
        if (hovered) {
            ImGuiWidgets.tooltip(Component.translatable(
                    external ? "npc_assembler.editor.external_on" : "npc_assembler.editor.external_off"));
        }
        if (clicked) {
            List<String> keys = new ArrayList<>();
            for (ExternalSetting<?> other : block.externalSettings()) {
                if (other.line().equals(setting.line())) {
                    keys.add(other.key());
                }
            }
            screen.setExternal(block, keys, !external);
        }
    }

    // The theme's text fields are 16 units tall and the rows (item slots, buttons, external dots) 18: the field sits
    // in the middle of an 18-tall row.
    private static final int THEME_FIELD_H = 16;

    private static boolean fieldRow(String id, ImString buffer) {
        return centeredInRow(() -> TextFields.field(id, buffer));
    }

    private static boolean fieldRow(String id, String hint, ImString buffer) {
        return centeredInRow(() -> TextFields.field(id, hint, buffer));
    }

    private static boolean centeredInRow(java.util.function.BooleanSupplier draw) {
        float unit = ImGuiScaling.guiPixel();
        float top = ImGui.getCursorPosY();
        ImGui.beginGroup();
        ImGui.setCursorPosY(top + (FIELD_H - THEME_FIELD_H) * 0.5F * unit);
        boolean result = draw.getAsBoolean();
        // the group ends where the row does
        ImGui.setCursorPosY(top + FIELD_H * unit);
        ImGui.dummy(0.0F, 0.0F);
        ImGui.endGroup();
        return result;
    }

    // ---- Locked-widget read-only rendering ----

    private void lockedTextField(String id, String value, float widthPx) {
        float unit = ImGuiScaling.guiPixel();
        float h = FIELD_H * unit;
        float x0 = ImGui.getCursorScreenPosX();
        float y0 = ImGui.getCursorScreenPosY();
        ImGui.invisibleButton("##locked_" + id, widthPx, h);
        if (ImGui.isItemVisible()) {
            ImDrawList dl = ImGui.getWindowDrawList();
            float inset = (FIELD_H - THEME_FIELD_H) * 0.5F * unit;
            float fh = THEME_FIELD_H * unit;
            ImGuiSprite.of(NpcImGui.SPRITE_TEXT_FIELD).withAlpha(0.55F).draw(dl, x0, y0 + inset, widthPx, fh);
            if (!value.isEmpty()) {
                dl.pushClipRect(x0 + 3.0F * unit, y0 + inset, x0 + widthPx - 3.0F * unit, y0 + inset + fh, true);
                ImGuiText.of(Component.literal(value))
                        .withColor(Theme.get().fieldText)
                        .withAlpha(0.55F)
                        .draw(dl, x0 + 4.0F * unit, y0 + inset + (fh - 9.0F * unit) * 0.5F);
                dl.popClipRect();
            }
        }
        if (ImGui.isItemHovered()) {
            ImGuiWidgets.tooltip(LOCKED_TOOLTIP);
        }
    }

    // A setting's name with its switch at the right of widthPx. Drawn here, not with ImGuiWidgets.toggle: that one
    // keeps a wider gap, and a long name then pushes the switch out of the panel. A long name wraps.
    private boolean switchRow(Component label, boolean value, float widthPx, boolean locked) {
        float unit = ImGuiScaling.guiPixel();
        float tw = 22.0F * unit;
        float th = 12.0F * unit;
        float x0 = ImGui.getCursorScreenPosX();
        float y0 = ImGui.getCursorScreenPosY();
        ImGuiText name = ImGuiText.of(label).withColor(Theme.get().panelText).withAlpha(locked ? 0.55F : 1.0F)
                .wrapped(Math.max(20.0F * unit, widthPx - tw - 3.0F * unit));
        float h = Math.max(FIELD_H * unit, name.height() + 3.0F * unit);
        boolean clicked = ImGui.invisibleButton("##switch_" + (seq++), widthPx, h);
        float alpha = locked ? 0.55F : 1.0F;
        if (ImGui.isItemVisible()) {
            ImDrawList dl = ImGui.getWindowDrawList();
            name.draw(dl, x0, y0 + (h - name.height()) * 0.5F);
            ResourceLocation sprite = value ? NpcImGui.SPRITE_TOGGLE_ON : NpcImGui.SPRITE_TOGGLE_OFF;
            ImGuiSprite.of(sprite).withAlpha(alpha).draw(dl, x0 + widthPx - tw, y0 + (h - th) * 0.5F, tw, th);
        }
        if (ImGui.isItemHovered() && locked) {
            ImGuiWidgets.tooltip(LOCKED_TOOLTIP);
        }
        if (clicked && !locked) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
        return clicked && !locked;
    }

    private void lockedItemSlot(String id, ItemStack stack) {
        float unit = ImGuiScaling.guiPixel();
        float size = 18.0F * unit;
        float x0 = ImGui.getCursorScreenPosX();
        float y0 = ImGui.getCursorScreenPosY();
        ImGui.invisibleButton("##locked_slot_" + id, size, size);
        if (ImGui.isItemVisible()) {
            ImDrawList dl = ImGui.getWindowDrawList();
            ImGuiSprite.of(NpcImGui.SPRITE_ITEM_SLOT).withAlpha(0.55F).draw(dl, x0, y0, size, size);
            if (!stack.isEmpty()) {
                ImGuiItems.draw(dl, stack, x0 + unit, y0 + unit, 16.0F * unit);
            }
        }
        if (ImGui.isItemHovered()) {
            ImGuiWidgets.tooltip(LOCKED_TOOLTIP);
        }
    }

    private boolean smallIcon(ImGuiIcon icon, String tooltipKey, boolean enabled) {
        Component tooltip = Component.translatable(tooltipKey);
        if (enabled) {
            return ImGuiWidgets.iconButton(icon, tooltip);
        }
        // a button that can't be used now: the disabled button background, as everywhere else
        ImGui.beginDisabled();
        ImGuiWidgets.iconButton(icon, tooltip);
        ImGui.endDisabled();
        if (ImGui.isItemHovered(ImGuiHoveredFlags.AllowWhenDisabled)) {
            ImGuiWidgets.tooltip(tooltip);
        }
        return false;
    }

    // ---- Field buffer & parsing helpers ----

    private String nextId(String prefix) {
        return prefix + "_" + (seq++);
    }

    private ImString buffer(String id, String modelValue, int maxLength) {
        ImString buf = textBuffers.get(id);
        if (buf == null) {
            buf = new ImString(modelValue, Math.max(maxLength + 1, 64));
            textBuffers.put(id, buf);
        } else if (!id.equals(activeFieldId) && !buf.get().equals(modelValue)) {
            buf.set(modelValue);
        }
        return buf;
    }

    private void trackActive(String id) {
        if (ImGui.isItemActive() || TextFields.lastFocused()) {
            activeFieldId = id;
        } else if (id.equals(activeFieldId)) {
            activeFieldId = null;
        }
    }

    private static String clampLength(ImString buf, int maxLength) {
        String text = buf.get();
        if (text.length() > maxLength) {
            text = text.substring(0, maxLength);
            buf.set(text);
        }
        return text;
    }

    private void parseInt(String text, String fieldId, Consumer<Integer> setter) {
        try {
            setter.accept(Integer.parseInt(text.trim()));
            screen.markEdited(fieldId);
        } catch (NumberFormatException ignored) {
            // wait for a valid number
        }
    }

    private void parseFloat(String text, String fieldId, Consumer<Float> setter) {
        try {
            setter.accept(Float.parseFloat(text.trim().replace(',', '.')));
            screen.markEdited(fieldId);
        } catch (NumberFormatException ignored) {
            // wait for a valid number
        }
    }

    private void pickItem(boolean blocksOnly, Consumer<ItemStack> onPick) {
        if (blocksOnly) {
            screen.openBlockPicker(onPick);
        } else {
            screen.openItemPicker(onPick);
        }
    }

    private void openTextEditor(String text, int characterLimit, Consumer<String> onSave) {
        screen.defer(() -> Minecraft.getInstance().setScreen(new TextEditorScreen(screen, text, characterLimit,
                NpcImGui.DIALOG_VARIABLES, Component.translatable("npc_assembler.editor.text_hint"), edited -> {
                    screen.pushUndo();
                    onSave.accept(edited);
                    screen.markEdited();
                    screen.rebuildInspector();
                })));
    }

    private static int clamp(int value, int min, int max) {
        return Mth.clamp(value, min, max);
    }
}
