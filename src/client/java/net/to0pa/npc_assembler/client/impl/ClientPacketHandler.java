package net.to0pa.npc_assembler.client.impl;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.to0pa.npc_assembler.impl.network.clientbound.ClientboundProgramError;
import net.to0pa.npc_assembler.impl.network.clientbound.ClientboundSaveResult;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.Entity;
import net.to0pa.npc_assembler.client.PlatformClient;
import net.to0pa.npc_assembler.client.impl.dialog.ClientDialog;
import net.to0pa.npc_assembler.client.impl.dialog.ItemPopup;
import net.to0pa.npc_assembler.client.impl.editor.BundleBlocks;
import net.to0pa.npc_assembler.client.impl.editor.EditorScreen;
import net.to0pa.npc_assembler.client.impl.editor.NarratorListScreen;
import net.to0pa.npc_assembler.impl.block.Unknown;
import net.to0pa.npc_assembler.impl.network.LargePayloads;
import net.to0pa.npc_assembler.impl.network.NpcPacket;
import net.to0pa.npc_assembler.impl.network.PacketRegistry;
import net.to0pa.npc_assembler.impl.network.clientbound.*;
import net.to0pa.npc_assembler.impl.npc.NpcBehavior;
import net.to0pa.npc_assembler.impl.server.SoundPacks;
import net.to0pa.npc_assembler.impl.theme.Themes;
import org.jetbrains.annotations.ApiStatus;

import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import java.util.Optional;

@ApiStatus.Internal
public final class ClientPacketHandler {
    private ClientPacketHandler() {}

    // Registers all clientbound handlers, called once from ClientHooks.init. Handler classes are named here
    // (client-only), never in common classes, so a dedicated server never links them.
    public static void init() {
        register(ClientboundOpenEditor.TYPE, ClientPacketHandler::openEditor);
        register(ClientboundShowDialog.TYPE, ClientPacketHandler::showDialog);
        register(ClientboundCloseDialog.TYPE, ClientPacketHandler::closeDialog);
        register(ClientboundSpawnParticles.TYPE, packet -> ClientParticles.spawn(packet.particle(), packet.x(), packet.y(), packet.z(),
                packet.amount(), packet.radius(), packet.speed(), packet.gravity(), packet.customGravity()));
        register(ClientboundItemPopup.TYPE, packet -> ItemPopup.show(packet.kind(), packet.item()));
        register(ClientboundLargePart.TYPE, LargePayloads::onClientboundPart);
        register(ClientboundNpcLook.TYPE, ClientPacketHandler::npcLook);
        register(ClientboundProgramError.TYPE, ClientPacketHandler::programError);
        register(ClientboundSaveResult.TYPE, ClientPacketHandler::saveResult);
        register(ClientboundNarratorList.TYPE, ClientPacketHandler::narratorList);
        register(ClientboundSyncSoundPacks.TYPE, packet -> SoundPacks.reload(packet.soundPacks()));
        register(ClientboundSyncThemes.TYPE, packet -> Themes.reload(packet.themes()));
        register(ClientboundSyncBundle.TYPE, packet -> BundleBlocks.reload(packet.entries()));
    }

    private static <T extends NpcPacket> void register(CustomPacketPayload.Type<T> type, Consumer<T> handler) {
        PacketRegistry.setClientboundHandler(type, handler);
        PlatformClient.INSTANCE.registerClientboundHandler(type, handler);
    }

    public static void openEditor(ClientboundOpenEditor packet) {
        NpcProgram program = packet.npc().program();
        EditorScreen screen = new EditorScreen(packet.entityId(), packet.narrator(), program);
        screen.setTemplates(packet.templates());
        if (!packet.npc().hasBlocks()) {
            screen.warnNotBlocks();
        }
        Minecraft.getInstance().setScreen(screen);
        // unknown blocks the server knows but this client doesn't would fail to decode loudly, so warn on the action bar instead
        Set<String> missingOnClient = new TreeSet<>();
        program.forEachBlock(block -> {
            if (block instanceof Unknown unknown && !packet.unknownOnServer().contains(unknown.type())) {
                missingOnClient.add(unknown.type());
            }
        });
        if (!missingOnClient.isEmpty() && Minecraft.getInstance().player != null) {
            Component warning = Component.translatable("npc_assembler.message.unknown_blocks", String.join(", ", missingOnClient));
            Minecraft.getInstance().player.displayClientMessage(warning, true);
        }
    }

    // the Narrators screen: refreshed when open, else opened
    public static void narratorList(ClientboundNarratorList packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof NarratorListScreen open) {
            open.update(packet.ids(), packet.problem());
        } else {
            mc.setScreen(new NarratorListScreen(packet.ids(), packet.problem()));
        }
    }

    public static void programError(ClientboundProgramError packet) {
        openEditor().ifPresent(editor -> editor.showError(packet));
    }

    public static void saveResult(ClientboundSaveResult packet) {
        openEditor().ifPresent(editor -> editor.showSaveResult(packet));
    }

    // the editor is open, or waits behind the chat its Test button started
    private static Optional<EditorScreen> openEditor() {
        Screen screen = Minecraft.getInstance().screen;
        if (screen == null) {
            screen = ClientDialog.screenBehind().orElse(null);
        }
        return screen instanceof EditorScreen editor ? Optional.of(editor) : Optional.empty();
    }

    public static void npcLook(ClientboundNpcLook packet) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        Entity entity = level.getEntity(packet.entityId());
        if (entity != null) {
            NpcBehavior.setClientLookMode(entity, packet.lookMode());
        }
    }

    public static void showDialog(ClientboundShowDialog packet) {
        ClientDialog.show(packet.sequence(), packet.entityId(), packet.info(), packet.pages(), packet.answers(), packet.more());
    }

    public static void closeDialog(ClientboundCloseDialog packet) {
        if (packet.cinematic()) {
            ClientDialog.hide();
        } else if (packet.paused()) {
            ClientDialog.pause();
        } else {
            ClientDialog.close();
        }
    }
}
