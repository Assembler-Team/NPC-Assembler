package net.to0pa.npc_assembler.client.impl.editor;

import com.macuguita.assembler_core.client.api.ImGuiScaling;
import com.macuguita.assembler_core.client.api.picker.ImGuiPickerScreen;
import com.macuguita.assembler_core.client.api.picker.ParticlePickerScreen;
import com.macuguita.assembler_core.client.api.picker.SoundPickerScreen;
import com.macuguita.assembler_core.client.api.widget.ImGuiButtonStyle;
import com.macuguita.assembler_core.client.api.widget.ImGuiButton;
import com.macuguita.assembler_core.client.api.render.ImGuiText;
import com.macuguita.assembler_core.client.api.render.ImGuiSprite;
import com.macuguita.assembler_core.client.api.theme.ImGuiFont;
import com.macuguita.assembler_core.client.api.theme.ImGuiTheme;
import com.macuguita.assembler_core.client.api.widget.ImGuiPanel;
import com.macuguita.assembler_core.client.api.widget.ImGuiWidgets;
import com.macuguita.imgui.ImDrawList;
import com.macuguita.imgui.type.ImString;
import com.macuguita.imgui.flag.ImGuiWindowFlags;
import com.macuguita.imgui.flag.ImGuiKey;
import com.macuguita.imgui.flag.ImGuiCond;
import com.macuguita.imgui.flag.ImGuiCol;
import com.macuguita.imgui.ImGui;
import com.macuguita.imgui.flag.ImGuiStyleVar;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.impl.theme.Theme;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

//? if >=1.21.9 {
/*import net.minecraft.network.chat.FontDescription;
*///?}

/**
 * Shared ImGui theme, color conversion, shadow and modal-backdrop helpers for NPC Assembler screens.
 */
@ApiStatus.Internal
public final class NpcImGui {
    public static final ImGuiTheme THEME = ImGuiTheme.assembler().withFont(ImGuiFont.minecraft());
    /** The variables of NPC dialog text, completed after "${" in its text boxes. */
    public static final List<String> DIALOG_VARIABLES = List.of("player", "self", "selfName", "selfUuid");

    public static final ResourceLocation TEX_BACKGROUND = tex("background");
    public static final ResourceLocation TEX_TOP_BAR = tex("top_bar");
    public static final ResourceLocation TEX_SIDE_BAR = tex("side_bar");
    public static final ResourceLocation TEX_BOTTOM_BAR = tex("bottom_bar");
    public static final ResourceLocation TEX_PANEL_BLUE = tex("panel_blue");
    public static final ResourceLocation TEX_PANEL_HOVER = tex("panel_hover");
    public static final ResourceLocation TEX_PANEL_SELECTED = tex("panel_selected");
    public static final ResourceLocation TEX_LOGO = tex("logo");
    public static final ResourceLocation TEX_TRASH = tex("trash");
    public static final ResourceLocation TEX_PIN = tex("pin");
    public static final ResourceLocation TEX_BUNDLE = tex("category_bundle");
    public static final ResourceLocation TEX_CATEGORY_ARROW = tex("category_arrow");
    public static final ResourceLocation TEX_DISCORD = tex("discord");
    public static final ResourceLocation TEX_EXTERNAL_ON = tex("external_on");
    public static final ResourceLocation TEX_EXTERNAL_OFF = tex("external_off");
    public static final ResourceLocation TEX_MENU_CHAT = tex("menu_chat");
    public static final ResourceLocation TEX_MENU_ENTITY = tex("menu_entity");
    public static final ResourceLocation TEX_FOLD_COLLAPSED = tex("category_collapsed");
    public static final ResourceLocation TEX_FOLD_EXPANDED = tex("category_expanded");

    public static final ResourceLocation SPRITE_PANEL = ImGuiPanel.LIGHT.sprite();
    public static final ResourceLocation SPRITE_TEXT_FIELD = modAssembler("text_field");
    public static final ResourceLocation SPRITE_TEXT_FIELD_FOCUSED = modAssembler("text_field_focused");
    public static final ResourceLocation SPRITE_ITEM_SLOT = modAssembler("item_slot");
    public static final ResourceLocation SPRITE_TOGGLE_ON = modAssembler("toggle_on");
    public static final ResourceLocation SPRITE_TOGGLE_OFF = modAssembler("toggle_off");
    public static final ResourceLocation TITLE_FONT = modAssembler("title");

