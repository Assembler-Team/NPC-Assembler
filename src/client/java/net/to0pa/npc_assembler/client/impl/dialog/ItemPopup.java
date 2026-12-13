package net.to0pa.npc_assembler.client.impl.dialog;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.to0pa.npc_assembler.client.impl.Slice;
import net.to0pa.npc_assembler.api.value.ItemSpec;
import net.to0pa.npc_assembler.impl.network.clientbound.ClientboundItemPopup;
import net.to0pa.npc_assembler.impl.theme.Theme;
import org.jetbrains.annotations.ApiStatus;

// The small popup above the portrait frame that shows an item (see ClientboundItemPopup).
@ApiStatus.Internal
public final class ItemPopup {
    private static ResourceLocation textureOf(Theme theme, ClientboundItemPopup.Kind kind) {
        return switch (kind) {
            case MISSING -> theme.dialogPopupMissing;
            case HAS_ITEMS -> theme.dialogPopupHasItems;
            case GIFT -> theme.dialogPopupGift;
        };
    }

    private static final int SLIDE_TICKS = 6;
    private static final int LATCH_TICKS = 4;
    private static final int EXPIRE_TICKS = 100;
    private static final long NO_PAGE = Long.MIN_VALUE;

    private static ClientboundItemPopup.Kind kind;
    private static ItemStack stack = ItemStack.EMPTY;
    private static int age;
    private static int hideStart = -1;
    private static long pageKey = NO_PAGE;

    private ItemPopup() {}

    public static void show(ClientboundItemPopup.Kind kind, ItemSpec item) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        // a new popup replaces the one shown without sliding it in again
        boolean replacing = ItemPopup.kind != null && hideStart < 0 && age >= SLIDE_TICKS;
        ItemPopup.kind = kind;
        stack = item.stackWithCount(mc.level.registryAccess());
        age = replacing ? SLIDE_TICKS : 0;
        hideStart = -1;
        pageKey = NO_PAGE;
    }

    public static void clear() {
        kind = null;
        stack = ItemStack.EMPTY;
        age = 0;
        hideStart = -1;
        pageKey = NO_PAGE;
    }

    public static void tick() {
        if (kind == null) {
            return;
        }
        age++;
        ClientDialog dialog = ClientDialog.current();
        boolean visible = dialog != null && !dialog.isHidden();
        if (pageKey == NO_PAGE) {
            if (visible && age >= LATCH_TICKS) {
                pageKey = dialog.pageKey();
            } else if (age > EXPIRE_TICKS) {
                clear();
            }
            return;
        }
        if (!visible) {
            clear();
            return;
        }
        if (hideStart < 0 && dialog.pageKey() != pageKey) {
            hideStart = age;
        }
        if (hideStart >= 0 && age - hideStart >= SLIDE_TICKS) {
            clear();
        }
    }

    public static void render(GuiGraphics graphics, Theme theme, int boxX, int boxY, float partialTick, float alpha) {
        if (kind == null) {
            return;
        }
        ResourceLocation textureId = textureOf(theme, kind);
        Slice texture = Slice.of(textureId);
        int w = texture.width;
        int h = texture.height;
        float time = age + partialTick;
        float shown = hideStart >= 0 ? 1.0F - (time - hideStart) / SLIDE_TICKS : time / SLIDE_TICKS;
        shown = Mth.clamp(shown, 0.0F, 1.0F);
        // ease out when coming up, ease in when going down
        float eased = 1.0F - (1.0F - shown) * (1.0F - shown);
        if (eased <= 0.0F) {
            return;
        }
        int x = boxX + theme.dialogPopupLeft;
        int restY = boxY - theme.dialogPopupGap - h;
        int y = restY + Math.round((h + theme.dialogPopupGap) * (1.0F - eased));
        // hidden behind the frame while it slides: nothing is drawn below the top of the box
        graphics.enableScissor(x, restY - 1, x + w, boxY);
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha);
        graphics.blit(textureId, x, y, 0, 0, w, h, w, h);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        if (!stack.isEmpty()) {
            int itemX = x + theme.dialogPopupItemX;
            int itemY = y + theme.dialogPopupItemY;
            graphics.renderItem(stack, itemX, itemY);
            renderDecorations(graphics, theme, stack, itemX, itemY);
        }
        graphics.disableScissor();
    }

    // Like GuiGraphics.renderItemDecorations, but the stack count uses the theme's popup font (a styled
    // component, since Font objects exist only per font manager id and can't be swapped per call).
    private static void renderDecorations(GuiGraphics graphics, Theme theme, ItemStack stack, int x, int y) {
        if (stack.isBarVisible()) {
            graphics.fill(x + 2, y + 13, x + 15, y + 15, 0xFF000000);
            graphics.fill(x + 2, y + 13, x + 2 + stack.getBarWidth(), y + 15, 0xFF000000 | stack.getBarColor());
        }
        int count = stack.getCount();
        if (count != 1) {
            Component text = Component.literal(String.valueOf(count)).withStyle(style -> style.withFont(theme.popupFont));
            graphics.drawString(Minecraft.getInstance().font, text, x + 17 - Minecraft.getInstance().font.width(text), y + 9, 0xFFFFFF, true);
        }
    }
}
