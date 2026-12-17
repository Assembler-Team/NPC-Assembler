package net.to0pa.npc_assembler.client.impl.editor;

import com.macuguita.mod_assembler.client.api.ImGuiScaling;
import com.macuguita.mod_assembler.client.api.render.ImGuiSprite;
import com.macuguita.mod_assembler.client.api.theme.ImGuiFont;
import com.macuguita.mod_assembler.client.api.theme.ImGuiTheme;
import com.macuguita.mod_assembler.client.api.widget.ImGuiPanel;
import com.macuguita.mod_assembler.client.api.widget.ImGuiWidgets;
import imgui.ImDrawList;
import imgui.ImGui;
import imgui.flag.ImGuiStyleVar;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.impl.theme.Theme;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Shared ImGui theme, color conversion, shadow and modal-backdrop helpers for NPC Assembler screens.
 */
@ApiStatus.Internal
public final class NpcImGui {
    public static final ImGuiTheme THEME = ImGuiTheme.assembler().withFont(ImGuiFont.minecraft());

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
     * Implemented by ImGui screens that can render behind a modal child screen in the same ImGui frame.
     */
    public interface Backdrop {
        void renderImGuiBackdrop();
    }

    private NpcImGui() {}

    private static ResourceLocation tex(String name) {
        return NpcAssembler.id("textures/gui/editor/ui/" + name + ".png");
    }

    private static ResourceLocation modAssembler(String name) {
        return Objects.requireNonNull(ResourceLocation.tryParse("mod_assembler:" + name), name);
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
     * Draws a sprite with the theme's drop shadow offset underneath it.
     */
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
        ImDrawList drawList = ImGui.getBackgroundDrawList();
        drawList.addRectFilled(0.0F, 0.0F, ImGui.getIO().getDisplaySizeX(), ImGui.getIO().getDisplaySizeY(),
                colorU32(Theme.get().popupShade));
    }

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