    public static final int PIN_W = 5;
    public static final int PIN_H = 9;
    public static final int BUNDLE_SIZE = 8;
    public static final int CATEGORY_ARROW_W = 4;
    public static final int CATEGORY_ARROW_H = 8;
    public static final int CATEGORY_ICON_SIZE = 9;
    public static final int DISCORD_SIZE = 16;
    public static final int FOLD_ARROW_SIZE = 7;

    private static final Map<ResourceLocation, Optional<ResourceLocation>> CATEGORY_ICONS = new HashMap<>();

    public static Optional<ResourceLocation> categoryIcon(ResourceLocation categoryId) {
        return CATEGORY_ICONS.computeIfAbsent(categoryId,
                id -> resolveCategoryIcon(Minecraft.getInstance().getResourceManager(), id));
    }

    static Optional<ResourceLocation> resolveCategoryIcon(ResourceManager resources, ResourceLocation categoryId) {
        ResourceLocation texture = categoryId.withPath("textures/gui/editor/ui/category_" + categoryId.getPath() + ".png");
        return resources.getResource(texture).map(resource -> texture);
    }

    static void applyPreloadedCategoryIcons(Map<ResourceLocation, Optional<ResourceLocation>> icons) {
        CATEGORY_ICONS.clear();
        CATEGORY_ICONS.putAll(icons);
    }

    /**
     * Implemented by ImGui screens that can render behind a modal child screen in the same ImGui frame, Assembler
     * Core's pickers included.
     */
    public interface Backdrop extends ImGuiPickerScreen.Backdrop {
    }

    /**
     * Draws the first texture of a particle (an id as typed in a block), or a question mark.
     */
    public static void drawParticle(ImDrawList drawList, @Nullable String id, float x, float y, float size) {
        ResourceLocation key = id == null ? null : ResourceLocation.tryParse(id.trim().toLowerCase(Locale.ROOT));
        if (key != null) {
            ParticlePickerScreen.drawParticle(drawList, key, x, y, size);
            return;
        }
        ImGuiText unknown = ImGuiText.of(Component.literal("?")).withColor(Theme.get().panelText & 0xFFFFFF);
        unknown.draw(drawList, x + (size - unknown.width()) / 2.0F, y + (size - unknown.height()) / 2.0F);
    }

    /**
     * Plays a sound (an id as typed in a block) to the player.
     */
    public static void previewSound(@Nullable String sound, float volume, float pitch) {
        ResourceLocation key = sound == null ? null : ResourceLocation.tryParse(sound.trim().toLowerCase(Locale.ROOT));
        if (key != null) {
            SoundPickerScreen.preview(key, volume, pitch);
        }
    }

    private NpcImGui() {}

    public static Style withFont(Style style, ResourceLocation font) {
        //~ if >=1.21.9 '(font)' -> '(new FontDescription.Resource(font))'
        return style.withFont(font);
    }

    private static ResourceLocation tex(String name) {
        return NpcAssembler.id("textures/gui/editor/ui/" + name + ".png");
    }

    private static ResourceLocation modAssembler(String name) {
        return Objects.requireNonNull(ResourceLocation.tryParse("assembler_core:" + name), name);
    }

    /**
     * Converts Minecraft {@code 0xAARRGGBB} into Dear ImGui's packed {@code 0xAABBGGRR}.
     */
    public static int colorU32(int argb) {
        int a = argb >>> 24 & 0xFF;
        int r = argb >>> 16 & 0xFF;
        int g = argb >>> 8 & 0xFF;
        int b = argb & 0xFF;
        return a << 24 | b << 16 | g << 8 | r;
    }

    /**
     * Converts {@code 0xRRGGBB} and opacity 0..1 into Dear ImGui's packed {@code 0xAABBGGRR}.
     */
    public static int colorU32(int rgb, float alpha) {
        int a = Math.round(Math.max(0.0F, Math.min(1.0F, alpha)) * 255.0F);
        int r = rgb >>> 16 & 0xFF;
        int g = rgb >>> 8 & 0xFF;
        int b = rgb & 0xFF;
        return a << 24 | b << 16 | g << 8 | r;
    }

    /**
     * Margins of the picker windows (sound, item, block, particle), as before the ImGui rewrite: 8 pixels around
     * the content and 4 between rows. Pop with {@link #popPickerStyle()} after the panel's end.
     */
    public static void pushPickerStyle(float unit) {
        ImGui.pushStyleVar(ImGuiStyleVar.WindowPadding, 8.0F * unit, 8.0F * unit);
        ImGui.pushStyleVar(ImGuiStyleVar.ItemSpacing, 4.0F * unit, 4.0F * unit);
    }

