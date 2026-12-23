package net.to0pa.npc_assembler.client.impl.editor;

import com.macuguita.assembler_core.client.api.FileDialogs;
import com.macuguita.assembler_core.client.api.ImGuiScaling;
import com.macuguita.assembler_core.client.api.ImGuiScreen;
import com.macuguita.assembler_core.client.api.anim.AnimatedFloat;
import com.macuguita.assembler_core.client.api.anim.Easing;
import com.macuguita.assembler_core.client.api.anim.Tween;
import com.macuguita.assembler_core.client.api.picker.ItemPickerScreen;
import com.macuguita.assembler_core.client.api.picker.ParticlePickerScreen;
import com.macuguita.assembler_core.client.api.picker.SoundPickerScreen;
import com.macuguita.assembler_core.client.api.render.ImGuiItems;
import com.macuguita.assembler_core.client.api.render.ImGuiSprite;
import com.macuguita.assembler_core.client.api.render.ImGuiText;
import com.macuguita.assembler_core.client.api.render.ImGuiTexture;
import com.macuguita.assembler_core.client.api.render.ImGuiTextures;
import com.macuguita.assembler_core.client.api.theme.ImGuiTheme;
import com.macuguita.assembler_core.client.api.widget.ImGuiButton;
import com.macuguita.assembler_core.client.api.widget.ImGuiButtonStyle;
import com.macuguita.assembler_core.client.api.widget.ImGuiIcon;
import com.macuguita.assembler_core.client.api.widget.ImGuiPanel;
import com.macuguita.assembler_core.client.api.widget.ImGuiTextBox;
import com.macuguita.assembler_core.client.api.widget.ImGuiWidgets;
import com.macuguita.imgui.ImDrawList;
import com.macuguita.imgui.ImGui;
import com.macuguita.imgui.flag.ImGuiCond;
import com.macuguita.imgui.flag.ImGuiHoveredFlags;
import com.macuguita.imgui.flag.ImGuiStyleVar;
import com.macuguita.imgui.flag.ImGuiWindowFlags;
import com.macuguita.imgui.type.ImString;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.Platform;
import net.to0pa.npc_assembler.api.NpcAssemblerRegistries;
import net.to0pa.npc_assembler.api.block.BlockCategory;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.BlockSubcategory;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.block.ValueBlock;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.client.api.BlockEditors;
import net.to0pa.npc_assembler.client.api.EditorSidePanels;
import net.to0pa.npc_assembler.client.impl.ClientPacketDistributor;
import net.to0pa.npc_assembler.client.impl.KeyIcons;
import net.to0pa.npc_assembler.client.impl.dialog.DialogHud;
import net.to0pa.npc_assembler.impl.block.BlockPin;
import net.to0pa.npc_assembler.impl.block.BlockValue;
import net.to0pa.npc_assembler.impl.block.DataCondition;
import net.to0pa.npc_assembler.impl.block.DataValue;
import net.to0pa.npc_assembler.impl.block.EntityPositionValue;
import net.to0pa.npc_assembler.impl.block.Equipment;
import net.to0pa.npc_assembler.impl.block.GetVariable;
import net.to0pa.npc_assembler.impl.block.AppendixStart;
import net.to0pa.npc_assembler.impl.block.Goto;
import net.to0pa.npc_assembler.impl.block.GotoAppendix;
import net.to0pa.npc_assembler.impl.block.HeadBlock;
import net.to0pa.npc_assembler.impl.block.IfCondition;
import net.to0pa.npc_assembler.impl.block.InlineValue;
import net.to0pa.npc_assembler.impl.block.TriggerBlock;
import net.to0pa.npc_assembler.impl.block.Loop;
import net.to0pa.npc_assembler.impl.block.NarratorRules;
import net.to0pa.npc_assembler.impl.block.NotValue;
import net.to0pa.npc_assembler.impl.block.ScoreboardValue;
import net.to0pa.npc_assembler.impl.block.SlotValue;
import net.to0pa.npc_assembler.impl.block.TargetHolder;
import net.to0pa.npc_assembler.impl.block.Variables;
import net.to0pa.npc_assembler.impl.network.clientbound.ClientboundProgramError;
import net.to0pa.npc_assembler.impl.network.clientbound.ClientboundSaveResult;
import net.to0pa.npc_assembler.impl.network.serverbound.ServerboundNarrator;
import net.to0pa.npc_assembler.impl.network.serverbound.ServerboundRemoveNpc;
import net.to0pa.npc_assembler.impl.registry.NpcAssemblerContent;
import net.to0pa.npc_assembler.impl.server.NpcTemplates;
import net.to0pa.npc_assembler.impl.theme.Theme;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Consumer;
import java.util.stream.Stream;

//? if >=26.1 {
/*import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.input.InputQuirks;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
*///?}

@ApiStatus.Internal
public class EditorScreen extends ImGuiScreen implements NpcImGui.Backdrop {
    private static final int TOP_H = 24;
    private static final int PALETTE_STRIP_W = 11;
    private static final int PALETTE_CONTENT_W = 104;
    private static final int PALETTE_W = PALETTE_STRIP_W + PALETTE_CONTENT_W;
    private static final int CATEGORY_PANEL_W = 100;
    private static final int CATEGORY_ROW_H = 14;
    private static final int BUNDLE_SEPARATOR_H = 7;
    private static final int CATEGORY_PANEL_EDGE = 3;
    private static final int CATEGORY_FOOTER_H = 34;
    private static final int CATEGORY_FOOTER_TEXT = 0x3A3A3A;
    private static final int CATEGORY_FOOTER_LINK = 0x2A8CFF;
    private static final int CATEGORY_FOOTER_LINK_HOVER = 0x5AA8FF;
    private static final int DISCORD_BUTTON_X = 8;
    private static final String DISCORD_URL = "https://discord.gg/k3fGJwJqzu";
    private static final int PALETTE_MARGIN = 8;
    private static final int PALETTE_INNER_W = PALETTE_CONTENT_W - PALETTE_MARGIN * 2;
    private static final int PALETTE_NAME_X = 14;
    private static final int PALETTE_NAME_W = PALETTE_CONTENT_W - PALETTE_MARGIN - 5 - PALETTE_NAME_X;
    private static final int PALETTE_LIST_TOP_OFFSET = 20;
    private static final int PALETTE_CONTENT_TOP_OFFSET = 24;
    private static final int VALUE_ROW_GAP = 5;
    private static final int BLOCK_ROW_GAP = 6;
    private static final int UNDO_LIMIT = 64;
    private static final int UNSNAP_OFFSET = 6;
    private static final int MENU_BUTTON_H = 16;
    private static final int MENU_ROW_STEP = 18;
    private static final int MENU_PAD = 5;
    private static final int MENU_MARGIN = 3;
    private static final int STATUS_H = 15;
    private static final float OPEN_ANIMATION_SEC = 0.45F;
    private static final int SNAP_DISTANCE = 22;
    private static final int TRASH_TEX_W = 16;
    private static final int TRASH_TEX_H = 26;
    private static final int TRASH_LID_V = 12;
    private static final int TRASH_LID_SEAT = 7;
    private static final int TRASH_TOP_V = 2 + TRASH_LID_SEAT;
    private static final int TRASH_BOTTOM_V = 24;
    private static final float TRASH_HINGE_U = 2.0F;
    private static final float TRASH_HINGE_V = 9.5F;
    private static final float TRASH_SCALE = 1.5F;
    private static final int TRASH_MARGIN = 6;
    private static final float TRASH_LID_ANGLE = 35.0F;
    private static final float TRASH_SHRINK = 0.45F;
    private static final int PALETTE_ENTRY_H = 22;
    private static final int PALETTE_CATEGORY_H = 14;
    private static final int PALETTE_CATEGORY_MARGIN = 5;
    private static final int POPUP_GAP = 6;
    private static final float BLOCK_MENU_ANIMATION_SEC = 0.14F;
    private static final float CLEAN_SEC = 0.45F;
    private static final float CLEAN_STAGGER_SEC = 0.05F;
    private static final int DATA_PIN_PILE = 3;
    private static final int NOTICE_GAP = 4;
    private static final String FILE_EXTENSION = ".npcassembler.json";
    private static final String MODAL_ID = "##editor_modal";

    public final int entityId;
    public final String narrator;

    private String shadow;
    private @Nullable Object lastEdited;
    private NpcProgram program;
    private @Nullable Map<String, ValueType<?>> variableLocks;
    private EditorLayout layout;
    private double panX;
    private double panY;
    private final AnimatedFloat zoomAnim = AnimatedFloat.of(1.0F, 20.0F).withSnap(0.002F);
    private float zoom = 1.0F;
    private double zoomAnchorX;
    private double zoomAnchorY;
    private double zoomCanvasX;
    private double zoomCanvasY;
    private boolean textureDebug;
    private @Nullable Inspector inspector;
    private final List<Inspector> leaving = new ArrayList<>();

    private final AnimatedFloat paletteScrollAnim = AnimatedFloat.of(0.0F, 20.0F).withSnap(0.5F);
    private int paletteScroll;
    private final AnimatedFloat categoriesShownAnim = AnimatedFloat.of(0.0F, 16.0F).withSnap(0.01F);
    private boolean categoriesOpen;
    private boolean categoriesLocked;
    private int categoriesAnchorY;

    private final Deque<String> undo = new ArrayDeque<>();
    private final Deque<String> redo = new ArrayDeque<>();
    private boolean dirty;
    private boolean saving;
    private @Nullable Component status;
    private long statusTime;
    private boolean statusWarning;

    private double pressX;
    private double pressY;
    private boolean moved;
    private EditorLayout.@Nullable BlockNode pressedNode;
    private EditorLayout.@Nullable AnswerNode pressedAnswer;
    private boolean pressedHat;
    private boolean panning;
    private double panStartX;
    private double panStartY;
    private int baseStartX;
    private int baseStartY;
    private @Nullable List<Program> dragStack;
    private double dragOffX;
    private double dragOffY;
    private @Nullable String dragOrigin;
    private final AnimatedFloat trashShownAnim = AnimatedFloat.of(0.0F, 14.0F).withSnap(0.01F);
    private final AnimatedFloat trashOpenAnim = AnimatedFloat.of(0.0F, 18.0F).withSnap(0.01F);
    private final AnimatedFloat paletteOpenAnim = AnimatedFloat.of(0.0F, 18.0F).withSnap(0.01F);
    private boolean dragLeftPalette;

    private final Tween openingTween = Tween.of(0.0F, 1.0F, OPEN_ANIMATION_SEC, Easing.CUBIC_OUT);
    private boolean openingStarted;

    private int discordButtonW;
    private int bundleNoticeHeight;

    private boolean menuOpen;
    private boolean templatesOpen;
    private int fileButtonX;
    private int menuX, menuY, menuW, menuH;
    private int subX, subY, subW, subH;
    private final List<NpcTemplates.TemplateEntry> templates = new ArrayList<>();

    private record MenuEntry(Component label, boolean danger, Runnable action) {}
    private List<MenuEntry> blockMenuEntries = List.of();
    private int blockMenuX, blockMenuY, blockMenuW, blockMenuH;
    private @Nullable Program menuBlock;
    private Tween blockMenuTween = Tween.of(0.0F, 1.0F, BLOCK_MENU_ANIMATION_SEC, Easing.CUBIC_OUT);
    private EditorLayout.@Nullable BlockNode menuPressNode;
    private boolean menuPressCanvas;
    private double menuGrabX;
    private double menuGrabY;
    private boolean holdCopy;

    private record Flying(List<Program> blocks, int x, int y, Tween tween) {}
    private final List<Flying> cleaning = new ArrayList<>();

    private final List<Program> multi = new ArrayList<>();
    private @Nullable Program multiAnchor;
    private final List<Program> multiRange = new ArrayList<>();

    private @Nullable Program failed;
    private @Nullable Runnable pendingAction;

    // Modal popup state (replaces legacy Popup)
    private static final class ModalDialog {
        final Component title;
        final boolean hasInput;
        final ImString input;
        final int maxLength;
        final Component confirmLabel;
        final boolean danger;
        final Runnable onConfirm;
        final Component cancelLabel;
        boolean needsOpen = true;
        boolean focusInput = true;

        ModalDialog(Component title, boolean hasInput, String initial, int maxLength,
                    Component confirmLabel, boolean danger, Runnable onConfirm, Component cancelLabel) {
            this.title = title;
            this.hasInput = hasInput;
            this.input = new ImString(initial, Math.max(maxLength + 1, 64));
            this.maxLength = maxLength;
            this.confirmLabel = confirmLabel;
            this.danger = danger;
            this.onConfirm = onConfirm;
            this.cancelLabel = cancelLabel;
        }
    }

    private @Nullable ModalDialog modal;

    public EditorScreen(int entityId, String narrator, NpcProgram program) {
        super(Component.translatable("npc_assembler.editor.title"));
        this.entityId = entityId;
        this.narrator = narrator;
        this.program = program;
        setHatHeight();
        this.layout = EditorLayout.of(program);
        this.shadow = program.toJson();
    }

    private void setHatHeight() {
        EditorLayout.hatHeight = isNarrator() ? EditorLayout.HAT_H : EditorLayout.NPC_HAT_H;
    }

    @Override
    public ImGuiTheme theme() {
        return NpcImGui.THEME;
    }

