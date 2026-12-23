package net.to0pa.npc_assembler.client;

import com.macuguita.assembler_core.client.api.ImGuiHudEvents;
import com.macuguita.assembler_core.client.api.theme.ImGuiFont;
import com.macuguita.imgui.ImDrawList;
import com.macuguita.imgui.ImGui;
import com.mojang.blaze3d.platform.InputConstants;
import io.netty.buffer.Unpooled;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
//? if >=26.1 {
/*import net.to0pa.npc_assembler.NpcAssembler;
*///?}
import net.to0pa.npc_assembler.client.impl.ClientPacketHandler;
import net.to0pa.npc_assembler.client.impl.KeyIcons;
import net.to0pa.npc_assembler.client.impl.ScreenOverlays;
import net.to0pa.npc_assembler.client.impl.SelectedTextures;
import net.to0pa.npc_assembler.client.impl.WandModeBar;
import net.to0pa.npc_assembler.client.impl.dialog.ClientDialog;
import net.to0pa.npc_assembler.client.impl.dialog.DialogHud;
import net.to0pa.npc_assembler.client.impl.dialog.ItemPopup;
import net.to0pa.npc_assembler.client.impl.editor.EditorCache;
import net.to0pa.npc_assembler.client.impl.editor.PositionPicker;
import net.to0pa.npc_assembler.impl.network.PacketRegistry;
import net.to0pa.npc_assembler.impl.util.KeyText;
import org.jetbrains.annotations.ApiStatus;
import org.lwjgl.glfw.GLFW;

import java.util.List;

//? if <1.21.9 {
import net.to0pa.npc_assembler.client.impl.backport.mannequin.ClientMannequins;
//?}

/**
 * Client events, called by each loader's client entry point.
 */
@ApiStatus.Internal
public final class ClientHooks {

    //? if >=26.1 {
    /*// named "key.category.npc_assembler.main" in the language file, registered by each loader's client entry point
    public static final KeyMapping.Category KEY_CATEGORY = new KeyMapping.Category(NpcAssembler.id("main"));
    *///?} else {
    public static final String KEY_CATEGORY = "key.categories.npc_assembler";
    //?}
    /**
     * Moves the selection up in menus: dialog answers, and the wand's mode bar.
     */
    public static final KeyMapping KEY_MENU_UP =
            new KeyMapping("key.npc_assembler.menu_up", InputConstants.KEY_UP, KEY_CATEGORY);
    /**
     * Moves the selection down in menus: dialog answers, and the wand's mode bar.
     */
    public static final KeyMapping KEY_MENU_DOWN =
            new KeyMapping("key.npc_assembler.menu_down", InputConstants.KEY_DOWN, KEY_CATEGORY);
    /**
     * Held with the NPC wand in hand: shows the wand's modes, and the mouse wheel or the menu keys pick one (see {@link WandModeBar}).
     */
    public static final KeyMapping KEY_WAND_MODES =
            new KeyMapping("key.npc_assembler.wand_modes", InputConstants.KEY_LALT, KEY_CATEGORY);

    /**
     * Registered by each loader's client entry point.
     */
    public static final List<KeyMapping> KEYS = List.of(KEY_MENU_UP, KEY_MENU_DOWN, KEY_WAND_MODES);

    /**
     * Called once by each loader's client entry point.
     */
    public static void init() {
        // Include Minecraft's bitmap font in Assembler Core's first font atlas build instead of rebuilding on editor open
        ImGuiFont.minecraft().preload();
        PlatformClient.INSTANCE.registerClientResourceReloadListener(EditorCache.class, EditorCache::prepare, EditorCache::apply);
        PlatformClient.INSTANCE.registerClientResourceReloadListener(SelectedTextures.class, SelectedTextures::reload);
        KeyText.setClientIconResolver(KeyIcons::icon);
        // client-side packet buffers (sendToServer size checks, split-packet reassembly). Needs Minecraft, so it lives here
        PacketRegistry.setClientBufferFactory(() -> {
            ClientLevel level = Minecraft.getInstance().level;
            return new RegistryFriendlyByteBuf(Unpooled.buffer(), level != null ? level.registryAccess() : null);
        });
        ClientPacketHandler.init();
        ImGuiHudEvents.RENDER.register(ImGuiHudEvents.BACKGROUND, ClientHooks::onRenderHudBackground);
        ImGuiHudEvents.RENDER.register(ImGuiHudEvents.DEFAULT, ClientHooks::onRenderHud);
        //? if <1.21.9 {
        ClientMannequins.init(); // renderer + client entity class for the backported mannequin
        //?}
    }

    private ClientHooks() {}