    public static void popPickerStyle() {
        ImGui.popStyleVar(2);
    }

    /** Vertical gap of {@code pixels} GUI pixels on top of the item spacing. */
    public static void gap(float unit, float pixels) {
        ImGui.setCursorPosY(ImGui.getCursorPosY() + pixels * unit);
    }

    public record PopupButton(Component label, boolean danger) {
    }

    private static final float POPUP_W = 220.0F;
    private static final float POPUP_PAD = 8.0F;
    private static final float POPUP_BUTTON_H = 16.0F;
    private static final float POPUP_BUTTON_GAP = 4.0F;

    /**
     * A warning or question box drawn like before the ImGui rewrite: 220 pixels wide over the theme's dark layer, the
     * message centred in the popup text color, an optional text field under it, then the buttons side by side over
     * the whole width (danger ones red). Open it first with {@code ImGui.openPopup(id)}.
     *
     * @return the index of the button pressed (0 also for Enter in the text field), -1 for none, -2 if not open
     */
    public static int popup(String id, Component message, @Nullable ImString input, PopupButton... buttons) {
        Theme theme = Theme.get();
        float unit = ImGuiScaling.guiPixel();
        float pad = POPUP_PAD * unit;
        float innerW = (POPUP_W - POPUP_PAD * 2.0F) * unit;
        ImGui.setNextWindowPos(ImGui.getIO().getDisplaySizeX() / 2.0F, ImGui.getIO().getDisplaySizeY() / 2.0F,
                ImGuiCond.Always, 0.5F, 0.5F);
        ImGui.setNextWindowSizeConstraints(POPUP_W * unit, 0.0F, POPUP_W * unit, Float.MAX_VALUE);
        ImGui.pushStyleColor(ImGuiCol.ModalWindowDimBg, colorU32(theme.popupShade));
        ImGui.pushStyleColor(ImGuiCol.Text, colorU32(theme.popupText));
        ImGui.pushStyleVar(ImGuiStyleVar.WindowPadding, pad, pad);
        ImGui.pushStyleVar(ImGuiStyleVar.ItemSpacing, POPUP_BUTTON_GAP * unit, pad);
        ImGui.pushStyleVar(ImGuiStyleVar.WindowBorderSize, 0.0F);
        int flags = ImGuiWindowFlags.NoTitleBar | ImGuiWindowFlags.NoResize | ImGuiWindowFlags.NoMove
                | ImGuiWindowFlags.NoScrollbar | ImGuiWindowFlags.NoSavedSettings | ImGuiWindowFlags.NoBackground
                | ImGuiWindowFlags.AlwaysAutoResize;
        if (!ImGui.beginPopupModal(id, flags)) {
            ImGui.popStyleVar(3);
            ImGui.popStyleColor(2);
            return -2;
        }
        ImDrawList drawList = ImGui.getWindowDrawList();
        drawList.pushClipRectFullScreen(); // the window's own clip would cut off the box's shadow
        ImGuiPanel.MENU.draw(drawList, ImGui.getWindowPosX(), ImGui.getWindowPosY(), ImGui.getWindowWidth(),
                ImGui.getWindowHeight());
        drawList.popClipRect();

        ImGuiText text = ImGuiText.of(message).withColor(theme.popupText & 0xFFFFFF).wrapped(innerW).centered()
                .withLineHeight(10.0F);
        ImGui.setCursorPosX(pad + Math.max(0.0F, (innerW - text.width()) / 2.0F));
        text.submit();

        int pressed = -1;
        if (input != null) {
            if (ImGui.isWindowAppearing()) {
                TextFields.focusNext();
            }
            ImGui.setNextItemWidth(innerW);
            TextFields.field("##popup_input", input);
            if (TextFields.lastEnter() && buttons.length > 0) {
                pressed = 0;
            }
        }
        int count = Math.max(1, buttons.length);
        float buttonW = (float) Math.floor((innerW - POPUP_BUTTON_GAP * unit * (count - 1)) / count);
        for (int i = 0; i < buttons.length; i++) {
            if (i > 0) {
                ImGui.sameLine(0.0F, POPUP_BUTTON_GAP * unit);
            }
            PopupButton button = buttons[i];
            if (ImGuiButton.of(button.label())
                    .withStyle(button.danger() ? ImGuiButtonStyle.DANGER : ImGuiButtonStyle.NORMAL)
                    .withSize(buttonW, POPUP_BUTTON_H * unit)
                    .withId("popup_button_" + i)
                    .submit()) {
                pressed = i;
            }
        }
        if (pressed >= 0) {
            ImGui.closeCurrentPopup();
        }
        ImGui.endPopup();
        ImGui.popStyleVar(3);
        ImGui.popStyleColor(2);
        return pressed;
    }

