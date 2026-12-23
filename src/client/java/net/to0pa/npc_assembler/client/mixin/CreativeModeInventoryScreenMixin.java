package net.to0pa.npc_assembler.client.mixin;

import dev.kikugie.fletching_table.mixin.MixinEnvironment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.CreativeModeTab;
import net.to0pa.npc_assembler.client.impl.creative.NpcCreativePage;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Shows NpcCreativePage instead of the item grid in the mod's creative tab. Nothing vanilla is cancelled.
@ApiStatus.Internal
@MixinEnvironment(type = MixinEnvironment.Env.CLIENT)
@Mixin(CreativeModeInventoryScreen.class)
public abstract class CreativeModeInventoryScreenMixin extends AbstractContainerScreen<CreativeModeInventoryScreen.ItemPickerMenu> {
    @Shadow
    private static CreativeModeTab selectedTab;
    @Shadow
    @Final
    static SimpleContainer CONTAINER;

    @Unique
    private @Nullable NpcCreativePage npc_assembler$page;

    private CreativeModeInventoryScreenMixin(CreativeModeInventoryScreen.ItemPickerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Inject(method = "selectTab", at = @At("HEAD"))
    private void npc_assembler$closePage(CreativeModeTab tab, CallbackInfo ci) {
        if (npc_assembler$page != null) {
            npc_assembler$page.close(menu);
            removeWidget(npc_assembler$page.documentationButton());
            npc_assembler$page = null;
        }
    }

    @Inject(method = "selectTab", at = @At("TAIL"))
    private void npc_assembler$openPage(CreativeModeTab tab, CallbackInfo ci) {
        if (NpcCreativePage.isPageTab(selectedTab)) {
            npc_assembler$page = NpcCreativePage.open(menu, CONTAINER, leftPos, topPos);
            addRenderableWidget(npc_assembler$page.documentationButton());
        }
    }

    //? if >=26.1 {
    /*@Inject(method = "extractBackground", at = @At("TAIL"))
    private void npc_assembler$renderPage(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
    *///?} else {
    @Inject(method = "renderBg", at = @At("TAIL"))
    private void npc_assembler$renderPage(GuiGraphics graphics, float partialTick, int mouseX, int mouseY, CallbackInfo ci) {
    //?}
        if (npc_assembler$page != null) {
            NpcCreativePage.renderBackground(graphics, leftPos, topPos);
            NpcCreativePage.renderText(graphics, font, leftPos, topPos);
        }
    }
}
