package net.to0pa.npc_assembler.client.impl.creative;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
//? if >=26.1 {
/*import net.minecraft.client.renderer.RenderPipelines;
*///?}
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.CreativeModeTab;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.client.impl.KeyIcons;
import net.to0pa.npc_assembler.impl.registry.NpcAssemblerContent;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.List;

// Opened and closed by the creative screen mixin each time a tab is selected.
@ApiStatus.Internal
public final class NpcCreativePage {
    private static final int GRID_SLOTS = 45;
    private static final int OFF_SCREEN = -2000;
    // The dark frame over the item grid, with the NPC Tool's slot
    public static final ResourceLocation FRAME = NpcAssembler.id("textures/gui/creative/frame.png");
    private static final int FRAME_LEFT = 8;
    private static final int FRAME_TOP = 16;
    private static final int FRAME_WIDTH = 163;
    private static final int FRAME_HEIGHT = 89;
    private static final int FRAME_TEXTURE_SCALE = 4;
    private static final int FRAME_TEXTURE_WIDTH = FRAME_WIDTH * FRAME_TEXTURE_SCALE;
    private static final int FRAME_TEXTURE_HEIGHT = FRAME_HEIGHT * FRAME_TEXTURE_SCALE;
    // The vanilla grid reaches 2 px lower than the frame. That strip is painted in the panel color.
    private static final int GRID_BOTTOM = 108;
    private static final int PANEL_COLOR = 0xFFC6C6C6;
    private static final int FRAME_RIGHT = FRAME_LEFT + FRAME_WIDTH;
    private static final int TITLE_COLOR = 0xFFFFFFFF;
    private static final int TEXT_COLOR = 0xFFD0D0D0;

    private static final int ITEM_X = 17;
    private static final int ITEM_Y = 28;
    private static final int TEXT_X = 36;
    private static final int TEXT_WIDTH = FRAME_RIGHT - 3 - TEXT_X;
    private static final int TITLE_Y = 27;
    private static final float TEXT_SCALE = 0.75F;
    private static final int HINT_LINE_HEIGHT = 12;
    private static final int HELP_X = 15;
    private static final int HELP_Y = 77;
    private static final int BUTTON_X = 15;
    private static final int BUTTON_Y = 84;
    private static final int BUTTON_WIDTH = 149;
    private static final int BUTTON_HEIGHT = 16;

    private final List<Slot> gridSlots;
    private final Button documentationButton;

    private NpcCreativePage(List<Slot> gridSlots, Button documentationButton) {
        this.gridSlots = gridSlots;
        this.documentationButton = documentationButton;
    }

    public static boolean isPageTab(CreativeModeTab tab) {
        return tab == NpcAssemblerContent.TAB.get();
    }

    // Moves the grid's slots: the first one (holding the NPC Tool) next to the title, the others off the screen,
    // so they can't be seen. The slots keep their menu indices, because the creative screen needs it.
    public static NpcCreativePage open(AbstractContainerMenu menu, Container grid, int left, int top) {
        List<Slot> original = new ArrayList<>(menu.slots.subList(0, GRID_SLOTS));
        for (int index = 0; index < GRID_SLOTS; index++) {
            Slot moved;
            if (index == 0) {
                moved = new Slot(grid, index, ITEM_X, ITEM_Y);
            } else {
                moved = new Slot(grid, index, OFF_SCREEN, OFF_SCREEN);
            }
            moved.index = index;
            menu.slots.set(index, moved);
        }
        Button button = Button.builder(Component.translatable("npc_assembler.creative.documentation"), NpcCreativePage::openDocumentation)
                .bounds(left + BUTTON_X, top + BUTTON_Y, BUTTON_WIDTH, BUTTON_HEIGHT)
                .build();
        return new NpcCreativePage(original, button);
    }

    private static void openDocumentation(Button button) {
        Util.getPlatform().openUri("https://npcassembler.macuguita.com/");
    }

    public Button documentationButton() {
        return documentationButton;
    }

    public void close(AbstractContainerMenu menu) {
        for (int index = 0; index < gridSlots.size(); index++) {
            menu.slots.set(index, gridSlots.get(index));
        }
    }

    // Hides the vanilla grid behind the frame.
    public static void renderBackground(GuiGraphics graphics, int left, int top) {
        graphics.fill(left + FRAME_LEFT, top + FRAME_TOP, left + FRAME_RIGHT, top + GRID_BOTTOM, PANEL_COLOR);
        //? if >=26.1 {
        /*graphics.blit(RenderPipelines.GUI_TEXTURED, FRAME, left + FRAME_LEFT, top + FRAME_TOP, 0, 0, FRAME_WIDTH, FRAME_HEIGHT,
                FRAME_TEXTURE_WIDTH, FRAME_TEXTURE_HEIGHT, FRAME_TEXTURE_WIDTH, FRAME_TEXTURE_HEIGHT);
        *///?} else {
        graphics.blit(FRAME, left + FRAME_LEFT, top + FRAME_TOP, FRAME_WIDTH, FRAME_HEIGHT, 0, 0,
                FRAME_TEXTURE_WIDTH, FRAME_TEXTURE_HEIGHT, FRAME_TEXTURE_WIDTH, FRAME_TEXTURE_HEIGHT);
        //?}
    }

    public static void renderText(GuiGraphics graphics, Font font, int left, int top) {
        float scale = textScale();
        int x = left + TEXT_X;
        float y = top + TITLE_Y;
        Component title = Component.translatable("npc_assembler.creative.title").withStyle(ChatFormatting.BOLD);
        y = drawLines(graphics, font, font.split(title, Math.round(TEXT_WIDTH / scale)), x, y, scale, font.lineHeight, TITLE_COLOR);
        y += 2;
        y = drawLines(graphics, font, font.split(Component.translatable("npc_assembler.creative.description"), Math.round(TEXT_WIDTH / scale)),
                x, y, scale, font.lineHeight, TEXT_COLOR);
        y += 2;
        drawLines(graphics, font, font.split(KeyIcons.translate("item.npc_assembler.npc_wand.change_mode"), Math.round(TEXT_WIDTH / scale)),
                x, y, scale, HINT_LINE_HEIGHT, TEXT_COLOR);

        drawLines(graphics, font, List.of(Component.translatable("npc_assembler.creative.need_help").getVisualOrderText()),
                left + HELP_X, top + HELP_Y, scale, font.lineHeight, TEXT_COLOR);
    }

    // 3/4 at GUI scale 4, 2/3 at 3, 1/2 at 2, full size at 1.
    private static float textScale() {
        int guiScale = Math.max(1, (int) Math.round(Minecraft.getInstance().getWindow().getGuiScale()));
        int screenPixelsPerFontPixel = Math.max(1, (int) Math.floor(guiScale * TEXT_SCALE));
        return (float) screenPixelsPerFontPixel / guiScale;
    }

    private static float drawLines(GuiGraphics graphics, Font font, List<FormattedCharSequence> lines, int x, float y,
                                   float scale, int lineHeight, int color) {
        for (FormattedCharSequence line : lines) {
            //? if >=26.1 {
            /*graphics.pose().pushMatrix();
            graphics.pose().translate(x, y);
            graphics.pose().scale(scale, scale);
            graphics.text(font, line, 0, 0, color, true);
            graphics.pose().popMatrix();
            *///?} else {
            graphics.pose().pushPose();
            graphics.pose().translate(x, y, 0);
            graphics.pose().scale(scale, scale, 1);
            graphics.drawString(font, line, 0, 0, color, true);
            graphics.pose().popPose();
            //?}
            y += lineHeight * scale;
        }
        return y;
    }
}
