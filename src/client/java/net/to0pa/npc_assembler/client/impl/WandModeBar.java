package net.to0pa.npc_assembler.client.impl;

import com.macuguita.assembler_core.client.api.ImGuiScaling;
import com.macuguita.assembler_core.client.api.anim.AnimatedFloat;
import com.macuguita.assembler_core.client.api.render.ImGuiItems;
import com.macuguita.assembler_core.client.api.render.ImGuiSprite;
import com.macuguita.assembler_core.client.api.render.ImGuiText;
import com.macuguita.imgui.ImDrawList;
import com.macuguita.imgui.ImGui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.to0pa.npc_assembler.client.ClientHooks;
import net.to0pa.npc_assembler.client.impl.editor.NpcImGui;
import net.to0pa.npc_assembler.impl.item.NpcWandItem;
import net.to0pa.npc_assembler.impl.item.WandMode;
import net.to0pa.npc_assembler.impl.network.serverbound.ServerboundSetWandMode;
import net.to0pa.npc_assembler.impl.registry.NpcAssemblerContent;
import org.jetbrains.annotations.ApiStatus;

import java.util.Optional;

// The wand's mode bar above the hotbar while the modes key is held. Wheel or menu up/down picks the mode.
@ApiStatus.Internal
public final class WandModeBar {
    private static final float SLOT_SIZE = 20.0F;
    private static final float PADDING = 5.0F;
    private static final int SELECTION_RGB = 0x767676;
    private static final float HOTBAR_GAP = 3.0F;
    private static final float HOTBAR_HEIGHT = 22.0F;
    private static final float HINT_HEIGHT = 13.0F;

    private static final AnimatedFloat SHOWN = AnimatedFloat.of(0.0F, 18.0F);
    private static final AnimatedFloat SELECTION = AnimatedFloat.of(0.0F, 22.0F).withSnap(0.01F);
    private static final AnimatedFloat HINT_SHOWN = AnimatedFloat.of(0.0F, 6.0F);

    private WandModeBar() {}

    private static Optional<ItemStack> heldWand(Minecraft mc) {
        if (mc.player == null) {
            return Optional.empty();
        }
        ItemStack held = mc.player.getMainHandItem();
        return held.getItem() instanceof NpcWandItem ? Optional.of(held) : Optional.empty();
    }

    public static boolean isOpen(Minecraft mc) {
        return mc.screen == null && ClientHooks.KEY_WAND_MODES.isDown() && heldWand(mc).isPresent();
    }

    public static void tick(Minecraft mc) {
        Optional<ItemStack> wand = heldWand(mc);
        boolean open = isOpen(mc);
        SHOWN.setTarget(open ? 1.0F : 0.0F);
        boolean hintWanted = mc.screen == null && wand.isPresent() && SHOWN.value() <= 0.01F && !open;
        if (hintWanted) {
            HINT_SHOWN.setTarget(1.0F);
        } else {
            HINT_SHOWN.jumpTo(0.0F);
        }
        if (wand.isEmpty()) {
            return;
        }
        float target = NpcWandItem.mode(wand.get()).ordinal();
        if (SHOWN.value() <= 0.05F) {
            SELECTION.jumpTo(target);
        } else {
            SELECTION.setTarget(target);
        }
    }

    public static boolean onScroll(double delta) {
        Minecraft mc = Minecraft.getInstance();
        if (delta == 0 || !isOpen(mc)) {
            return false;
        }
        select(mc, delta > 0 ? -1 : 1);
        return true;
    }

    public static void select(Minecraft mc, int steps) {
        ItemStack wand = heldWand(mc).orElseThrow();
        WandMode next = NpcWandItem.mode(wand).cycle(steps);
        NpcWandItem.setMode(wand, next);
        ClientPacketDistributor.sendToServer(new ServerboundSetWandMode(next));
        mc.getSoundManager().play(SimpleSoundInstance.forUI(NpcAssemblerContent.SOUND_SELECT.get(), 1.2F, 0.5F));
    }

    public static void render(ImDrawList drawList) {
        Minecraft mc = Minecraft.getInstance();
        Optional<ItemStack> wand = heldWand(mc);
        if (wand.isEmpty()) {
            SHOWN.jumpTo(0.0F);
            HINT_SHOWN.jumpTo(0.0F);
            return;
        }
        float alpha = SHOWN.update();
        float hintAlpha = HINT_SHOWN.update();
        float slide = SELECTION.update();

        float unit = ImGuiScaling.guiPixel();
        float screenW = ImGui.getIO().getDisplaySizeX() / unit;
        float screenH = ImGui.getIO().getDisplaySizeY() / unit;
        float hotbarTop = screenH - HOTBAR_HEIGHT;

        if (hintAlpha > 0.01F && !isOpen(mc)) {
            Component hint = KeyIcons.translate("item.npc_assembler.npc_wand.change_mode");
            ImGuiText text = ImGuiText.of(hint).withShadow().withAlpha(hintAlpha);
            text.draw(drawList, (screenW * unit - text.width()) / 2.0F, (hotbarTop - HINT_HEIGHT) * unit);
        }
        if (alpha <= 0.01F) {
            return;
        }

        WandMode[] modes = WandMode.values();
        WandMode current = NpcWandItem.mode(wand.get());
        float width = modes.length * SLOT_SIZE + PADDING * 2.0F;
        float height = SLOT_SIZE + PADDING * 2.0F;
        float left = (screenW - width) / 2.0F;
        float top = hotbarTop - HOTBAR_GAP - height + (1.0F - alpha) * 6.0F;

        ImGuiSprite.of(NpcImGui.SPRITE_PANEL)
                .withAlpha(alpha)
                .draw(drawList, left * unit, top * unit, width * unit, height * unit);

        float selectedLeft = left + PADDING + slide * SLOT_SIZE;
        drawList.addRectFilled(selectedLeft * unit, (top + PADDING) * unit,
                (selectedLeft + SLOT_SIZE) * unit, (top + PADDING + SLOT_SIZE) * unit,
                selectionColor(alpha));

        if (alpha > 0.4F) {
            float itemInset = (SLOT_SIZE - 16.0F) / 2.0F;
            for (WandMode mode : modes) {
                float slotLeft = left + PADDING + mode.ordinal() * SLOT_SIZE;
                ImGuiItems.draw(drawList, NpcWandItem.withMode(wand.get(), mode),
                        (slotLeft + itemInset) * unit, (top + PADDING + itemInset) * unit, 16.0F * unit);
            }
            ImGuiText name = ImGuiText.of(Component.translatable(current.translationKey()))
                    .withShadow()
                    .withAlpha(alpha);
            name.draw(drawList, (screenW * unit - name.width()) / 2.0F,
                    (top - mc.font.lineHeight - 1.0F) * unit);
        }
    }

    private static int selectionColor(float alpha) {
        return Math.round(Math.max(0.0F, Math.min(1.0F, alpha)) * 255.0F) << 24
                | (SELECTION_RGB & 0xFF) << 16 | (SELECTION_RGB & 0xFF00) | (SELECTION_RGB >> 16 & 0xFF);
    }
}