    @Override
    public boolean drawsBackground() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false; // handled in keyPressed so unsaved changes prompt works
    }

    void defer(Runnable action) {
        this.pendingAction = action;
    }

    public void warnNotBlocks() {
        setWarning(Component.translatable("npc_assembler.editor.not_blocks"));
    }

    public void showSaveResult(ClientboundSaveResult result) {
        if (result.entityId() != entityId) {
            return;
        }
        if (result.problem().isEmpty()) {
            setStatus(Component.translatable("npc_assembler.editor.saved"));
        } else {
            dirty |= saving;
            Object detail = NarratorRules.INCOMPATIBLE_PROBLEM.equals(result.problem())
                    ? Component.translatable(result.detail())
                    : result.detail();
            setWarning(Component.translatable(result.problem(), detail));
        }
        saving = false;
    }

    public void showError(ClientboundProgramError error) {
        if (error.entityId() != entityId) {
            return;
        }
        blockAt(error.path()).ifPresent(block -> {
            failed = block;
            setWarning(Component.translatable("npc_assembler.editor.program_stopped", error.message()));
        });
    }

    private Optional<Program> blockAt(List<Integer> path) {
        List<Program> blocks = program.script;
        int first = 0;
        if (!path.isEmpty() && path.get(0) < 0) {
            // under a Trigger block: the loose stack, counted from -1
            int loose = -1 - path.get(0);
            if (loose >= program.loose.size()) {
                return Optional.empty();
            }
            blocks = program.loose.get(loose).blocks;
            first = 1;
        }
        for (int i = first; i < path.size(); i += 2) {
            if (path.get(i) < 0 || path.get(i) >= blocks.size()) {
                return Optional.empty();
            }
            Program block = blocks.get(path.get(i));
            if (i + 1 >= path.size()) {
                return Optional.of(block);
            }
            if (path.get(i + 1) >= block.branchCount()) {
                return Optional.empty();
            }
            blocks = block.branch(path.get(i + 1));
        }
        return Optional.empty();
    }

    public NpcProgram program() {
        return program;
    }

    private boolean isDebugging() {
        return textureDebug && Platform.INSTANCE.isDevelopmentEnvironment();
    }

    public boolean isNarrator() {
        return !narrator.isEmpty();
    }

    private boolean unusable(BlockKind kind) {
        return isNarrator() && !NarratorRules.compatible(kind);
    }

    private boolean unusable(BlockPin pin) {
        if (!isNarrator()) {
            return false;
        }
        if (pin.hasData()) {
            return !pin.blocks().stream().allMatch(NarratorRules::deepCompatible);
        }
        return pin.kind().map(this::unusable).orElse(false);
    }

    private boolean unusable(PaletteHit hit) {
        return hit.pin() != null ? unusable(hit.pin()) : unusable(hit.kind());
    }

    private boolean narratorBlocked() {
        if (!isNarrator()) {
            return false;
        }
        Optional<Program> incompatible = NarratorRules.firstIncompatible(program);
        incompatible.ifPresent(block -> {
            failed = block;
            setWarning(Component.translatable(NarratorRules.INCOMPATIBLE_PROBLEM,
                    Component.translatable(block.kind().translationKey())));
        });
        return incompatible.isPresent();
    }

    @Override
    public void onClose() {
        ImGuiTextBox.clearFocus();
        super.onClose();
        if (isNarrator()) {
            ClientPacketDistributor.sendToServer(new ServerboundNarrator(ServerboundNarrator.Action.LIST, ""));
        }
    }

    void openEquipmentEditor(Equipment equipment) {
        defer(() -> Minecraft.getInstance().setScreen(new EquipmentScreen(this, equipment)));
    }

    HolderLookup.Provider registries() {
        if (minecraft == null || minecraft.level == null) {
            return HolderLookup.Provider.create(Stream.empty());
        }
        return minecraft.level.registryAccess();
    }

    Entity npcEntity() {
        return minecraft == null || minecraft.level == null || entityId < 0 ? null : minecraft.level.getEntity(entityId);
    }

    // The pickers are Assembler Core's. What the last item or block pick was, for the callbacks that need more than
    // the stack: whether it came from the inventory (keep its count) and the block it stands for
    static boolean lastPickFromInventory;
    static @Nullable Block lastPickedBlock;

    void openParticlePicker(Consumer<ResourceLocation> onPick) {
        defer(() -> Minecraft.getInstance().setScreen(new ParticlePickerScreen(this, picked -> {
            onPick.accept(picked);
            rebuildInspector();
        })));
    }

    void openSoundPicker(Consumer<ResourceLocation> onPick) {
        defer(() -> Minecraft.getInstance().setScreen(new SoundPickerScreen(this, picked -> {
            onPick.accept(picked);
            rebuildInspector();
        })));
    }

    void openItemPicker(Consumer<ItemStack> onPick) {
        defer(() -> Minecraft.getInstance().setScreen(ItemPickerScreen.items(this, pick -> picked(pick, onPick))));
    }

    void openBlockPicker(Consumer<ItemStack> onPick) {
        defer(() -> Minecraft.getInstance().setScreen(ItemPickerScreen.blocks(this, pick -> picked(pick, onPick))));
    }

    private void picked(ItemPickerScreen.Pick pick, Consumer<ItemStack> onPick) {
        lastPickFromInventory = pick.fromInventory();
        lastPickedBlock = pick.block();
        onPick.accept(pick.stack());
        rebuildInspector();
    }

    private void fixAutoCoordinates() {
        List<EntityPositionValue> found = new ArrayList<>();
        program.forEachBlock(block -> collectPositions(block, found));
        for (EntityPositionValue position : found) {
            if (position.coordinate == EntityPositionValue.Coordinate.AUTO) {
                EntityPositionValue.Hole hole = EntityPositionValue.holeOf(program, position);
                if (hole != null && hole.notPosition()) {
                    position.coordinate = EntityPositionValue.Coordinate.X;
                }
            }
        }
    }

    private static void collectPositions(Program block, List<EntityPositionValue> found) {
        if (block instanceof EntityPositionValue position) {
            found.add(position);
        }
        for (ExternalSetting<?> setting : block.externalSettings()) {
            ValueBlock<?> value = block.input(setting.key());
            if (value != null) {
                collectPositions(value, found);
            }
        }
    }

    private void syncAndUnsnapVariables() {
        boolean anyMoved = false;
        for (int pass = 0; pass < 16; pass++) {
            if (variableLocks == null) {
                variableLocks = Variables.savedLocks(program);
            }
            variableLocks = Variables.sync(program, variableLocks);
            if (!unsnapMismatched()) {
                break;
            }
            anyMoved = true;
        }
        if (anyMoved) {
            layout = EditorLayout.of(program);
            if (inspector != null) {
                rebuildInspector();
            }
        }
    }

    private boolean unsnapMismatched() {
        EditorLayout fresh = EditorLayout.of(program);
        boolean movedAny = false;
        for (EditorLayout.BlockNode node : fresh.blocks) {
            EditorLayout.HoleNode hole = node.hole();
            if (hole == null || !(node.block() instanceof ValueBlock<?> value) || hole.accepts(value)
                    || hole.owner().input(hole.setting().key()) != value) {
                continue;
            }
            hole.owner().setInput(hole.setting().key(), null);
            program.loose.add(new NpcProgram.LooseStack(hole.x() + UNSNAP_OFFSET, hole.y() + hole.h() + UNSNAP_OFFSET,
                    new ArrayList<>(List.of(value))));
            movedAny = true;
        }
        return movedAny;
    }

    void markDirty() {
        syncAndUnsnapVariables();
        dirty = true;
        lastEdited = null;
        shadow = program.toJson();
    }

    void markEdited() {
        markEdited(inspector != null ? inspector.activeFieldId() : null);
    }

    void markEdited(@Nullable Object field) {
        failed = null;
        dirty = true;
        syncAndUnsnapVariables();
        String now = program.toJson();
        if (now.equals(shadow)) {
            return;
        }
        if (field == null || !field.equals(lastEdited)) {
            if (undo.isEmpty() || !undo.peek().equals(shadow)) {
                undo.push(shadow);
                while (undo.size() > UNDO_LIMIT) {
                    undo.removeLast();
                }
            }
            redo.clear();
        }
        lastEdited = field;
        shadow = now;
    }

    void pushUndo() {
        lastEdited = null;
        String snapshot = program.toJson();
        if (!undo.isEmpty() && undo.peek().equals(snapshot)) {
            return;
        }
        undo.push(snapshot);
        while (undo.size() > UNDO_LIMIT) {
            undo.removeLast();
        }
        redo.clear();
    }

    public void setTemplates(List<NpcTemplates.TemplateEntry> list) {
        templates.clear();
        templates.addAll(list);
    }

    @Override
    protected void init() {
        Component noticeComp = Component.translatable("npc_assembler.editor.palette.bundle.notice",
                Component.translatable("npc_assembler.editor.palette.bundle.notice_bold").withStyle(ChatFormatting.BOLD));
        bundleNoticeHeight = font.split(noticeComp, PALETTE_INNER_W).size() * font.lineHeight;
        discordButtonW = NpcImGui.DISCORD_SIZE + 6
                + font.width(Component.translatable("npc_assembler.editor.palette.discord").withStyle(ChatFormatting.BOLD));
        setHatHeight();
        layout = EditorLayout.of(program);
        closeBlockMenu();
    }

    @Override
    public void tick() {
        super.tick();
        Inspector.tickPreview();
    }

    @Override
    public void renderImGui() {
        BlockPainter.newFrame();
        try {
            renderEditor(true);
        } finally {
            BlockPainter.endFrame();
        }
        if (pendingAction != null) {
            Runnable action = pendingAction;
            pendingAction = null;
            action.run();
        }
    }

    @Override
    public void renderImGuiBackdrop() {
        BlockPainter.newFrame();
        try {
            renderEditor(false);
        } finally {
            BlockPainter.endFrame();
        }
    }

    private void renderEditor(boolean interactive) {
        float unit = ImGuiScaling.guiPixel();
        boolean active = interactive && modal == null;
        double mouseX = active ? ImGui.getMousePosX() / unit : -1000.0;
        double mouseY = active ? ImGui.getMousePosY() / unit : -1000.0;

        Theme theme = Theme.get();
        if (!openingStarted) {
            openingStarted = true;
            openingTween.restart();
        }
        float opening = openingTween.update();
        float hidden = 1.0F - opening;

        animateZoom();
        layout = EditorLayout.of(program);
        Optional<EditorLayout.DropTarget> dropTarget = active ? findTarget(mouseX, mouseY) : Optional.empty();
        Optional<ValueSnap> holeTarget = active ? findHole(mouseX, mouseY) : Optional.empty();
        EditorLayout view = dropTarget.isPresent() && dropTarget.get().above() == null
                ? EditorLayout.withGap(program, dropTarget.get(), EditorLayout.stackHeight(dragStack)) : layout;

        ImDrawList bg = ImGui.getBackgroundDrawList();
        ImDrawList fg = ImGui.getForegroundDrawList();
        float dispW = width * unit;
        float dispH = height * unit;

        // 1. Background fill & canvas
        bg.addRectFilled(0.0F, 0.0F, dispW, dispH, NpcImGui.colorU32(theme.editorBackground));
        if (opening < 1.0F) {
            bg.pushClipRect(0.0F, 0.0F, dispW, dispH, true);
        } else {
            bg.pushClipRect(PALETTE_W * unit, TOP_H * unit, dispW, (height - STATUS_H) * unit, true);
        }
        drawCanvasBackground(bg, unit);

        float originX = (float) ((PALETTE_W + panX) * unit);
        float originY = (float) ((TOP_H + panY) * unit);
        BlockPainter.Canvas canvas = BlockPainter.Canvas.atZoom(bg, originX, originY, zoom);

        String hatTitleKey = isNarrator() ? "npc_assembler.editor.base_narrator" : "npc_assembler.editor.base";
        boolean hatSelected = inspector != null && inspector.target == Inspector.BASE;
        EditorLayout.BlockNode selectedNode = null;
        Object selected = menuBlock != null ? menuBlock : inspector != null ? inspector.target : null;
        List<EditorLayout.BlockNode> multiNodes = multi.isEmpty() ? null : new ArrayList<>();
        // the blocks stack by stack (a stack with all that is inside it), the hat's first
        Set<List<Program>> roots = Collections.newSetFromMap(new IdentityHashMap<>());
        roots.add(program.script);
        for (NpcProgram.LooseStack stack : program.loose) {
            roots.add(stack.blocks);
        }
        List<Program> root = program.script;
        List<EditorLayout.BlockNode> stackNodes = new ArrayList<>();
        boolean withHat = true;
        for (EditorLayout.BlockNode node : view.blocks) {
            if (node.list() != root && roots.contains(node.list())) {
                drawStackNodes(canvas, view, stackNodes, withHat, hatSelected, hatTitleKey);
                stackNodes.clear();
                root = node.list();
                withHat = false;
            }
            if (node.hole() == null && onScreen(node)) {
                stackNodes.add(node);
            }
            if (selected != null && selected == node.block()) {
                selectedNode = node;
            } else if (node.hole() == null && multiNodes != null && isMulti(node.block()) && onScreen(node)) {
                multiNodes.add(node);
            }
        }
        drawStackNodes(canvas, view, stackNodes, withHat, hatSelected, hatTitleKey);
        // the highlighted ones again, on top (their stack already cast their shadows)
        BlockPainter.Canvas bodies = canvas.withPass(BlockPainter.Pass.BODY);
        if (multiNodes != null) {
            for (EditorLayout.BlockNode node : multiNodes) {
                BlockPainter.drawBlock(bodies, node.block(), node.x(), node.y(), program, BlockPainter.Selection.MULTI);
            }
        }
        if (selectedNode != null) {
            BlockPainter.drawBlock(bodies, selectedNode.block(), selectedNode.x(), selectedNode.y(), program,
                    BlockPainter.Selection.SELECTED);
        }
        outlineFailed(canvas, view);
        if (hatSelected) {
            BlockPainter.drawHat(bodies, program, view.hatX, view.hatY, BlockPainter.Selection.SELECTED, hatTitleKey);
        }
        if (holeTarget.isPresent()) {
            ValueSnap snap = holeTarget.get();
            EditorLayout.BlockNode wrapNode = snap.wrap();
            EditorLayout.HoleNode hole = snap.hole();
            if (wrapNode != null) {
                drawOutlinePart(canvas, unit, wrapNode.block(), wrapNode.x(), wrapNode.y(),
                        wrapNode.x() - 2, wrapNode.y() - 2, wrapNode.x() + EditorLayout.POINT_DEPTH + 3, wrapNode.y() + wrapNode.h() + 2);
            } else if (hole != null && snap.fits() && hole.owner() instanceof NotValue not) {
                int notX = hole.x() - EditorLayout.notChildX(not);
                drawOutlinePart(canvas, unit, not, notX, hole.y() + 1,
                        hole.x() - 1, hole.y() - 1, hole.x() + EditorLayout.POINT_DEPTH + 2, hole.y() + hole.h() + 1);
            } else if (hole != null) {
                ValueBlock<?> inHole = hole.owner().input(hole.setting().key());
                if (inHole != null && snap.fits()) {
                    BlockPainter.drawBlock(bodies, inHole, hole.x(), hole.y() + 1, program, BlockPainter.Selection.SELECTED);
                } else {
                    BlockPainter.drawHole(canvas, hole.owner(), EditorLayout.holeType(hole.owner(), hole.setting()),
                            hole.x(), hole.y(), hole.w(), hole.h(), snap.fits(), !snap.fits());
                }
            }
        }
        if (dropTarget.isPresent() && dropTarget.get().above() != null) {
            EditorLayout.DropTarget target = dropTarget.get();
            Program first = target.list().get(0);
            int tx = target.x();
            int ty = target.y();
            drawOutlinePart(canvas, unit, first, tx, ty, tx - 2, ty - 2, tx + EditorLayout.width(first) + 2, ty + 4);
        } else if (dropTarget.isPresent()) {
            int tx = dropTarget.get().x();
            int ty = dropTarget.get().y();
            BlockPainter.drawSprite(canvas, BlockPainter.DROP_LINE, BlockPainter.Selection.NONE,
                    tx, ty - 1, EditorLayout.BLOCK_W, 3, false);
        }
        EditorLayout.clearGap();
        bg.popClipRect();

        // Trash can in bottom-left of canvas
        drawTrash(bg, unit, mouseX, mouseY);

        // Opening fade veil
        if (opening < 1.0F) {
            int cover = Math.round((1.0F - opening) * 255.0F) << 24 | (theme.editorBackground & 0xFFFFFF);
            bg.addRectFilled(0.0F, 0.0F, dispW, dispH, NpcImGui.colorU32(cover));
        }

        // 2. Palette sidebar & category drawer (drawn on bg drawlist)
        int paletteSlide = Math.round(-hidden * PALETTE_W);
        Component canvasTooltip = null;
        if (active && holeTarget.isPresent() && !holeTarget.get().fits() && holeTarget.get().hole() != null) {
            canvasTooltip = Component.translatable("npc_assembler.editor.hole_takes",
                    holeTarget.get().hole().setting().type().displayName());
        } else if (active && opening >= 1.0F) {
            canvasTooltip = findHoleTooltip(mouseX, mouseY);
        }
        // the top bar's shadow goes under the side bar, so it is drawn here and the bar itself later on top
        NpcImGui.drawShadow(bg, ImGuiSprite.ofTexture(NpcImGui.TEX_TOP_BAR),
                0.0F, Math.round(-hidden * TOP_H) * unit, width * unit, TOP_H * unit);
        Component paletteTooltip = drawPalette(bg, unit, theme, mouseX, mouseY, paletteSlide, active);
        renderSidePanels(unit, paletteSlide + categoryShift() + PALETTE_STRIP_W, active);
        if (paletteTooltip != null) {
            canvasTooltip = paletteTooltip;
        }

        // 3. Bottom status bar
        drawBottomBar(bg, unit, theme, Math.round(hidden * STATUS_H));

        // 4. Inspectors (leaving + active)
        leaving.removeIf(Inspector::closed);
        int inspectorSlide = Math.round(hidden * (Inspector.WIDTH + 8));
        for (Inspector old : leaving) {
            old.render(width, false);
        }
        if (inspector != null) {
            inspector.measure(width - PALETTE_W - 8);
            if (!updateInspectorBounds(inspectorSlide)) {
                inspector = null;
            } else {
                inspector.render(width, active);
            }
        }

        // 5. Top bar window with interactive buttons
        renderTopBar(unit, theme, Math.round(-hidden * TOP_H), active);

        // 6. File dropdown & templates submenu
        if (menuOpen) {
            renderFileMenu(unit, active);
        }

        // 7. Right-click context menu
        if (!blockMenuEntries.isEmpty()) {
            renderBlockContextMenu(unit, active);
        }

        // 8. Clean-canvas flying stacks & dragged stack on foreground drawlist
        drawCleaning(fg, unit);
        if (dragStack != null) {
            float shrink = 1.0F - TRASH_SHRINK * Math.max(trashOpenAnim.value(), paletteOpenAnim.value());
            float dragScale = shrink * zoom;
            float dragOriginX = (float) ((mouseX - dragOffX * shrink) * unit);
            float dragOriginY = (float) ((mouseY - dragOffY * shrink) * unit);
            BlockPainter.Canvas dragCanvas = BlockPainter.Canvas.atZoom(fg, dragOriginX, dragOriginY, dragScale);
            BlockPainter.drawStack(dragCanvas, dragStack, 0, 0, program);
        }

        // 9. Canvas / palette tooltip
        if (active && canvasTooltip != null) {
            ImGuiWidgets.tooltip(canvasTooltip);
        }

        if (isDebugging()) {
            TextureDebugWindow.render();
        }

        // 10. Modal popup dialog
        if (modal != null) {
            renderModal(unit);
        }
    }

    // A stack's blocks, all shadows below all bodies, so none falls on another block of the stack. The selected and
    // multi-selected ones are left out of the bodies: they are drawn over everything afterwards.
    private void drawStackNodes(BlockPainter.Canvas canvas, EditorLayout view, List<EditorLayout.BlockNode> nodes,
                                boolean withHat, boolean hatSelected, String hatTitleKey) {
        Object selected = menuBlock != null ? menuBlock : inspector != null ? inspector.target : null;
        BlockPainter.Canvas shadows = canvas.withPass(BlockPainter.Pass.SHADOW);
        BlockPainter.Canvas bodies = canvas.withPass(BlockPainter.Pass.BODY);
        if (withHat) {
            BlockPainter.drawHat(shadows, program, view.hatX, view.hatY, BlockPainter.Selection.NONE, hatTitleKey);
        }
        for (EditorLayout.BlockNode node : nodes) {
            BlockPainter.drawBlock(shadows, node.block(), node.x(), node.y(), program, BlockPainter.Selection.NONE);
        }
        if (withHat && !hatSelected) {
            BlockPainter.drawHat(bodies, program, view.hatX, view.hatY, BlockPainter.Selection.NONE, hatTitleKey);
        }
        for (EditorLayout.BlockNode node : nodes) {
            if (selected != node.block() && !isMulti(node.block())) {
                BlockPainter.drawBlock(bodies, node.block(), node.x(), node.y(), program, BlockPainter.Selection.NONE);
            }
        }
    }

    private void outlineFailed(BlockPainter.Canvas canvas, EditorLayout view) {
        if (failed == null) {
            return;
        }
        int col = NpcImGui.colorU32(0xFF000000 | Theme.get().colorWarning);
        float thickness = Math.max(1.0F, canvas.pixel());
        for (EditorLayout.BlockNode node : view.blocks) {
            if (node.block() == failed) {
                float x0 = canvas.sx(node.x() - 1);
                float y0 = canvas.sy(node.y() - 1);
                float x1 = canvas.sx(node.x() + EditorLayout.width(node.block()) + 1);
                float y1 = canvas.sy(node.y() + EditorLayout.height(node.block()) + 1);
                canvas.drawList().addRect(x0, y0, x1, y1, col, 0.0F, 0, thickness);
            }
        }
    }

    private void drawOutlinePart(BlockPainter.Canvas canvas, float unit, Program block, int x, int y,
                                 int x0, int y0, int x1, int y1) {
        ImDrawList dl = canvas.drawList();
        dl.pushClipRect(sx(x0) * unit, sy(y0) * unit, sx(x1) * unit, sy(y1) * unit, true);
        BlockPainter.drawBlock(canvas.withPass(BlockPainter.Pass.BODY), block, x, y, program, BlockPainter.Selection.SELECTED);
        dl.popClipRect();
    }

    private void drawCanvasBackground(ImDrawList dl, float unit) {
        ImGuiSprite bg = ImGuiSprite.ofTexture(NpcImGui.TEX_BACKGROUND);
        int tw = Math.max(1, bg.spriteWidth());
        int th = Math.max(1, bg.spriteHeight());
        int x = Mth.floor(cx(0) / tw) * tw;
        int y = Mth.floor(cy(0) / th) * th;
        int w = Mth.ceil(width / zoom) + 2 * tw;
        int h = Mth.ceil(height / zoom) + 2 * th;
        float pixel = zoom * unit;
        float sx0 = (float) ((PALETTE_W + panX + x * zoom) * unit);
        float sy0 = (float) ((TOP_H + panY + y * zoom) * unit);
        bg.withPixelSize(pixel).draw(dl, sx0, sy0, w * pixel, h * pixel);
    }

    private void renderTopBar(float unit, Theme theme, int slideY, boolean active) {
        int flags = ImGuiWindowFlags.NoTitleBar
                | ImGuiWindowFlags.NoResize
                | ImGuiWindowFlags.NoMove
                | ImGuiWindowFlags.NoCollapse
                | ImGuiWindowFlags.NoSavedSettings
                | ImGuiWindowFlags.NoScrollbar
                | ImGuiWindowFlags.NoScrollWithMouse
                | ImGuiWindowFlags.NoBackground;
        if (!active) {
            flags |= ImGuiWindowFlags.NoInputs;
        }
        ImGui.setNextWindowPos(0.0F, slideY * unit);
        ImGui.setNextWindowSize(width * unit, TOP_H * unit);
        ImGui.pushStyleVar(ImGuiStyleVar.WindowPadding, 0.0F, 0.0F);
        ImGui.pushStyleVar(ImGuiStyleVar.WindowBorderSize, 0.0F);
        if (ImGui.begin("##editor_topbar", flags)) {
            ImDrawList dl = ImGui.getWindowDrawList();
            float barY = slideY * unit;
            // its shadow was drawn before the side bar, under it
            ImGuiSprite.ofTexture(NpcImGui.TEX_TOP_BAR).draw(dl, 0.0F, barY, width * unit, TOP_H * unit);

            int logoSize = TOP_H - 8;
            ImGuiSprite.ofTexture(NpcImGui.TEX_LOGO).draw(dl,
                    4.0F * unit, barY + 4.0F * unit, logoSize * unit, logoSize * unit);

            Component title = Component.translatable("npc_assembler.editor.title").append(dirty ? " *" : "");
            int titleX = 4 + logoSize + 4;
            ImGuiText.of(title).withColor(theme.editorText).draw(dl, titleX * unit, barY + 8.0F * unit);
            ImGuiText.of(Component.literal("v" + NpcAssembler.VERSION)).withColor(theme.editorSubtext)
                    .draw(dl, (titleX + font.width(title) + 6) * unit, barY + 8.0F * unit);

            String[] keys = {"save", "test", "file", "undo", "redo", "close"};
            Runnable[] actions = {this::save, this::test, this::toggleFileMenu, this::undo, this::redo, this::requestClose};
            int bw = 44;
            int bh = 16;
            int total = 0;
            for (String key : keys) {
                total += (isIcon(key) ? bh : bw) + 3;
            }
            int bx = width - total - 2;
            for (int i = 0; i < keys.length; i++) {
                String key = keys[i];
                if (key.equals("file")) {
                    fileButtonX = bx;
                }
                ImGui.setCursorPos(bx * unit, 3.0F * unit);
                Component name = Component.translatable("npc_assembler.editor." + key);
                Component tip = KeyIcons.translate("npc_assembler.editor.key_" + key);
                if (isIcon(key)) {
                    ImGuiIcon icon = key.equals("undo") ? ImGuiIcon.UNDO : ImGuiIcon.REDO;
                    // nothing to undo or redo: the disabled button background
                    boolean usable = key.equals("undo") ? !undo.isEmpty() : !redo.isEmpty();
                    ImGui.beginDisabled(!usable);
                    if (ImGuiWidgets.iconButton(icon, tip) && usable) {
                        actions[i].run();
                    }
                    ImGui.endDisabled();
                    if (!usable && ImGui.isItemHovered(ImGuiHoveredFlags.AllowWhenDisabled)) {
                        ImGuiWidgets.tooltip(tip);
                    }
                    bx += bh + 3;
                } else {
                    if (ImGuiButton.of(name).withSize(bw * unit, bh * unit).withId("top_" + key).submit()) {
                        actions[i].run();
                    }
                    if (ImGui.isItemHovered()) {
                        ImGuiWidgets.tooltip(tip);
                    }
                    bx += bw + 3;
                }
            }
        }
        ImGui.end();
        ImGui.popStyleVar(2);
    }

    private static boolean isIcon(String key) {
        return key.equals("undo") || key.equals("redo");
    }

    private void drawBottomBar(ImDrawList dl, float unit, Theme theme, int slideY) {
        float y = (height - STATUS_H + slideY) * unit;
        ImGuiSprite.ofTexture(NpcImGui.TEX_BOTTOM_BAR).draw(dl, 0.0F, y, width * unit, STATUS_H * unit);
        boolean recent = status != null && Util.getMillis() - statusTime < 5000;
        Component left = recent ? status : KeyIcons.translate("npc_assembler.editor.help");
        int missing = countMissingTargets();
        int missingAppendices = countMissingAppendices();
        Component warn = missing > 0 ? Component.translatable("npc_assembler.editor.warn_goto", missing)
                : missingAppendices > 0 ? Component.translatable("npc_assembler.editor.warn_appendix", missingAppendices) : null;
        // the text on the left stops before the warning
        float leftEnd = (warn == null ? width : width - font.width(warn) - 12) * unit;
        dl.pushClipRect(0.0F, y, leftEnd, y + STATUS_H * unit, true);
        ImGuiText.of(left).withColor(recent && statusWarning ? theme.colorWarning : theme.editorStatusText)
                .draw(dl, 6.0F * unit, y + 4.0F * unit);
        dl.popClipRect();
        if (warn != null) {
            ImGuiText.of(warn).withColor(theme.colorWarning)
                    .draw(dl, (width - font.width(warn) - 6) * unit, y + 4.0F * unit);
        }
    }

    private void renderFileMenu(float unit, boolean active) {
        menuW = 90;
        menuX = Math.min(fileButtonX, width - menuW - 2);
        menuY = TOP_H + MENU_MARGIN;
        menuH = MENU_PAD * 2 + 3 * MENU_ROW_STEP - 2;
        int flags = ImGuiWindowFlags.NoTitleBar
                | ImGuiWindowFlags.NoResize
                | ImGuiWindowFlags.NoMove
                | ImGuiWindowFlags.NoCollapse
                | ImGuiWindowFlags.NoSavedSettings
                | ImGuiWindowFlags.NoScrollbar
                | ImGuiWindowFlags.NoScrollWithMouse;
        if (!active) {
            flags |= ImGuiWindowFlags.NoInputs;
        }
        ImGui.setNextWindowPos(menuX * unit, menuY * unit);
        ImGui.setNextWindowSize(menuW * unit, menuH * unit);
        setMenuContentSize(menuW, menuH, unit);
        ImGui.pushStyleVar(ImGuiStyleVar.WindowPadding, MENU_PAD * unit, MENU_PAD * unit);
        ImGui.pushStyleVar(ImGuiStyleVar.ItemSpacing, 0.0F, 2.0F * unit);
        if (ImGuiPanel.MENU.begin("##editor_file_menu", flags)) {
            float btnW = (menuW - MENU_PAD * 2) * unit;
            float btnH = MENU_BUTTON_H * unit;
            if (ImGuiButton.of(Component.translatable("npc_assembler.editor.save_file")).withSize(btnW, btnH).withId("m_save").submit()) {
                menuOpen = false;
                saveFile();
            }
            if (ImGuiButton.of(Component.translatable("npc_assembler.editor.load_file")).withSize(btnW, btnH).withId("m_load").submit()) {
                menuOpen = false;
                loadFile();
            }
            if (ImGuiButton.of(Component.translatable("npc_assembler.editor.templates")).withSize(btnW, btnH).withId("m_tpl").submit()) {
                templatesOpen = !templatesOpen;
            }
        }
        ImGuiPanel.MENU.end();
        ImGui.popStyleVar(2);

        if (templatesOpen) {
            subW = 110;
            subX = menuX - subW - 2;
            subY = menuY + MENU_PAD + 36 - MENU_PAD;
            int rows = Math.max(1, templates.size());
            subH = MENU_PAD * 2 + rows * MENU_ROW_STEP - 2;
            ImGui.setNextWindowPos(subX * unit, subY * unit);
            ImGui.setNextWindowSize(subW * unit, subH * unit);
            setMenuContentSize(subW, subH, unit);
            ImGui.pushStyleVar(ImGuiStyleVar.WindowPadding, MENU_PAD * unit, MENU_PAD * unit);
            ImGui.pushStyleVar(ImGuiStyleVar.ItemSpacing, 0.0F, 2.0F * unit);
            if (ImGuiPanel.MENU.begin("##editor_templates_menu", flags)) {
                float btnW = (subW - MENU_PAD * 2) * unit;
                float btnH = MENU_BUTTON_H * unit;
                if (templates.isEmpty()) {
                    ImGui.beginDisabled();
                    ImGuiButton.of(Component.translatable("npc_assembler.editor.no_templates")).withSize(btnW, btnH).submit();
                    ImGui.endDisabled();
                } else {
                    for (int i = 0; i < templates.size(); i++) {
                        NpcTemplates.TemplateEntry template = templates.get(i);
                        if (ImGuiButton.of(Component.translatable(template.name()))
                                .withSize(btnW, btnH).withId("tpl_" + i).submit()) {
                            menuOpen = false;
                            templatesOpen = false;
                            loadTemplate(template);
                        }
                    }
                }
            }
            ImGuiPanel.MENU.end();
            ImGui.popStyleVar(2);
        }
    }

    /**
     * While a menu is smaller than its buttons (the right-click menu grows open) ImGui counts the window as
     * scrollable and the panel background leaves out a scrollbar strip on the right, even with NoScrollbar.
     * Pinning the content size to the inner area keeps the background whole. Same fix as Inspector.drawWindow.
     */
    private static void setMenuContentSize(int w, int h, float unit) {
        ImGui.setNextWindowContentSize(Math.max(1.0F, w - 2 * MENU_PAD) * unit,
                Math.max(1.0F, h - 2 * MENU_PAD) * unit);
    }

    private void renderBlockContextMenu(float unit, boolean active) {
        float grow = blockMenuTween.update();
        int shownH = Math.max(Math.min(blockMenuH, 8), Math.round(blockMenuH * grow));
        int flags = ImGuiWindowFlags.NoTitleBar
                | ImGuiWindowFlags.NoResize
                | ImGuiWindowFlags.NoMove
                | ImGuiWindowFlags.NoCollapse
                | ImGuiWindowFlags.NoSavedSettings
                | ImGuiWindowFlags.NoScrollbar
                | ImGuiWindowFlags.NoScrollWithMouse;
        if (!active) {
            flags |= ImGuiWindowFlags.NoInputs;
        }
        ImGui.setNextWindowPos(blockMenuX * unit, blockMenuY * unit);
        ImGui.setNextWindowSize(blockMenuW * unit, shownH * unit);
        setMenuContentSize(blockMenuW, shownH, unit);
        ImGui.pushStyleVar(ImGuiStyleVar.WindowPadding, MENU_PAD * unit, MENU_PAD * unit);
        ImGui.pushStyleVar(ImGuiStyleVar.ItemSpacing, 0.0F, 2.0F * unit);
        Runnable clicked = null;
        if (ImGuiPanel.MENU.begin("##editor_block_menu", flags)) {
            float btnW = (blockMenuW - MENU_PAD * 2) * unit;
            float btnH = MENU_BUTTON_H * unit;
            for (int i = 0; i < blockMenuEntries.size(); i++) {
                MenuEntry entry = blockMenuEntries.get(i);
                ImGuiButton btn = ImGuiButton.of(entry.label())
                        .withStyle(entry.danger() ? ImGuiButtonStyle.DANGER : ImGuiButtonStyle.NORMAL)
                        .withSize(btnW, btnH)
                        .withId("ctx_" + i);
                if (btn.submit()) {
                    clicked = entry.action();
                }
            }
        }
        ImGuiPanel.MENU.end();
        ImGui.popStyleVar(2);
        if (clicked != null) {
            closeBlockMenu();
            clicked.run();
        }
    }

    private void renderModal(float unit) {
        ModalDialog m = modal;
        if (m == null) {
            return;
        }
        if (m.needsOpen) {
            ImGui.openPopup(MODAL_ID);
            m.needsOpen = false;
        }
        // like before: the confirm button first (red when it destroys something), then cancel
        int pressed = NpcImGui.popup(MODAL_ID, m.title, m.hasInput ? m.input : null,
                new NpcImGui.PopupButton(m.confirmLabel, m.danger),
                new NpcImGui.PopupButton(m.cancelLabel, false));
        if (m.hasInput && m.input.get().length() > m.maxLength) {
            m.input.set(m.input.get().substring(0, m.maxLength));
        }
        if (pressed == 0) {
            modal = null;
            m.onConfirm.run();
        } else if (pressed == 1) {
            modal = null;
        }
    }

    private boolean onScreen(EditorLayout.BlockNode node) {
        int x = sx(node.x());
        int y = sy(node.y());
        return x < width && x + (EditorLayout.width(node.block()) + 8) * zoom > PALETTE_W
                && y < height - STATUS_H && y + (EditorLayout.height(node.block()) + 8) * zoom > TOP_H;
    }

    // ---- Palette & Category Drawer ----

    private @Nullable Component drawPalette(ImDrawList dl, float unit, Theme theme,
                                            double mouseX, double mouseY, int slideOffset, boolean active) {
        paletteScroll = Math.round(paletteScrollAnim.update());
        updateCategoryPanel(mouseX, mouseY, active);
        categoriesShownAnim.setTarget(categoriesOpen ? 1.0F : 0.0F);
        categoriesShownAnim.update();
        int shift = categoryShift();

        int sideX = slideOffset + shift;
        NpcImGui.drawShadowed(dl, ImGuiSprite.ofTexture(NpcImGui.TEX_SIDE_BAR),
                sideX * unit, TOP_H * unit, PALETTE_W * unit, (height - STATUS_H - TOP_H) * unit);
        drawCategoryStrip(dl, unit, theme, sideX);
        drawPaletteContent(dl, unit, theme, sideX + PALETTE_STRIP_W);

        Component tooltip = null;
        if (active && isNarrator() && dragStack == null && !menuOpen && blockMenuEntries.isEmpty()
                && categoryPanelRight() <= 0 && mouseX >= PALETTE_STRIP_W && mouseX < PALETTE_W) {
            Optional<PaletteHit> hit = paletteAt(mouseX, mouseY);
            if (hit.isPresent() && unusable(hit.get())) {
                tooltip = Component.translatable("npc_assembler.narrators.incompatible_tooltip");
            }
        }
        if (categoryPanelRight() > 0) {
            drawCategoryPanel(dl, unit, theme, categoryPanelRight() - CATEGORY_PANEL_W, mouseX, mouseY);
        }
        return tooltip;
    }

    private void drawPaletteContent(ImDrawList dl, float unit, Theme theme, int left) {
        Component heading = Component.translatable("npc_assembler.editor.palette")
                .withStyle(s -> NpcImGui.withFont(s, NpcImGui.TITLE_FONT));
        ImGuiText.of(heading).withColor(theme.sidebarText).withScale(1.5F)
                .draw(dl, (left + PALETTE_MARGIN) * unit, (TOP_H + 5) * unit);

        int listTop = TOP_H + PALETTE_LIST_TOP_OFFSET;
        int listBottom = paletteListBottom();
        List<PaletteSection> sections = paletteSections();
        int content = paletteHeight(sections);
        clampPaletteScroll(content);

        dl.pushClipRect(Math.max(0, left) * unit, listTop * unit, (left + PALETTE_CONTENT_W) * unit, listBottom * unit, true);
        int y = TOP_H + PALETTE_CONTENT_TOP_OFFSET - paletteScroll;
        for (PaletteSection section : sections) {
            y += PALETTE_CATEGORY_MARGIN;
            boolean folded = FOLDED_PALETTE.contains(section.key());
            if (y + PALETTE_CATEGORY_H > listTop && y < listBottom) {
                Component title = Component.translatable(section.key()).withStyle(ChatFormatting.BOLD);
                ResourceLocation arrow = folded ? NpcImGui.TEX_FOLD_COLLAPSED : NpcImGui.TEX_FOLD_EXPANDED;
                ImGuiTextures.of(arrow).draw(dl, (left + PALETTE_MARGIN) * unit, y * unit,
                        NpcImGui.FOLD_ARROW_SIZE * unit, NpcImGui.FOLD_ARROW_SIZE * unit);
                int titleX = PALETTE_MARGIN + NpcImGui.FOLD_ARROW_SIZE + 3;
                if (section.kind() == SectionKind.PINNED) {
                    ImGuiTextures.of(NpcImGui.TEX_PIN).draw(dl, (left + titleX) * unit, (y - 1) * unit,
                            NpcImGui.PIN_W * unit, NpcImGui.PIN_H * unit);
                    titleX += NpcImGui.PIN_W + 3;
                } else if (section.kind() == SectionKind.BUNDLE) {
                    ImGuiTextures.of(NpcImGui.TEX_BUNDLE).draw(dl, (left + titleX) * unit, y * unit,
                            NpcImGui.BUNDLE_SIZE * unit, NpcImGui.BUNDLE_SIZE * unit);
                    titleX += NpcImGui.BUNDLE_SIZE + 3;
                }
                ImGuiText.of(title).withColor(theme.sidebarText).draw(dl, (left + titleX) * unit, y * unit);
                int lineX = left + titleX + font.width(title) + 4;
                int lineEnd = left + PALETTE_CONTENT_W - PALETTE_MARGIN;
                if (lineEnd > lineX) {
                    dl.addRectFilled(lineX * unit, (y + 4) * unit, lineEnd * unit, (y + 5) * unit,
                            NpcImGui.colorU32(0xFF000000 | theme.sidebarText));
                }
            }
            y += PALETTE_CATEGORY_H;
            if (!folded && section.kind() == SectionKind.BUNDLE) {
                Component noticeComp = Component.translatable("npc_assembler.editor.palette.bundle.notice",
                        Component.translatable("npc_assembler.editor.palette.bundle.notice_bold").withStyle(ChatFormatting.BOLD));
                if (y + bundleNoticeHeight > listTop && y < listBottom) {
                    ImGuiText.of(noticeComp).withColor(theme.sidebarText).wrapped(PALETTE_INNER_W * unit)
                            .draw(dl, (left + PALETTE_MARGIN) * unit, y * unit);
                }
                y += bundleNoticeHeight + NOTICE_GAP;
            }
            PinBadge badge = section.kind() == SectionKind.BUNDLE ? PinBadge.BUNDLE : PinBadge.PIN;
            for (BlockPin pin : shownPins(section)) {
                int step = pinStep(pin);
                if (y + step > listTop && y < listBottom) {
                    boolean grayed = unusable(pin);
                    if (pin.hasData()) {
                        drawDataPin(dl, unit, theme, pin, left, y, badge, grayed);
                    } else {
                        int entryY = y;
                        pin.kind().ifPresent(kind -> drawKindEntry(dl, unit, theme, kind, left, entryY, grayed));
                    }
                }
                y += step;
            }
            for (BlockKind kind : shownKinds(section)) {
                int step = entryStep(kind);
                if (y + step > listTop && y < listBottom) {
                    drawKindEntry(dl, unit, theme, kind, left, y, unusable(kind));
                }
                y += step;
            }
        }
        dl.popClipRect();

        int shown = listBottom - listTop;
        if (content > shown) {
            int barH = Math.max(12, shown * shown / content);
            int barY = listTop + (int) ((shown - barH) * (double) paletteScroll / (content - shown));
            int sbCol = NpcImGui.colorU32((theme.sidebarText & 0xFFFFFF) | 0xC0000000);
            dl.addRectFilled((left + PALETTE_CONTENT_W - 5) * unit, barY * unit,
                    (left + PALETTE_CONTENT_W - 3) * unit, (barY + barH) * unit, sbCol);
        }
    }

    private void drawPaletteName(ImDrawList dl, float unit, Theme theme, Component name, int color,
                                 int left, int textY, int nameX, int nameW, boolean grayed) {
        int col = grayed ? dimRgb(color) : color;
        ImGuiText text = ImGuiText.of(name).withColor(col).scrolling(Math.max(8, nameW) * unit);
        if (theme.blockTextShadow != 0) {
            text = text.withShadow();
        }
        text.draw(dl, (left + nameX) * unit, textY * unit);
    }

    private static int dimRgb(int rgb) {
        int r = ((rgb >>> 16) & 0xFF) / 2;
        int g = ((rgb >>> 8) & 0xFF) / 2;
        int b = (rgb & 0xFF) / 2;
        return r << 16 | g << 8 | b;
    }

    private void drawKindEntry(ImDrawList dl, float unit, Theme theme, BlockKind kind, int left, int y, boolean grayed) {
        Optional<Program> preview = preview(kind);
        if (preview.isPresent()) {
            Program sample = preview.get();
            float scale = previewScale(sample);
            // no shadow in the side bar: only blocks on the canvas cast one
            BlockPainter.Canvas previewCanvas = BlockPainter.Canvas.atZoom(dl, (left + PALETTE_MARGIN) * unit, y * unit, scale)
                    .withPass(BlockPainter.Pass.BODY);
            BlockPainter.drawPreview(previewCanvas, sample, PALETTE_INNER_W);
            if (grayed) {
                dl.addRectFilled((left + PALETTE_MARGIN) * unit, y * unit,
                        (left + PALETTE_MARGIN + PALETTE_INNER_W) * unit, (y + previewEntryH(sample)) * unit,
                        NpcImGui.colorU32(0x70000000));
            }
            return;
        }
        int tint = grayed ? 0x808080 : 0xFFFFFF;
        if (isSlotKind(kind)) {
            drawPaletteSkin(dl, unit, BlockPainter.skin(kind), tint,
                    (left + PALETTE_MARGIN), y,
                    EditorLayout.SLOT_VALUE_W, EditorLayout.SLOT_VALUE_H);
            ImGuiText.of(Component.translatable(kind.translationKey()))
                    .withColor(grayed ? dimRgb(theme.sidebarText) : theme.sidebarText)
                    .draw(dl, (left + PALETTE_MARGIN + EditorLayout.SLOT_VALUE_W + 4) * unit,
                            (y + (EditorLayout.SLOT_VALUE_H - 8) / 2.0F) * unit);
            return;
        }
        if (isValueKind(kind)) {
            int entryH = valueEntryH(kind);
            drawPaletteSkin(dl, unit, BlockPainter.skin(kind), tint,
                    (left + PALETTE_MARGIN), y,
                    PALETTE_INNER_W, entryH);
            int inset = EditorLayout.hasColorStrip(kind) ? EditorLayout.DATA_VALUE_TEXT_X - EditorLayout.VALUE_TEXT_X : 0;
            drawPaletteName(dl, unit, theme, Component.translatable(kind.translationKey()),
                    BlockEditors.get(kind).textColor(theme), left, y + (entryH - 8) / 2,
                    PALETTE_NAME_X + 2 + inset, PALETTE_NAME_W - PALETTE_MARGIN - inset, grayed);
            return;
        }
        drawPaletteSkin(dl, unit, BlockPainter.skin(kind), tint,
                    (left + PALETTE_MARGIN), y,
                    PALETTE_INNER_W, (PALETTE_ENTRY_H + EditorLayout.OVERLAP));
        drawPaletteName(dl, unit, theme, Component.translatable(kind.translationKey()),
                BlockEditors.get(kind).textColor(theme), left, y + EditorLayout.TEXT_Y,
                PALETTE_NAME_X, PALETTE_NAME_W, grayed);
    }

    // A block skin in the palette, at (x, y) in GUI units.
    private static void drawPaletteSkin(ImDrawList dl, float unit, ResourceLocation skin, int tint,
                                        int x, int y, int w, int h) {
        BlockPainter.drawSprite(BlockPainter.Canvas.atZoom(dl, 0.0F, 0.0F, 1.0F), skin, BlockPainter.Selection.NONE,
                x, y, w, h, false, tint);
    }

    private enum PinBadge { PIN, BUNDLE }

    private void drawDataPin(ImDrawList dl, float unit, Theme theme, BlockPin pin, int left, int y, PinBadge badge, boolean grayed) {
        List<Program> blocks = pin.blocks();
        Program first = blocks.get(0);
        Component baseName = pin.name().isEmpty() ? dataPinLabel(blocks) : Component.literal(pin.name());
        Component name = baseName.copy().withStyle(ChatFormatting.ITALIC);
        int color = BlockEditors.get(first.kind()).textColor(theme);
        int iconW = badge == PinBadge.BUNDLE ? NpcImGui.BUNDLE_SIZE : NpcImGui.PIN_W;
        int iconH = badge == PinBadge.BUNDLE ? NpcImGui.BUNDLE_SIZE : NpcImGui.PIN_H;
        int pinX = PALETTE_CONTENT_W - PALETTE_MARGIN - 5 - iconW;
        int tint = grayed ? 0x808080 : 0xFFFFFF;
        ResourceLocation badgeTex = badge == PinBadge.BUNDLE ? NpcImGui.TEX_BUNDLE : NpcImGui.TEX_PIN;
        int badgeTint = grayed ? NpcImGui.colorU32(0xFF808080) : 0xFFFFFFFF;

        if (first instanceof SlotValue slot && blocks.size() == 1) {
            drawPaletteSkin(dl, unit, BlockPainter.valueSkin(slot), tint,
                    (left + PALETTE_MARGIN), y,
                    EditorLayout.SLOT_VALUE_W, EditorLayout.SLOT_VALUE_H);
            ItemStack icon = slot instanceof BlockValue ? BlockIcons.icon(slot.item.id) : slot.item.stack(registries());
            if (!icon.isEmpty()) {
                ImGuiItems.draw(dl, icon, (left + PALETTE_MARGIN + EditorLayout.SLOT_ITEM_X) * unit,
                        (y + EditorLayout.SLOT_ITEM_Y) * unit, 16.0F * unit);
            }
            int textX = PALETTE_MARGIN + EditorLayout.SLOT_VALUE_W + 4;
            int textW = Math.max(8, pinX - textX - 3);
            drawPaletteName(dl, unit, theme, name, theme.sidebarText, left, y + (EditorLayout.SLOT_VALUE_H - 8) / 2, textX, textW, grayed);
            ImGuiTextures.of(badgeTex).draw(dl, (left + pinX) * unit, (y + (EditorLayout.SLOT_VALUE_H - iconH) / 2) * unit,
                    iconW * unit, iconH * unit, badgeTint);
            return;
        }
        if (first instanceof ValueBlock<?> value && blocks.size() == 1) {
            int entryH = valueEntryH(first.kind());
            int inset = EditorLayout.hasColorStrip(value) ? EditorLayout.DATA_VALUE_TEXT_X - EditorLayout.VALUE_TEXT_X : 0;
            drawPaletteSkin(dl, unit, BlockPainter.valueSkin(value), tint,
                    (left + PALETTE_MARGIN), y,
                    PALETTE_INNER_W, entryH);
            int textX = PALETTE_NAME_X + 2 + inset;
            drawPaletteName(dl, unit, theme, name, color, left, y + (entryH - 8) / 2, textX, Math.max(8, pinX - textX - 3), grayed);
            ImGuiTextures.of(badgeTex).draw(dl, (left + pinX) * unit, (y + (entryH - iconH) / 2) * unit,
                    iconW * unit, iconH * unit, badgeTint);
            return;
        }
        if (blocks.size() > 1) {
            drawPaletteSkin(dl, unit, BlockPainter.skin(blocks.get(1).kind()), tint,
                    (left + PALETTE_MARGIN + 3), (y + DATA_PIN_PILE),
                    (PALETTE_INNER_W - 3), (PALETTE_ENTRY_H + EditorLayout.OVERLAP));
        }
        drawPaletteSkin(dl, unit, BlockPainter.skin(first.kind()), tint,
                    (left + PALETTE_MARGIN), y,
                    PALETTE_INNER_W, (PALETTE_ENTRY_H + EditorLayout.OVERLAP));
        drawPaletteName(dl, unit, theme, name, color, left, y + EditorLayout.TEXT_Y, PALETTE_NAME_X, pinX - PALETTE_NAME_X - 3, grayed);
        ImGuiTextures.of(badgeTex).draw(dl, (left + pinX) * unit,
                (y + EditorLayout.TEXT_Y - 1 + (NpcImGui.PIN_H - iconH) / 2) * unit,
                iconW * unit, iconH * unit, badgeTint);
    }

    private void drawCategoryStrip(ImDrawList dl, float unit, Theme theme, int sideX) {
        int ax = sideX + (PALETTE_STRIP_W - 1 - NpcImGui.CATEGORY_ARROW_W) / 2;
        int ay = TOP_H + (height - STATUS_H - TOP_H - NpcImGui.CATEGORY_ARROW_H) / 2;
        ImGuiTexture arrow = categoriesOpen
                ? ImGuiTextures.region(NpcImGui.TEX_CATEGORY_ARROW, 1.0F, 0.0F, 0.0F, 1.0F)
                : ImGuiTextures.of(NpcImGui.TEX_CATEGORY_ARROW);
        arrow.draw(dl, ax * unit, ay * unit, NpcImGui.CATEGORY_ARROW_W * unit, NpcImGui.CATEGORY_ARROW_H * unit);
        dl.addRectFilled((sideX + PALETTE_STRIP_W - 1) * unit, (TOP_H + 4) * unit,
                (sideX + PALETTE_STRIP_W) * unit, (height - STATUS_H - 4) * unit,
                NpcImGui.colorU32((theme.sidebarText & 0xFFFFFF) | 0x50000000));
    }

    private void drawCategoryPanel(ImDrawList dl, float unit, Theme theme, int x, double mouseX, double mouseY) {
        // no drop shadow: it fell on the side bar strip and flickered there while the panel slid shut
        ImGuiSprite.ofTexture(NpcImGui.TEX_SIDE_BAR).draw(dl,
                x * unit, TOP_H * unit, CATEGORY_PANEL_W * unit, (height - STATUS_H - TOP_H) * unit);
        Component panelTitle = Component.translatable("npc_assembler.editor.palette.categories")
                .withStyle(s -> NpcImGui.withFont(s, NpcImGui.TITLE_FONT));
        ImGuiText titleText = ImGuiText.of(panelTitle).withColor(theme.sidebarText).withScale(1.5F);
        float titleX = x * unit + ((CATEGORY_PANEL_W - CATEGORY_PANEL_EDGE) * unit - titleText.width()) * 0.5F;
        titleText.draw(dl, titleX, (TOP_H + 5) * unit);

        List<BlockCategory> categories = paletteCategories();
        Optional<BlockCategory> shown = shownCategory(categories);
        int listTop = categoryListTop(categories);
        int listBottom = height - STATUS_H - CATEGORY_FOOTER_H;
        Optional<BlockCategory> hovered = categoryAt(categories, listTop, mouseX, mouseY);

        dl.pushClipRect(Math.max(0, x) * unit, TOP_H * unit, (x + CATEGORY_PANEL_W) * unit, Math.max(TOP_H, listBottom) * unit, true);
        int y = listTop;
        boolean anyIcon = false;
        for (BlockCategory category : categories) {
            ResourceLocation id = category.id();
            anyIcon |= id != null && NpcImGui.categoryIcon(id).isPresent();
        }
        int rowHighlight = theme.sidebarText & 0xFFFFFF;
        for (BlockCategory category : categories) {
            boolean picked = shown.isPresent() && category == shown.get();
            if (picked || (hovered.isPresent() && hovered.get() == category)) {
                dl.addRectFilled((x + 4) * unit, y * unit, (x + CATEGORY_PANEL_W - 6) * unit, (y + CATEGORY_ROW_H) * unit,
                        NpcImGui.colorU32(rowHighlight | (picked ? 0x30000000 : 0x18000000)));
            }
            Component name = Component.translatable(category.translationKey());
            if (picked) {
                name = name.copy().withStyle(ChatFormatting.BOLD);
            }
            int textX = x + PALETTE_MARGIN;
            if (anyIcon) {
                ResourceLocation id = category.id();
                Optional<ResourceLocation> icon = id == null ? Optional.empty() : NpcImGui.categoryIcon(id);
                if (icon.isPresent()) {
                    int size = NpcImGui.CATEGORY_ICON_SIZE;
                    // on a whole pixel: half a pixel off, the icon's top row shows again under it (a line under Basic's bubble)
                    ImGuiTextures.of(icon.get()).draw(dl, textX * unit, (y + (CATEGORY_ROW_H - size) / 2) * unit,
                            size * unit, size * unit);
                }
                textX += NpcImGui.CATEGORY_ICON_SIZE + 4;
            }
            ImGuiText.of(name).withColor(theme.sidebarText).draw(dl, textX * unit, (y + (CATEGORY_ROW_H - 8) / 2.0F) * unit);
            y += CATEGORY_ROW_H;
        }
        int separatorY = y + BUNDLE_SEPARATOR_H / 2;
        dl.addRectFilled((x + PALETTE_MARGIN) * unit, separatorY * unit,
                (x + CATEGORY_PANEL_W - CATEGORY_PANEL_EDGE - PALETTE_MARGIN) * unit, (separatorY + 1) * unit,
                NpcImGui.colorU32(rowHighlight | 0x80000000));
        y += BUNDLE_SEPARATOR_H;
        boolean bundlePicked = bundleShown();
        if (bundlePicked || isOnBundleRow(categories, listTop, mouseX, mouseY)) {
            dl.addRectFilled((x + 4) * unit, y * unit, (x + CATEGORY_PANEL_W - 6) * unit, (y + CATEGORY_ROW_H) * unit,
                    NpcImGui.colorU32(rowHighlight | (bundlePicked ? 0x30000000 : 0x18000000)));
        }
        ImGuiTextures.of(NpcImGui.TEX_BUNDLE).draw(dl,
                (x + PALETTE_MARGIN + (NpcImGui.CATEGORY_ICON_SIZE - NpcImGui.BUNDLE_SIZE) / 2) * unit,
                (y + (CATEGORY_ROW_H - NpcImGui.BUNDLE_SIZE) / 2) * unit,
                NpcImGui.BUNDLE_SIZE * unit, NpcImGui.BUNDLE_SIZE * unit);
        Component bundleName = Component.translatable(BUNDLE_KEY);
        if (bundlePicked) {
            bundleName = bundleName.copy().withStyle(ChatFormatting.BOLD);
        }
        ImGuiText.of(bundleName).withColor(theme.sidebarText)
                .draw(dl, (x + PALETTE_MARGIN + NpcImGui.CATEGORY_ICON_SIZE + 4) * unit, (y + (CATEGORY_ROW_H - 8) / 2.0F) * unit);
        dl.popClipRect();

        dl.pushClipRect(Math.max(0, x) * unit, TOP_H * unit, (x + CATEGORY_PANEL_W) * unit, (height - STATUS_H) * unit, true);
        drawCategoryFooter(dl, unit, x, mouseX, mouseY);
        dl.popClipRect();
    }

    private void drawCategoryFooter(ImDrawList dl, float unit, int x, double mouseX, double mouseY) {
        int innerW = CATEGORY_PANEL_W - CATEGORY_PANEL_EDGE;
        int logoY = discordButtonY();
        Component question = Component.translatable("npc_assembler.editor.palette.suggestion").withStyle(ChatFormatting.BOLD);
        int questionW = font.width(question);
        float scale = Math.min(1.0F, (innerW - 4) / (float) Math.max(1, questionW));
        ImGuiText.of(question).withColor(CATEGORY_FOOTER_TEXT).withZoom(scale)
                .draw(dl, (x + (innerW - questionW * scale) / 2.0F) * unit, (logoY - 4 - 8 * scale) * unit);

        boolean hovered = isOnDiscordButton(mouseX, mouseY);
        Component link = hovered
                ? Component.translatable("npc_assembler.editor.palette.discord").withStyle(ChatFormatting.BOLD, ChatFormatting.UNDERLINE)
                : Component.translatable("npc_assembler.editor.palette.discord").withStyle(ChatFormatting.BOLD);
        int rowX = x + DISCORD_BUTTON_X;
        ImGuiTextures.of(NpcImGui.TEX_DISCORD).draw(dl, rowX * unit, logoY * unit,
                NpcImGui.DISCORD_SIZE * unit, NpcImGui.DISCORD_SIZE * unit);
        ImGuiText.of(link).withColor(hovered ? CATEGORY_FOOTER_LINK_HOVER : CATEGORY_FOOTER_LINK)
                .draw(dl, (rowX + NpcImGui.DISCORD_SIZE + 6) * unit, (logoY + (NpcImGui.DISCORD_SIZE - 8) / 2.0F) * unit);
    }

    // ---- Trash & Cleaning Animations ----

    private int trashX() {
        return PALETTE_W + TRASH_MARGIN;
    }

    private int trashY() {
        return height - STATUS_H - TRASH_MARGIN - Math.round(TRASH_BOTTOM_V * TRASH_SCALE);
    }

    private boolean overTrash(double mouseX, double mouseY) {
        int pad = 6;
        return dragStack != null && mouseX >= trashX() - pad && mouseX < trashX() + Math.round(TRASH_TEX_W * TRASH_SCALE) + pad
                && mouseY >= trashY() + TRASH_TOP_V * TRASH_SCALE - pad && mouseY < height - STATUS_H;
    }

    private boolean overPaletteBin(double mouseX) {
        return dragStack != null && dragLeftPalette && mouseX < PALETTE_W;
    }

    private void drawTrash(ImDrawList dl, float unit, double mouseX, double mouseY) {
        trashShownAnim.setTarget(dragStack != null || !cleaning.isEmpty() ? 1.0F : 0.0F);
        float trashShown = trashShownAnim.update();
        if (dragStack != null && mouseX >= PALETTE_W) {
            dragLeftPalette = true;
        }
        trashOpenAnim.setTarget(overTrash(mouseX, mouseY) || !cleaning.isEmpty() ? 1.0F : 0.0F);
        float trashOpen = trashOpenAnim.update();
        paletteOpenAnim.setTarget(overPaletteBin(mouseX) ? 1.0F : 0.0F);
        paletteOpenAnim.update();

        if (trashShown <= 0.0F) {
            return;
        }
        float x = trashX();
        float y = trashY() + (1.0F - trashShown) * ((TRASH_BOTTOM_V - TRASH_TOP_V) * TRASH_SCALE + TRASH_MARGIN);
        float scale = TRASH_SCALE * unit;

        dl.pushClipRect(PALETTE_W * unit, TOP_H * unit, width * unit, (height - STATUS_H) * unit, true);
        // Bin body
        ImGuiTexture body = ImGuiTextures.region(NpcImGui.TEX_TRASH,
                0.0F, TRASH_LID_V / (float) TRASH_TEX_H, 1.0F, 1.0F);
        body.draw(dl, x * unit, y * unit + TRASH_LID_V * scale,
                TRASH_TEX_W * scale, (TRASH_TEX_H - TRASH_LID_V) * scale);

        // Hinged lid rotated via Mod-Assembler's drawRotated!
        ImGuiTexture lid = ImGuiTextures.region(NpcImGui.TEX_TRASH,
                0.0F, 0.0F, 1.0F, TRASH_LID_V / (float) TRASH_TEX_H);
        float lidY = y * unit + (TRASH_LID_SEAT - 1.5F * trashOpen) * scale;
        float pivotX = TRASH_HINGE_U / TRASH_TEX_W;
        float pivotY = TRASH_HINGE_V / TRASH_LID_V;
        float angleRad = (float) Math.toRadians(-TRASH_LID_ANGLE * trashOpen);
        lid.drawRotated(dl, x * unit, lidY, TRASH_TEX_W * scale, TRASH_LID_V * scale, pivotX, pivotY, angleRad);
        dl.popClipRect();
    }

    private void drawCleaning(ImDrawList dl, float unit) {
        if (cleaning.isEmpty()) {
            return;
        }
        float trashCenterX = trashX() + TRASH_TEX_W * TRASH_SCALE / 2.0F;
        float trashCenterY = trashY() + (TRASH_TOP_V + 4) * TRASH_SCALE;
        boolean flying = false;
        dl.pushClipRect(PALETTE_W * unit, TOP_H * unit, width * unit, (height - STATUS_H) * unit, true);
        for (Flying stack : cleaning) {
            float eased = stack.tween().update();
            if (stack.tween().isFinished()) {
                continue;
            }
            flying = true;
            float startX = sx(stack.x());
            float startY = sy(stack.y());
            float curX = startX + (trashCenterX - startX) * eased;
            float curY = startY + (trashCenterY - startY) * eased;
            float scale = Math.max(0.05F, zoom * (1.0F - 0.9F * eased));
            BlockPainter.Canvas flyCanvas = BlockPainter.Canvas.atZoom(dl, curX * unit, curY * unit, scale);
            BlockPainter.drawStack(flyCanvas, stack.blocks(), 0, 0, program);
        }
        dl.popClipRect();
        if (!flying) {
            cleaning.clear();
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(NpcAssemblerContent.SOUND_SNAP.get(), 1.0F, 0.6F));
        }
    }

    // ---- Zoom & Coordinate Transforms ----

    private int sx(int canvasX) {
        return (int) Math.round(PALETTE_W + panX + canvasX * zoom);
    }

    private int sy(int canvasY) {
        return (int) Math.round(TOP_H + panY + canvasY * zoom);
    }

    private double cx(double screenX) {
        return (screenX - PALETTE_W - panX) / zoom;
    }

    private double cy(double screenY) {
        return (screenY - TOP_H - panY) / zoom;
    }

    private float[] zoomSteps() {
        double gui = minecraft == null ? 1 : minecraft.getWindow().getGuiScale();
        TreeSet<Float> steps = new TreeSet<>();
        steps.add(1.0F);
        steps.add((float) (0.5 / gui));
        for (int step = 1; step <= Mth.floor(2 * gui); step++) {
            steps.add((float) (step / gui));
        }
        steps.removeIf(value -> value < 0.3F || value > 2.0F);
        float[] out = new float[steps.size()];
        int i = 0;
        for (float z : steps) {
            out[i++] = z;
        }
        return out;
    }

    private void animateZoom() {
        if (zoomAnim.isSettled()) {
            return;
        }
        zoom = zoomAnim.updateLog();
        panX = zoomAnchorX - PALETTE_W - zoomCanvasX * zoom;
        panY = zoomAnchorY - TOP_H - zoomCanvasY * zoom;
        if (zoomAnim.isSettled() && minecraft != null) {
            double gui = minecraft.getWindow().getGuiScale();
            panX = Math.round(panX * gui) / gui;
            panY = Math.round(panY * gui) / gui;
        }
    }

    // ---- Mouse & Keyboard Input ----

    private boolean isOverFileMenu(double mouseX, double mouseY) {
        if (!menuOpen) {
            return false;
        }
        boolean onMain = mouseX >= menuX && mouseX < menuX + menuW && mouseY >= menuY && mouseY < menuY + menuH;
        boolean onSub = templatesOpen && mouseX >= subX && mouseX < subX + subW && mouseY >= subY && mouseY < subY + subH;
        return onMain || onSub;
    }

    private boolean isOverBlockMenu(double mouseX, double mouseY) {
        return !blockMenuEntries.isEmpty()
                && mouseX >= blockMenuX && mouseX < blockMenuX + blockMenuW
                && mouseY >= blockMenuY && mouseY < blockMenuY + blockMenuH;
    }

    //? if >=26.1 {
    /*@Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
    *///?} else {
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
    //?}
        if (isDebugging() && TextureDebugWindow.hovered()) {
            return true;
        }
        if (modal != null) {
            return true;
        }
        if (dragStack != null) {
            if (button == 1) {
                cancelHeldCopy();
            }
            return true;
        }
        if (!blockMenuEntries.isEmpty()) {
            if (isOverBlockMenu(mouseX, mouseY)) {
                return true; // ImGui context menu handles clicks
            }
            closeBlockMenu();
        }
        if (menuOpen) {
            if (isOverFileMenu(mouseX, mouseY)) {
                return true; // ImGui file menu handles clicks
            }
            if (mouseY >= TOP_H || mouseX < fileButtonX || mouseX >= fileButtonX + 44) {
                menuOpen = false;
                templatesOpen = false;
            }
        }
        if (mouseY < TOP_H || mouseY >= height - STATUS_H) {
            return false; // handled by top bar ImGui window or status bar
        }
        if (inspector != null && inspector.contains(mouseX, mouseY)) {
            return true; // handled by Inspector ImGui window
        }
        if (isOverSidePanels(mouseX, mouseY)) {
            return true; // handled by the side panels' ImGui windows
        }
        ImGuiTextBox.clearFocus();

        pressX = mouseX;
        pressY = mouseY;
        moved = false;
        if (categoryShift() > 0 && mouseX < categoryShift() + PALETTE_W) {
            if (button == 0 && isOnDiscordButton(mouseX, mouseY)) {
                openDiscord();
            } else if (button == 0 && mouseX < categoryPanelRight()) {
                Optional<BlockCategory> picked = categoryAt(mouseX, mouseY);
                if (picked.isPresent()) {
                    showCategory(picked.get());
                } else if (isOnBundleRow(mouseX, mouseY)) {
                    showBundle();
                }
            }
            return true;
        }
        if (mouseX < PALETTE_STRIP_W) {
            return true;
        }
        if (mouseX < PALETTE_W) {
            Optional<String> folding = button == 0 ? paletteTitleAt(mouseX, mouseY) : Optional.empty();
            if (folding.isPresent()) {
                String key = folding.get();
                if (!FOLDED_PALETTE.remove(key)) {
                    FOLDED_PALETTE.add(key);
                }
                clampPaletteScroll();
                return true;
            }
            Optional<PaletteHit> hit = paletteAt(mouseX, mouseY);
            if (hit.isPresent() && button == 1) {
                if (hit.get().pin() != null && hit.get().bundle()) {
                    openBundleMenu(hit.get().pin(), mouseX, mouseY);
                } else if (hit.get().pin() != null) {
                    openPinMenu(hit.get().pin(), mouseX, mouseY);
                } else {
                    openBlockMenu(null, hit.get().kind(), mouseX, mouseY);
                }
                return true;
            }
            if (hit.isPresent() && button == 0 && unusable(hit.get())) {
                return true;
            }
            if (hit.isPresent() && button == 0) {
                List<Program> stack = new ArrayList<>();
                if (hit.get().pin() != null) {
                    stack.addAll(hit.get().pin().copy());
                } else if (hit.get().kind() != null) {
                    Program created = Program.create(hit.get().kind());
                    BlockEditors.of(created).onCreated(created);
                    stack.add(created);
                }
                if (stack.isEmpty()) {
                    return true;
                }
                if (isNarrator()) {
                    stack.forEach(NarratorRules::adapt);
                }
                clearMulti();
                pushUndo();
                dragStack = stack;
                dragOrigin = null;
                dragLeftPalette = false;
                dragOffX = (mouseX - PALETTE_STRIP_W - PALETTE_MARGIN) * zoom;
                dragOffY = (mouseY - hit.get().y()) * zoom;
                closeInspector();
            }
            return true;
        }
        double x = cx(mouseX);
        double y = cy(mouseY);
        if (button == 1) {
            for (int i = layout.blocks.size() - 1; i >= 0; i--) {
                EditorLayout.BlockNode node = layout.blocks.get(i);
                if (node.contains(x, y)) {
                    menuPressNode = node;
                    break;
                }
            }
            menuPressCanvas = menuPressNode == null && !layout.hatContains(x, y);
        }
        if (button == 0) {
            for (int i = layout.blocks.size() - 1; i >= 0; i--) {
                EditorLayout.BlockNode node = layout.blocks.get(i);
                if (node.contains(x, y)) {
                    pressedNode = node;
                    for (EditorLayout.AnswerNode answer : layout.answers) {
                        if (answer.block() == node.block() && answer.contains(x, y)) {
                            pressedAnswer = answer;
                        }
                    }
                    return true;
                }
            }
            if (layout.hatContains(x, y)) {
                pressedHat = true;
                baseStartX = program.baseX;
                baseStartY = program.baseY;
                return true;
            }
        }
        panning = true;
        panStartX = panX;
        panStartY = panY;
        return true;
    }

    //? if >=26.1 {
    /*@Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        double mouseX = event.x();
        double mouseY = event.y();
    *///?} else {
    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
    //?}
        if (modal != null) {
            return true;
        }
        if (pressedNode == null && !pressedHat && !panning && dragStack == null) {
            return false;
        }
        if (Math.abs(mouseX - pressX) > 3 || Math.abs(mouseY - pressY) > 3) {
            moved = true;
        }
        if (dragStack != null || !moved) {
            return true;
        }
        if (pressedNode != null) {
            if (hasAltDown()) {
                pickUpCopy(pressedNode);
            } else {
                pickUp(pressedNode);
            }
            pressedNode = null;
            pressedAnswer = null;
        } else if (pressedHat) {
            program.baseX = baseStartX + (int) ((mouseX - pressX) / zoom);
            program.baseY = baseStartY + (int) ((mouseY - pressY) / zoom);
            markDirty();
        } else {
            panX = panStartX + (mouseX - pressX);
            panY = panStartY + (mouseY - pressY);
        }
        return true;
    }

    //? if >=26.1 {
    /*@Override
    public boolean mouseReleased(MouseButtonEvent event) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
    *///?} else {
    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
    //?}
        if (modal != null) {
            return true;
        }
        if (dragStack != null) {
            if (holdCopy) {
                holdCopy = false;
                return true;
            }
            drop(mouseX, mouseY);
            resetPress();
            return true;
        }
        if (!moved) {
            boolean modifier = hasShiftDown() || hasControlDown();
            if (button == 0 && !modifier && (pressedNode != null || pressedAnswer != null || pressedHat || panning)) {
                clearMulti();
            }
            if (menuPressNode != null) {
                EditorLayout.BlockNode node = menuPressNode;
                menuGrabX = pressX - sx(node.x());
                menuGrabY = pressY - sy(node.y());
                if (isMulti(node.block())) {
                    openGroupMenu(mouseX, mouseY);
                } else {
                    clearMulti();
                    openBlockMenu(node.block(), node.block().kind(), mouseX, mouseY);
                    menuBlock = node.block();
                }
            } else if (button == 0 && modifier && pressedNode != null) {
                selectMulti(pressedNode);
            } else if (menuPressCanvas) {
                openBlockMenu(null, null, mouseX, mouseY);
            } else if (pressedAnswer != null) {
                openInspector(pressedAnswer.block());
            } else if (pressedNode != null) {
                openInspector(pressedNode.block());
            } else if (pressedHat) {
                openInspector(Inspector.BASE);
            } else if (panning && (docked() || (inspector != null && inspector.popup))) {
                closeInspector();
            }
        }
        resetPress();
        //~ if >=26.1 'mouseX, mouseY, button' -> 'event'
        return super.mouseReleased(mouseX, mouseY, button);
    }

    //? if >=26.1 {
    /*// Screen had these until 1.21.8. As there, Command counts as Control on macOS.
    private static boolean hasControlDown() {
        Window window = Minecraft.getInstance().getWindow();
        return InputQuirks.REPLACE_CTRL_KEY_WITH_CMD_KEY
                ? InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_SUPER) || InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT_SUPER)
                : Minecraft.getInstance().hasControlDown();
    }

    private static boolean hasShiftDown() {
        return Minecraft.getInstance().hasShiftDown();
    }

    private static boolean hasAltDown() {
        return Minecraft.getInstance().hasAltDown();
    }
    *///?}

    private void resetPress() {
        menuPressNode = null;
        menuPressCanvas = false;
        pressedNode = null;
        pressedAnswer = null;
        pressedHat = false;
        panning = false;
        moved = false;
    }

    //? if >=1.20.2 {
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (isDebugging() && TextureDebugWindow.hovered()) {
            return true;
        }
        return handleScroll(mouseX, mouseY, scrollY);
    }
    //?} else {
    /*@Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        return handleScroll(mouseX, mouseY, delta);
    }
    *///?}

    private boolean handleScroll(double mouseX, double mouseY, double delta) {
        if (modal != null) {
            return true;
        }
        closeBlockMenu();
        if (categoryShift() > 0 && mouseX < categoryShift() + PALETTE_W) {
            return true;
        }
        if (isOverSidePanels(mouseX, mouseY)) {
            return false; // scrolled by ImGui inside the panel
        }
        if (mouseX < PALETTE_W && mouseY >= TOP_H && mouseY < height - STATUS_H) {
            paletteScrollAnim.setTarget((float) (paletteScrollAnim.target() - delta * 20.0));
            clampPaletteScroll();
            return true;
        }
        if (inspector != null && inspector.contains(mouseX, mouseY)) {
            return false; // handled by ImGui SmoothScroll inside Inspector
        }
        if (mouseX < PALETTE_W || mouseY < TOP_H || mouseY >= height - STATUS_H) {
            return false;
        }
        float[] zooms = zoomSteps();
        int step = 0;
        while (step < zooms.length - 1 && zooms[step] < zoomAnim.target() - 1.0E-4F) {
            step++;
        }
        int next = Mth.clamp(step + (delta > 0 ? 1 : -1), 0, zooms.length - 1);
        if (Mth.abs(zooms[next] - zoomAnim.target()) < 1.0E-4F) {
            return true;
        }
        zoomAnchorX = mouseX;
        zoomAnchorY = mouseY;
        zoomCanvasX = cx(mouseX);
        zoomCanvasY = cy(mouseY);
        zoomAnim.setTarget(zooms[next]);
        setStatus(Component.translatable("npc_assembler.editor.zoom", Math.round(zoomAnim.target() * 100)));
        return true;
    }

    //? if >=26.1 {
    /*@Override
    public boolean keyPressed(KeyEvent event) {
        int keyCode = event.key();
        int scanCode = event.scancode();
    *///?} else {
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
    //?}
        if (keyCode == GLFW.GLFW_KEY_F8 && Platform.INSTANCE.isDevelopmentEnvironment()) {
            textureDebug = !textureDebug;
            return true;
        }
        if (modal != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                modal = null;
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                ModalDialog m = modal;
                modal = null;
                m.onConfirm.run();
                return true;
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (dragStack != null) {
                cancelHeldCopy();
                return true;
            }
            if (!blockMenuEntries.isEmpty()) {
                closeBlockMenu();
                return true;
            }
            if (menuOpen) {
                menuOpen = false;
                templatesOpen = false;
                return true;
            }
            if (!multi.isEmpty()) {
                clearMulti();
                return true;
            }
            if (inspector != null) {
                closeInspector();
                ImGuiTextBox.clearFocus();
                return true;
            }
            if (ImGuiTextBox.anyFocused()) {
                ImGuiTextBox.clearFocus(); // leaves a side panel's text field first
                return true;
            }
            requestClose();
            return true;
        }
        if (hasControlDown() && !hasAltDown()) {
            if (isLetter(keyCode, scanCode, 'z')) {
                if (hasShiftDown()) {
                    redo();
                } else {
                    undo();
                }
                return true;
            }
            if (isLetter(keyCode, scanCode, 'y')) {
                redo();
                return true;
            }
        }
        boolean typing = (inspector != null && inspector.isTyping()) || ImGui.getIO().getWantTextInput();
        if (typing) {
            return false;
        }
        if (hasControlDown() && isLetter(keyCode, scanCode, 't')) {
            test();
            return true;
        }
        if (hasControlDown() && isLetter(keyCode, scanCode, 's')) {
            if (hasShiftDown()) {
                saveFile();
            } else {
                save();
            }
            return true;
        }
        if ((keyCode == GLFW.GLFW_KEY_DELETE || keyCode == GLFW.GLFW_KEY_BACKSPACE) && !multi.isEmpty()) {
            deleteMulti();
            return true;
        }
        if ((keyCode == GLFW.GLFW_KEY_DELETE || keyCode == GLFW.GLFW_KEY_BACKSPACE)
                && inspector != null && inspector.target instanceof Program block) {
            deleteBlock(block);
            return true;
        }
        return false;
    }

    // ---- Inspector Management ----

    private void openInspector(Object target) {
        if (inspector != null && inspector.target == target && docked(inspector)) {
            return;
        }
        closeInspector();
        pushUndo();
        inspector = new Inspector(this, target);
        updateInspectorBounds(0);
        if (inspector != null && (docked(inspector) || inspector.popup)) {
            blockRect(inspector.target).ifPresent(r -> inspector.startOpening(r[0], r[1], r[2], r[3]));
        }
    }

    void closeInspector() {
        if (inspector != null) {
            if (docked(inspector)) {
                inspector.startClosing();
                leaving.add(inspector);
            } else if (inspector.popup && blockRect(inspector.target).isPresent()) {
                int[] r = blockRect(inspector.target).get();
                inspector.startShrinking(r[0], r[1], r[2], r[3]);
                leaving.add(inspector);
            }
            inspector = null;
        }
    }

    private static boolean docked() {
        return Theme.get().panelDocked != 0;
    }

    private static boolean docked(Inspector panel) {
        return docked() && !panel.popup;
    }

    private Optional<int[]> blockRect(Object target) {
        if (target == Inspector.BASE) {
            return Optional.of(new int[]{sx(layout.hatX), sy(layout.hatY),
                    Math.round(EditorLayout.BLOCK_W * zoom), Math.round(EditorLayout.hatHeight * zoom)});
        }
        for (EditorLayout.BlockNode n : layout.blocks) {
            if (n.block() == target) {
                Program block = (Program) target;
                return Optional.of(new int[]{sx(n.x()), sy(n.y()),
                        Math.round(EditorLayout.width(block) * zoom), Math.round(EditorLayout.height(block) * zoom)});
            }
        }
        return Optional.empty();
    }

    void rebuildInspector() {
        if (inspector != null) {
            inspector.resetBuffers();
            layout = EditorLayout.of(program);
        }
    }

    private boolean updateInspectorBounds(int slideOffset) {
        if (inspector == null) {
            return false;
        }
        if (docked(inspector)) {
            if (blockRect(inspector.target).isEmpty()) {
                return false;
            }
            int margin = Theme.get().panelMargin;
            int maxH = height - STATUS_H - margin - (TOP_H + margin);
            inspector.setBounds(width - Inspector.WIDTH - margin + slideOffset, TOP_H + margin, maxH);
            return true;
        }
        int bx;
        int by;
        if (inspector.target == Inspector.BASE) {
            bx = sx(layout.hatX);
            by = sy(layout.hatY);
        } else {
            EditorLayout.BlockNode node = null;
            for (EditorLayout.BlockNode layoutNode : layout.blocks) {
                if (layoutNode.block() == inspector.target) {
                    node = layoutNode;
                }
            }
            if (node == null) {
                return false;
            }
            bx = sx(node.x());
            by = sy(node.y());
        }
        int blockW = Math.round((inspector.target instanceof Program pb ? EditorLayout.width(pb) : EditorLayout.BLOCK_W) * zoom);
        if (inspector.popup) {
            inspector.fitPopupWidth(width - PALETTE_W - 8);
            int panelW = inspector.width();
            int h = inspector.height();
            int maxH = height - STATUS_H - TOP_H - 8;
            int shownH = Math.min(h, maxH);
            int px = Mth.clamp(bx + (blockW - panelW) / 2, PALETTE_W + 4, width - panelW - 4);
            int py = by - shownH - POPUP_GAP;
            if (py < TOP_H + 4) {
                int blockH = Math.round(EditorLayout.height((Program) inspector.target) * zoom);
                py = Math.min(by + blockH + POPUP_GAP, height - STATUS_H - 4 - shownH);
            }
            inspector.setBounds(px + slideOffset, Math.max(TOP_H + 4, py), maxH);
            return true;
        }
        int panelW = inspector.width();
        int px = bx + blockW + 10;
        if (px + panelW > width - 4) {
            px = bx - panelW - 10;
        }
        px = Mth.clamp(px, PALETTE_W + 4, width - panelW - 4);
        int maxH = height - STATUS_H - TOP_H - 8;
        int py = Math.max(TOP_H + 4, Math.min(by, height - STATUS_H - 4 - Math.min(inspector.height(), maxH)));
        inspector.setBounds(px + slideOffset, py, maxH);
        return true;
    }

    // ---- Palette Helpers ----

    private static int pinEntryH(BlockPin pin) {
        if (!pin.hasData()) {
            return pin.kind().map(EditorScreen::entryH).orElse(PALETTE_ENTRY_H);
        }
        List<Program> blocks = pin.blocks();
        if (blocks.size() == 1 && blocks.get(0) instanceof SlotValue) {
            return EditorLayout.SLOT_VALUE_H;
        }
        if (blocks.size() == 1 && blocks.get(0) instanceof ValueBlock<?>) {
            return valueEntryH(blocks.get(0).kind());
        }
        return PALETTE_ENTRY_H + (blocks.size() > 1 ? DATA_PIN_PILE : 0);
    }

    private static int pinStep(BlockPin pin) {
        if (!pin.hasData()) {
            return pin.kind().map(EditorScreen::entryStep).orElse(PALETTE_ENTRY_H + BLOCK_ROW_GAP);
        }
        List<Program> blocks = pin.blocks();
        int gap = blocks.size() == 1 && blocks.get(0) instanceof ValueBlock<?> ? VALUE_ROW_GAP : BLOCK_ROW_GAP;
        return pinEntryH(pin) + gap;
    }

    private static int entryH(BlockKind kind) {
        Optional<Program> sample = preview(kind);
        if (sample.isPresent()) {
            return previewEntryH(sample.get());
        }
        if (isSlotKind(kind)) {
            return EditorLayout.SLOT_VALUE_H;
        }
        return isValueKind(kind) ? valueEntryH(kind) : PALETTE_ENTRY_H;
    }

    private static final Set<String> FOLDED_PALETTE = new HashSet<>();
    private static final String PINNED_KEY = "npc_assembler.editor.palette.pinned";
    private static final String BUNDLE_KEY = "npc_assembler.editor.palette.bundle";

    private enum SectionKind { CATEGORY, PINNED, BUNDLE }
    private record PaletteSection(String key, SectionKind kind, List<BlockKind> kinds, List<BlockPin> pins) {}
    private record PaletteHit(@Nullable BlockKind kind, @Nullable BlockPin pin, int y, boolean bundle) {
        PaletteHit(BlockKind kind, int y) {
            this(kind, null, y, false);
        }
    }

    private int shownNoticeHeight(PaletteSection section) {
        if (FOLDED_PALETTE.contains(section.key()) || section.kind() != SectionKind.BUNDLE || bundleNoticeHeight <= 0) {
            return 0;
        }
        return bundleNoticeHeight + NOTICE_GAP;
    }

    private static List<BlockKind> shownKinds(PaletteSection section) {
        return FOLDED_PALETTE.contains(section.key()) ? List.of() : section.kinds();
    }

    private static List<BlockPin> shownPins(PaletteSection section) {
        return FOLDED_PALETTE.contains(section.key()) ? List.of() : section.pins();
    }

    private static int pinsHeight(List<BlockPin> pins) {
        int h = 0;
        for (BlockPin pin : pins) {
            h += pinStep(pin);
        }
        return h;
    }

    private Optional<String> paletteTitleAt(double mouseX, double mouseY) {
        mouseX -= PALETTE_STRIP_W;
        if (mouseY < TOP_H + PALETTE_LIST_TOP_OFFSET || mouseY >= paletteListBottom()
                || mouseX < 4 || mouseX >= PALETTE_CONTENT_W - 4) {
            return Optional.empty();
        }
        int y = TOP_H + PALETTE_CONTENT_TOP_OFFSET - paletteScroll;
        for (PaletteSection section : paletteSections()) {
            y += PALETTE_CATEGORY_MARGIN;
            if (mouseY >= y - 2 && mouseY < y + 10) {
                return Optional.of(section.key());
            }
            y += PALETTE_CATEGORY_H + shownNoticeHeight(section) + pinsHeight(shownPins(section)) + kindsHeight(shownKinds(section));
        }
        return Optional.empty();
    }

    private static List<PaletteSection> paletteSections() {
        List<PaletteSection> shown = new ArrayList<>();
        if (bundleShown()) {
            shown.add(new PaletteSection(BUNDLE_KEY, SectionKind.BUNDLE, List.of(), BundleBlocks.pins()));
            return shown;
        }
        List<BlockPin> pinned = PinnedBlocks.pins();
        if (!pinned.isEmpty()) {
            shown.add(new PaletteSection(PINNED_KEY, SectionKind.PINNED, List.of(), pinned));
        }
        Optional<BlockCategory> current = shownCategory();
        if (current.isEmpty()) {
            return shown;
        }
        BlockCategory category = current.get();
        List<BlockKind> loose = new ArrayList<>();
        Map<BlockSubcategory, List<BlockKind>> groups = new LinkedHashMap<>();
        for (BlockKind kind : category.kinds()) {
            if (kind.subcategory == null) {
                loose.add(kind);
            } else {
                groups.computeIfAbsent(kind.subcategory, sub -> new ArrayList<>()).add(kind);
            }
        }
        if (!loose.isEmpty() || groups.isEmpty()) {
            shown.add(new PaletteSection(category.translationKey(), SectionKind.CATEGORY, loose, List.of()));
        }
        List<BlockSubcategory> subs = new ArrayList<>(groups.keySet());
        subs.sort(Comparator.comparingInt(BlockSubcategory::weight).reversed());
        for (BlockSubcategory sub : subs) {
            shown.add(new PaletteSection(sub.translationKey(), SectionKind.CATEGORY, groups.get(sub), List.of()));
        }
        return shown;
    }

    private static @Nullable String shownCategoryKey;

    private static List<BlockCategory> paletteCategories() {
        List<BlockCategory> categories = new ArrayList<>();
        for (BlockCategory category : BlockCategory.all()) {
            if (!category.kinds().isEmpty()) {
                categories.add(category);
            }
        }
        return categories;
    }

    private static Optional<BlockCategory> shownCategory() {
        if (bundleShown()) {
            return Optional.empty();
        }
        return shownCategory(paletteCategories());
    }

    private static Optional<BlockCategory> shownCategory(List<BlockCategory> categories) {
        if (bundleShown()) {
            return Optional.empty();
        }
        for (BlockCategory category : categories) {
            if (category.translationKey().equals(shownCategoryKey)) {
                return Optional.of(category);
            }
        }
        return categories.isEmpty() ? Optional.empty() : Optional.of(categories.get(0));
    }

    private static boolean bundleShown() {
        return BUNDLE_KEY.equals(shownCategoryKey);
    }

    private void showBundle() {
        showCategory(BUNDLE_KEY);
    }

    private void showCategory(BlockCategory category) {
        showCategory(category.translationKey());
    }

    private void showCategory(String key) {
        shownCategoryKey = key;
        FOLDED_PALETTE.remove(shownCategoryKey);
        paletteScrollAnim.jumpTo(0.0F);
        paletteScroll = 0;
        clampPaletteScroll();
        categoriesOpen = false;
        categoriesLocked = true;
    }

    private int categoryShift() {
        return Math.round(categoriesShownAnim.value() * (CATEGORY_PANEL_W - PALETTE_STRIP_W));
    }

    private int categoryPanelRight() {
        return Math.round(categoriesShownAnim.value() * CATEGORY_PANEL_W);
    }

    private void updateCategoryPanel(double mouseX, double mouseY, boolean active) {
        int shift = categoryShift();
        boolean inBar = active && mouseY >= TOP_H && mouseY < height - STATUS_H;
        boolean onStrip = inBar && mouseX >= shift && mouseX < shift + PALETTE_STRIP_W;
        boolean onPanel = inBar && mouseX >= 0 && mouseX < categoryPanelRight();
        if (!onStrip && categoryPanelRight() == 0) {
            categoriesLocked = false;
        }
        if (!active || dragStack != null || menuOpen || modal != null || !blockMenuEntries.isEmpty()) {
            categoriesOpen = false;
        } else if (onStrip && !categoriesLocked) {
            if (!categoriesOpen) {
                categoriesAnchorY = (int) mouseY;
            }
            categoriesOpen = true;
        } else if (!onStrip && !onPanel) {
            categoriesOpen = false;
        }
    }

    private int discordButtonY() {
        return height - STATUS_H - 5 - NpcImGui.DISCORD_SIZE;
    }

    private boolean isOnDiscordButton(double mouseX, double mouseY) {
        if (categoryPanelRight() <= 0) {
            return false;
        }
        int left = categoryPanelRight() - CATEGORY_PANEL_W + DISCORD_BUTTON_X;
        int top = discordButtonY();
        return mouseX >= left && mouseX < left + discordButtonW && mouseY >= top && mouseY < top + NpcImGui.DISCORD_SIZE;
    }

    private void openDiscord() {
        defer(() -> Minecraft.getInstance().setScreen(new ConfirmLinkScreen(open -> {
            if (open) {
                Util.getPlatform().openUri(DISCORD_URL);
            }
            Minecraft.getInstance().setScreen(this);
        }, DISCORD_URL, true)));
    }

    private int categoryListTop(List<BlockCategory> categories) {
        int listH = (categories.size() + 1) * CATEGORY_ROW_H + BUNDLE_SEPARATOR_H;
        int top = categoriesAnchorY - listH / 2;
        return Math.max(TOP_H + 22, Math.min(top, height - STATUS_H - CATEGORY_FOOTER_H - 4 - listH));
    }

    private boolean isOnBundleRow(double mouseX, double mouseY) {
        List<BlockCategory> categories = paletteCategories();
        return isOnBundleRow(categories, categoryListTop(categories), mouseX, mouseY);
    }

    private boolean isOnBundleRow(List<BlockCategory> categories, int listTop, double mouseX, double mouseY) {
        int x = categoryPanelRight() - CATEGORY_PANEL_W;
        if (categoryPanelRight() <= 0 || mouseX < x + 4 || mouseX >= x + CATEGORY_PANEL_W - 6
                || mouseY >= height - STATUS_H - CATEGORY_FOOTER_H) {
            return false;
        }
        int y = listTop + categories.size() * CATEGORY_ROW_H + BUNDLE_SEPARATOR_H;
        return mouseY >= y && mouseY < y + CATEGORY_ROW_H;
    }

    private Optional<BlockCategory> categoryAt(double mouseX, double mouseY) {
        List<BlockCategory> categories = paletteCategories();
        return categoryAt(categories, categoryListTop(categories), mouseX, mouseY);
    }

    private Optional<BlockCategory> categoryAt(List<BlockCategory> categories, int listTop, double mouseX, double mouseY) {
        int x = categoryPanelRight() - CATEGORY_PANEL_W;
        if (categoryPanelRight() <= 0 || mouseX < x + 4 || mouseX >= x + CATEGORY_PANEL_W - 6
                || mouseY >= height - STATUS_H - CATEGORY_FOOTER_H) {
            return Optional.empty();
        }
        int y = listTop;
        for (BlockCategory category : categories) {
            if (mouseY >= y && mouseY < y + CATEGORY_ROW_H) {
                return Optional.of(category);
            }
            y += CATEGORY_ROW_H;
        }
        return Optional.empty();
    }

    private int paletteHeight(List<PaletteSection> sections) {
        int h = 4;
        for (PaletteSection section : sections) {
            h += PALETTE_CATEGORY_MARGIN + PALETTE_CATEGORY_H + shownNoticeHeight(section)
                    + pinsHeight(shownPins(section)) + kindsHeight(shownKinds(section));
        }
        return h;
    }

    private void clampPaletteScroll() {
        clampPaletteScroll(paletteHeight(paletteSections()));
    }

    private void clampPaletteScroll(int content) {
        int shown = paletteListBottom() - TOP_H - PALETTE_LIST_TOP_OFFSET;
        int max = Math.max(0, content - shown);
        float clampedTarget = Mth.clamp(paletteScrollAnim.target(), 0.0F, max);
        paletteScrollAnim.setTarget(clampedTarget);
        if (paletteScrollAnim.value() > max) {
            paletteScrollAnim.jumpTo(max);
        } else if (paletteScrollAnim.value() < 0.0F) {
            paletteScrollAnim.jumpTo(0.0F);
        }
        paletteScroll = Math.round(paletteScrollAnim.value());
    }

    private Optional<PaletteHit> paletteAt(double mouseX, double mouseY) {
        mouseX -= PALETTE_STRIP_W;
        if (mouseY < TOP_H + PALETTE_LIST_TOP_OFFSET || mouseY >= paletteListBottom()) {
            return Optional.empty();
        }
        int y = TOP_H + PALETTE_CONTENT_TOP_OFFSET - paletteScroll;
        for (PaletteSection section : paletteSections()) {
            boolean isBundle = section.kind() == SectionKind.BUNDLE;
            y += PALETTE_CATEGORY_MARGIN + PALETTE_CATEGORY_H + shownNoticeHeight(section);
            for (BlockPin pin : shownPins(section)) {
                if (mouseX >= PALETTE_MARGIN && mouseX < PALETTE_CONTENT_W - PALETTE_MARGIN
                        && mouseY >= y && mouseY < y + pinEntryH(pin)) {
                    if (pin.hasData()) {
                        return Optional.of(new PaletteHit(null, pin, y, isBundle));
                    }
                    int hitY = y;
                    return pin.kind().map(kind -> new PaletteHit(kind, null, hitY, isBundle));
                }
                y += pinStep(pin);
            }
            for (BlockKind kind : shownKinds(section)) {
                int entryH = entryH(kind);
                if (mouseX >= PALETTE_MARGIN && mouseX < PALETTE_CONTENT_W - PALETTE_MARGIN
                        && mouseY >= y && mouseY < y + entryH) {
                    return Optional.of(new PaletteHit(kind, y));
                }
                y += entryStep(kind);
            }
        }
        return Optional.empty();
    }

    // ---- Drag, Drop & Snap ----

    private void pickUp(EditorLayout.BlockNode node) {
        clearMulti();
        pushUndo();
        dragOrigin = program.toJson();
        if (node.hole() != null) {
            node.hole().owner().setInput(node.hole().setting().key(), null);
            dragStack = new ArrayList<>(List.of(node.block()));
            dragLeftPalette = true;
            dragOffX = pressX - sx(node.x());
            dragOffY = pressY - sy(node.y());
            closeInspector();
            layout = EditorLayout.of(program);
            return;
        }
        List<Program> list = node.list();
        List<Program> tail = list.subList(node.index(), list.size());
        dragStack = new ArrayList<>(tail);
        dragLeftPalette = true;
        tail.clear();
        program.loose.removeIf(stack -> stack.blocks.isEmpty());
        dragOffX = pressX - sx(node.x());
        dragOffY = pressY - sy(node.y());
        closeInspector();
        layout = EditorLayout.of(program);
    }

    private void pickUpCopy(EditorLayout.BlockNode node) {
        clearMulti();
        pushUndo();
        Program copy = node.block().duplicate();
        dragStack = new ArrayList<>(List.of(copy));
        dragLeftPalette = true;
        dragOrigin = null;
        dragOffX = pressX - sx(node.x());
        dragOffY = pressY - sy(node.y());
        closeInspector();
    }

    private void drop(double mouseX, double mouseY) {
        boolean trash = overTrash(mouseX, mouseY) || overPaletteBin(mouseX);
        List<Program> stack = dragStack;
        String origin = dragOrigin;
        dragStack = null;
        dragOrigin = null;
        if (trash) {
            markDirty();
            setStatus(KeyIcons.translate("npc_assembler.editor.deleted"));
            return;
        }
        if (mouseX < PALETTE_W) {
            if (origin != null) {
                program = NpcProgram.fromJson(origin);
                variableLocks = null;
            }
            if (!undo.isEmpty() && undo.peek().equals(program.toJson())) {
                undo.pop();
            }
            layout = EditorLayout.of(program);
            return;
        }
        if (stack == null) {
            return;
        }
        // a copied (or pinned) Trigger block: it becomes a trigger the NPC does not have yet, if there is one left
        if (origin == null && !stack.isEmpty() && stack.get(0) instanceof TriggerBlock added
                && !TriggerEditors.makeUnique(program, added.trigger)) {
            if (!undo.isEmpty() && undo.peek().equals(program.toJson())) {
                undo.pop();
            }
            layout = EditorLayout.of(program);
            setWarning(Component.translatable("npc_assembler.editor.all_triggers_used"));
            return;
        }
        if (origin == null && !stack.isEmpty() && stack.get(0) instanceof AppendixStart added) {
            AppendixEditors.makeUnique(program, added);
        }
        layout = EditorLayout.of(program);
        Optional<ValueSnap> snap = findHole(mouseX, mouseY, stack).filter(ValueSnap::fits);
        Optional<EditorLayout.DropTarget> target = findTarget(mouseX, mouseY, stack);
        boolean snappedIntoHole = false;
        if (snap.isPresent()) {
            ValueBlock<?> value = (ValueBlock<?>) stack.get(0);
            EditorLayout.BlockNode wrapNode = snap.get().wrap();
            EditorLayout.HoleNode hole = snap.get().hole();
            if (wrapNode != null) {
                wrapInNot((NotValue) value, wrapNode);
            } else if (hole != null) {
                ValueBlock<?> replaced = hole.owner().input(hole.setting().key());
                hole.owner().setInput(hole.setting().key(), value);
                if (replaced != null) {
                    program.loose.add(new NpcProgram.LooseStack(hole.x() + UNSNAP_OFFSET, hole.y() + hole.h() + UNSNAP_OFFSET,
                            new ArrayList<>(List.of(replaced))));
                }
            }
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(
                    NpcAssemblerContent.SOUND_SNAP.get(), 1.0F, 0.8F));
            fixAutoCoordinates();
            snappedIntoHole = true;
        } else if (target.isPresent()) {
            target.get().list().addAll(target.get().index(), stack);
            if (target.get().above() != null) {
                target.get().above().x = target.get().x();
                target.get().above().y -= EditorLayout.stackHeight(stack);
            }
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(
                    NpcAssemblerContent.SOUND_SNAP.get(), 1.0F, 0.8F));
        } else {
            int x = (int) cx(mouseX - dragOffX);
            int y = (int) cy(mouseY - dragOffY);
            program.loose.add(new NpcProgram.LooseStack(x, y, stack));
        }
        markDirty();
        layout = EditorLayout.of(program);
        if (snappedIntoHole && inspector != null) {
            rebuildInspector();
        }
    }

    private Optional<EditorLayout.DropTarget> findTarget(double mouseX, double mouseY) {
        if (dragStack == null || mouseX < PALETTE_W || overTrash(mouseX, mouseY)) {
            return Optional.empty();
        }
        return findTarget(mouseX, mouseY, dragStack);
    }

    private Optional<EditorLayout.DropTarget> findTarget(double mouseX, double mouseY, List<Program> stack) {
        // a Trigger or Appendix start block heads its own stack: it never snaps into another
        if (isValueStack(stack) || stack.stream().anyMatch(block -> block instanceof HeadBlock)) {
            return Optional.empty();
        }
        double topX = cx(mouseX - dragOffX);
        double topY = cy(mouseY - dragOffY);
        boolean endsWithCap = !stack.isEmpty() && stack.get(stack.size() - 1).isCap();
        EditorLayout.DropTarget best = null;
        double bestDistance = SNAP_DISTANCE * SNAP_DISTANCE;
        int stackH = EditorLayout.stackHeight(stack);
        for (EditorLayout.DropTarget target : layout.targets) {
            if (endsWithCap && target.index() < target.list().size()) {
                continue;
            }
            double dx = topX - target.x();
            double dy = target.above() != null ? topY + stackH - target.y() : topY - target.y();
            double distance = dx * dx + dy * dy;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = target;
            }
        }
        return Optional.ofNullable(best);
    }

    // ---- Context Menus & Modals ----

    private void openBlockMenu(@Nullable Program block, @Nullable BlockKind kind, double mouseX, double mouseY) {
        List<MenuEntry> entries = new ArrayList<>();
        if (block != null) {
            entries.add(new MenuEntry(Component.translatable("npc_assembler.editor.menu.copy"), false, () -> copyBlock(block)));
        }
        if (kind == null) {
            entries.add(new MenuEntry(Component.translatable("npc_assembler.editor.menu.clean_canvas"), true, this::cleanCanvas));
        } else {
            boolean pinned = PinnedBlocks.isPinned(kind);
            entries.add(new MenuEntry(Component.translatable(pinned ? "npc_assembler.editor.menu.unpin" : "npc_assembler.editor.menu.pin"),
                    false, () -> togglePin(kind)));
        }
        if (block != null) {
            entries.add(new MenuEntry(Component.translatable("npc_assembler.editor.menu.pin_data"), false,
                    () -> pinData(List.of(block.duplicate()))));
            entries.add(new MenuEntry(Component.translatable("npc_assembler.editor.menu.bundle_add"), false,
                    () -> bundleData(List.of(block.duplicate()))));
        } else if (kind != null) {
            boolean bundled = BundleBlocks.contains(kind);
            entries.add(new MenuEntry(Component.translatable(bundled ? "npc_assembler.editor.menu.bundle_remove" : "npc_assembler.editor.menu.bundle_add"),
                    false, () -> toggleBundle(kind)));
        }
        if (block != null) {
            entries.add(new MenuEntry(Component.translatable("npc_assembler.editor.menu.delete"), true, () -> deleteBlock(block)));
        }
        openMenu(entries, mouseX, mouseY);
    }

    private void openGroupMenu(double mouseX, double mouseY) {
        List<Program> roots = multiRoots();
        int stackCount = groupStackSize(roots);
        List<MenuEntry> entries = new ArrayList<>();
        if (stackCount > 0) {
            entries.add(new MenuEntry(Component.translatable("npc_assembler.editor.menu.copy_selection", stackCount), false,
                    () -> holdCopy(groupStack(roots))));
            entries.add(new MenuEntry(Component.translatable("npc_assembler.editor.menu.pin_selection", stackCount), false,
                    () -> pinData(groupStack(roots))));
            entries.add(new MenuEntry(Component.translatable("npc_assembler.editor.menu.bundle_add_selection", stackCount), false,
                    () -> bundleData(groupStack(roots))));
        }
        entries.add(new MenuEntry(Component.translatable("npc_assembler.editor.menu.delete_selection", roots.size()),
                true, this::deleteMulti));
        openMenu(entries, mouseX, mouseY);
    }

    private void openPinMenu(BlockPin pin, double mouseX, double mouseY) {
        List<MenuEntry> entries = new ArrayList<>();
        entries.add(new MenuEntry(Component.translatable("npc_assembler.editor.menu.rename"), false, () -> renamePin(pin)));
        entries.add(new MenuEntry(Component.translatable("npc_assembler.editor.menu.unpin"), false, () -> {
            PinnedBlocks.unpin(pin);
            clampPaletteScroll();
            setStatus(Component.translatable("npc_assembler.editor.unpinned"));
        }));
        if (!BundleBlocks.contains(pin)) {
            entries.add(new MenuEntry(Component.translatable("npc_assembler.editor.menu.bundle_add"), false, () -> {
                BundleBlocks.add(pin);
                setStatus(Component.translatable("npc_assembler.editor.bundled"));
            }));
        }
        openMenu(entries, mouseX, mouseY);
    }

    private void openBundleMenu(BlockPin pin, double mouseX, double mouseY) {
        openMenu(List.of(
                new MenuEntry(Component.translatable("npc_assembler.editor.menu.rename"), false, () -> renameBundled(pin)),
                new MenuEntry(Component.translatable("npc_assembler.editor.menu.bundle_remove"), false, () -> {
                    BundleBlocks.remove(pin);
                    setStatus(Component.translatable("npc_assembler.editor.unbundled"));
                })), mouseX, mouseY);
    }

    private void askPinName(String titleKey, String confirmKey, String initial, Consumer<String> onConfirm) {
        ModalDialog[] ref = new ModalDialog[1];
        ref[0] = new ModalDialog(
                Component.translatable(titleKey), true, initial, BlockPin.MAX_NAME_LENGTH,
                Component.translatable(confirmKey), false,
                () -> onConfirm.accept(ref[0].input.get().strip()),
                Component.translatable("npc_assembler.editor.cancel"));
        showModal(ref[0]);
    }

    private void showModal(ModalDialog next) {
        modal = next;
        menuOpen = false;
        templatesOpen = false;
        closeBlockMenu();
        ImGuiTextBox.clearFocus();
    }

    private void bundleData(List<Program> blocks) {
        if (blocks.isEmpty()) {
            return;
        }
        if (BundleBlocks.containsData(blocks)) {
            setStatus(Component.translatable("npc_assembler.editor.already_bundled"));
            return;
        }
        askPinName("npc_assembler.editor.bundle_name", "npc_assembler.editor.bundle_confirm",
                dataPinLabel(blocks).getString(), name -> {
                    BundleBlocks.addData(blocks, name);
                    setStatus(Component.translatable("npc_assembler.editor.bundled"));
                });
    }

    private void renameBundled(BlockPin pin) {
        String initial = pin.name().isEmpty() ? dataPinLabel(pin.blocks()).getString() : pin.name();
        askPinName("npc_assembler.editor.bundle_name", "npc_assembler.editor.pin_rename_confirm",
                initial, name -> BundleBlocks.rename(pin, name));
    }

    private void toggleBundle(BlockKind kind) {
        if (BundleBlocks.contains(kind)) {
            BundleBlocks.remove(kind);
            setStatus(Component.translatable("npc_assembler.editor.unbundled"));
        } else {
            BundleBlocks.add(kind);
            setStatus(Component.translatable("npc_assembler.editor.bundled"));
        }
    }

    private void openMenu(List<MenuEntry> entries, double mouseX, double mouseY) {
        closeBlockMenu();
        menuOpen = false;
        templatesOpen = false;
        blockMenuEntries = List.copyOf(entries);
        blockMenuTween = Tween.of(0.0F, 1.0F, BLOCK_MENU_ANIMATION_SEC, Easing.CUBIC_OUT);
        int textW = 0;
        for (MenuEntry entry : entries) {
            textW = Math.max(textW, font.width(entry.label()));
        }
        blockMenuW = Math.max(64, textW + 16 + MENU_PAD * 2);
        blockMenuH = MENU_PAD * 2 + entries.size() * MENU_ROW_STEP - 2;
        int x = (int) mouseX;
        int y = (int) mouseY;
        if (x + blockMenuW > width - 2) {
            x -= blockMenuW;
        }
        if (y + blockMenuH > height - STATUS_H - 2) {
            y -= blockMenuH;
        }
        blockMenuX = Mth.clamp(x, 2, Math.max(2, width - blockMenuW - 2));
        blockMenuY = Mth.clamp(y, TOP_H + 2, Math.max(TOP_H + 2, height - STATUS_H - blockMenuH - 2));
    }

    private void pinData(List<Program> blocks) {
        if (blocks.isEmpty()) {
            return;
        }
        if (PinnedBlocks.isDataPinned(blocks)) {
            setStatus(Component.translatable("npc_assembler.editor.already_pinned"));
            return;
        }
        askPinName("npc_assembler.editor.pin_name", "npc_assembler.editor.pin_confirm",
                dataPinLabel(blocks).getString(), name -> {
                    PinnedBlocks.pinData(blocks, name);
                    clampPaletteScroll();
                    setStatus(Component.translatable("npc_assembler.editor.pinned_data"));
                });
    }

    private void renamePin(BlockPin pin) {
        String initial = pin.name().isEmpty() ? dataPinLabel(pin.blocks()).getString() : pin.name();
        askPinName("npc_assembler.editor.pin_name", "npc_assembler.editor.pin_rename_confirm",
                initial, name -> PinnedBlocks.rename(pin, name));
    }

    private static Component dataPinLabel(List<Program> blocks) {
        Component name = Component.translatable(blocks.get(0).kind().translationKey());
        return blocks.size() > 1 ? Component.translatable("npc_assembler.editor.palette.pinned_group", name, blocks.size() - 1) : name;
    }

    // ---- Multi-selection ----

    private boolean isMulti(Program block) {
        for (Program selected : multi) {
            if (selected == block) {
                return true;
            }
        }
        return false;
    }

    private void clearMulti() {
        multi.clear();
        multiRange.clear();
        multiAnchor = null;
    }

    private void selectMulti(EditorLayout.BlockNode node) {
        Program block = node.block();
        if (multi.isEmpty() && inspector != null && inspector.target instanceof Program current && current != block) {
            multi.add(current);
            multiAnchor = current;
        }
        closeInspector();
        if (hasShiftDown() && !hasControlDown() && multiAnchor != null && multiAnchor != block && node.hole() == null) {
            for (EditorLayout.BlockNode anchor : layout.blocks) {
                if (anchor.block() == multiAnchor && anchor.hole() == null && anchor.list() == node.list()) {
                    for (Program previous : multiRange) {
                        multi.removeIf(selected -> selected == previous);
                    }
                    multiRange.clear();
                    int from = Math.min(anchor.index(), node.index());
                    int to = Math.max(anchor.index(), node.index());
                    for (int i = from; i <= to && i < node.list().size(); i++) {
                        Program entry = node.list().get(i);
                        if (!isMulti(entry)) {
                            multi.add(entry);
                            multiRange.add(entry);
                        }
                    }
                    showMultiStatus();
                    return;
                }
            }
        }
        multiRange.clear();
        if (isMulti(block)) {
            if (hasControlDown()) {
                multi.removeIf(selected -> selected == block);
                if (multi.isEmpty()) {
                    multiAnchor = null;
                } else if (multiAnchor == block) {
                    multiAnchor = multi.get(multi.size() - 1);
                }
            } else {
                multiAnchor = block;
            }
        } else {
            multi.add(block);
            multiAnchor = block;
        }
        showMultiStatus();
    }

    private void showMultiStatus() {
        if (!multi.isEmpty()) {
            setStatus(KeyIcons.translate("npc_assembler.editor.selection_hint", multi.size()));
        }
    }

    private void pruneMulti() {
        if (multi.isEmpty()) {
            return;
        }
        Set<Program> shown = Collections.newSetFromMap(new IdentityHashMap<>());
        for (EditorLayout.BlockNode node : layout.blocks) {
            shown.add(node.block());
        }
        multi.removeIf(block -> !shown.contains(block));
        multiRange.removeIf(block -> !shown.contains(block));
        if (multiAnchor != null && !shown.contains(multiAnchor)) {
            multiAnchor = multi.isEmpty() ? null : multi.get(multi.size() - 1);
        }
    }

    private List<Program> multiRoots() {
        Set<Program> inside = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Program block : multi) {
            collectInside(block, inside);
        }
        Set<Program> added = Collections.newSetFromMap(new IdentityHashMap<>());
        List<Program> roots = new ArrayList<>();
        for (EditorLayout.BlockNode node : layout.blocks) {
            Program block = node.block();
            if (isMulti(block) && !inside.contains(block) && added.add(block)) {
                roots.add(block);
            }
        }
        return roots;
    }

    private static void collectInside(Program block, Set<Program> found) {
        for (int i = 0; i < block.branchCount(); i++) {
            for (Program child : block.branch(i)) {
                found.add(child);
                collectInside(child, found);
            }
        }
        for (ExternalSetting<?> setting : block.externalSettings()) {
            ValueBlock<?> value = block.input(setting.key());
            if (value != null) {
                found.add(value);
                collectInside(value, found);
            }
        }
    }

    // (Trigger and Appendix start blocks are left out: they only go at the top of a stack of their own)
    private static int groupStackSize(List<Program> roots) {
        int count = 0;
        boolean hasCap = false;
        for (Program block : roots) {
            if (block instanceof ValueBlock<?> || block instanceof HeadBlock) {
                continue;
            }
            if (block.isCap()) {
                hasCap = true;
            } else {
                count++;
            }
        }
        if (hasCap) {
            count++;
        }
        return count == 0 && roots.size() == 1 ? 1 : count;
    }

    private static List<Program> groupStack(List<Program> roots) {
        List<Program> stack = new ArrayList<>();
        Program cap = null;
        for (Program block : roots) {
            if (block instanceof ValueBlock<?> || block instanceof HeadBlock) {
                continue;
            }
            if (block.isCap()) {
                cap = block;
            } else {
                stack.add(block.duplicate());
            }
        }
        if (cap != null) {
            stack.add(cap.duplicate());
        }
        if (stack.isEmpty() && roots.size() == 1) {
            stack.add(roots.get(0).duplicate());
        }
        return stack;
    }

    private void deleteMulti() {
        List<Program> roots = multiRoots();
        if (roots.isEmpty()) {
            clearMulti();
            return;
        }
        pushUndo();
        for (Program block : roots) {
            for (EditorLayout.BlockNode node : layout.blocks) {
                if (node.block() == block) {
                    if (node.hole() != null) {
                        node.hole().owner().setInput(node.hole().setting().key(), null);
                    } else {
                        node.list().removeIf(candidate -> candidate == block);
                    }
                    break;
                }
            }
        }
        program.loose.removeIf(stack -> stack.blocks.isEmpty());
        clearMulti();
        closeInspector();
        markDirty();
        layout = EditorLayout.of(program);
        setStatus(KeyIcons.translate("npc_assembler.editor.deleted"));
    }

    private void cleanCanvas() {
        // the stacks under Trigger blocks and the appendices run, so they are not loose blocks: they stay
        List<NpcProgram.LooseStack> clean = program.loose.stream()
                .filter(stack -> !HeadBlock.heads(stack))
                .toList();
        if (clean.isEmpty()) {
            return;
        }
        pushUndo();
        closeInspector();
        cleaning.clear();
        for (int i = 0; i < clean.size(); i++) {
            NpcProgram.LooseStack loose = clean.get(i);
            Tween t = Tween.of(0.0F, 1.0F, CLEAN_SEC, Easing.QUAD_IN).withDelay(i * CLEAN_STAGGER_SEC);
            cleaning.add(new Flying(new ArrayList<>(loose.blocks), loose.x, loose.y, t));
        }
        program.loose.removeAll(clean);
        markDirty();
        layout = EditorLayout.of(program);
        pruneMulti();
        setStatus(KeyIcons.translate("npc_assembler.editor.canvas_cleaned"));
    }

    private void closeBlockMenu() {
        blockMenuEntries = List.of();
        menuBlock = null;
    }

    private void copyBlock(Program block) {
        holdCopy(List.of(block.duplicate()));
    }

    private void holdCopy(List<Program> copies) {
        clearMulti();
        pushUndo();
        dragStack = new ArrayList<>(copies);
        dragOrigin = null;
        dragLeftPalette = true;
        dragOffX = menuGrabX;
        dragOffY = menuGrabY;
        holdCopy = true;
        closeInspector();
        setStatus(KeyIcons.translate("npc_assembler.editor.copy_hint"));
    }

    private void cancelHeldCopy() {
        dragStack = null;
        holdCopy = false;
        if (!undo.isEmpty() && undo.peek().equals(program.toJson())) {
            undo.pop();
        }
        resetPress();
    }

    // ---- Kind Caching & Value Holes ----

    private static final Map<BlockKind, Boolean> VALUE_KINDS = new HashMap<>();
    private static final Map<BlockKind, Optional<Program>> PREVIEWS = new HashMap<>();
    private static final Map<BlockKind, Integer> VALUE_ENTRY_H = new HashMap<>();
    private static final Map<BlockKind, Boolean> SLOT_KINDS = new HashMap<>();

    static void warmKindCaches() {
        for (BlockKind kind : NpcAssemblerRegistries.BLOCK_KINDS) {
            isValueKind(kind);
            preview(kind);
            valueEntryH(kind);
            isSlotKind(kind);
        }
    }

    static boolean isValueKind(BlockKind kind) {
        return VALUE_KINDS.computeIfAbsent(kind, type -> type.create() instanceof ValueBlock<?>);
    }

    private static float previewScale(Program preview) {
        if (!(preview instanceof ValueBlock<?> value)) {
            return 1.0F;
        }
        float fit = Math.min(1.0F, PALETTE_INNER_W / (float) EditorLayout.valueWidth(value));
        return fit;
    }

    private static int previewEntryH(Program preview) {
        return Mth.ceil(BlockPainter.previewHeight(preview) * previewScale(preview));
    }

    private static Optional<Program> preview(BlockKind kind) {
        return PREVIEWS.computeIfAbsent(kind, type -> {
            Program block = type.create();
            boolean inline = block instanceof InlineValue<?> && !(block instanceof DataValue || block instanceof ScoreboardValue
                    || block instanceof EntityPositionValue || block instanceof GetVariable);
            return inline || block instanceof IfCondition || block instanceof Loop ? Optional.of(block) : Optional.empty();
        });
    }

    private static int valueEntryH(BlockKind kind) {
        return VALUE_ENTRY_H.computeIfAbsent(kind, type -> type.create() instanceof ValueBlock<?> value
                && EditorLayout.pointy(value.valueType()) ? EditorLayout.LOGIC_VALUE_H : EditorLayout.VALUE_H);
    }

    static boolean isSlotKind(BlockKind kind) {
        return SLOT_KINDS.computeIfAbsent(kind, type -> type.create() instanceof SlotValue);
    }

    private static int entryStep(BlockKind kind) {
        Optional<Program> sample = preview(kind);
        if (sample.isPresent()) {
            int gap = sample.get() instanceof ValueBlock<?> ? VALUE_ROW_GAP : BLOCK_ROW_GAP;
            return previewEntryH(sample.get()) + gap;
        }
        if (isSlotKind(kind)) {
            return EditorLayout.SLOT_VALUE_H + VALUE_ROW_GAP;
        }
        return isValueKind(kind) ? valueEntryH(kind) + VALUE_ROW_GAP : PALETTE_ENTRY_H + BLOCK_ROW_GAP;
    }

    private static int kindsHeight(List<BlockKind> kinds) {
        int h = 0;
        for (BlockKind kind : kinds) {
            h += entryStep(kind);
        }
        return h;
    }

    private @Nullable Component findHoleTooltip(double mouseX, double mouseY) {
        if (dragStack != null || menuOpen || !blockMenuEntries.isEmpty()
                || mouseX < PALETTE_W || mouseY < TOP_H || mouseY >= height - STATUS_H
                || (inspector != null && inspector.contains(mouseX, mouseY))) {
            return null;
        }
        double x = cx(mouseX);
        double y = cy(mouseY);
        for (EditorLayout.HoleNode hole : layout.holes) {
            if (!hole.contains(x, y) || hole.owner().input(hole.setting().key()) != null || coveredAbove(hole, x, y)) {
                continue;
            }
            return Component.translatable("npc_assembler.editor.hole_takes", hole.setting().type().displayName());
        }
        return null;
    }

    private boolean coveredAbove(EditorLayout.HoleNode hole, double x, double y) {
        for (int i = layout.blocks.size() - 1; i >= 0; i--) {
            EditorLayout.BlockNode node = layout.blocks.get(i);
            if (node.block() == hole.owner()) {
                return false;
            }
            if (node.contains(x, y)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isValueStack(@Nullable List<Program> stack) {
        return stack != null && stack.size() == 1 && stack.get(0) instanceof ValueBlock<?>;
    }

    record ValueSnap(EditorLayout.@Nullable HoleNode hole, EditorLayout.@Nullable BlockNode wrap, boolean fits) {}

    private Optional<ValueSnap> findHole(double mouseX, double mouseY) {
        if (dragStack == null || mouseX < PALETTE_W || overTrash(mouseX, mouseY)) {
            return Optional.empty();
        }
        return findHole(mouseX, mouseY, dragStack);
    }

    private Optional<ValueSnap> findHole(double mouseX, double mouseY, List<Program> stack) {
        if (!isValueStack(stack)) {
            return Optional.empty();
        }
        ValueBlock<?> value = (ValueBlock<?>) stack.get(0);
        double topX = cx(mouseX - dragOffX);
        double topY = cy(mouseY - dragOffY);
        ValueSnap best = null;
        double bestDistance = SNAP_DISTANCE * SNAP_DISTANCE;
        for (EditorLayout.HoleNode hole : layout.holes) {
            if (hole.owner() == value) {
                continue;
            }
            double dx = topX - hole.x();
            double dy = topY - (hole.y() + 1);
            double distance = dx * dx + dy * dy;
            if (!hole.accepts(value)) {
                distance += 1;
            }
            if (distance < bestDistance) {
                bestDistance = distance;
                best = new ValueSnap(hole, null, hole.accepts(value));
            }
        }
        if (value instanceof NotValue not && not.input(NotValue.INPUT.key()) == null) {
            int offset = EditorLayout.notChildX(not);
            for (EditorLayout.BlockNode node : layout.blocks) {
                if (!(node.block() instanceof ValueBlock<?> logic) || logic == value || logic.valueType() != ValueType.BOOLEAN) {
                    continue;
                }
                double dx = topX - (node.x() - offset);
                double dy = topY - node.y();
                double distance = dx * dx + dy * dy;
                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = new ValueSnap(null, node, true);
                }
            }
        }
        return Optional.ofNullable(best);
    }

    private void wrapInNot(NotValue not, EditorLayout.BlockNode node) {
        ValueBlock<?> logic = (ValueBlock<?>) node.block();
        if (node.hole() != null) {
            node.hole().owner().setInput(node.hole().setting().key(), not);
        } else {
            for (NpcProgram.LooseStack loose : program.loose) {
                if (loose.blocks == node.list()) {
                    loose.blocks.set(node.index(), not);
                    loose.x -= EditorLayout.notChildX(not);
                }
            }
        }
        not.setInput(NotValue.INPUT.key(), logic);
    }

    void setExternal(Program block, List<String> keys, boolean external) {
        pushUndo();
        for (ExternalSetting<?> setting : block.externalSettings()) {
            if (!keys.contains(setting.key())) {
                continue;
            }
            boolean entity = setting == DataCondition.ENTITY_SETTING && block instanceof TargetHolder;
            if (external) {
                block.setExternal(setting.key(), true);
                if (block.input(setting.key()) == null) {
                    ValueBlock<?> initial = entity
                            ? TargetHolder.externalBlock((TargetHolder) block)
                            : valueBlockFor(setting, block.ownValue(setting));
                    block.setInput(setting.key(), initial);
                }
            } else if (entity) {
                TargetHolder.takeBack((TargetHolder) block, block.setExternal(setting.key(), false));
            } else {
                ValueBlock<?> value = block.setExternal(setting.key(), false);
                Object held = value != null && setting.type().accepts(value.valueType()) ? value.preview() : null;
                if (held != null) {
                    block.setOwnValue(setting, held);
                }
            }
        }
        layout = EditorLayout.of(program);
        markEdited(null);
        rebuildInspector();
    }

    @SuppressWarnings("unchecked")
    private static <T> ValueBlock<?> valueBlockFor(ExternalSetting<T> setting, Object own) {
        if (own == null) {
            return null;
        }
        try {
            return setting.type().makeBlock((T) own);
        } catch (ClassCastException e) {
            return null;
        }
    }

    private void togglePin(BlockKind kind) {
        boolean pinned = PinnedBlocks.toggle(kind);
        clampPaletteScroll();
        setStatus(Component.translatable(pinned ? "npc_assembler.editor.pinned" : "npc_assembler.editor.unpinned"));
    }

    private void deleteBlock(Program block) {
        for (EditorLayout.BlockNode node : layout.blocks) {
            if (node.block() == block) {
                pushUndo();
                if (node.hole() != null) {
                    node.hole().owner().setInput(node.hole().setting().key(), null);
                } else {
                    node.list().remove(node.index());
                }
                program.loose.removeIf(stack -> stack.blocks.isEmpty());
                closeInspector();
                markDirty();
                layout = EditorLayout.of(program);
                pruneMulti();
                setStatus(KeyIcons.translate("npc_assembler.editor.deleted"));
                return;
            }
        }
    }

    // ---- Save / Test / Files / Templates / Undo / Close ----

    private int countMissingAppendices() {
        int[] count = {0};
        program.forEachBlock(block -> {
            if (block instanceof GotoAppendix jump && AppendixStart.find(program, jump.target).isEmpty()) {
                count[0]++;
            }
        });
        return count[0];
    }

    private int countMissingTargets() {
        int[] count = {0};
        program.forEachBlock(block -> {
            if (block instanceof Goto jump && BlockPainter.findDialog(program, jump.target).isEmpty()) {
                count[0]++;
            }
        });
        return count[0];
    }

    private void save() {
        if (narratorBlocked()) {
            return;
        }
        program.info.boxHeight = isNarrator() ? DialogHud.measureNarrator(program) : DialogHud.measure(program);
        ClientPacketDistributor.saveProgram(entityId, narrator, program.save());
        dirty = false;
        saving = true;
        setStatus(Component.translatable("npc_assembler.editor.saving"));
    }

    private void test() {
        if (narratorBlocked()) {
            return;
        }
        program.info.boxHeight = isNarrator() ? DialogHud.measureNarrator(program) : DialogHud.measure(program);
        ClientPacketDistributor.testProgram(entityId, narrator, program.save());
    }

    // The NPC block's "Add trigger": a new Trigger block on the canvas, right of the NPC block, under the other ones
    void addTrigger() {
        defer(() -> {
            TriggerBlock trigger = TriggerBlock.createDefault();
            if (!TriggerEditors.makeUnique(program, trigger.trigger)) {
                return;
            }
            pushUndo();
            int x = program.baseX + EditorLayout.BLOCK_W + 24;
            int y = program.baseY;
            for (NpcProgram.LooseStack stack : program.loose) {
                if (!stack.blocks.isEmpty() && stack.blocks.get(0) instanceof TriggerBlock && stack.x == x) {
                    y = Math.max(y, stack.y + EditorLayout.stackHeight(stack.blocks) + 16);
                }
            }
            program.loose.add(new NpcProgram.LooseStack(x, y, new ArrayList<>(List.of(trigger))));
            markDirty();
            layout = EditorLayout.of(program);
            openInspector(trigger);
        });
    }

    void removeNpc() {
        ClientPacketDistributor.sendToServer(new ServerboundRemoveNpc(entityId));
        dirty = false;
        defer(this::onClose);
    }

    private void toggleFileMenu() {
        menuOpen = !menuOpen;
        templatesOpen = false;
    }

    private void confirmReplace(Runnable replace) {
        if (program.isBlankOrDefault()) {
            replace.run();
            return;
        }
        showModal(new ModalDialog(
                Component.translatable("npc_assembler.editor.replace_warning"), false, "", 0,
                Component.translatable("npc_assembler.editor.replace"), true, replace,
                Component.translatable("npc_assembler.editor.cancel")));
    }

    // ---- Side panels (EditorSidePanels) ----

    private int sidePanelsHeight() {
        int total = 0;
        for (EditorSidePanels.Panel panel : EditorSidePanels.all()) {
            total += Math.max(0, panel.height(this, height));
        }
        // the list keeps some room
        return Math.min(total, Math.max(0, height - STATUS_H - TOP_H - PALETTE_LIST_TOP_OFFSET - 40));
    }

    private int paletteListBottom() {
        return height - STATUS_H - sidePanelsHeight();
    }

    private boolean isOverSidePanels(double mouseX, double mouseY) {
        int panels = sidePanelsHeight();
        return panels > 0 && categoryShift() <= 0 && mouseX >= PALETTE_STRIP_W && mouseX < PALETTE_W
                && mouseY >= height - STATUS_H - panels && mouseY < height - STATUS_H;
    }

    private void renderSidePanels(float unit, int left, boolean active) {
        int room = sidePanelsHeight();
        if (room <= 0) {
            return;
        }
        int y = height - STATUS_H - room;
        List<EditorSidePanels.Panel> panels = EditorSidePanels.all();
        for (int i = 0; i < panels.size(); i++) {
            EditorSidePanels.Panel panel = panels.get(i);
            int h = Math.min(Math.max(0, panel.height(this, height)), height - STATUS_H - y);
            if (h <= 0) {
                continue;
            }
            ImGui.setNextWindowPos(left * unit, y * unit, ImGuiCond.Always);
            ImGui.setNextWindowSize(PALETTE_CONTENT_W * unit, h * unit, ImGuiCond.Always);
            ImGui.pushStyleVar(ImGuiStyleVar.WindowPadding, 0.0F, 0.0F);
            ImGui.pushStyleVar(ImGuiStyleVar.WindowBorderSize, 0.0F);
            int flags = ImGuiWindowFlags.NoDecoration | ImGuiWindowFlags.NoBackground | ImGuiWindowFlags.NoMove
                    | ImGuiWindowFlags.NoSavedSettings | ImGuiWindowFlags.NoScrollWithMouse;
            if (ImGui.begin("##editor_side_panel_" + i, flags)) {
                panel.render(this, left, y, PALETTE_CONTENT_W, h, active);
            }
            ImGui.end();
            ImGui.popStyleVar(2);
            y += h;
        }
    }

    /**
     * Replaces the whole program being edited (blocks, loose stacks and the NPC's settings) with {@code loaded},
     * as one step that Ctrl+Z undoes. Used by addons that write programs (for example an AI assistant).
     */
    public void replaceProgram(NpcProgram loaded, Component status) {
        NpcProgram copy = loaded.copy();
        pushUndo();
        program.script = copy.script;
        program.loose = copy.loose;
        program.baseX = copy.baseX;
        program.baseY = copy.baseY;
        program.info = copy.info;
        variableLocks = null;
        closeInspector();
        markDirty();
        layout = EditorLayout.of(program);
        pruneMulti();
        setStatus(status);
    }

    private void loadTemplate(NpcTemplates.TemplateEntry template) {
        NpcProgram loaded = template.program().copy();
        Component name = Component.translatable(template.name());
        confirmReplace(() -> {
            pushUndo();
            program.script = loaded.script;
            program.loose = loaded.loose;
            program.baseX = loaded.baseX;
            program.baseY = loaded.baseY;
            variableLocks = null;
            closeInspector();
            markDirty();
            layout = EditorLayout.of(program);
            pruneMulti();
            setStatus(KeyIcons.translate("npc_assembler.editor.template_loaded", name.getString()));
        });
    }

    private Path filesFolder() throws IOException {
        Path dir = Objects.requireNonNull(minecraft).gameDirectory.toPath().resolve("npc_assembler");
        Files.createDirectories(dir);
        return dir;
    }

    private void saveFile() {
        if (minecraft == null) {
            return;
        }
        try {
            String name = program.info.name.replaceAll("[^A-Za-z0-9_ -]", "").trim();
            Path suggested = filesFolder().resolve((name.isEmpty() ? "npc" : name) + FILE_EXTENSION);
            String title = Component.translatable("npc_assembler.editor.save_file").getString();
            FileDialogs.save(title, suggested).thenAccept(optional -> optional.ifPresent(chosenPath -> {
                try {
                    String chosen = chosenPath.toString();
                    if (!chosen.toLowerCase(Locale.ROOT).endsWith(FILE_EXTENSION)) {
                        if (chosen.toLowerCase(Locale.ROOT).endsWith(".json")) {
                            chosen = chosen.substring(0, chosen.length() - 5);
                        }
                        chosen += FILE_EXTENSION;
                    }
                    Path path = Path.of(chosen);
                    Files.writeString(path, program.toJson());
                    setStatus(Component.translatable("npc_assembler.editor.file_saved", path.getFileName().toString()));
                } catch (Exception e) {
                    NpcAssembler.LOGGER.warn("Could not save the NPC file", e);
                    setWarning(Component.translatable("npc_assembler.editor.file_save_failed"));
                }
            }));
        } catch (Exception e) {
            NpcAssembler.LOGGER.warn("Could not save the NPC file", e);
            setWarning(Component.translatable("npc_assembler.editor.file_save_failed"));
        }
    }

    private void loadFile() {
        if (minecraft == null) {
            return;
        }
        try {
            String title = Component.translatable("npc_assembler.editor.load_file").getString();
            FileDialogs.open(title, filesFolder()).thenAccept(optional -> optional.ifPresent(path -> {
                try {
                    NpcProgram loaded = NpcProgram.fromJson(Files.readString(path));
                    confirmReplace(() -> {
                        pushUndo();
                        program = loaded;
                        variableLocks = null;
                        closeInspector();
                        markDirty();
                        layout = EditorLayout.of(program);
                        pruneMulti();
                        setStatus(KeyIcons.translate("npc_assembler.editor.file_loaded", path.getFileName().toString()));
                    });
                } catch (Exception e) {
                    NpcAssembler.LOGGER.warn("Could not load the NPC file", e);
                    setWarning(Component.translatable("npc_assembler.editor.file_load_failed"));
                }
            }));
        } catch (Exception e) {
            NpcAssembler.LOGGER.warn("Could not load the NPC file", e);
            setWarning(Component.translatable("npc_assembler.editor.file_load_failed"));
        }
    }

    private void undo() {
        if (undo.isEmpty()) {
            return;
        }
        redo.push(program.toJson());
        closeBlockMenu();
        program = NpcProgram.fromJson(undo.pop());
        variableLocks = null;
        closeInspector();
        ImGuiTextBox.clearFocus();
        markDirty();
        layout = EditorLayout.of(program);
        pruneMulti();
    }

    private void redo() {
        if (redo.isEmpty()) {
            return;
        }
        undo.push(program.toJson());
        closeBlockMenu();
        program = NpcProgram.fromJson(redo.pop());
        variableLocks = null;
        closeInspector();
        ImGuiTextBox.clearFocus();
        markDirty();
        layout = EditorLayout.of(program);
        pruneMulti();
    }

    static boolean isLetter(int keyCode, int scanCode, char letter) {
        String name = GLFW.glfwGetKeyName(keyCode, scanCode);
        if (name != null && name.length() == 1) {
            return Character.toLowerCase(name.charAt(0)) == letter;
        }
        return keyCode == GLFW.GLFW_KEY_A + (letter - 'a');
    }

    public void requestClose() {
        if (dirty) {
            showModal(new ModalDialog(
                    Component.translatable("npc_assembler.editor.unsaved"), false, "", 0,
                    Component.translatable("npc_assembler.editor.discard_close"), true,
                    () -> defer(this::onClose),
                    Component.translatable("npc_assembler.editor.cancel")));
            return;
        }
        defer(this::onClose);
    }

    private void setStatus(Component text) {
        status = text;
        statusWarning = false;
        statusTime = Util.getMillis();
    }

    private void setWarning(Component text) {
        status = text;
        statusWarning = true;
        statusTime = Util.getMillis();
    }
}