    /**
     * Start of every client tick, before Minecraft handles its own key bindings.
     */
    public static void onClientTick(Minecraft mc) {
        ItemPopup.tick();
        WandModeBar.tick(mc);
        if (PositionPicker.isActive()) {
            PositionPicker.tick(mc);
            drainMenuKeys();
            return;
        }
        ClientDialog dialog = ClientDialog.current();
        if (dialog == null) {
            // no dialog: while the wand's mode bar is shown, the menu keys pick the mode like the wheel does
            if (WandModeBar.isOpen(mc)) {
                while (KEY_MENU_UP.consumeClick()) {
                    WandModeBar.select(mc, -1);
                }
                while (KEY_MENU_DOWN.consumeClick()) {
                    WandModeBar.select(mc, 1);
                }
            } else {
                // nothing to navigate: drop the presses now instead of letting them pile up and all
                // fire at once when a dialog or the mode bar opens next, keeping the keys free otherwise
                drainMenuKeys();
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            ClientDialog.reset();
            return;
        }
        dialog.tick();
        if (mc.screen != null) {
            drainMenuKeys();
            return;
        }
        Options options = mc.options;
        while (options.keyUse.consumeClick()) {
            dialog.confirm();
        }
        // Holding right-click must not keep using items while talking.
        options.keyUse.setDown(false);
        while (KEY_MENU_UP.consumeClick()) {
            dialog.move(-1);
        }
        while (KEY_MENU_DOWN.consumeClick()) {
            dialog.move(1);
        }
        if (dialog.canExit()) {
            // the key that closes a menu (inventory key by default) leaves the dialog instead of opening it
            while (options.keyInventory.consumeClick()) {
                dialog.exit();
            }
        }
    }

    /**
     * Discards pending menu up/down presses without acting on them, so they are consumed right away
     * instead of lingering until a dialog or the wand's mode bar happens to be open.
     */
    private static void drainMenuKeys() {
        drainClicks(KEY_MENU_UP);
        drainClicks(KEY_MENU_DOWN);
    }

    @SuppressWarnings("StatementWithEmptyBody")
    private static void drainClicks(KeyMapping key) {
        while (key.consumeClick()) {
            // discard queued clicks
        }
    }

    /**
     * A raw key press, called from the keyboard handler mixin. Returns true when the key was eaten:
     * Escape leaves the dialog early when the NPC allows it, or leaves the editor's Choose position mode, instead of opening the pause menu.
     */
    public static boolean onRawKeyPress(int key, int action) {
        if (key != InputConstants.KEY_ESCAPE || action != GLFW.GLFW_PRESS) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (PositionPicker.isActive() && mc.screen == null) {
            PositionPicker.cancel(); // Escape leaves the editor's Choose position mode
            return true;
        }
        ClientDialog dialog = ClientDialog.current();
        if (dialog == null || mc.screen != null || !dialog.canExit()) {
            return false;
        }
        dialog.exit();
        return true;
    }

    /**
     * Every frame after the mouse turned the player, so it can override the look: turns the camera to the NPC's head when the dialog locks it.
     */
    public static void lockCamera() {
        ClientDialog dialog = ClientDialog.current();
        Minecraft mc = Minecraft.getInstance();
        if (dialog == null || !dialog.info().lockCamera || mc.player == null || mc.level == null
                || dialog.entityId() < 0 || mc.screen != null) {
            return;
        }
        Entity npc = mc.level.getEntity(dialog.entityId());
        if (npc == null) {
            return;
        }
        Player player = mc.player;
        // positions between the last two ticks, as drawn this frame, so the camera follows smoothly when the NPC or player moves
        //? if >=1.21 {
        //~ if >=26.1 'getTimer' -> 'getDeltaTracker'
        float partialTick = mc.getTimer().getGameTimeDeltaPartialTick(true);
        //?} else {
        /*float partialTick = mc.getFrameTime();
         *///?}
        Vec3 from = player.getEyePosition(partialTick);
        // aim a bit under the eyes so the whole head is in view
        Vec3 to = npc.getEyePosition(partialTick).subtract(0, npc.getBbHeight() * 0.15, 0);
        double dx = to.x - from.x;
        double dy = to.y - from.y;
        double dz = to.z - from.z;
        float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
        float pitch = (float) -(Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * Mth.RAD_TO_DEG);
        // ease in over a few frames, then stay locked
        float blend = dialog.age() < 10 ? 0.25F : 1.0F;
        float newYaw = player.getYRot() + Mth.wrapDegrees(yaw - player.getYRot()) * blend;
        float newPitch = player.getXRot() + (pitch - player.getXRot()) * blend;
        player.setYRot(newYaw);
        player.setXRot(newPitch);
        player.yRotO = newYaw;
        player.xRotO = newPitch;
        player.setYHeadRot(newYaw);
        player.yHeadRotO = newYaw;
    }

    private static void onRenderHudBackground(float partialTick) {
        ImDrawList drawList = ImGui.getBackgroundDrawList();
        if (PositionPicker.isActive()) {
            PositionPicker.renderOverlay(drawList);
            return;
        }
        if (ClientDialog.isTesting()) {
            ScreenOverlays.render(drawList, ScreenOverlays.TEST);
        }
    }

    private static void onRenderHud(float partialTick) {
        if (PositionPicker.isActive()) {
            return;
        }
        ImDrawList drawList = ImGui.getBackgroundDrawList();
        ClientDialog dialog = ClientDialog.current();
        if (dialog != null) {
            DialogHud.render(drawList, dialog, partialTick);
        } else {
            WandModeBar.render(drawList);
        }
    }

    /**
     * Returns true to cancel normal scrolling: while a dialog is open, or while picking an NPC wand mode.
     */
    public static boolean onScroll(double delta) {
        if (PositionPicker.isActive() && Minecraft.getInstance().screen == null) {
            return true; // keep the hotbar and wand mode unchanged while picking
        }

        ClientDialog dialog = ClientDialog.current();
        if (dialog == null) {
            return WandModeBar.onScroll(delta);
        }
        if (Minecraft.getInstance().screen != null || delta == 0) {
            return false;
        }
        dialog.move(delta > 0 ? -1 : 1);
        return true;
    }
}