    /**
     * Draws only the theme's drop shadow of a sprite, for a shadow that must lie under things drawn earlier than the
     * sprite itself.
     */
    public static void drawShadow(ImDrawList drawList, ImGuiSprite sprite, float x, float y, float width, float height) {
        Theme theme = Theme.get();
        int offset = theme.uiShadowOffset;
        int shadowAlpha = theme.uiShadow >>> 24 & 0xFF;
        if (offset != 0 && shadowAlpha > 0) {
            float unit = ImGuiScaling.guiPixel();
            sprite.withColor(theme.uiShadow & 0xFFFFFF)
                    .withAlpha(shadowAlpha / 255.0F)
                    .draw(drawList, x + offset * unit, y + offset * unit, width, height);
        }
    }

    /**
     * Draws a sprite with the theme's drop shadow offset underneath it.
     */
    public static void drawShadowed(ImDrawList drawList, ImGuiSprite sprite, float x, float y, float width, float height) {
        Theme theme = Theme.get();
        int offset = theme.uiShadowOffset;
        int shadowAlpha = theme.uiShadow >>> 24 & 0xFF;
        if (offset != 0 && shadowAlpha > 0) {
            float unit = ImGuiScaling.guiPixel();
            sprite.withColor(theme.uiShadow & 0xFFFFFF)
                    .withAlpha(shadowAlpha / 255.0F)
                    .draw(drawList, x + offset * unit, y + offset * unit, width, height);
        }
        sprite.draw(drawList, x, y, width, height);
    }

    /**
     * Draws the parent screen (if it supports ImGui backdrop rendering) followed by the modal dim veil.
     */
    public static void renderBackdrop(@Nullable Screen parent) {
        if (parent instanceof Backdrop backdrop) {
            backdrop.renderImGuiBackdrop();
        }
        // The veil is a window over the whole screen, submitted after the parent's windows and before the popup's own,
        // so it dims everything the parent drew: its panels and bars too, not only what is on the background list.
        float width = ImGui.getIO().getDisplaySizeX();
        float height = ImGui.getIO().getDisplaySizeY();
        ImGui.setNextWindowPos(0.0F, 0.0F);
        ImGui.setNextWindowSize(width, height);
        int frame = ImGui.getFrameCount();
        if (frame != lastVeilFrame + 1) {
            // the popup just opened: lift the veil over the parent's windows
            ImGui.setNextWindowFocus();
        }
        lastVeilFrame = frame;
        ImGui.pushStyleVar(ImGuiStyleVar.WindowPadding, 0.0F, 0.0F);
        ImGui.pushStyleVar(ImGuiStyleVar.WindowBorderSize, 0.0F);
        int flags = ImGuiWindowFlags.NoDecoration | ImGuiWindowFlags.NoInputs | ImGuiWindowFlags.NoNav
                | ImGuiWindowFlags.NoBackground | ImGuiWindowFlags.NoSavedSettings | ImGuiWindowFlags.NoMove;
        if (ImGui.begin("##npc_popup_veil", flags)) {
            ImGui.getWindowDrawList().addRectFilled(0.0F, 0.0F, width, height, colorU32(Theme.get().popupShade));
        }
        ImGui.end();
        ImGui.popStyleVar(2);
    }

    private static int lastVeilFrame = -10;

    /**
     * Submits a clickable color swatch square with black border and hover outline.
     */
    public static boolean colorSwatch(String id, float size, int rgb, Component tooltip) {
        float x = ImGui.getCursorScreenPosX();
        float y = ImGui.getCursorScreenPosY();
        boolean clicked = ImGui.invisibleButton(id, size, size);
        boolean hovered = ImGui.isItemHovered();
        if (ImGui.isItemVisible()) {
            float unit = ImGuiScaling.guiPixel();
            ImDrawList drawList = ImGui.getWindowDrawList();
            drawList.addRectFilled(x, y, x + size, y + size, colorU32(0xFF000000));
            drawList.addRectFilled(x + unit, y + unit, x + size - unit, y + size - unit, colorU32(0xFF000000 | rgb));
            if (hovered) {
                drawList.addRect(x, y, x + size, y + size, colorU32(0xFFFFFFFF), 0.0F, 0, unit);
            }
        }
        if (hovered) {
            ImGuiWidgets.tooltip(tooltip);
        }
        return clicked;
    }
}
