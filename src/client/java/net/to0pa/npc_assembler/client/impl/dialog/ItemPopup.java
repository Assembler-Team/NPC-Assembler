package net.to0pa.npc_assembler.client.impl.dialog;

import com.macuguita.assembler_core.client.api.ImGuiScaling;
import com.macuguita.assembler_core.client.api.anim.Easing;
import com.macuguita.assembler_core.client.api.anim.Tween;
import com.macuguita.assembler_core.client.api.render.ImGuiItems;
import com.macuguita.assembler_core.client.api.render.ImGuiSprite;
import com.macuguita.imgui.ImDrawList;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.to0pa.npc_assembler.api.value.ItemSpec;
import net.to0pa.npc_assembler.impl.network.clientbound.ClientboundItemPopup;
import net.to0pa.npc_assembler.impl.theme.Theme;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

// The small popup above the portrait frame that shows an item (see ClientboundItemPopup).
@ApiStatus.Internal
public final class ItemPopup {
    private static final float SLIDE_SECONDS = 0.3F;
    private static final int LATCH_TICKS = 4;
    private static final int EXPIRE_TICKS = 100;
    private static final long NO_PAGE = Long.MIN_VALUE;

    private static ClientboundItemPopup.@Nullable Kind kind;
    private static ItemStack stack = ItemStack.EMPTY;
    private static final Tween SLIDE = Tween.of(0.0F, 1.0F, SLIDE_SECONDS, Easing.QUAD_OUT);
    private static int age;
    private static boolean hiding;
    private static long pageKey = NO_PAGE;

    private ItemPopup() {}

    private static ResourceLocation textureOf(Theme theme, ClientboundItemPopup.Kind kind) {
        return switch (kind) {
            case MISSING -> theme.dialogPopupMissing;
            case HAS_ITEMS -> theme.dialogPopupHasItems;
            case GIFT -> theme.dialogPopupGift;
        };
    }

    public static void show(ClientboundItemPopup.Kind kind, ItemSpec item) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        // a new popup replaces the one shown without sliding it in again
        boolean replacing = ItemPopup.kind != null && !hiding && SLIDE.isFinished();
        ItemPopup.kind = kind;
        stack = item.stackWithCount(mc.level.registryAccess());
        age = 0;
        hiding = false;
        pageKey = NO_PAGE;
        SLIDE.restart();
        if (replacing) {
            SLIDE.finish();
        }
    }

    public static void clear() {
        kind = null;
        stack = ItemStack.EMPTY;
        age = 0;
        hiding = false;
        pageKey = NO_PAGE;
        SLIDE.restart();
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
        if (!hiding && dialog.pageKey() != pageKey) {
            hiding = true;
            SLIDE.playBackward();
        }
        if (hiding && SLIDE.isFinished()) {
            clear();
        }
    }

    public static void render(ImDrawList drawList, Theme theme, float boxX, float boxY, float alpha) {
        if (kind == null) {
            return;
        }
        float eased = SLIDE.update();
        if (hiding && SLIDE.isFinished()) {
            clear();
            return;
        }
        if (eased <= 0.0F || alpha <= 0.0F) {
            return;
        }
        float unit = ImGuiScaling.guiPixel();
        ImGuiSprite sprite = ImGuiSprite.ofTexture(textureOf(theme, kind));
        float w = sprite.spriteWidth() * unit;
        float h = sprite.spriteHeight() * unit;
        float x = boxX + theme.dialogPopupLeft * unit;
        float gap = theme.dialogPopupGap * unit;
        float restY = boxY - gap - h;
        float y = restY + (h + gap) * (1.0F - eased);
        // hidden behind the frame while it slides: nothing is drawn below the top of the box
        drawList.pushClipRect(x, restY - unit, x + w, boxY, true);
        try {
            sprite.withAlpha(alpha).draw(drawList, x, y, w, h);
            if (!stack.isEmpty()) {
                float itemX = x + theme.dialogPopupItemX * unit;
                float itemY = y + theme.dialogPopupItemY * unit;
                ImGuiItems.draw(drawList, stack, itemX, itemY, 16.0F * unit, theme.popupFont);
            }
        } finally {
            drawList.popClipRect();
        }
    }
}
