package net.to0pa.npc_assembler.impl.theme;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import net.minecraft.resources.ResourceLocation;
import net.to0pa.npc_assembler.NpcAssembler;
import org.jetbrains.annotations.ApiStatus;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Colors, sizes, font and textures of the dialog box and the editor UI, from a theme file
 * (data/&lt;namespace&gt;/npc_assembler/themes/*.json, loaded by {@link Themes}). Missing values keep the
 * defaults below. The editor UI always uses the default theme; each NPC's dialog uses its own (see
 * {@link net.to0pa.npc_assembler.impl.block.NpcInfo#theme}).
 *
 * <p>File format: a flat object of field name to value. Colors are {@code "#RRGGBB"}, {@code "#AARRGGBB"} or a
 * plain number, sizes are numbers, the font and textures are resource locations. Unknown names are ignored.
 */
@ApiStatus.Internal
public final class Theme {
    /**
     * theme file values: int, or a string that is a "#RRGGBB"/"#AARRGGBB" color or a plain number.
     */
    private static final Codec<Either<Integer, String>> VALUE_CODEC = Codec.either(Codec.INT, Codec.STRING);

    /**
     * The whole theme file object: a map of field name to value. Unknown names are ignored by {@link #fromMap}.
     */
    public static final Codec<Theme> CODEC = Codec.unboundedMap(Codec.STRING, VALUE_CODEC)
            .xmap(Theme::fromMap, Theme::toMap);

    /**
     * A translation key shown in the theme picker, empty for the raw theme id.
     */
    public String name = "";
    /**
     * Where the dialog box sits: "bottom" (default) or "top".
     */
    public String dialogAnchor = "bottom";
    /**
     * Font of the dialog page text. The answers, the NPC name and the hint line have their own fonts below.
     */
    public ResourceLocation dialogFont = ResourceLocation.tryParse("minecraft:default");
    /**
     * Font of the answer options.
     */
    public ResourceLocation answerFont = ResourceLocation.tryParse("minecraft:default");
    /**
     * Font of the NPC name (inside the box or on the name tab).
     */
    public ResourceLocation nameFont = ResourceLocation.tryParse("minecraft:default");
    /**
     * Font of the hint line ("Press ... to continue").
     */
    public ResourceLocation hintFont = ResourceLocation.tryParse("minecraft:default");
    /**
     * Font of the item popup's decorations (the stack count; the durability bar is not text).
     */
    public ResourceLocation popupFont = ResourceLocation.tryParse("minecraft:default");
    /**
     * Height of one line of dialog page text, in GUI pixels at 100% text scale (the NPC's text scale multiplies it).
     */
    public int dialogLineHeight = 10;
    /**
     * Height of one answer option row, in GUI pixels at 100% text scale.
     */
    public int answerLineHeight = 12;
    public ResourceLocation dialogBox = NpcAssembler.id("textures/gui/dialog/box.png");
    /**
     * The box of a narrator's dialog (no entity, so no portrait frame), with its own text and name positions.
     */
    public ResourceLocation narratorBox = NpcAssembler.id("textures/gui/dialog/box_narrator.png");
    public int narratorContentLeft = 21;
    public int narratorNameX = 20;
    public ResourceLocation dialogNameTab = NpcAssembler.id("textures/gui/dialog/name_tab.png");
    public ResourceLocation dialogAnswerSelected = NpcAssembler.id("textures/gui/dialog/answer_selected.png");
    public ResourceLocation dialogPopupMissing = NpcAssembler.id("textures/gui/dialog/popup_missing.png");
    public ResourceLocation dialogPopupHasItems = NpcAssembler.id("textures/gui/dialog/popup_has_items.png");
    public ResourceLocation dialogPopupGift = NpcAssembler.id("textures/gui/dialog/popup_gift.png");

    public int dialogText = 0xFFFFFFFF;
    public int dialogHint = 0xFF3F3F3F;
    public int answerText = 0xFFDDDDDD;
    public int answerSelectedText = 0xFFFFFFFF;
    public int answerKey = 0xFFAAAAAA;
    /**
     * 1 draws a shadow under the dialog text (for light text on a dark box), 0 does not.
     */
    public int dialogTextShadow = 1;
    public int dialogWidth = 300;
    public int dialogBottomMargin = 40;
    /**
     * Distance from the screen's top edge when {@link #dialogAnchor} is "top".
     */
    public int dialogTopMargin = 40;
    /**
     * Where text goes inside the box texture, in GUI pixels from each edge of the box.
     */
    public int dialogContentLeft = 77;
    public int dialogContentTop = 24;
    public int dialogContentRight = 22;
    public int dialogContentBottom = 24;
    /**
     * 1: the NPC name is written inside the box at (dialogNameX, dialogNameY). 0: on the name tab texture above the box.
     */
    public int dialogNameInBox = 1;
    public int dialogNameX = 76;
    public int dialogNameY = 6;
    /**
     * 1: shows the NPC entity in the box (the left panel of the box texture). 0: no preview.
     */
    public int dialogPortrait = 1;
    /**
     * Area of the entity preview, in GUI pixels from the box's left, top and bottom edges.
     */
    public int dialogPortraitLeft = 19;
    public int dialogPortraitTop = 7;
    public int dialogPortraitWidth = 41;
    public int dialogPortraitBottom = 18;
    /**
     * Item popups above the portrait frame: left edge from the box's left, gap above the box, item slot inside the popup.
     */
    public int dialogPopupLeft = 12;
    public int dialogPopupGap = 3;
    public int dialogPopupItemX = 6;
    public int dialogPopupItemY = 6;
    /**
     * The hint line ("Press ... to continue"), measured from the bottom edge of the box.
     */
    public int dialogHintBottom = 14;

    public int editorBackground = 0xFF1E1F24;
    public int editorGrid = 0xFF26282E;
    public int editorPalette = 0xFF15161A;
    public int editorPanel = 0xF0101114;
    public int editorPanelBorder = 0xFF4A4D57;
    public int editorText = 0xFFFFFFFF;
    public int editorSubtext = 0xFFB0B4BE;
    public int editorStatusText = 0xFF291A0C;
    public int sidebarText = 0xFF3F3F3F;
    public int fieldText = 0xFFFFFFFF;
    /**
     * Text of a trade item field holding an exact item (custom name, enchantments...).
     */
    public int fieldTextCustom = 0xFFD9A6FF;
    /**
     * See-through layer drawn over the editor behind a popup (alpha first: #AARRGGBB).
     */
    public int popupShade = 0xA0000000;
    /**
     * Drop shadow color under every editor element (blocks, panels, buttons, fields...).
     */
    public int uiShadow = 0x80000000;
    public int uiShadowOffset = 2;
    public int popupText = 0xFFFFFFFF;
    /**
     * 1: the settings panel docks at the right of the screen. 0: it opens next to its block.
     */
    public int panelDocked = 1;
    public int panelMargin = 5;
    public int panelOpenMs = 320;
    public int panelCloseMs = 180;
    public int panelText = 0xFF3F3F3F;
    public int blockText = 0xFF000000;
    public int blockSubtext = 0x80000000;
    public int blockTextShadow = 0;
    public int colorBase = 0xFFB0703C;
    public int colorDialog = 0xFF3C78D8;
    public int colorAnswer = 0xFF2E5FAE;
    public int colorCommand = 0xFF8E44AD;
    public int colorGoto = 0xFF16A085;
    public int colorEnd = 0xFFC0392B;
    public int colorWarning = 0xFFB35C00;

    public Theme() {}

    /**
     * The default theme, used by the editor UI and as the fallback when an NPC's theme is missing.
     */
    public static Theme get() {
        return Themes.get(Themes.DEFAULT);
    }

    private static Theme fromMap(Map<String, Either<Integer, String>> values) {
        Theme theme = new Theme();
        for (Map.Entry<String, Either<Integer, String>> entry : values.entrySet()) {
            String name = entry.getKey();
            Either<Integer, String> value = entry.getValue();
            switch (name) {
                case "name" -> text(value).ifPresent(v -> theme.name = v);
                case "dialogAnchor" -> text(value).ifPresent(v -> theme.dialogAnchor = v);
                case "dialogFont" -> id(value).ifPresent(v -> theme.dialogFont = v);
                case "answerFont" -> id(value).ifPresent(v -> theme.answerFont = v);
                case "nameFont" -> id(value).ifPresent(v -> theme.nameFont = v);
                case "hintFont" -> id(value).ifPresent(v -> theme.hintFont = v);
                case "popupFont" -> id(value).ifPresent(v -> theme.popupFont = v);
                case "dialogLineHeight" -> theme.dialogLineHeight = color(value);
                case "answerLineHeight" -> theme.answerLineHeight = color(value);
                case "dialogBox" -> id(value).ifPresent(v -> theme.dialogBox = v);
                case "narratorBox" -> id(value).ifPresent(v -> theme.narratorBox = v);
                case "narratorContentLeft" -> theme.narratorContentLeft = color(value);
                case "narratorNameX" -> theme.narratorNameX = color(value);
                case "dialogNameTab" -> id(value).ifPresent(v -> theme.dialogNameTab = v);
                case "dialogAnswerSelected" -> id(value).ifPresent(v -> theme.dialogAnswerSelected = v);
                case "dialogPopupMissing" -> id(value).ifPresent(v -> theme.dialogPopupMissing = v);
                case "dialogPopupHasItems" -> id(value).ifPresent(v -> theme.dialogPopupHasItems = v);
                case "dialogPopupGift" -> id(value).ifPresent(v -> theme.dialogPopupGift = v);
                case "dialogText" -> theme.dialogText = color(value);
                case "dialogHint" -> theme.dialogHint = color(value);
                case "answerText" -> theme.answerText = color(value);
                case "answerSelectedText" -> theme.answerSelectedText = color(value);
                case "answerKey" -> theme.answerKey = color(value);
                case "dialogTextShadow" -> theme.dialogTextShadow = color(value);
                case "dialogWidth" -> theme.dialogWidth = color(value);
                case "dialogBottomMargin" -> theme.dialogBottomMargin = color(value);
                case "dialogTopMargin" -> theme.dialogTopMargin = color(value);
                case "dialogContentLeft" -> theme.dialogContentLeft = color(value);
                case "dialogContentTop" -> theme.dialogContentTop = color(value);
                case "dialogContentRight" -> theme.dialogContentRight = color(value);
                case "dialogContentBottom" -> theme.dialogContentBottom = color(value);
                case "dialogNameInBox" -> theme.dialogNameInBox = color(value);
                case "dialogNameX" -> theme.dialogNameX = color(value);
                case "dialogNameY" -> theme.dialogNameY = color(value);
                case "dialogPortrait" -> theme.dialogPortrait = color(value);
                case "dialogPortraitLeft" -> theme.dialogPortraitLeft = color(value);
                case "dialogPortraitTop" -> theme.dialogPortraitTop = color(value);
                case "dialogPortraitWidth" -> theme.dialogPortraitWidth = color(value);
                case "dialogPortraitBottom" -> theme.dialogPortraitBottom = color(value);
                case "dialogPopupLeft" -> theme.dialogPopupLeft = color(value);
                case "dialogPopupGap" -> theme.dialogPopupGap = color(value);
                case "dialogPopupItemX" -> theme.dialogPopupItemX = color(value);
                case "dialogPopupItemY" -> theme.dialogPopupItemY = color(value);
                case "dialogHintBottom" -> theme.dialogHintBottom = color(value);
                case "editorBackground" -> theme.editorBackground = color(value);
                case "editorGrid" -> theme.editorGrid = color(value);
                case "editorPalette" -> theme.editorPalette = color(value);
                case "editorPanel" -> theme.editorPanel = color(value);
                case "editorPanelBorder" -> theme.editorPanelBorder = color(value);
                case "editorText" -> theme.editorText = color(value);
                case "editorSubtext" -> theme.editorSubtext = color(value);
                case "editorStatusText" -> theme.editorStatusText = color(value);
                case "sidebarText" -> theme.sidebarText = color(value);
                case "fieldText" -> theme.fieldText = color(value);
                case "fieldTextCustom" -> theme.fieldTextCustom = color(value);
                case "popupShade" -> theme.popupShade = color(value);
                case "uiShadow" -> theme.uiShadow = color(value);
                case "uiShadowOffset" -> theme.uiShadowOffset = color(value);
                case "popupText" -> theme.popupText = color(value);
                case "panelDocked" -> theme.panelDocked = color(value);
                case "panelMargin" -> theme.panelMargin = color(value);
                case "panelOpenMs" -> theme.panelOpenMs = color(value);
                case "panelCloseMs" -> theme.panelCloseMs = color(value);
                case "panelText" -> theme.panelText = color(value);
                case "blockText" -> theme.blockText = color(value);
                case "blockSubtext" -> theme.blockSubtext = color(value);
                case "blockTextShadow" -> theme.blockTextShadow = color(value);
                case "colorBase" -> theme.colorBase = color(value);
                case "colorDialog" -> theme.colorDialog = color(value);
                case "colorAnswer" -> theme.colorAnswer = color(value);
                case "colorCommand" -> theme.colorCommand = color(value);
                case "colorGoto" -> theme.colorGoto = color(value);
                case "colorEnd" -> theme.colorEnd = color(value);
                case "colorWarning" -> theme.colorWarning = color(value);
                default -> {}
            }
        }
        return theme;
    }

    private Map<String, Either<Integer, String>> toMap() {
        Map<String, Either<Integer, String>> map = new HashMap<>();
        map.put("name", Either.right(name));
        map.put("dialogAnchor", Either.right(dialogAnchor));
        map.put("dialogFont", Either.right(dialogFont.toString()));
        map.put("answerFont", Either.right(answerFont.toString()));
        map.put("nameFont", Either.right(nameFont.toString()));
        map.put("hintFont", Either.right(hintFont.toString()));
        map.put("popupFont", Either.right(popupFont.toString()));
        map.put("dialogLineHeight", Either.left(dialogLineHeight));
        map.put("answerLineHeight", Either.left(answerLineHeight));
        map.put("dialogBox", Either.right(dialogBox.toString()));
        map.put("narratorBox", Either.right(narratorBox.toString()));
        map.put("narratorContentLeft", Either.left(narratorContentLeft));
        map.put("narratorNameX", Either.left(narratorNameX));
        map.put("dialogNameTab", Either.right(dialogNameTab.toString()));
        map.put("dialogAnswerSelected", Either.right(dialogAnswerSelected.toString()));
        map.put("dialogPopupMissing", Either.right(dialogPopupMissing.toString()));
        map.put("dialogPopupHasItems", Either.right(dialogPopupHasItems.toString()));
        map.put("dialogPopupGift", Either.right(dialogPopupGift.toString()));
        map.put("dialogText", Either.left(dialogText));
        map.put("dialogHint", Either.left(dialogHint));
        map.put("answerText", Either.left(answerText));
        map.put("answerSelectedText", Either.left(answerSelectedText));
        map.put("answerKey", Either.left(answerKey));
        map.put("dialogTextShadow", Either.left(dialogTextShadow));
        map.put("dialogWidth", Either.left(dialogWidth));
        map.put("dialogBottomMargin", Either.left(dialogBottomMargin));
        map.put("dialogTopMargin", Either.left(dialogTopMargin));
        map.put("dialogContentLeft", Either.left(dialogContentLeft));
        map.put("dialogContentTop", Either.left(dialogContentTop));
        map.put("dialogContentRight", Either.left(dialogContentRight));
        map.put("dialogContentBottom", Either.left(dialogContentBottom));
        map.put("dialogNameInBox", Either.left(dialogNameInBox));
        map.put("dialogNameX", Either.left(dialogNameX));
        map.put("dialogNameY", Either.left(dialogNameY));
        map.put("dialogPortrait", Either.left(dialogPortrait));
        map.put("dialogPortraitLeft", Either.left(dialogPortraitLeft));
        map.put("dialogPortraitTop", Either.left(dialogPortraitTop));
        map.put("dialogPortraitWidth", Either.left(dialogPortraitWidth));
        map.put("dialogPortraitBottom", Either.left(dialogPortraitBottom));
        map.put("dialogPopupLeft", Either.left(dialogPopupLeft));
        map.put("dialogPopupGap", Either.left(dialogPopupGap));
        map.put("dialogPopupItemX", Either.left(dialogPopupItemX));
        map.put("dialogPopupItemY", Either.left(dialogPopupItemY));
        map.put("dialogHintBottom", Either.left(dialogHintBottom));
        map.put("editorBackground", Either.left(editorBackground));
        map.put("editorGrid", Either.left(editorGrid));
        map.put("editorPalette", Either.left(editorPalette));
        map.put("editorPanel", Either.left(editorPanel));
        map.put("editorPanelBorder", Either.left(editorPanelBorder));
        map.put("editorText", Either.left(editorText));
        map.put("editorSubtext", Either.left(editorSubtext));
        map.put("editorStatusText", Either.left(editorStatusText));
        map.put("sidebarText", Either.left(sidebarText));
        map.put("fieldText", Either.left(fieldText));
        map.put("fieldTextCustom", Either.left(fieldTextCustom));
        map.put("popupShade", Either.left(popupShade));
        map.put("uiShadow", Either.left(uiShadow));
        map.put("uiShadowOffset", Either.left(uiShadowOffset));
        map.put("popupText", Either.left(popupText));
        map.put("panelDocked", Either.left(panelDocked));
        map.put("panelMargin", Either.left(panelMargin));
        map.put("panelOpenMs", Either.left(panelOpenMs));
        map.put("panelCloseMs", Either.left(panelCloseMs));
        map.put("panelText", Either.left(panelText));
        map.put("blockText", Either.left(blockText));
        map.put("blockSubtext", Either.left(blockSubtext));
        map.put("blockTextShadow", Either.left(blockTextShadow));
        map.put("colorBase", Either.left(colorBase));
        map.put("colorDialog", Either.left(colorDialog));
        map.put("colorAnswer", Either.left(colorAnswer));
        map.put("colorCommand", Either.left(colorCommand));
        map.put("colorGoto", Either.left(colorGoto));
        map.put("colorEnd", Either.left(colorEnd));
        map.put("colorWarning", Either.left(colorWarning));
        return map;
    }

    private static int color(Either<Integer, String> value) {
        return value.map(i -> i, Theme::parse);
    }

    private static Optional<ResourceLocation> id(Either<Integer, String> value) {
        return value.right().map(ResourceLocation::tryParse);
    }

    private static Optional<String> text(Either<Integer, String> value) {
        return value.right();
    }

    private static int parse(String value) {
        if (value.startsWith("#")) {
            String hex = value.substring(1);
            long parsed = Long.parseLong(hex, 16);
            return (int) (hex.length() <= 6 ? (0xFF000000L | parsed) : parsed);
        }
        return Integer.parseInt(value);
    }
}
