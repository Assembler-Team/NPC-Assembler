package net.to0pa.npc_assembler.client.impl.editor;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import org.jetbrains.annotations.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.api.block.BlockCategory;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.BlockSubcategory;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.block.ValueBlock;
import net.to0pa.npc_assembler.impl.block.DataCondition;
import net.to0pa.npc_assembler.impl.block.DataValue;
import net.to0pa.npc_assembler.impl.block.Variables;
import net.to0pa.npc_assembler.impl.block.TargetHolder;
import net.to0pa.npc_assembler.impl.block.EntityPositionValue;
import net.to0pa.npc_assembler.impl.block.ScoreboardValue;
import net.to0pa.npc_assembler.impl.block.SlotValue;
import net.to0pa.npc_assembler.impl.block.BlockCategories;
import net.minecraft.util.FormattedCharSequence;
import net.to0pa.npc_assembler.impl.block.IfCondition;
import net.to0pa.npc_assembler.impl.block.InlineValue;
import net.to0pa.npc_assembler.impl.block.BlockKinds;
import net.to0pa.npc_assembler.impl.block.NotValue;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.client.api.BlockEditors;
import net.to0pa.npc_assembler.client.api.EditorSkinScreen;
import net.to0pa.npc_assembler.client.impl.ClientPacketDistributor;
import net.to0pa.npc_assembler.client.impl.GuiUtil;
import net.to0pa.npc_assembler.client.impl.KeyIcons;
import net.to0pa.npc_assembler.client.impl.Slice;
import net.to0pa.npc_assembler.client.impl.dialog.DialogHud;
import net.to0pa.npc_assembler.impl.block.Equipment;
import net.to0pa.npc_assembler.impl.block.Goto;
import net.to0pa.npc_assembler.impl.network.clientbound.ClientboundProgramError;
import net.to0pa.npc_assembler.impl.network.clientbound.ClientboundSaveResult;
import net.to0pa.npc_assembler.impl.network.serverbound.ServerboundRemoveNpc;
import net.to0pa.npc_assembler.impl.network.serverbound.ServerboundNarrator;
import net.to0pa.npc_assembler.impl.block.NarratorRules;
import net.to0pa.npc_assembler.impl.registry.NpcAssemblerContent;
import net.to0pa.npc_assembler.impl.server.NpcTemplates;
import net.to0pa.npc_assembler.impl.theme.Theme;
import org.jetbrains.annotations.ApiStatus;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Consumer;
import java.util.stream.Stream;

//? if >=1.21 {
import java.time.Duration;
//?}

@ApiStatus.Internal
public class EditorScreen extends Screen implements EditorSkinScreen {
    private static final int TOP_H = 24;
    // The side bar: a thin strip on its left (the category menu icon, hovering it opens the category panel), then the
    // blocks of the shown category (PALETTE_CONTENT_W wide).
    private static final int PALETTE_STRIP_W = 11;
    private static final int PALETTE_CONTENT_W = 104;
    private static final int PALETTE_W = PALETTE_STRIP_W + PALETTE_CONTENT_W;
    // The category panel that slides out of the strip, pushing the side bar right.
    private static final int CATEGORY_PANEL_W = 100;
    private static final int CATEGORY_ROW_H = 14;
    // the gap with a line between the categories and the Bundle in the category panel
    private static final int BUNDLE_SEPARATOR_H = 7;
    // The darker right border of the side bar texture (side_bar.png: 2 grey + 1 black columns).
    private static final int CATEGORY_PANEL_EDGE = 3;
    // the "Block Idea? / discord" footer of the category panel: its height, text and link colours
    private static final int CATEGORY_FOOTER_H = 34;
    private static final int CATEGORY_FOOTER_TEXT = 0xFF3A3A3A;
    private static final int CATEGORY_FOOTER_LINK = 0xFF2A8CFF;
    private static final int CATEGORY_FOOTER_LINK_HOVER = 0xFF5AA8FF;
    // the Discord button's left edge in the panel (lined up with the category names) and where it leads
    private static final int DISCORD_BUTTON_X = 8;
    private static final String DISCORD_URL = "https://discord.gg/k3fGJwJqzu";
    // Where a palette block's name starts and how wide it may be before it scrolls (inside the content).
    private static final int PALETTE_NAME_X = 14;
    private static final int PALETTE_NAME_W = PALETTE_CONTENT_W - 8 - 5 - PALETTE_NAME_X;
    private static final int STATUS_H = 15;
    private static final int OPEN_ANIMATION_MS = 450;
    private static final int SNAP_DISTANCE = 22;
    private static final int TRASH_TEX_W = 16;
    private static final int TRASH_TEX_H = 26;
    private static final int TRASH_LID_V = 12;
    // Pixels the trash lid is drawn lower than in the texture, so closed it covers the bin's opening.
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
    // the gray filter of the palette entries a narrator can't use (see grayIf)
    private static final float UNUSABLE_TINT = 0.5F;
    private static final float UNUSABLE_ALPHA = 1.0F;
    private static final int PALETTE_CATEGORY_H = 14;
    private static final int PALETTE_CATEGORY_MARGIN = 5;
    public final int entityId;
    // the narrator's id when editing a narrator (a dialog with no entity, entityId -1), else empty
    public final String narrator;
    private String shadow;
    private Object lastEdited;
    private NpcProgram program;
    // the variable type locks of the last sync (see Variables.sync), so the first value set keeps its lock
    private Map<String, net.to0pa.npc_assembler.api.value.ValueType<?>> variableLocks;
    private EditorLayout layout;
    private double panX;
    private double panY;
    private float zoom = 1.0F;
    private float targetZoom = 1.0F;
    private double zoomAnchorX;
    private double zoomAnchorY;
    private double zoomCanvasX;
    private double zoomCanvasY;
    private long zoomTime;
    private Inspector inspector;
    // between a value block and its popup
    private static final int POPUP_GAP = 6;
    private int paletteScroll;
    private double paletteTarget;
    private double paletteShown;
    private long paletteFrame;
    // How far the category panel is out (0 closed, 1 open), whether it should be, and a lock after a category was
    // picked: the panel doesn't open again until the mouse has left the strip.
    private float categoriesShown;
    private boolean categoriesOpen;
    private boolean categoriesLocked;
    // The mouse height when the category panel opened: the category list is centred on it.
    private int categoriesAnchorY;
    private final List<Inspector> leaving = new ArrayList<>();
    private final Deque<String> undo = new ArrayDeque<>();
    private final Deque<String> redo = new ArrayDeque<>();
    private boolean dirty;
    // a save was sent and the server has not answered
    private boolean saving;
    private Popup popup;
    private Component status;
    private long statusTime;
    private boolean statusWarning;

    private double pressX;
    private double pressY;
    private boolean moved;
    private EditorLayout.BlockNode pressedNode;
    private EditorLayout.AnswerNode pressedAnswer;
    private boolean pressedHat;
    private boolean panning;
    private double panStartX;
    private double panStartY;
    private int baseStartX;
    private int baseStartY;
    private List<Program> dragStack;
    private double dragOffX;
    private double dragOffY;
    // The program before the dragged blocks were picked up, to restore them when dropped on the side bar.
    private String dragOrigin;
    private float trashShown;
    private float trashOpen;
    // Like trashOpen, for blocks held over the side bar (dropping them there deletes them too)
    private float paletteOpen;
    // True once the dragged blocks were over the canvas, so a new block still over the side bar isn't shrunk
    private boolean dragLeftPalette;
    private long trashFrame;

    // First frame time, for the opening animation (kept when returning from a picker).
    private long openedAt;

    public EditorScreen(int entityId, NpcProgram program) {
        this(entityId, "", program);
    }

    public EditorScreen(int entityId, String narrator, NpcProgram program) {
        super(Component.translatable("npc_assembler.editor.title"));
        this.entityId = entityId;
        this.narrator = narrator;
        this.program = program;
        this.layout = EditorLayout.of(program);
        this.shadow = program.toJson();
    }

    // the block the program stopped at, outlined until something changes
    private @Nullable Program failed;

    public void warnNotBlocks() {
        setStatus(Component.translatable("npc_assembler.editor.not_blocks"), true);
    }

    // the answer to Save, or why Test could not start
    public void showSaveResult(ClientboundSaveResult result) {
        if (result.entityId() != entityId) {
            return;
        }
        if (result.problem().isEmpty()) {
            setStatus(Component.translatable("npc_assembler.editor.saved"), false);
        } else {
            // closing must still warn that the changes were not kept
            dirty |= saving;
            // a narrator's block it can't use comes as the block's name key
            Object detail = NarratorRules.INCOMPATIBLE_PROBLEM.equals(result.problem())
                    ? Component.translatable(result.detail()) : result.detail();
            setStatus(Component.translatable(result.problem(), detail), true);
        }
        saving = false;
    }

    public void showError(ClientboundProgramError error) {
        if (error.entityId() != entityId) {
            return;
        }
        blockAt(error.path()).ifPresent(block -> {
            failed = block;
            setStatus(Component.translatable("npc_assembler.editor.program_stopped", error.message()), true);
        });
    }

    // see DebugMarks: an index in the script, then pairs of output and index in it
    private Optional<Program> blockAt(List<Integer> path) {
        List<Program> blocks = program.script;
        for (int i = 0; i < path.size(); i += 2) {
            if (path.get(i) >= blocks.size()) {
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

    private void outlineFailed(GuiGraphics graphics, EditorLayout view) {
        for (EditorLayout.BlockNode node : view.blocks) {
            if (node.block() == failed) {
                graphics.renderOutline(node.x() - 1, node.y() - 1, EditorLayout.width(node.block()) + 2,
                        EditorLayout.height(node.block()) + 2, Theme.get().colorWarning);
            }
        }
    }

    public NpcProgram program() {
        return program;
    }

    // Editing a narrator: blocks and options that need the NPC's entity are not offered (see NarratorRules).
    public boolean isNarrator() {
        return !narrator.isEmpty();
    }

    // A narrator's palette entry it can't use: grayed out, can't be dragged.
    private boolean unusable(BlockKind kind) {
        return isNarrator() && !NarratorRules.compatible(kind);
    }

    private boolean unusable(PinnedBlocks.Pin pin) {
        return isNarrator() && !pin.blocks().stream().allMatch(NarratorRules::deepCompatible);
    }

    // a narrator's program with a block it can't use (pasted, loaded from a file or a template) is not sent
    private boolean narratorBlocked() {
        if (!isNarrator()) {
            return false;
        }
        Optional<Program> incompatible = NarratorRules.firstIncompatible(program);
        incompatible.ifPresent(block -> {
            failed = block;
            setStatus(Component.translatable(NarratorRules.INCOMPATIBLE_PROBLEM,
                    Component.translatable(block.kind().translationKey())), true);
        });
        return incompatible.isPresent();
    }

    @Override
    public void onClose() {
        super.onClose();
        if (isNarrator()) {
            // back to the Narrators list
            ClientPacketDistributor.sendToServer(new ServerboundNarrator(ServerboundNarrator.Action.LIST, ""));
        }
    }

    Font font() {
        return font;
    }

    private static ItemStack tooltipItem = ItemStack.EMPTY;
    private static Component tooltipText;

    static void showTooltip(ItemStack item, Component text) {
        tooltipItem = item;
        tooltipText = item.isEmpty() ? text : null;
    }

    static void renderQueuedTooltip(GuiGraphics graphics, Font font, int mouseX, int mouseY) {
        if (!tooltipItem.isEmpty() || tooltipText != null) {
            graphics.flush();
            if (!tooltipItem.isEmpty()) {
                graphics.renderTooltip(font, tooltipItem, mouseX, mouseY);
            } else {
                graphics.renderTooltip(font, tooltipText, mouseX, mouseY);
            }
        }
        tooltipItem = ItemStack.EMPTY;
        tooltipText = null;
    }

    void openEquipmentEditor(Equipment equipment) {
        minecraft.setScreen(new EquipmentScreen(this, equipment));
    }

    HolderLookup.Provider registries() {
        // the screen is not attached yet when the OpenEditor packet fills the templates (minecraft is null)
        if (minecraft == null || minecraft.level == null) {
            return HolderLookup.Provider.create(Stream.empty());
        }
        return minecraft.level.registryAccess();
    }

    Entity npcEntity() {
        return minecraft == null || minecraft.level == null || entityId < 0 ? null : minecraft.level.getEntity(entityId);
    }

    void openParticlePicker(Consumer<ResourceLocation> onPick) {
        minecraft.setScreen(new ParticlePickerScreen(this, onPick));
    }

    void openSoundPicker(Consumer<ResourceLocation> onPick) {
        minecraft.setScreen(new SoundPickerScreen(this, onPick));
    }

    void openItemPicker(Consumer<ItemStack> onPick) {
        minecraft.setScreen(new ItemPickerScreen(this, onPick));
    }

    // The item picker listing only blocks, including those without an item (see ItemPickerScreen.lastPickedBlock).
    void openBlockPicker(Consumer<ItemStack> onPick) {
        minecraft.setScreen(new ItemPickerScreen(this, true, onPick));
    }

    void addPanelWidget(AbstractWidget widget) {
        addWidget(widget); // the panel draws its own widgets, so it can move them
    }

    void removePanelWidget(AbstractWidget widget) {
        removeWidget(widget);
    }

    // Entity position blocks on Auto that ended up in a hole of no position (directly or through other value blocks)
    // have no coordinate to give: they become X (their popup then offers only X, Y and Z).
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

    // Locks / frees the variables (Set / Get variable blocks) after a change: a Set variable hole and the Get
    // variable blocks of a name follow the type of the first value set in it. Call unsnapMismatched after it.
    private void syncVariables() {
        if (variableLocks == null) {
            variableLocks = Variables.savedLocks(program);
        }
        variableLocks = Variables.sync(program, variableLocks);
    }

    // A value block whose value type changed while in a hole (Check entity data value's "Returns") no longer fits
    // there: it pops out, loose just under the hole, like a value replaced by a drop. Part of the same undo step.
    private void unsnapMismatched() {
        EditorLayout fresh = EditorLayout.of(program);
        boolean moved = false;
        for (EditorLayout.BlockNode node : fresh.blocks) {
            EditorLayout.HoleNode hole = node.hole();
            if (hole == null || !(node.block() instanceof ValueBlock<?> value) || hole.accepts(value)
                    || hole.owner().input(hole.setting().key()) != value) {
                continue;
            }
            hole.owner().setInput(hole.setting().key(), null);
            program.loose.add(new NpcProgram.LooseStack(hole.x() + 6, hole.y() + hole.h() + 6, new ArrayList<>(List.of(value))));
            moved = true;
        }
        if (moved) {
            layout = EditorLayout.of(program);
            if (inspector != null) {
                rebuildInspector(); // a popup follows its block; the owner's locked field unlocks
            }
        }
    }

    void markDirty() {
        syncVariables();
        dirty = true;
        lastEdited = null;
        shadow = program.toJson();
    }

    // After a settings change: typing in one field is one undo step, moving to another starts a new one.
    void markEdited() {
        failed = null;
        dirty = true;
        syncVariables();
        unsnapMismatched();
        String now = program.toJson();
        if (now.equals(shadow)) {
            return;
        }
        Object field = getFocused();
        if (field == null || field != lastEdited) {
            if (undo.isEmpty() || !undo.peek().equals(shadow)) {
                undo.push(shadow);
                while (undo.size() > 64) {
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
        while (undo.size() > 64) {
            undo.removeLast();
        }
        redo.clear();
    }

    private boolean menuOpen;
    private Button fileButton;
    private final List<Button> menuButtons = new ArrayList<>();
    private static final int MENU_PAD = 5;
    private static final int BUTTON_Y = 3;
    private static final int MENU_MARGIN = 3;
    private int menuX;
    private int menuY;
    private int menuW;
    private int menuH;
    private boolean templatesOpen;
    private final List<Button> templateButtons = new ArrayList<>();
    private int subX;
    private int subY;
    private int subW;
    private int subH;
    private final List<NpcTemplates.TemplateEntry> templates = new ArrayList<>();
    // The right-click menu of a block (Copy, Pin, Delete) or of a palette entry (Pin only). Open while it has buttons.
    private final List<Button> blockMenuButtons = new ArrayList<>();
    private int blockMenuX;
    private int blockMenuY;
    private int blockMenuW;
    private int blockMenuH;
    // The block whose right-click menu is open: drawn selected (white outline) while the menu shows
    private Program menuBlock;
    // When the menu opened, for its grow-down animation
    private long blockMenuOpenedAt;
    private static final int BLOCK_MENU_ANIMATION_MS = 140;
    // The block under a right press: its menu opens on release, unless the mouse moved (then it pans)
    private EditorLayout.BlockNode menuPressNode;
    // a right click on the empty canvas: its menu (Clean canvas) opens on release
    private boolean menuPressCanvas;
    // Clean canvas: the stacks flying into the trash (canvas position of their top-left), since cleanStart
    private record Flying(List<Program> blocks, int x, int y) {
    }
    private final List<Flying> cleaning = new ArrayList<>();
    private long cleanStart;
    private static final int CLEAN_MS = 450;
    // each next stack leaves this much later
    private static final int CLEAN_STAGGER_MS = 50;
    // Where the right-clicked block was grabbed, so a copy hangs from the mouse at the same spot
    private double menuGrabX;
    private double menuGrabY;
    // True from the Copy click until its release: the copy then follows the mouse and the next click places it
    private boolean holdCopy;
    // The multi-selection (Shift / Ctrl + click on blocks), drawn with a blue outline. Right-click one of its
    // blocks to copy, pin or delete them together; Delete / Backspace deletes them, Esc or a plain click clears it.
    private final List<Program> multi = new ArrayList<>();
    // the block a Shift + click selects from (the last one clicked)
    private Program multiAnchor;

    public void setTemplates(List<NpcTemplates.TemplateEntry> list) {
        templates.clear();
        templates.addAll(list);
    }

    @Override
    protected void init() {
        EditorSkin.clearCategoryIcons(); // re-checked on open, in case resource packs changed
        layout = EditorLayout.of(program);
        closeBlockMenu();
        if (popup != null) {
            popup.layout(font, width, height);
        }
        String[] keys = {"save", "test", "file", "undo", "redo", "close"};
        Runnable[] actions = {this::save, this::test, this::toggleFileMenu, this::undo, this::redo, this::requestClose};
        int bw = 44;
        int bh = 16;
        int total = 0;
        for (String key : keys) {
            total += (isIcon(key) ? bh : bw) + 3;
        }
        int x = width - total - 2;
        for (int i = 0; i < keys.length; i++) {
            Runnable action = actions[i];
            Component name = Component.translatable("npc_assembler.editor." + keys[i]);
            Button b;
            if (isIcon(keys[i])) {
                b = addRenderableWidget(new EditorSkin.IconButton(keys[i], x, BUTTON_Y, bh, name, btn -> action.run()));
                x += bh + 3;
            } else {
                b = addRenderableWidget(new EditorSkin.SkinnedButton("button", x, BUTTON_Y, bw, bh, name, btn -> action.run()));
                x += bw + 3;
            }
            if (keys[i].equals("file")) {
                fileButton = b;
            }
            {
                // the keybind tooltip, after hovering for 1 second
                b.setTooltip(Tooltip.create(
                        KeyIcons.translate("npc_assembler.editor.key_" + keys[i])));
                //? if >=1.21 {
                b.setTooltipDelay(Duration.ofSeconds(1));
                //?} else {
                /*b.setTooltipDelay(1000);
                 *///?}
            }
        }
        menuButtons.clear();
        menuW = 90;
        menuX = Math.min(fileButton.getX(), width - menuW - 2);
        menuY = TOP_H + MENU_MARGIN;
        menuButtons.add(new EditorSkin.SkinnedButton("button", menuX + MENU_PAD, menuY + MENU_PAD, menuW - MENU_PAD * 2, 16, Component.translatable("npc_assembler.editor.save_file"), value -> {
            menuOpen = false;
            saveFile();
        }));
        menuButtons.add(new EditorSkin.SkinnedButton("button", menuX + MENU_PAD, menuY + MENU_PAD + 18, menuW - MENU_PAD * 2, 16, Component.translatable("npc_assembler.editor.load_file"), value -> {
            menuOpen = false;
            loadFile();
        }));
        int templatesRow = menuY + MENU_PAD + 36;
        menuButtons.add(new EditorSkin.SkinnedButton("button", menuX + MENU_PAD, templatesRow, menuW - MENU_PAD * 2, 16, Component.translatable("npc_assembler.editor.templates"), value -> templatesOpen = !templatesOpen));
        menuH = MENU_PAD * 2 + menuButtons.size() * 18 - 2;
        templateButtons.clear();
        subW = 110;
        subX = menuX - subW - 2;
        subY = templatesRow - MENU_PAD;
        for (int i = 0; i < templates.size(); i++) {
            NpcTemplates.TemplateEntry template = templates.get(i);
            templateButtons.add(new EditorSkin.SkinnedButton("button", subX + MENU_PAD, subY + MENU_PAD + i * 18, subW - MENU_PAD * 2, 16, Component.translatable(template.name()), value -> {
                menuOpen = false;
                loadTemplate(template);
            }));
        }
        if (templates.isEmpty()) {
            Button none = new EditorSkin.SkinnedButton("button", subX + MENU_PAD, subY + MENU_PAD, subW - MENU_PAD * 2, 16, Component.translatable("npc_assembler.editor.no_templates"), value -> {
            });
            none.active = false;
            templateButtons.add(none);
        }
        subH = MENU_PAD * 2 + templateButtons.size() * 18 - 2;
        if (inspector != null) {
            placeInspector();
        }
    }

    private static boolean isIcon(String key) {
        return key.equals("undo") || key.equals("redo");
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        Inspector.tickPreview(); // the sound pack preview button
    }

    //? if >=1.20.2 {
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // the canvas is drawn in render(). No vanilla blur/dirt background
    }
    //?}

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        BlockPainter.newFrame();
        try {
            renderEditor(graphics, mouseX, mouseY, partialTick);
        } finally {
            BlockPainter.endFrame();
        }
    }

    private void renderEditor(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int realMouseX = mouseX;
        int realMouseY = mouseY;
        if (popup != null) {
            // nothing under the popup reacts to the mouse
            mouseX = -1000;
            mouseY = -1000;
        }
        Theme theme = Theme.get();
        animateZoom();
        layout = EditorLayout.of(program);
        pruneMulti();
        // drop target is found on the normal layout. The drawing opens room for the dragged stack there
        Optional<EditorLayout.DropTarget> dropTarget = findTarget(mouseX, mouseY);
        Optional<ValueSnap> holeTarget = findHole(mouseX, mouseY);
        // a stack snapping onto the top of a loose stack opens no gap: the loose stack moves up when it is dropped
        EditorLayout view = dropTarget.isPresent() && dropTarget.get().above() == null
                ? EditorLayout.withGap(program, dropTarget.get(), EditorLayout.stackHeight(dragStack)) : layout;

        // canvas, pushed back in depth so the settings panel and widgets always cover it
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, -100);
        graphics.fill(0, 0, width, height, theme.editorBackground);
        float opening = openingProgress();
        if (opening < 1.0F) {
            // while the bars slide in, the canvas also shows behind them, so no flat color peeks through the gaps
            graphics.enableScissor(0, 0, width, height);
        } else {
            graphics.enableScissor(PALETTE_W, TOP_H, width, height - STATUS_H);
        }
        drawCanvasBackground(graphics);
        // everything else sits in front of the shadows, which only show on the background
        GuiUtil.setShadowFloorHere(graphics, 0.5F);
        graphics.pose().translate(0, 0, 1);
        graphics.pose().translate(PALETTE_W + panX, TOP_H + panY, 0);
        graphics.pose().scale(zoom, zoom, 1);
        // the selected block is drawn last, so its white outline is not covered by its neighbours
        boolean hatSelected = inspector != null && inspector.target == Inspector.BASE;
        if (!hatSelected) {
            BlockPainter.drawHat(graphics, font, program, view.hatX, view.hatY, false);
        }
        EditorLayout.BlockNode selectedNode = null;
        Object selected = menuBlock != null ? menuBlock : inspector != null ? inspector.target : null;
        List<EditorLayout.BlockNode> multiNodes = new ArrayList<>();
        for (EditorLayout.BlockNode node : view.blocks) {
            if (selected != null && selected == node.block()) {
                selectedNode = node;
                continue;
            }
            if (isMulti(node.block())) {
                multiNodes.add(node); // drawn after the others, with its blue outline
                continue;
            }
            if (node.hole() != null || !onScreen(node)) {
                continue; // a value block in a hole is drawn with the block that holds it
            }
            BlockPainter.drawBlock(graphics, font, node.block(), node.x(), node.y(), program, false);
            graphics.flush(); // text is batched. Flush so the next block covers it properly
        }
        for (EditorLayout.BlockNode node : multiNodes) {
            BlockPainter.drawBlockBlue(graphics, font, node.block(), node.x(), node.y(), program);
            graphics.flush();
        }
        if (selectedNode != null) {
            BlockPainter.drawBlock(graphics, font, selectedNode.block(), selectedNode.x(), selectedNode.y(), program, true);
            graphics.flush();
        }
        outlineFailed(graphics, view);
        if (hatSelected) {
            BlockPainter.drawHat(graphics, font, program, view.hatX, view.hatY, true);
            graphics.flush();
        }
        if (holeTarget.isPresent()) {
            ValueSnap snap = holeTarget.get();
            if (snap.wrap() != null) {
                // Not about to go in front of this Logic block: the white outline on the Logic block's left side only
                EditorLayout.BlockNode node = snap.wrap();
                drawOutlinePart(graphics, node.block(), node.x(), node.y(),
                        node.x() - 2, node.y() - 2, node.x() + EditorLayout.POINT_DEPTH + 3, node.y() + node.h() + 2);
            } else if (snap.fits() && snap.hole().owner() instanceof NotValue not) {
                // a Logic block about to go after Not: the white outline on Not's point only
                EditorLayout.HoleNode hole = snap.hole();
                int notX = hole.x() - EditorLayout.notChildX(not);
                drawOutlinePart(graphics, not, notX, hole.y() + 1,
                        hole.x() - 1, hole.y() - 1, hole.x() + EditorLayout.POINT_DEPTH + 2, hole.y() + hole.h() + 1);
            } else {
                EditorLayout.HoleNode hole = snap.hole();
                ValueBlock<?> inHole = hole.owner().input(hole.setting().key());
                if (inHole != null && snap.fits()) {
                    // the value in the hole is about to be replaced: white outline around it
                    BlockPainter.drawBlock(graphics, font, inHole, hole.x(), hole.y() + 1, program, true);
                } else {
                    // white: it fits; red: it doesn't (the tooltip tells what the hole takes)
                    BlockPainter.drawHole(graphics, hole.owner(), EditorLayout.holeType(hole.owner(), hole.setting()), hole.x(), hole.y(), hole.w(), hole.h(),
                            snap.fits(), !snap.fits());
                }
            }
            graphics.flush();
        }
        if (dropTarget.isPresent() && dropTarget.get().above() != null) {
            // joining the top of a loose stack: the white outline along the top edge of its first block
            EditorLayout.DropTarget target = dropTarget.get();
            Program first = target.list().get(0);
            int tx = target.x();
            int ty = target.y();
            drawOutlinePart(graphics, first, tx, ty, tx - 2, ty - 2, tx + EditorLayout.width(first) + 2, ty + 4);
        } else if (dropTarget.isPresent()) {
            int tx = dropTarget.get().x();
            int ty = dropTarget.get().y();
            GuiUtil.sliced(graphics, BlockPainter.DROP_LINE, tx, ty - 1, EditorLayout.BLOCK_W, 3);
            graphics.flush();
        }
        EditorLayout.clearGap();
        graphics.disableScissor();
        graphics.flush();
        graphics.pose().popPose();

        if (holeTarget.isPresent() && !holeTarget.get().fits()) {
            showTooltip(ItemStack.EMPTY, Component.translatable("npc_assembler.editor.hole_takes",
                    holeTarget.get().hole().setting().type().displayName()));
        }
        if (opening >= 1.0F) {
            queueHoleTooltip(mouseX, mouseY);
        }
        drawTrash(graphics, mouseX, mouseY);

        if (opening < 1.0F) {
            // the canvas fades in: covered by the background color, less and less
            int cover = Math.round((1.0F - opening) * 255) << 24 | (theme.editorBackground & 0xFFFFFF);
            // no depth written, or the bars' shadows (drawn deeper, on the canvas floor) would be hidden until the end
            RenderSystem.depthMask(false);
            graphics.fill(0, 0, width, height, cover);
            graphics.flush();
            RenderSystem.depthMask(true);
        }
        float hidden = 1.0F - opening; // how far the bars still are from their place
        graphics.pose().pushPose();
        graphics.pose().translate(-hidden * PALETTE_W, 0, 0);
        drawPalette(graphics, theme, mouseX, mouseY);
        graphics.flush();
        graphics.pose().popPose();
        leaving.removeIf(Inspector::closed);
        graphics.pose().pushPose();
        graphics.pose().translate(hidden * (Inspector.WIDTH + 8), 0, 0);
        for (Inspector old : leaving) {
            old.render(graphics, font, width, mouseX, mouseY, partialTick);
        }
        if (inspector != null) {
            // in front of a panel that is still leaving (text has depth, so it would show through)
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 20);
            inspector.render(graphics, font, width, mouseX, mouseY, partialTick);
            graphics.flush();
            graphics.pose().popPose();
        }
        graphics.flush();
        graphics.pose().popPose();
        graphics.pose().pushPose();
        graphics.pose().translate(0, hidden * STATUS_H, 60);
        drawBottomBar(graphics, theme);
        graphics.flush();
        graphics.pose().popPose();

        // the top bar and its buttons (the screen's only own widgets) slide down together
        graphics.pose().pushPose();
        graphics.pose().translate(0, -hidden * TOP_H, 0);
        drawBars(graphics, theme);
        graphics.flush();
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.flush();
        graphics.pose().popPose();

        if (menuOpen) {
            graphics.flush();
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 150);
            GuiUtil.setShadowFloorHere(graphics, -0.5F); // the menu's shadow falls on what is under the menu
            GuiUtil.slicedShadowed(graphics, EditorSkin.MENU, menuX, menuY, menuW, menuH);
            for (Button b : menuButtons) {
                b.render(graphics, mouseX, mouseY, partialTick);
            }
            if (templatesOpen) {
                GuiUtil.slicedShadowed(graphics, EditorSkin.MENU, subX, subY, subW, subH);
                for (Button b : templateButtons) {
                    b.render(graphics, mouseX, mouseY, partialTick);
                }
            }
            GuiUtil.setShadowFloor(-99.5F);
            graphics.flush();
            graphics.pose().popPose();
        }
        if (!blockMenuButtons.isEmpty()) {
            graphics.flush();
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 150);
            GuiUtil.setShadowFloorHere(graphics, -0.5F);
            // grows from its top edge down: the box is drawn at its current height, the buttons are uncovered by it
            float phase = Math.min(1.0F, (Util.getMillis() - blockMenuOpenedAt) / (float) BLOCK_MENU_ANIMATION_MS);
            float grow = 1.0F - (float) Math.pow(1.0F - phase, 3);
            int shownH = Math.max(1, Math.round(blockMenuH * grow));
            GuiUtil.slicedShadowed(graphics, EditorSkin.MENU, blockMenuX, blockMenuY, blockMenuW, Math.max(shownH, Math.min(blockMenuH, 8)));
            graphics.enableScissor(blockMenuX, blockMenuY, blockMenuX + blockMenuW, blockMenuY + shownH);
            for (Button b : blockMenuButtons) {
                b.render(graphics, mouseX, mouseY, partialTick);
            }
            graphics.disableScissor();
            GuiUtil.setShadowFloor(-99.5F);
            graphics.flush();
            graphics.pose().popPose();
        }

        drawCleaning(graphics);
        if (dragStack != null) {
            graphics.flush();
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 200);
            // shrinks toward the mouse while over the trash or the side bar
            float shrink = 1.0F - TRASH_SHRINK * Math.max(trashOpen, paletteOpen);
            graphics.pose().translate(mouseX, mouseY, 0);
            graphics.pose().scale(shrink, shrink, 1);
            graphics.pose().translate(-dragOffX, -dragOffY, 0);
            graphics.pose().scale(zoom, zoom, 1);
            // the canvas spot under the dragged block's top-left corner, for the pattern seen through its holes
            BlockPainter.setPatternOrigin(Mth.floor(cx(mouseX - dragOffX * shrink)), Mth.floor(cy(mouseY - dragOffY * shrink)));
            BlockPainter.drawStack(graphics, font, dragStack, 0, 0, program);
            graphics.flush();
            BlockPainter.setPatternOrigin(0, 0);
            graphics.pose().popPose();
        }
        if (popup == null) {
            renderQueuedTooltip(graphics, font, realMouseX, realMouseY);
        }
        tooltipItem = ItemStack.EMPTY;
        tooltipText = null;
        if (popup != null) {
            graphics.flush();
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 300);
            popup.render(graphics, font, width, height, realMouseX, realMouseY, partialTick);
            graphics.flush();
            graphics.pose().popPose();
        }
    }

    private boolean onScreen(EditorLayout.BlockNode node) {
        int x = sx(node.x());
        int y = sy(node.y());
        return x < width && x + (EditorLayout.width(node.block()) + 8) * zoom > PALETTE_W
                && y < height - STATUS_H && y + (EditorLayout.height(node.block()) + 8) * zoom > TOP_H;
    }

    private float openingProgress() {
        long now = Util.getMillis();
        if (openedAt == 0) {
            openedAt = now;
        }
        float phase = Math.min(1.0F, (now - openedAt) / (float) OPEN_ANIMATION_MS);
        return 1.0F - (float) Math.pow(1.0F - phase, 3);
    }

    private void drawCanvasBackground(GuiGraphics graphics) {
        Slice tile = Slice.of(EditorSkin.BACKGROUND);
        int tw = Math.max(1, tile.width);
        int th = Math.max(1, tile.height);
        // drawn in canvas units, so it scales with the blocks
        // covers the whole screen (the scissor keeps it to the canvas), so it also fills behind the bars while they slide in
        int x = Mth.floor(cx(0) / tw) * tw;
        int y = Mth.floor(cy(0) / th) * th;
        int w = Mth.ceil(width / zoom) + 2 * tw;
        int h = Mth.ceil(height / zoom) + 2 * th;
        graphics.pose().pushPose();
        graphics.pose().translate(PALETTE_W + panX, TOP_H + panY, 0);
        graphics.pose().scale(zoom, zoom, 1);
        GuiUtil.sliced(graphics, EditorSkin.BACKGROUND, x, y, w, h);
        graphics.pose().popPose();
    }

    static double ease(double current, double target, double seconds) {
        double next = current + (target - current) * (1 - Math.exp(-seconds * 20));
        return Math.abs(target - next) < 0.5 ? target : next;
    }

    private void drawPaletteName(GuiGraphics graphics, Theme theme, BlockKind kind, int textY) {
        drawPaletteName(graphics, theme, kind, textY, PALETTE_NAME_X, PALETTE_NAME_W);
    }

    // nameX / nameW: where the name may show (value blocks keep clear of their notch and bump)
    private void drawPaletteName(GuiGraphics graphics, Theme theme, BlockKind kind, int textY, int nameX, int nameW) {
        drawPaletteName(graphics, theme, Component.translatable(kind.translationKey()), BlockEditors.get(kind).textColor(theme),
                textY, nameX, nameW);
    }

    private void drawPaletteName(GuiGraphics graphics, Theme theme, Component name, int color, int textY, int nameX, int nameW) {
        boolean shadow = theme.blockTextShadow != 0;
        EditorSkin.drawScrolling(graphics, nameX, textY - 1, nameW, font.lineHeight + 2, font.width(name),
                offset -> graphics.drawString(font, name, nameX - offset, textY, color, shadow));
    }

    private void drawPalette(GuiGraphics graphics, Theme theme, int mouseX, int mouseY) {
        long now = System.nanoTime();
        double seconds = paletteFrame == 0 ? 0 : Math.min(0.1, (now - paletteFrame) / 1.0E9);
        paletteShown = ease(paletteShown, paletteTarget, seconds);
        paletteFrame = now;
        updateCategoryPanel(mouseX, mouseY);
        categoriesShown = easeTo(categoriesShown, categoriesOpen ? 1.0F : 0.0F, (float) seconds, 16);
        int shift = categoryShift();
        graphics.pose().pushPose();
        graphics.pose().translate(shift, 0, 0);
        GuiUtil.slicedShadowed(graphics, EditorSkin.SIDE_BAR, 0, TOP_H, PALETTE_W, height - STATUS_H - TOP_H);
        drawCategoryStrip(graphics, theme);
        graphics.pose().translate(PALETTE_STRIP_W, 0, 0);
        drawPaletteContent(graphics, theme, shift + PALETTE_STRIP_W);
        graphics.flush();
        graphics.pose().popPose();
        if (isNarrator() && dragStack == null && categoryPanelRight() <= 0 && mouseX >= PALETTE_STRIP_W && mouseX < PALETTE_W) {
            paletteAt(mouseX, mouseY)
                    .filter(hit -> hit.pin() != null ? unusable(hit.pin()) : unusable(hit.kind()))
                    .ifPresent(hit -> showTooltip(ItemStack.EMPTY, Component.translatable("npc_assembler.narrators.incompatible_tooltip")));
        }
        if (categoryPanelRight() > 0) {
            // on top of the side bar: it goes further than the side bar and stops on the strip's line (parallax)
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 10);
            drawCategoryPanel(graphics, theme, categoryPanelRight() - CATEGORY_PANEL_W, mouseX, mouseY);
            graphics.flush();
            graphics.pose().popPose();
        }
    }

    // The side bar's own blocks list, drawn from x 0 (left is where it starts on screen, for the scissor).
    private void drawPaletteContent(GuiGraphics graphics, Theme theme, int left) {
        EditorSkin.drawTitle(graphics, font, Component.translatable("npc_assembler.editor.palette"),
                8, TOP_H + 5, theme.sidebarText);
        int listTop = TOP_H + 20;
        int listBottom = height - STATUS_H;
        clampPaletteScroll();
        graphics.enableScissor(left, listTop, left + PALETTE_CONTENT_W, listBottom);
        int y = TOP_H + 24 - paletteScroll;
        for (PaletteSection section : paletteSections()) {
            y += PALETTE_CATEGORY_MARGIN;
            Component title = Component.translatable(section.key()).withStyle(ChatFormatting.BOLD);
            EditorSkin.FoldButton.drawArrow(graphics, 8, y,
                    EditorSkin.FoldArrow.of(FOLDED_PALETTE.contains(section.key())));
            int titleX = 8 + EditorSkin.FoldButton.ARROW_SIZE + 3;
            if (section.pinned()) {
                // the pin icon between the arrow and the title
                RenderSystem.enableBlend();
                graphics.blit(EditorSkin.PIN, titleX, y - 1, 0, 0, EditorSkin.PIN_W, EditorSkin.PIN_H, EditorSkin.PIN_W, EditorSkin.PIN_H);
                RenderSystem.disableBlend();
                titleX += EditorSkin.PIN_W + 3;
            } else if (section.bundle()) {
                drawBundleIcon(graphics, titleX, y);
                titleX += EditorSkin.BUNDLE_SIZE + 3;
            }
            graphics.drawString(font, title, titleX, y, theme.sidebarText, false);
            int lineX = titleX + font.width(title) + 4;
            graphics.fill(lineX, y + 4, PALETTE_CONTENT_W - 8, y + 5, theme.sidebarText);
            y += PALETTE_CATEGORY_H;
            if (!FOLDED_PALETTE.contains(section.key())) {
                for (FormattedCharSequence line : noticeLines(section)) {
                    graphics.drawString(font, line, 8, y, section.bundle() ? theme.sidebarText : NOTICE_COLOR, false);
                    y += font.lineHeight;
                }
                y += noticeHeight(section) > 0 ? NOTICE_GAP : 0;
            }
            for (PinnedBlocks.Pin pin : shownPins(section)) {
                boolean gray = pin.hasData() ? unusable(pin) : unusable(pin.kind());
                grayIf(graphics, gray);
                if (pin.hasData()) {
                    drawDataPin(graphics, theme, pin, y, section.bundle());
                } else {
                    drawKindEntry(graphics, theme, pin.kind(), y);
                }
                ungray(graphics, gray);
                y += pinStep(pin);
            }
            for (BlockKind kind : shownKinds(section)) {
                boolean gray = unusable(kind);
                grayIf(graphics, gray);
                drawKindEntry(graphics, theme, kind, y);
                ungray(graphics, gray);
                y += entryStep(kind);
            }
        }
        graphics.disableScissor();
        int content = paletteHeight();
        int shown = listBottom - listTop;
        if (content > shown) {
            int barH = Math.max(12, shown * shown / content);
            int barY = listTop + (int) ((shown - barH) * (double) paletteScroll / (content - shown));
            graphics.fill(PALETTE_CONTENT_W - 5, barY, PALETTE_CONTENT_W - 3, barY + barH, (theme.sidebarText & 0xFFFFFF) | 0xC0000000);
        }
    }

    // A palette entry a narrator can't use is drawn through a gray filter: everything in it (skin, holes, text) is
    // multiplied by UNUSABLE_TINT (opaque, so the overlapping slices show no seams).
    private static void grayIf(GuiGraphics graphics, boolean gray) {
        if (gray) {
            graphics.flush();
            RenderSystem.enableBlend();
            GuiUtil.tint(UNUSABLE_TINT, UNUSABLE_TINT, UNUSABLE_TINT, UNUSABLE_ALPHA);
        }
    }

    private static void ungray(GuiGraphics graphics, boolean gray) {
        if (gray) {
            graphics.flush();
            GuiUtil.untint();
        }
    }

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

    // Dragged blocks over the side bar are deleted when dropped, once they have been over the canvas.
    private boolean overPaletteBin(double mouseX) {
        return dragStack != null && dragLeftPalette && mouseX < PALETTE_W;
    }

    // The trash in the canvas's bottom left: slides up while blocks are dragged, opens over it.
    private void drawTrash(GuiGraphics graphics, int mouseX, int mouseY) {
        long now = System.nanoTime();
        float seconds = trashFrame == 0 ? 0 : (float) Math.min(0.1, (now - trashFrame) / 1.0E9);
        trashFrame = now;
        trashShown = easeTo(trashShown, dragStack != null || !cleaning.isEmpty() ? 1.0F : 0.0F, seconds, 14);
        if (dragStack != null && mouseX >= PALETTE_W) {
            dragLeftPalette = true;
        }
        trashOpen = easeTo(trashOpen, overTrash(mouseX, mouseY) || !cleaning.isEmpty() ? 1.0F : 0.0F, seconds, 18);
        paletteOpen = easeTo(paletteOpen, overPaletteBin(mouseX) ? 1.0F : 0.0F, seconds, 18);
        if (trashShown <= 0.0F) {
            return;
        }
        int x = trashX();
        // hidden: its top is at the bottom bar's top edge. The scissor keeps it behind the bar
        int y = trashY() + Math.round((1.0F - trashShown) * ((TRASH_BOTTOM_V - TRASH_TOP_V) * TRASH_SCALE + TRASH_MARGIN));
        graphics.enableScissor(PALETTE_W, TOP_H, width, height - STATUS_H);
        graphics.pose().pushPose();
        // drawn in texture pixels from here on
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(TRASH_SCALE, TRASH_SCALE, 1);
        graphics.blit(EditorSkin.TRASH, 0, TRASH_LID_V, TRASH_TEX_W, TRASH_TEX_H - TRASH_LID_V,
                0, TRASH_LID_V, TRASH_TEX_W, TRASH_TEX_H - TRASH_LID_V, TRASH_TEX_W, TRASH_TEX_H);
        // the lid is drawn TRASH_LID_SEAT pixels lower than in the texture, over the bin's opening.
        // open, it turns on its left hinge and lifts a little
        graphics.pose().translate(TRASH_HINGE_U, TRASH_LID_SEAT + TRASH_HINGE_V - 1.5F * trashOpen, 0);
        graphics.pose().mulPose(Axis.ZP.rotationDegrees(-TRASH_LID_ANGLE * trashOpen));
        graphics.pose().translate(-TRASH_HINGE_U, -TRASH_HINGE_V, 0);
        graphics.blit(EditorSkin.TRASH, 0, 0, TRASH_TEX_W, TRASH_LID_V,
                0, 0, TRASH_TEX_W, TRASH_LID_V, TRASH_TEX_W, TRASH_TEX_H);
        graphics.pose().popPose();
        graphics.disableScissor();
        graphics.flush();
    }

    private static float easeTo(float current, float target, float seconds, float speed) {
        float next = current + (target - current) * (1.0F - (float) Math.exp(-seconds * speed));
        return Math.abs(target - next) < 0.01F ? target : next;
    }

    private void drawBars(GuiGraphics graphics, Theme theme) {
        GuiUtil.slicedShadowed(graphics, EditorSkin.TOP_BAR, 0, 0, width, TOP_H);
        Component title = Component.translatable("npc_assembler.editor.title").append(dirty ? " *" : "");
        int logoSize = TOP_H - 8;
        Slice logo = Slice.of(EditorSkin.LOGO);
        GuiUtil.withShadow(graphics, () -> graphics.blit(EditorSkin.LOGO, 4, 4, logoSize, logoSize, 0, 0, logo.width, logo.height, logo.width, logo.height));
        int titleX = 4 + logoSize + 4;
        graphics.drawString(font, title, titleX, 8, theme.editorText, false);
        graphics.drawString(font, "v" + NpcAssembler.VERSION, titleX + font.width(title) + 6, 8,
                theme.editorSubtext, false);
    }

    private void drawBottomBar(GuiGraphics graphics, Theme theme) {
        GuiUtil.sliced(graphics, EditorSkin.BOTTOM_BAR, 0, height - STATUS_H, width, STATUS_H);
        boolean recent = status != null && Util.getMillis() - statusTime < 5000;
        Component left = recent ? status : KeyIcons.translate("npc_assembler.editor.help");
        graphics.drawString(font, left, 6, height - STATUS_H + 4, recent && statusWarning ? theme.colorWarning : theme.editorStatusText, false);
        int missing = countMissingTargets();
        if (missing > 0) {
            Component warn = Component.translatable("npc_assembler.editor.warn_goto", missing);
            graphics.drawString(font, warn, width - font.width(warn) - 6, height - STATUS_H + 4, theme.colorWarning, false);
        }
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


    // A block at canvas (x, y) drawn with its white (selected) outline, but only inside the canvas rectangle
    // (x0, y0)-(x1, y1): the part of the outline where a block is about to connect.
    private void drawOutlinePart(GuiGraphics graphics, Program block, int x, int y, int x0, int y0, int x1, int y1) {
        graphics.flush();
        graphics.enableScissor(sx(x0), sy(y0), sx(x1), sy(y1)); // the scissor is in screen coordinates
        BlockPainter.drawBlock(graphics, font, block, x, y, program, true);
        graphics.flush();
        graphics.disableScissor();
    }

    private int sx(int canvasX) {
        return (int) Math.round(PALETTE_W + panX + canvasX * zoom);
    }

    private int sy(int canvasY) {
        return (int) Math.round(TOP_H + panY + canvasY * zoom);
    }

    // Zoom steps where every texture pixel covers a whole number of screen pixels.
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
        if (zoom == targetZoom) {
            return;
        }
        long now = System.nanoTime();
        double seconds = Math.min(0.1, (now - zoomTime) / 1.0E9);
        zoomTime = now;
        // exponential ease: covers most of the way in the first frames, then slows down
        double blend = 1 - Math.exp(-seconds * 20);
        zoom = (float) (Math.log(zoom) + (Math.log(targetZoom) - Math.log(zoom)) * blend);
        zoom = (float) Math.exp(zoom);
        boolean done = Mth.abs(zoom - targetZoom) < 0.002F;
        if (done) {
            zoom = targetZoom;
        }
        panX = zoomAnchorX - PALETTE_W - zoomCanvasX * zoom;
        panY = zoomAnchorY - TOP_H - zoomCanvasY * zoom;
        if (done) {
            // on whole screen pixels, so the pixels of every block line up evenly
            double gui = minecraft.getWindow().getGuiScale();
            panX = Math.round(panX * gui) / gui;
            panY = Math.round(panY * gui) / gui;
            if (inspector != null && !docked(inspector)) {
                rebuildInspector();
            }
        }
    }

    private double cx(double screenX) {
        return (screenX - PALETTE_W - panX) / zoom;
    }

    private double cy(double screenY) {
        return (screenY - TOP_H - panY) / zoom;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (popup != null) {
            return popup.mouseClicked(mouseX, mouseY, button);
        }
        if (dragStack != null) {
            // a copy from the right-click menu follows the mouse: this click places it (on release), a right click cancels it
            if (button == 1) {
                cancelHeldCopy();
            }
            return true;
        }
        if (!blockMenuButtons.isEmpty()) {
            for (Button b : List.copyOf(blockMenuButtons)) {
                if (b.mouseClicked(mouseX, mouseY, button)) {
                    return true;
                }
            }
            boolean onMenu = mouseX >= blockMenuX && mouseX < blockMenuX + blockMenuW
                    && mouseY >= blockMenuY && mouseY < blockMenuY + blockMenuH;
            closeBlockMenu();
            if (onMenu) {
                return true;
            }
            // a click elsewhere closes the menu and still does what it does
        }
        if (menuOpen) {
            for (Button b : menuButtons) {
                if (b.mouseClicked(mouseX, mouseY, button)) {
                    return true;
                }
            }
            if (templatesOpen) {
                for (Button b : templateButtons) {
                    if (b.mouseClicked(mouseX, mouseY, button)) {
                        return true;
                    }
                }
            }
            boolean onMenu = mouseX >= menuX && mouseX < menuX + menuW && mouseY >= menuY && mouseY < menuY + menuH
                    || templatesOpen && mouseX >= subX && mouseX < subX + subW && mouseY >= subY && mouseY < subY + subH;
            if (onMenu) {
                return true;
            }
            if (!fileButton.isMouseOver(mouseX, mouseY)) {
                menuOpen = false;
            }
        }
        if (mouseY >= height - STATUS_H) {
            return false; // the bottom bar covers the panel: nothing under it can be clicked
        }
        if (inspector != null && inspector.moving() && inspector.contains(mouseX, mouseY)) {
            return true; // wait until the panel has arrived
        }
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (inspector != null && inspector.contains(mouseX, mouseY)) {
            return true;
        }
        setFocused(null);
        if (mouseY < TOP_H || mouseY >= height - STATUS_H) {
            return false;
        }
        pressX = mouseX;
        pressY = mouseY;
        moved = false;
        if (categoryShift() > 0 && mouseX < categoryShift() + PALETTE_W) {
            // the category panel is out: a click picks a category, the moved side bar ignores clicks meanwhile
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
                    openBundleMenu(hit.get().pin(), mouseX, mouseY); // bundle blocks with their data: Rename, Remove
                } else if (hit.get().pin() != null) {
                    openPinMenu(hit.get().pin(), mouseX, mouseY); // pinned blocks with their data: Rename, Unpin, bundle
                } else {
                    openBlockMenu(null, hit.get().kind(), mouseX, mouseY); // only Pin / Unpin for a palette entry
                }
                return true;
            }
            if (hit.isPresent() && button == 0 && (hit.get().pin() != null ? unusable(hit.get().pin()) : unusable(hit.get().kind()))) {
                return true; // grayed out in a narrator's editor
            }
            if (hit.isPresent() && button == 0) {
                List<Program> stack = new ArrayList<>();
                if (hit.get().pin() != null) {
                    stack.addAll(hit.get().pin().copy()); // a copy of the pinned blocks, settings included
                } else {
                    Program created = Program.create(hit.get().kind());
                    BlockEditors.of(created).onCreated(created);
                    stack.add(created);
                }
                if (stack.isEmpty()) {
                    return true;
                }
                if (isNarrator()) {
                    // The NPC becomes The player, the NPC's look and held item are off
                    stack.forEach(NarratorRules::adapt);
                }
                pushUndo();
                dragStack = stack;
                dragOrigin = null;
                dragLeftPalette = false;
                dragOffX = (mouseX - PALETTE_STRIP_W - 8) * zoom;
                int top = hit.get().y();
                dragOffY = (mouseY - top) * zoom;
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
                    menuPressNode = node; // the menu opens on release, a drag still pans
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

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (popup != null) {
            return true;
        }
        if (super.mouseDragged(mouseX, mouseY, button, dragX, dragY)) {
            return true;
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
            if (inspector != null) {
                rebuildInspector();
            }
        } else if (panning) {
            panX = panStartX + (mouseX - pressX);
            panY = panStartY + (mouseY - pressY);
            if (inspector != null) {
                rebuildInspector();
            }
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (popup != null) {
            return true;
        }
        if (dragStack != null) {
            if (holdCopy) {
                holdCopy = false; // the release of the Copy click: the copy keeps following the mouse
                return true;
            }
            drop(mouseX, mouseY);
            resetPress();
            return true;
        }
        if (!moved) {
            boolean modifier = hasShiftDown() || hasControlDown();
            if (button == 0 && !modifier && (pressedNode != null || pressedAnswer != null || pressedHat || panning)) {
                clearMulti(); // a plain click (on a block or the canvas) ends the multi-selection
            }
            if (menuPressNode != null) {
                EditorLayout.BlockNode node = menuPressNode;
                menuGrabX = pressX - sx(node.x());
                menuGrabY = pressY - sy(node.y());
                if (isMulti(node.block())) {
                    openGroupMenu(mouseX, mouseY); // the whole multi-selection: Copy, Pin with data, Delete
                } else {
                    clearMulti();
                    openBlockMenu(node.block(), node.block().kind(), mouseX, mouseY);
                    menuBlock = node.block();
                }
            } else if (button == 0 && modifier && pressedNode != null) {
                selectMulti(pressedNode);
            } else if (menuPressCanvas) {
                openBlockMenu(null, null, mouseX, mouseY); // the canvas's menu: Clean canvas
            } else if (pressedAnswer != null) {
                openInspector(pressedAnswer.block());
            } else if (pressedNode != null) {
                openInspector(pressedNode.block());
            } else if (pressedHat) {
                openInspector(Inspector.BASE);
            } else if (panning && (docked() || (inspector != null && inspector.popup))) {
                closeInspector(); // a click on the empty canvas deselects (and closes a value block's popup)
            }
        }
        resetPress();
        return super.mouseReleased(mouseX, mouseY, button);
    }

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
        if (popup != null) {
            return true;
        }
        closeBlockMenu();
        if (scrollPanel(mouseX, mouseY, scrollY)) {
            return true;
        }
        if (super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)) {
            return true;
        }
        return scroll(mouseX, mouseY, scrollY);
    }
    //?} else {
    /*@Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (popup != null) {
            return true;
        }
        closeBlockMenu();
        if (scrollPanel(mouseX, mouseY, delta)) {
            return true;
        }
        if (super.mouseScrolled(mouseX, mouseY, delta)) {
            return true;
        }
        return scroll(mouseX, mouseY, delta);
    }
    *///?}

    // The wheel over the settings panel scrolls the panel, not the buttons under the mouse.
    private boolean scrollPanel(double mouseX, double mouseY, double delta) {
        if (categoryShift() > 0 && mouseX < categoryShift() + PALETTE_W) {
            return true;
        }
        if (mouseX < PALETTE_W && mouseY >= TOP_H && mouseY < height - STATUS_H) {
            paletteTarget -= delta * 20;
            clampPaletteScroll();
            return true;
        }
        if (inspector == null || !inspector.contains(mouseX, mouseY)) {
            return false;
        }
        if (getChildAt(mouseX, mouseY).orElse(null) instanceof MultiLineEditBox) {
            return false;
        }
        inspector.scrollBy(-delta * 16);
        return true;
    }

    private boolean scroll(double mouseX, double mouseY, double delta) {
        if (inspector != null && inspector.contains(mouseX, mouseY)) {
            inspector.scrollBy(-delta * 16);
            return true;
        }
        if (mouseX < PALETTE_W) {
            return false;
        }
        // the wheel zooms, keeping the point under the mouse in place (dragging the canvas moves it)
        float[] zooms = zoomSteps();
        int step = 0;
        while (step < zooms.length - 1 && zooms[step] < targetZoom - 1.0E-4F) {
            step++;
        }
        int next = Mth.clamp(step + (delta > 0 ? 1 : -1), 0, zooms.length - 1);
        if (Mth.abs(zooms[next] - targetZoom) < 1.0E-4F) {
            return true;
        }
        zoomAnchorX = mouseX;
        zoomAnchorY = mouseY;
        zoomCanvasX = cx(mouseX);
        zoomCanvasY = cy(mouseY);
        targetZoom = zooms[next];
        zoomTime = System.nanoTime();
        setStatus(Component.translatable("npc_assembler.editor.zoom", Math.round(targetZoom * 100)), false);
        if (inspector != null) {
            rebuildInspector();
        }
        return true;
    }

    // One block type of the palette, its row starting at y.
    private void drawKindEntry(GuiGraphics graphics, Theme theme, BlockKind kind, int y) {
        Program preview = preview(kind);
        if (preview != null) {
            // drawn like on the canvas, holes included (Condition with its first output only)
            // scaled down when wider than the palette (e.g. Compare items)
            float scale = previewScale(preview);
            graphics.pose().pushPose();
            graphics.pose().translate(8, y, 0);
            graphics.pose().scale(scale, scale, 1);
            BlockPainter.drawPreview(graphics, font, preview, 0, 0, PALETTE_CONTENT_W - 16);
            graphics.flush();
            graphics.pose().popPose();
            graphics.flush();
            return;
        }
        if (isSlotKind(kind)) {
            // value blocks with an item slot keep their size, the name on their right
            GuiUtil.slicedShadowed(graphics, BlockPainter.skin(kind), 8, y, EditorLayout.SLOT_VALUE_W, EditorLayout.SLOT_VALUE_H);
            graphics.drawString(font, Component.translatable(kind.translationKey()), 8 + EditorLayout.SLOT_VALUE_W + 4,
                    y + (EditorLayout.SLOT_VALUE_H - 8) / 2, theme.sidebarText, false);
            return;
        }
        if (isValueKind(kind)) {
            // value blocks are thinner and have no bump: centred in the row
            int top = y;
            int entryH = valueEntryH(kind);
            GuiUtil.slicedShadowed(graphics, BlockPainter.skin(kind), 8, top, PALETTE_CONTENT_W - 16, entryH);
            // (Check entity data value: after the coloured strip on its left)
            int inset = kind == BlockKinds.DATA_VALUE || kind == BlockKinds.SCOREBOARD_VALUE || kind == BlockKinds.GET_VARIABLE || kind == BlockKinds.GET_GLOBAL_VARIABLE ? EditorLayout.DATA_VALUE_TEXT_X - EditorLayout.VALUE_TEXT_X : 0;
            drawPaletteName(graphics, theme, kind, top + (entryH - 8) / 2, PALETTE_NAME_X + 2 + inset, PALETTE_NAME_W - 8 - inset);
            return;
        }
        GuiUtil.slicedShadowed(graphics, BlockPainter.skin(kind), 8, y, PALETTE_CONTENT_W - 16, PALETTE_ENTRY_H + EditorLayout.OVERLAP);
        drawPaletteName(graphics, theme, kind, y + EditorLayout.TEXT_Y);
    }

    // Pinned blocks with their data (Pin with data): a bar with the first block's skin and name in italics, and the
    // pin icon on its right. A group shows "+N" after the name and the next block's bar peeking out under it. A
    // single value block is drawn like the palette's value blocks.
    // (bundle: an entry of the Bundle category, with the bundle icon instead of the pin)
    private void drawDataPin(GuiGraphics graphics, Theme theme, PinnedBlocks.Pin pin, int y, boolean bundle) {
        List<Program> blocks = pin.blocks();
        Program first = blocks.get(0);
        // the name typed when it was pinned, in italics (pinned types show theirs upright)
        Component name = (pin.name().isEmpty() ? dataPinLabel(blocks) : Component.literal(pin.name())).copy().withStyle(ChatFormatting.ITALIC);
        int color = BlockEditors.get(first.kind()).textColor(theme);
        int iconW = bundle ? EditorSkin.BUNDLE_SIZE : EditorSkin.PIN_W;
        int iconH = bundle ? EditorSkin.BUNDLE_SIZE : EditorSkin.PIN_H;
        int pinX = PALETTE_CONTENT_W - 8 - 5 - iconW;
        if (first instanceof ValueBlock<?> value && blocks.size() == 1) {
            int entryH = valueEntryH(first.kind());
            GuiUtil.slicedShadowed(graphics, BlockPainter.valueSkin(value), 8, y, PALETTE_CONTENT_W - 16, entryH);
            drawPaletteName(graphics, theme, name, color, y + (entryH - 8) / 2, PALETTE_NAME_X + 2, pinX - PALETTE_NAME_X - 5);
            drawPinIcon(graphics, pinX, y + (entryH - iconH) / 2, bundle);
            return;
        }
        if (blocks.size() > 1) {
            // the next block's bar, a little lower and to the right, as if the group were a pile
            GuiUtil.slicedShadowed(graphics, BlockPainter.skin(blocks.get(1).kind()), 11, y + DATA_PIN_PILE, PALETTE_CONTENT_W - 19,
                    PALETTE_ENTRY_H + EditorLayout.OVERLAP);
            graphics.flush();
        }
        GuiUtil.slicedShadowed(graphics, BlockPainter.skin(first.kind()), 8, y, PALETTE_CONTENT_W - 16, PALETTE_ENTRY_H + EditorLayout.OVERLAP);
        drawPaletteName(graphics, theme, name, color, y + EditorLayout.TEXT_Y, PALETTE_NAME_X, pinX - PALETTE_NAME_X - 3);
        drawPinIcon(graphics, pinX, y + EditorLayout.TEXT_Y - 1 + (EditorSkin.PIN_H - iconH) / 2, bundle);
    }

    private static final int DATA_PIN_PILE = 3;

    private static void drawBundleIcon(GuiGraphics graphics, int x, int y) {
        int size = EditorSkin.BUNDLE_SIZE;
        RenderSystem.enableBlend();
        graphics.blit(EditorSkin.BUNDLE, x, y, 0, 0, size, size, size, size);
        RenderSystem.disableBlend();
    }

    private void drawPinIcon(GuiGraphics graphics, int x, int y, boolean bundle) {
        if (bundle) {
            drawBundleIcon(graphics, x, y);
            return;
        }
        RenderSystem.enableBlend();
        graphics.blit(EditorSkin.PIN, x, y, 0, 0, EditorSkin.PIN_W, EditorSkin.PIN_H, EditorSkin.PIN_W, EditorSkin.PIN_H);
        RenderSystem.disableBlend();
    }

    // Row height of a pinned entry, and from it to the next one.
    private static int pinEntryH(PinnedBlocks.Pin pin) {
        if (!pin.hasData()) {
            return entryH(pin.kind());
        }
        List<Program> blocks = pin.blocks();
        if (blocks.size() == 1 && blocks.get(0) instanceof ValueBlock<?>) {
            return valueEntryH(blocks.get(0).kind());
        }
        return PALETTE_ENTRY_H + (blocks.size() > 1 ? DATA_PIN_PILE : 0);
    }

    private static int pinStep(PinnedBlocks.Pin pin) {
        if (!pin.hasData()) {
            return entryStep(pin.kind());
        }
        List<Program> blocks = pin.blocks();
        return pinEntryH(pin) + (blocks.size() == 1 && blocks.get(0) instanceof ValueBlock<?> ? 5 : 6);
    }

    private static int entryH(BlockKind kind) {
        return preview(kind) != null ? previewEntryH(preview(kind))
                : isSlotKind(kind) ? EditorLayout.SLOT_VALUE_H : isValueKind(kind) ? valueEntryH(kind) : PALETTE_ENTRY_H;
    }

    // Palette categories folded with their title's arrow (by translation key: BlockCategory is a record that only
    // holds its weight, so categories with the same weight are equal), kept while the game runs.
    private static final Set<String> FOLDED_PALETTE = new HashSet<>();
    private static final String PINNED_KEY = "npc_assembler.editor.palette.pinned";
    // the Bundle "category" (see BundleBlocks): not a BlockCategory, it is listed under the real ones in the panel
    private static final String BUNDLE_KEY = "npc_assembler.editor.palette.bundle";

    // One titled group of the palette: a block category, or the pinned blocks (see PinnedBlocks).
    // (the Pinned section lists pins: pinned types and pinned blocks with their data, in pinning order)
    // (bundle: the Bundle category's section, its pins are the server-wide bundle's entries)
    private record PaletteSection(String key, List<BlockKind> kinds, boolean pinned, List<PinnedBlocks.Pin> pins, boolean bundle) {
        PaletteSection(String key, List<BlockKind> kinds, boolean pinned, List<PinnedBlocks.Pin> pins) {
            this(key, kinds, pinned, pins, false);
        }
    }

    // A red warning under a section's title: the Legacy category tells its blocks will be removed.
    private static final int NOTICE_COLOR = 0xFFB02020;
    private static final int NOTICE_GAP = 4;

    private List<FormattedCharSequence> noticeLines(PaletteSection section) {
        if (section.bundle()) {
            // how to fill it, with "server wide" in bold (theme's text colour, not red)
            return font.split(Component.translatable("npc_assembler.editor.palette.bundle.notice",
                    Component.translatable("npc_assembler.editor.palette.bundle.notice_bold").withStyle(ChatFormatting.BOLD)),
                    PALETTE_CONTENT_W - 16);
        }
        if (!section.key().equals(BlockCategories.LEGACY.translationKey())) {
            return List.of();
        }
        return font.split(Component.translatable("npc_assembler.editor.palette.legacy.notice"), PALETTE_CONTENT_W - 16);
    }

    private int noticeHeight(PaletteSection section) {
        int lines = noticeLines(section).size();
        return lines == 0 ? 0 : lines * font.lineHeight;
    }

    // The notice's height with its gap, or 0 while the section is folded.
    private int shownNoticeHeight(PaletteSection section) {
        int h = noticeHeight(section);
        return h == 0 || FOLDED_PALETTE.contains(section.key()) ? 0 : h + NOTICE_GAP;
    }

    // A palette entry under the mouse, with the top of its row (a pinned type is in the palette twice).
    // pin: set for pinned blocks with their data (kind is null then)
    // bundle: the entry is in the Bundle category
    private record PaletteHit(BlockKind kind, PinnedBlocks.Pin pin, int y, boolean bundle) {
        PaletteHit(BlockKind kind, PinnedBlocks.Pin pin, int y) {
            this(kind, pin, y, false);
        }
    }

    private static List<BlockKind> shownKinds(PaletteSection section) {
        return FOLDED_PALETTE.contains(section.key()) ? List.of() : section.kinds();
    }

    private static List<PinnedBlocks.Pin> shownPins(PaletteSection section) {
        return FOLDED_PALETTE.contains(section.key()) ? List.of() : section.pins();
    }

    private static int pinsHeight(List<PinnedBlocks.Pin> pins) {
        int h = 0;
        for (PinnedBlocks.Pin pin : pins) {
            h += pinStep(pin);
        }
        return h;
    }

    // The palette section whose title row is under the mouse, if any (by its translation key).
    private Optional<String> paletteTitleAt(double mouseX, double mouseY) {
        mouseX -= PALETTE_STRIP_W;
        if (mouseY < TOP_H + 20 || mouseY >= height - STATUS_H || mouseX < 4 || mouseX >= PALETTE_CONTENT_W - 4) {
            return Optional.empty();
        }
        int y = TOP_H + 24 - paletteScroll;
        for (PaletteSection section : paletteSections()) {
            y += PALETTE_CATEGORY_MARGIN;
            if (mouseY >= y - 2 && mouseY < y + 10) {
                return Optional.of(section.key());
            }
            y += PALETTE_CATEGORY_H + shownNoticeHeight(section) + pinsHeight(shownPins(section)) + kindsHeight(shownKinds(section));
        }
        return Optional.empty();
    }

    // The "Pinned" section on top, only while a block is pinned, then the category picked in the category panel.
    // The Bundle category shows only the bundle (with its how-to notice, even while empty).
    private static List<PaletteSection> paletteSections() {
        List<PaletteSection> shown = new ArrayList<>();
        if (bundleShown()) {
            shown.add(new PaletteSection(BUNDLE_KEY, List.of(), false, BundleBlocks.pins(), true));
            return shown;
        }
        List<PinnedBlocks.Pin> pinned = PinnedBlocks.pins();
        if (!pinned.isEmpty()) {
            shown.add(new PaletteSection(PINNED_KEY, List.of(), true, pinned));
        }
        BlockCategory category = shownCategory();
        if (category == null) {
            return shown;
        }
        // blocks without a subcategory under the category's own title, then one titled section per subcategory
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
            shown.add(new PaletteSection(category.translationKey(), loose, false, List.of()));
        }
        List<BlockSubcategory> subs = new ArrayList<>(groups.keySet());
        subs.sort(Comparator.comparingInt(BlockSubcategory::weight).reversed()); // stable: equal weights keep their order
        for (BlockSubcategory sub : subs) {
            shown.add(new PaletteSection(sub.translationKey(), groups.get(sub), false, List.of()));
        }
        return shown;
    }

    // The category the side bar shows (by translation key, see FOLDED_PALETTE), kept while the game runs.
    private static String shownCategoryKey;

    // Every category that has blocks, in palette order (what the category panel lists).
    private static List<BlockCategory> paletteCategories() {
        List<BlockCategory> categories = new ArrayList<>();
        for (BlockCategory category : BlockCategory.all()) {
            if (!category.kinds().isEmpty()) {
                categories.add(category);
            }
        }
        return categories;
    }

    // The picked category, or the first one when none was picked yet (or it is gone).
    private static BlockCategory shownCategory() {
        if (bundleShown()) {
            return null;
        }
        List<BlockCategory> categories = paletteCategories();
        for (BlockCategory category : categories) {
            if (category.translationKey().equals(shownCategoryKey)) {
                return category;
            }
        }
        return categories.isEmpty() ? null : categories.get(0);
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
        FOLDED_PALETTE.remove(shownCategoryKey); // a folded category would show nothing
        paletteTarget = 0;
        paletteShown = 0;
        clampPaletteScroll();
        categoriesOpen = false;
        categoriesLocked = true;
    }

    // How far right the side bar is pushed by the category panel: a bit less than the panel moves, so open, the panel
    // covers the strip and its right edge sits on the strip's line.
    private int categoryShift() {
        return Math.round(categoriesShown * (CATEGORY_PANEL_W - PALETTE_STRIP_W));
    }

    // The category panel's right edge on screen (0 closed, CATEGORY_PANEL_W open).
    private int categoryPanelRight() {
        return Math.round(categoriesShown * CATEGORY_PANEL_W);
    }

    // Opens the category panel while the mouse is on the strip, keeps it open while the mouse is on the panel.
    private void updateCategoryPanel(int mouseX, int mouseY) {
        int shift = categoryShift();
        boolean inBar = mouseY >= TOP_H && mouseY < height - STATUS_H;
        boolean onStrip = inBar && mouseX >= shift && mouseX < shift + PALETTE_STRIP_W;
        boolean onPanel = inBar && mouseX >= 0 && mouseX < categoryPanelRight();
        if (!onStrip && categoryPanelRight() == 0) {
            // only once the panel is fully back in: while it closes, the strip slides under the mouse
            categoriesLocked = false;
        }
        if (dragStack != null || menuOpen || popup != null || !blockMenuButtons.isEmpty()) {
            categoriesOpen = false;
        } else if (onStrip && !categoriesLocked) {
            if (!categoriesOpen) {
                categoriesAnchorY = mouseY; // the list opens centred on the mouse
            }
            categoriesOpen = true;
        } else if (!onStrip && !onPanel) {
            categoriesOpen = false;
        }
    }

    // The strip on the side bar's left: an arrow in its middle (pointing left while the panel is out) and a line
    // between it and the blocks.
    private void drawCategoryStrip(GuiGraphics graphics, Theme theme) {
        int color = theme.sidebarText;
        int x = (PALETTE_STRIP_W - 1 - EditorSkin.CATEGORY_ARROW_W) / 2;
        int y = TOP_H + (height - STATUS_H - TOP_H - EditorSkin.CATEGORY_ARROW_H) / 2;
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        if (categoriesOpen) {
            graphics.pose().translate(EditorSkin.CATEGORY_ARROW_W, 0, 0);
            graphics.pose().scale(-1, 1, 1);
        }
        RenderSystem.enableBlend();
        graphics.blit(EditorSkin.CATEGORY_ARROW, 0, 0, 0, 0, EditorSkin.CATEGORY_ARROW_W, EditorSkin.CATEGORY_ARROW_H,
                EditorSkin.CATEGORY_ARROW_W, EditorSkin.CATEGORY_ARROW_H);
        RenderSystem.disableBlend();
        graphics.pose().popPose();
        graphics.fill(PALETTE_STRIP_W - 1, TOP_H + 4, PALETTE_STRIP_W, height - STATUS_H - 4, (color & 0xFFFFFF) | 0x50000000);
    }

    // The category list, its left edge at x (it slides in from off screen).
    private void drawCategoryPanel(GuiGraphics graphics, Theme theme, int x, int mouseX, int mouseY) {
        GuiUtil.slicedShadowed(graphics, EditorSkin.SIDE_BAR, x, TOP_H, CATEGORY_PANEL_W, height - STATUS_H - TOP_H);
        // centred in the light part of the texture (its right edge is CATEGORY_PANEL_EDGE px of darker border)
        Component panelTitle = Component.translatable("npc_assembler.editor.palette.categories");
        int titleW = Math.round(font.width(EditorSkin.title(panelTitle)) * EditorSkin.TITLE_SCALE);
        EditorSkin.drawTitle(graphics, font, panelTitle,
                x + (CATEGORY_PANEL_W - CATEGORY_PANEL_EDGE - titleW) / 2, TOP_H + 5, theme.sidebarText);
        graphics.enableScissor(Math.max(0, x), TOP_H, x + CATEGORY_PANEL_W, height - STATUS_H);
        BlockCategory shown = shownCategory();
        Optional<BlockCategory> hovered = categoryAt(mouseX, mouseY);
        int y = categoryListTop();
        boolean anyIcon = false;
        for (BlockCategory category : paletteCategories()) {
            ResourceLocation id = category.id();
            anyIcon |= id != null && EditorSkin.categoryIcon(id) != null;
        }
        for (BlockCategory category : paletteCategories()) {
            boolean picked = category == shown;
            if (picked || hovered.isPresent() && hovered.get() == category) {
                graphics.fill(x + 4, y, x + CATEGORY_PANEL_W - 6, y + CATEGORY_ROW_H,
                        (theme.sidebarText & 0xFFFFFF) | (picked ? 0x30000000 : 0x18000000));
            }
            Component name = Component.translatable(category.translationKey());
            if (picked) {
                name = name.copy().withStyle(ChatFormatting.BOLD);
            }
            int textX = x + 8;
            if (anyIcon) {
                ResourceLocation id = category.id();
                ResourceLocation icon = id == null ? null : EditorSkin.categoryIcon(id);
                if (icon != null) {
                    int size = EditorSkin.CATEGORY_ICON_SIZE;
                    RenderSystem.enableBlend();
                    graphics.blit(icon, textX, y + (CATEGORY_ROW_H - size) / 2, 0, 0, size, size, size, size);
                    RenderSystem.disableBlend();
                }
                textX += EditorSkin.CATEGORY_ICON_SIZE + 4; // names stay aligned, with or without an icon
            }
            graphics.drawString(font, name, textX, y + (CATEGORY_ROW_H - 8) / 2, theme.sidebarText, false);
            y += CATEGORY_ROW_H;
        }
        // a thin line, then the Bundle (it is not a real category)
        graphics.fill(x + 8, y + BUNDLE_SEPARATOR_H / 2, x + CATEGORY_PANEL_W - CATEGORY_PANEL_EDGE - 8, y + BUNDLE_SEPARATOR_H / 2 + 1,
                (theme.sidebarText & 0xFFFFFF) | 0x80000000);
        y += BUNDLE_SEPARATOR_H;
        boolean bundlePicked = bundleShown();
        if (bundlePicked || isOnBundleRow(mouseX, mouseY)) {
            graphics.fill(x + 4, y, x + CATEGORY_PANEL_W - 6, y + CATEGORY_ROW_H,
                    (theme.sidebarText & 0xFFFFFF) | (bundlePicked ? 0x30000000 : 0x18000000));
        }
        drawBundleIcon(graphics, x + 8 + (EditorSkin.CATEGORY_ICON_SIZE - EditorSkin.BUNDLE_SIZE) / 2,
                y + (CATEGORY_ROW_H - EditorSkin.BUNDLE_SIZE) / 2);
        Component bundleName = Component.translatable(BUNDLE_KEY);
        if (bundlePicked) {
            bundleName = bundleName.copy().withStyle(ChatFormatting.BOLD);
        }
        graphics.drawString(font, bundleName, x + 8 + EditorSkin.CATEGORY_ICON_SIZE + 4, y + (CATEGORY_ROW_H - 8) / 2,
                theme.sidebarText, false);
        drawCategoryFooter(graphics, x, mouseX, mouseY);
        graphics.disableScissor();
    }

    // "Block Idea?" with a Discord button (logo + blue "discord", on the left) under it, at the bottom of the
    // category panel. Clicking the button asks to open DISCORD_URL.
    private void drawCategoryFooter(GuiGraphics graphics, int x, int mouseX, int mouseY) {
        int innerW = CATEGORY_PANEL_W - CATEGORY_PANEL_EDGE;
        int logoY = discordButtonY();
        Component question = Component.translatable("npc_assembler.editor.palette.suggestion").withStyle(ChatFormatting.BOLD);
        int questionW = font.width(question);
        float scale = Math.min(1.0F, (innerW - 4) / (float) questionW); // shrunk only if a translation is too long
        graphics.pose().pushPose();
        graphics.pose().translate(x + (innerW - questionW * scale) / 2.0F, logoY - 4 - 8 * scale, 0);
        graphics.pose().scale(scale, scale, 1);
        graphics.drawString(font, question, 0, 0, CATEGORY_FOOTER_TEXT, false);
        graphics.pose().popPose();

        boolean hovered = isOnDiscordButton(mouseX, mouseY);
        Component link = Component.translatable("npc_assembler.editor.palette.discord")
                .withStyle(hovered ? new ChatFormatting[]{ChatFormatting.BOLD, ChatFormatting.UNDERLINE} : new ChatFormatting[]{ChatFormatting.BOLD});
        int rowX = x + DISCORD_BUTTON_X;
        RenderSystem.enableBlend();
        graphics.blit(EditorSkin.DISCORD, rowX, logoY, 0, 0, EditorSkin.DISCORD_SIZE, EditorSkin.DISCORD_SIZE,
                EditorSkin.DISCORD_SIZE, EditorSkin.DISCORD_SIZE);
        RenderSystem.disableBlend();
        graphics.drawString(font, link, rowX + EditorSkin.DISCORD_SIZE + 6, logoY + (EditorSkin.DISCORD_SIZE - 8) / 2,
                hovered ? CATEGORY_FOOTER_LINK_HOVER : CATEGORY_FOOTER_LINK, false);
    }

    private int discordButtonY() {
        return height - STATUS_H - 5 - EditorSkin.DISCORD_SIZE;
    }

    // Whether the mouse is on the Discord button (logo or text) of the category panel (only while the panel is out).
    private boolean isOnDiscordButton(double mouseX, double mouseY) {
        if (categoryPanelRight() <= 0) {
            return false;
        }
        int left = categoryPanelRight() - CATEGORY_PANEL_W + DISCORD_BUTTON_X;
        int w = EditorSkin.DISCORD_SIZE + 6
                + font.width(Component.translatable("npc_assembler.editor.palette.discord").withStyle(ChatFormatting.BOLD));
        int top = discordButtonY();
        return mouseX >= left && mouseX < left + w && mouseY >= top && mouseY < top + EditorSkin.DISCORD_SIZE;
    }

    // Asks (vanilla link prompt) before opening the Discord invite, then comes back to the editor.
    private void openDiscord() {
        minecraft.setScreen(new net.minecraft.client.gui.screens.ConfirmLinkScreen(open -> {
            if (open) {
                Util.getPlatform().openUri(DISCORD_URL);
            }
            minecraft.setScreen(this);
        }, DISCORD_URL, true));
    }

    // The top of the category list: centred on where the mouse was when the panel opened, kept inside the panel.
    private int categoryListTop() {
        int listH = (paletteCategories().size() + 1) * CATEGORY_ROW_H + BUNDLE_SEPARATOR_H; // + the line and the Bundle
        int top = categoriesAnchorY - listH / 2;
        return Math.max(TOP_H + 22, Math.min(top, height - STATUS_H - CATEGORY_FOOTER_H - 4 - listH));
    }

    // Whether the mouse is on the panel's Bundle row, under the line after the categories.
    private boolean isOnBundleRow(double mouseX, double mouseY) {
        int x = categoryPanelRight() - CATEGORY_PANEL_W;
        if (categoryPanelRight() <= 0 || mouseX < x + 4 || mouseX >= x + CATEGORY_PANEL_W - 6) {
            return false;
        }
        int y = categoryListTop() + paletteCategories().size() * CATEGORY_ROW_H + BUNDLE_SEPARATOR_H;
        return mouseY >= y && mouseY < y + CATEGORY_ROW_H;
    }

    // The category row of the panel under the mouse (only while the panel is out).
    private Optional<BlockCategory> categoryAt(double mouseX, double mouseY) {
        int x = categoryPanelRight() - CATEGORY_PANEL_W;
        if (categoryPanelRight() <= 0 || mouseX < x + 4 || mouseX >= x + CATEGORY_PANEL_W - 6) {
            return Optional.empty();
        }
        int y = categoryListTop();
        for (BlockCategory category : paletteCategories()) {
            if (mouseY >= y && mouseY < y + CATEGORY_ROW_H) {
                return Optional.of(category);
            }
            y += CATEGORY_ROW_H;
        }
        return Optional.empty();
    }

    private int paletteHeight() {
        int h = 4;
        for (PaletteSection section : paletteSections()) {
            h += PALETTE_CATEGORY_MARGIN + PALETTE_CATEGORY_H + shownNoticeHeight(section) + pinsHeight(shownPins(section))
                    + kindsHeight(shownKinds(section));
        }
        return h;
    }

    private void clampPaletteScroll() {
        int shown = height - STATUS_H - TOP_H - 20;
        int max = Math.max(0, paletteHeight() - shown);
        paletteTarget = Mth.clamp(paletteTarget, 0, max);
        paletteShown = Mth.clamp(paletteShown, 0, max);
        paletteScroll = (int) Math.round(paletteShown);
    }

    private Optional<PaletteHit> paletteAt(double mouseX, double mouseY) {
        mouseX -= PALETTE_STRIP_W;
        if (mouseY < TOP_H + 20 || mouseY >= height - STATUS_H) {
            return Optional.empty();
        }
        int y = TOP_H + 24 - paletteScroll;
        for (PaletteSection section : paletteSections()) {
            y += PALETTE_CATEGORY_MARGIN + PALETTE_CATEGORY_H + shownNoticeHeight(section);
            for (PinnedBlocks.Pin pin : shownPins(section)) {
                if (mouseX >= 8 && mouseX < PALETTE_CONTENT_W - 8 && mouseY >= y && mouseY < y + pinEntryH(pin)) {
                    return Optional.of(pin.hasData() ? new PaletteHit(null, pin, y, section.bundle())
                            : new PaletteHit(pin.kind(), null, y, section.bundle()));
                }
                y += pinStep(pin);
            }
            for (BlockKind kind : shownKinds(section)) {
                int entryH = entryH(kind);
                if (mouseX >= 8 && mouseX < PALETTE_CONTENT_W - 8 && mouseY >= y && mouseY < y + entryH) {
                    return Optional.of(new PaletteHit(kind, null, y));
                }
                y += entryStep(kind);
            }
        }
        return Optional.empty();
    }

    private void pickUp(EditorLayout.BlockNode node) {
        pushUndo();
        dragOrigin = program.toJson();
        if (node.hole() != null) {
            // a value block taken out of its hole: the hole stays, empty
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
            setStatus(KeyIcons.translate("npc_assembler.editor.deleted"), false);
            return;
        }
        if (mouseX < PALETTE_W) {
            // a new block dropped back on the side bar without reaching the canvas: nothing changes
            if (origin != null) {
                program = NpcProgram.fromJson(origin);
            }
            if (!undo.isEmpty() && undo.peek().equals(program.toJson())) {
                undo.pop();
            }
            layout = EditorLayout.of(program);
            return;
        }
        markDirty();
        layout = EditorLayout.of(program);
        Optional<ValueSnap> snap = findHole(mouseX, mouseY, stack).filter(ValueSnap::fits);
        Optional<EditorLayout.DropTarget> target = findTarget(mouseX, mouseY, stack);
        if (snap.isPresent()) {
            ValueBlock<?> value = (ValueBlock<?>) stack.get(0);
            if (snap.get().wrap() != null) {
                wrapInNot((NotValue) value, snap.get().wrap());
            } else {
                EditorLayout.HoleNode hole = snap.get().hole();
                ValueBlock<?> replaced = hole.owner().input(hole.setting().key());
                hole.owner().setInput(hole.setting().key(), value);
                if (replaced != null) {
                    // the value that was in the hole pops out, loose just under it
                    program.loose.add(new NpcProgram.LooseStack(hole.x() + 6, hole.y() + hole.h() + 6, new ArrayList<>(List.of(replaced))));
                }
            }
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(
                    NpcAssemblerContent.SOUND_SNAP.get(), 1.0F, 0.8F));
            fixAutoCoordinates();
            syncVariables(); // a value set in a Set variable hole locks its variable to its type
            unsnapMismatched();
            if (inspector != null) {
                rebuildInspector(); // the setting's field is locked while its hole is filled
            }
        } else if (target.isPresent()) {
            target.get().list().addAll(target.get().index(), stack);
            if (target.get().above() != null) {
                // snapped by its bottom onto a loose stack: that stack's blocks stay where they were
                target.get().above().x = target.get().x();
                target.get().above().y -= EditorLayout.stackHeight(stack);
            }
            // click when the block snaps into place (sound npc_assembler:editor.snap, see sounds.json)
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(
                    NpcAssemblerContent.SOUND_SNAP.get(), 1.0F, 0.8F));
        } else {
            int x = (int) cx(mouseX - dragOffX);
            int y = (int) cy(mouseY - dragOffY);
            program.loose.add(new NpcProgram.LooseStack(x, y, stack));
        }
    }

    private Optional<EditorLayout.DropTarget> findTarget(double mouseX, double mouseY) {
        if (dragStack == null || mouseX < PALETTE_W || overTrash(mouseX, mouseY)) {
            return Optional.empty(); // nothing opens room for blocks about to be put back or thrown away
        }
        return findTarget(mouseX, mouseY, dragStack);
    }

    private Optional<EditorLayout.DropTarget> findTarget(double mouseX, double mouseY, List<Program> stack) {
        if (isValueStack(stack)) {
            return Optional.empty(); // value blocks only go in holes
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
            // on top of a loose stack: the dragged stack's bottom meets the loose stack's top
            double dy = target.above() != null ? topY + stackH - target.y() : topY - target.y();
            double distance = dx * dx + dy * dy;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = target;
            }
        }
        return Optional.ofNullable(best);
    }

    private void openInspector(Object target) {
        if (inspector != null && inspector.target == target && docked(inspector)) {
            return;
        }
        closeInspector();
        pushUndo();
        inspector = new Inspector(this, target);
        placeInspector();
        // the panel (and a value block's popup) grows out of the block
        if (inspector != null && (docked(inspector) || inspector.popup)) {
            Optional<int[]> r = blockRect(inspector.target);
            if (r.isPresent()) {
                inspector.startOpening(r.get()[0], r.get()[1], r.get()[2], r.get()[3]);
            }
        }
    }

    void closeInspector() {
        if (inspector != null) {
            if (docked(inspector)) {
                inspector.startClosing();
                leaving.add(inspector);
            } else if (inspector.popup && blockRect(inspector.target).isPresent()) {
                // a value block's popup shrinks back into its block, like it came out of it
                int[] r = blockRect(inspector.target).get();
                inspector.startShrinking(r[0], r[1], r[2], r[3]);
                leaving.add(inspector);
            } else {
                inspector.remove();
            }
            inspector = null;
        }
    }

    private static boolean docked() {
        return Theme.get().panelDocked != 0;
    }

    // A value block's popup always floats above its block, whatever the theme says.
    private static boolean docked(Inspector panel) {
        return docked() && !panel.popup;
    }

    private Optional<int[]> blockRect(Object target) {
        if (target == Inspector.BASE) {
            return Optional.of(new int[]{sx(layout.hatX), sy(layout.hatY), Math.round(EditorLayout.BLOCK_W * zoom), Math.round(EditorLayout.HAT_H * zoom)});
        }
        for (EditorLayout.BlockNode n : layout.blocks) {
            if (n.block() == target) {
                Program block = (Program) target;
                return Optional.of(new int[]{sx(n.x()), sy(n.y()), Math.round(EditorLayout.width(block) * zoom), Math.round(EditorLayout.height(block) * zoom)});
            }
        }
        return Optional.empty();
    }

    void rebuildInspector() {
        if (inspector != null) {
            inspector.remove();
            layout = EditorLayout.of(program);
            placeInspector();
        }
    }

    private void placeInspector() {
        if (docked(inspector)) {
            if (blockRect(inspector.target).isEmpty()) {
                inspector = null;
                return;
            }
            int margin = Theme.get().panelMargin;
            inspector.build(width - Inspector.WIDTH - margin, TOP_H + margin);
            // taller than the room above the bottom bar: it scrolls
            inspector.setMaxHeight(height - STATUS_H - margin - (TOP_H + margin));
            return;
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
                inspector = null;
                return;
            }
            bx = sx(node.x());
            by = sy(node.y());
        }
        int blockW = Math.round((inspector.target instanceof Program pb ? EditorLayout.width(pb) : EditorLayout.BLOCK_W) * zoom);
        int panelW = inspector.width();
        if (inspector.popup) {
            placePopup(bx, by, blockW);
            return;
        }
        int x = bx + blockW + 10;
        if (x + panelW > width - 4) {
            x = bx - panelW - 10;
        }
        x = Mth.clamp(x, PALETTE_W + 4, width - panelW - 4);
        int y = Math.max(TOP_H + 4, by);
        inspector.build(x, y);
        int maxY = height - STATUS_H - 4 - inspector.height();
        if (y > maxY) {
            inspector.remove();
            inspector.build(x, Math.max(TOP_H + 4, maxY));
        }
    }

    // A value block's popup: centred above the block, or below it when there is no room above.
    private void placePopup(int bx, int by, int blockW) {
        // measured first: as wide as its text needs, and its height decides where it goes
        inspector.build(0, 0);
        inspector.remove();
        if (inspector.fitPopupWidth(width - PALETTE_W - 8)) {
            inspector.build(0, 0); // the height at the new width (labels wrap differently)
            inspector.remove();
        }
        int h = inspector.height();
        int panelW = inspector.width();
        int x = Mth.clamp(bx + (blockW - panelW) / 2, PALETTE_W + 4, width - panelW - 4);
        int y = by - h - POPUP_GAP;
        if (y < TOP_H + 4) {
            int blockH = Math.round(EditorLayout.height((Program) inspector.target) * zoom);
            y = Math.min(by + blockH + POPUP_GAP, height - STATUS_H - 4 - h);
        }
        inspector.build(x, Math.max(TOP_H + 4, y));
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        return popup != null ? popup.charTyped(codePoint, modifiers) : super.charTyped(codePoint, modifiers);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (popup != null) {
            return popup.keyPressed(keyCode, scanCode, modifiers);
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (dragStack != null) {
                cancelHeldCopy();
                return true;
            }
            if (!blockMenuButtons.isEmpty()) {
                closeBlockMenu();
                return true;
            }
            if (!multi.isEmpty()) {
                clearMulti();
                return true;
            }
            if (inspector != null) {
                closeInspector();
                setFocused(null);
                return true;
            }
            requestClose();
            return true;
        }
        // Undo / redo work everywhere, even while typing in a field (text fields have no undo of their own).
        // Letters are matched by what the key types, so Ctrl+Z is the Z key on AZERTY keyboards too.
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
        if (super.keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }
        if (getFocused() instanceof EditBox || getFocused() instanceof MultiLineEditBox) {
            return false;
        }
        if (hasControlDown() && isLetter(keyCode, scanCode, 't')) {
            test();
            return true;
        }
        if (hasControlDown() && isLetter(keyCode, scanCode, 's')) {
            if (hasShiftDown()) {
                saveFile(); // Ctrl+Shift+S: save the NPC to a file on the computer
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

    // One button of a right-click menu.
    private record MenuEntry(Component label, String texture, Runnable action) {
    }

    // The right-click menu at the mouse: Copy, Pin / Unpin, Pin with data and Delete for a block on the canvas
    // (block not null), only Pin / Unpin for a palette entry, only Clean canvas for the empty canvas (both null).
    private void openBlockMenu(Program block, BlockKind kind, double mouseX, double mouseY) {
        List<MenuEntry> entries = new ArrayList<>();
        if (block != null) {
            entries.add(new MenuEntry(Component.translatable("npc_assembler.editor.menu.copy"), "button", () -> copyBlock(block)));
        }
        if (kind == null) {
            // the empty canvas
            entries.add(new MenuEntry(Component.translatable("npc_assembler.editor.menu.clean_canvas"), "button_danger", this::cleanCanvas));
        } else {
            boolean pinned = PinnedBlocks.isPinned(kind);
            entries.add(new MenuEntry(Component.translatable(pinned ? "npc_assembler.editor.menu.unpin" : "npc_assembler.editor.menu.pin"),
                    "button", () -> togglePin(kind)));
        }
        if (block != null) {
            entries.add(new MenuEntry(Component.translatable("npc_assembler.editor.menu.pin_data"), "button",
                    () -> pinData(List.of(block.duplicate()))));
            // a block on the canvas goes to the bundle with its settings
            entries.add(new MenuEntry(Component.translatable("npc_assembler.editor.menu.bundle_add"), "button",
                    () -> bundleData(List.of(block.duplicate()))));
        } else if (kind != null) {
            // a palette entry: its block type
            boolean bundled = BundleBlocks.contains(kind);
            entries.add(new MenuEntry(Component.translatable(bundled ? "npc_assembler.editor.menu.bundle_remove" : "npc_assembler.editor.menu.bundle_add"),
                    "button", () -> toggleBundle(kind)));
        }
        if (block != null) {
            entries.add(new MenuEntry(Component.translatable("npc_assembler.editor.menu.delete"), "button_danger", () -> deleteBlock(block)));
        }
        openMenu(entries, mouseX, mouseY);
    }

    // The right-click menu of the multi-selection: its blocks are copied, pinned (as one palette entry) or deleted
    // together. Copy and Pin need a stack (see groupStack), so they are left out for several value blocks alone.
    private void openGroupMenu(double mouseX, double mouseY) {
        int count = multiRoots().size();
        List<MenuEntry> entries = new ArrayList<>();
        if (!groupStack().isEmpty()) {
            entries.add(new MenuEntry(Component.translatable("npc_assembler.editor.menu.copy_selection", count), "button",
                    () -> holdCopy(groupStack())));
            entries.add(new MenuEntry(Component.translatable("npc_assembler.editor.menu.pin_selection", count), "button",
                    () -> pinData(groupStack())));
            entries.add(new MenuEntry(Component.translatable("npc_assembler.editor.menu.bundle_add_selection", count), "button",
                    () -> bundleData(groupStack())));
        }
        entries.add(new MenuEntry(Component.translatable("npc_assembler.editor.menu.delete_selection", count), "button_danger", this::deleteMulti));
        openMenu(entries, mouseX, mouseY);
    }

    // The right-click menu of pinned blocks with their data in the palette: Rename, Unpin and Add to the bundle.
    private void openPinMenu(PinnedBlocks.Pin pin, double mouseX, double mouseY) {
        List<MenuEntry> entries = new ArrayList<>();
        entries.add(new MenuEntry(Component.translatable("npc_assembler.editor.menu.rename"), "button", () -> renamePin(pin)));
        entries.add(new MenuEntry(Component.translatable("npc_assembler.editor.menu.unpin"), "button", () -> {
            PinnedBlocks.unpin(pin);
            clampPaletteScroll();
            setStatus(Component.translatable("npc_assembler.editor.unpinned"), false);
        }));
        if (!BundleBlocks.contains(pin)) {
            entries.add(new MenuEntry(Component.translatable("npc_assembler.editor.menu.bundle_add"), "button", () -> {
                BundleBlocks.add(pin);
                setStatus(Component.translatable("npc_assembler.editor.bundled"), false);
            }));
        }
        openMenu(entries, mouseX, mouseY);
    }

    // The right-click menu of blocks with their data in the Bundle category: Rename and Remove from the bundle.
    private void openBundleMenu(PinnedBlocks.Pin pin, double mouseX, double mouseY) {
        openMenu(List.of(new MenuEntry(Component.translatable("npc_assembler.editor.menu.rename"), "button", () -> renameBundled(pin)),
                new MenuEntry(Component.translatable("npc_assembler.editor.menu.bundle_remove"), "button", () -> {
            BundleBlocks.remove(pin);
            setStatus(Component.translatable("npc_assembler.editor.unbundled"), false);
        })), mouseX, mouseY);
    }

    // Add to the bundle (canvas blocks): asks for a name like Pin with data, then sends the blocks with their settings
    // to the server-wide bundle.
    private void bundleData(List<Program> blocks) {
        if (blocks.isEmpty()) {
            return;
        }
        if (BundleBlocks.containsData(blocks)) {
            setStatus(Component.translatable("npc_assembler.editor.already_bundled"), false);
            return;
        }
        Popup ask = Popup.of(Component.translatable("npc_assembler.editor.bundle_name"))
                .input(dataPinLabel(blocks).getString(), PIN_NAME_MAX);
        ask.button(Component.translatable("npc_assembler.editor.bundle_confirm"), () -> {
            BundleBlocks.addData(blocks, ask.text().strip());
            setStatus(Component.translatable("npc_assembler.editor.bundled"), false);
        }).button(Component.translatable("npc_assembler.editor.cancel"), null);
        showPopup(ask);
    }

    private void renameBundled(PinnedBlocks.Pin pin) {
        Popup ask = Popup.of(Component.translatable("npc_assembler.editor.bundle_name"))
                .input(pin.name().isEmpty() ? dataPinLabel(pin.blocks()).getString() : pin.name(), PIN_NAME_MAX);
        ask.button(Component.translatable("npc_assembler.editor.pin_rename_confirm"), () -> BundleBlocks.rename(pin, ask.text().strip()))
                .button(Component.translatable("npc_assembler.editor.cancel"), null);
        showPopup(ask);
    }

    private void toggleBundle(BlockKind kind) {
        if (BundleBlocks.contains(kind)) {
            BundleBlocks.remove(kind);
            setStatus(Component.translatable("npc_assembler.editor.unbundled"), false);
        } else {
            BundleBlocks.add(kind);
            setStatus(Component.translatable("npc_assembler.editor.bundled"), false);
        }
    }

    // Opens a right-click menu at the mouse, toward the room left on screen.
    private void openMenu(List<MenuEntry> entries, double mouseX, double mouseY) {
        closeBlockMenu();
        menuOpen = false;
        blockMenuOpenedAt = Util.getMillis();
        int textW = 0;
        for (MenuEntry entry : entries) {
            textW = Math.max(textW, font.width(entry.label()));
        }
        blockMenuW = Math.max(64, textW + 16 + MENU_PAD * 2);
        blockMenuH = MENU_PAD * 2 + entries.size() * 18 - 2;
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
        for (int i = 0; i < entries.size(); i++) {
            MenuEntry entry = entries.get(i);
            blockMenuButtons.add(new EditorSkin.SkinnedButton(entry.texture(), blockMenuX + MENU_PAD, blockMenuY + MENU_PAD + i * 18,
                    blockMenuW - MENU_PAD * 2, 16, entry.label(), value -> {
                closeBlockMenu();
                entry.action().run();
            }));
        }
    }

    // Pin with data: asks for a name, then the blocks, with their settings, become one entry of the palette's Pinned
    // category, shown with that name (an empty name shows the default one, see dataPinLabel).
    private void pinData(List<Program> blocks) {
        if (blocks.isEmpty()) {
            return;
        }
        if (PinnedBlocks.isDataPinned(blocks)) {
            setStatus(Component.translatable("npc_assembler.editor.already_pinned"), false);
            return;
        }
        Popup ask = Popup.of(Component.translatable("npc_assembler.editor.pin_name"))
                .input(dataPinLabel(blocks).getString(), PIN_NAME_MAX);
        ask.button(Component.translatable("npc_assembler.editor.pin_confirm"), () -> {
            PinnedBlocks.pinData(blocks, ask.text().strip());
            clampPaletteScroll();
            setStatus(Component.translatable("npc_assembler.editor.pinned_data"), false);
        }).button(Component.translatable("npc_assembler.editor.cancel"), null);
        showPopup(ask);
    }

    private static final int PIN_NAME_MAX = 48;

    private void renamePin(PinnedBlocks.Pin pin) {
        Popup ask = Popup.of(Component.translatable("npc_assembler.editor.pin_name"))
                .input(pin.name().isEmpty() ? dataPinLabel(pin.blocks()).getString() : pin.name(), PIN_NAME_MAX);
        ask.button(Component.translatable("npc_assembler.editor.pin_rename_confirm"), () -> PinnedBlocks.rename(pin, ask.text().strip()))
                .button(Component.translatable("npc_assembler.editor.cancel"), null);
        showPopup(ask);
    }

    // The name pinned blocks get when none was typed: the first block's name, "+N" for the others.
    private static Component dataPinLabel(List<Program> blocks) {
        Component name = Component.translatable(blocks.get(0).kind().translationKey());
        return blocks.size() > 1 ? Component.translatable("npc_assembler.editor.palette.pinned_group", name, blocks.size() - 1) : name;
    }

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
        multiAnchor = null;
    }

    // Shift / Ctrl + click on a block. Ctrl adds it to the multi-selection or takes it out; Shift adds it, and every
    // block between it and the last clicked one when both are in the same stack. The block selected before (its
    // settings panel open) joins the selection first.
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
                    int from = Math.min(anchor.index(), node.index());
                    int to = Math.max(anchor.index(), node.index());
                    for (int i = from; i <= to && i < node.list().size(); i++) {
                        if (!isMulti(node.list().get(i))) {
                            multi.add(node.list().get(i));
                        }
                    }
                    showMultiStatus();
                    return; // the anchor stays, so another Shift + click changes the range's other end
                }
            }
        }
        if (isMulti(block)) {
            if (hasControlDown()) {
                multi.removeIf(selected -> selected == block);
            }
        } else {
            multi.add(block);
        }
        multiAnchor = block;
        showMultiStatus();
    }

    private void showMultiStatus() {
        if (!multi.isEmpty()) {
            setStatus(KeyIcons.translate("npc_assembler.editor.selection_hint", multi.size()), false);
        }
    }

    // Blocks no longer on the canvas (deleted, undo, a loaded file...) leave the multi-selection.
    private void pruneMulti() {
        if (multi.isEmpty()) {
            return;
        }
        Set<Program> shown = Collections.newSetFromMap(new IdentityHashMap<>());
        for (EditorLayout.BlockNode node : layout.blocks) {
            shown.add(node.block());
        }
        multi.removeIf(block -> !shown.contains(block));
        if (multiAnchor != null && !shown.contains(multiAnchor)) {
            multiAnchor = null;
        }
    }

    // The selected blocks that are not inside another selected block (those go with it), in canvas order.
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

    // every block inside this one: in its outputs, and the value blocks in its holes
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

    // The multi-selection as one stack of copies (settings included), for Copy and Pin with data: its blocks in
    // canvas order, one under the other. A value block alone in a hole only comes along inside its selected holder
    // (a stack can't mix them), except when it is the only selected block. A block that ends a stack (Goto...)
    // goes last, and only the last one of them is kept.
    private List<Program> groupStack() {
        List<Program> roots = multiRoots();
        List<Program> stack = new ArrayList<>();
        Program cap = null;
        for (Program block : roots) {
            if (block instanceof ValueBlock<?>) {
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

    // Delete for the multi-selection: its blocks go away together, one undo step.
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
                        node.list().removeIf(b -> b == block);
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
        setStatus(KeyIcons.translate("npc_assembler.editor.deleted"), false);
    }

    // Clean canvas: every stack not connected to the base block flies into the trash (undoable).
    private void cleanCanvas() {
        if (program.loose.isEmpty()) {
            return;
        }
        pushUndo();
        closeInspector();
        cleaning.clear();
        for (NpcProgram.LooseStack loose : program.loose) {
            cleaning.add(new Flying(new ArrayList<>(loose.blocks), loose.x, loose.y));
        }
        program.loose.clear();
        cleanStart = Util.getMillis();
        markDirty();
        layout = EditorLayout.of(program);
        setStatus(KeyIcons.translate("npc_assembler.editor.canvas_cleaned"), false);
    }

    // The stacks of Clean canvas on their way to the trash: they speed up and shrink into its opening.
    private void drawCleaning(GuiGraphics graphics) {
        if (cleaning.isEmpty()) {
            return;
        }
        long elapsed = Util.getMillis() - cleanStart;
        float trashCenterX = trashX() + TRASH_TEX_W * TRASH_SCALE / 2.0F;
        float trashCenterY = trashY() + (TRASH_TOP_V + 4) * TRASH_SCALE;
        boolean flying = false;
        graphics.flush();
        graphics.enableScissor(PALETTE_W, TOP_H, width, height - STATUS_H);
        for (int i = 0; i < cleaning.size(); i++) {
            Flying stack = cleaning.get(i);
            float t = Mth.clamp((elapsed - i * CLEAN_STAGGER_MS) / (float) CLEAN_MS, 0.0F, 1.0F);
            if (t >= 1.0F) {
                continue;
            }
            flying = true;
            float eased = t * t; // ease in: leaves gently, then dives in
            float startX = sx(stack.x());
            float startY = sy(stack.y());
            float scale = zoom * (1.0F - 0.9F * eased);
            graphics.pose().pushPose();
            graphics.pose().translate(startX + (trashCenterX - startX) * eased, startY + (trashCenterY - startY) * eased, 200);
            graphics.pose().scale(scale, scale, 1);
            BlockPainter.setPatternOrigin(stack.x(), stack.y());
            BlockPainter.drawStack(graphics, font, stack.blocks(), 0, 0, program);
            BlockPainter.setPatternOrigin(0, 0);
            graphics.flush();
            graphics.pose().popPose();
        }
        graphics.disableScissor();
        if (!flying) {
            cleaning.clear();
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(NpcAssemblerContent.SOUND_SNAP.get(), 1.0F, 0.6F));
        }
    }

    private void closeBlockMenu() {
        blockMenuButtons.clear();
        menuBlock = null;
    }

    // Copy from the right-click menu: a copy of the block (with its settings) hangs from the mouse until the next click.
    private void copyBlock(Program block) {
        holdCopy(List.of(block.duplicate()));
    }

    // These copies hang from the mouse until the next click (Copy of a block or of the multi-selection).
    private void holdCopy(List<Program> copies) {
        pushUndo();
        dragStack = new ArrayList<>(copies);
        dragOrigin = null;
        dragLeftPalette = true;
        dragOffX = menuGrabX;
        dragOffY = menuGrabY;
        holdCopy = true;
        closeInspector();
        setStatus(KeyIcons.translate("npc_assembler.editor.copy_hint"), false);
    }

    private void cancelHeldCopy() {
        dragStack = null;
        holdCopy = false;
        if (!undo.isEmpty() && undo.peek().equals(program.toJson())) {
            undo.pop();
        }
        resetPress();
    }

    private static final Map<BlockKind, Boolean> VALUE_KINDS = new HashMap<>();

    // True for the type of a value block (see ValueBlock), which the palette draws thinner.
    static boolean isValueKind(BlockKind kind) {
        return VALUE_KINDS.computeIfAbsent(kind, type -> type.create() instanceof ValueBlock<?>);
    }

    private static final Map<BlockKind, Optional<Program>> PREVIEWS = new HashMap<>();

    // The block the palette draws for this type like on the canvas (Calculation, Compare, Condition), or null for a
    // type shown as a bar with its name.
    // A palette preview wider than the palette is drawn smaller.
    private static float previewScale(Program preview) {
        return preview instanceof ValueBlock<?> value ? Math.min(1.0F, (PALETTE_CONTENT_W - 16) / (float) EditorLayout.valueWidth(value)) : 1.0F;
    }

    private static int previewEntryH(Program preview) {
        return Mth.ceil(BlockPainter.previewHeight(preview) * previewScale(preview));
    }

    private static Program preview(BlockKind kind) {
        return PREVIEWS.computeIfAbsent(kind, type -> {
            Program block = type.create();
            // (the value blocks with an Entity choice are inline only for their UUID hole: listed by name like before)
            boolean inline = block instanceof InlineValue<?> && !(block instanceof DataValue || block instanceof ScoreboardValue
                    || block instanceof EntityPositionValue || block instanceof net.to0pa.npc_assembler.impl.block.GetVariable);
            return inline || block instanceof IfCondition ? Optional.of(block) : Optional.empty();
        }).orElse(null);
    }

    private static final Map<BlockKind, Integer> VALUE_ENTRY_H = new HashMap<>();

    // Height of a value block in the palette: Logic's pointy texture keeps its height, the others are VALUE_H.
    private static int valueEntryH(BlockKind kind) {
        return VALUE_ENTRY_H.computeIfAbsent(kind, type -> type.create() instanceof ValueBlock<?> value
                && EditorLayout.pointy(value.valueType()) ? EditorLayout.LOGIC_VALUE_H : EditorLayout.VALUE_H);
    }

    private static final Map<BlockKind, Boolean> SLOT_KINDS = new HashMap<>();

    // True for the type of a value block with an item slot (Block, Item), which keeps its size in the palette.
    static boolean isSlotKind(BlockKind kind) {
        return SLOT_KINDS.computeIfAbsent(kind, type -> type.create() instanceof SlotValue);
    }

    // From one palette entry to the next: value blocks are thinner and only 5 px apart.
    private static int entryStep(BlockKind kind) {
        Program preview = preview(kind);
        if (preview != null) {
            return previewEntryH(preview) + (preview instanceof ValueBlock<?> ? 5 : 6);
        }
        if (isSlotKind(kind)) {
            return EditorLayout.SLOT_VALUE_H + 5;
        }
        return isValueKind(kind) ? valueEntryH(kind) + 5 : PALETTE_ENTRY_H + 6;
    }

    private static int kindsHeight(List<BlockKind> kinds) {
        int h = 0;
        for (BlockKind kind : kinds) {
            h += entryStep(kind);
        }
        return h;
    }

    // An empty hole under the mouse tells which value block it takes. Tooltips queued later (panel, buttons) win.
    private void queueHoleTooltip(int mouseX, int mouseY) {
        if (dragStack != null || menuOpen || !blockMenuButtons.isEmpty()
                || mouseX < PALETTE_W || mouseY < TOP_H || mouseY >= height - STATUS_H
                || (inspector != null && inspector.contains(mouseX, mouseY))) {
            return;
        }
        double x = cx(mouseX);
        double y = cy(mouseY);
        for (EditorLayout.HoleNode hole : layout.holes) {
            if (!hole.contains(x, y) || hole.owner().input(hole.setting().key()) != null || coveredAbove(hole, x, y)) {
                continue;
            }
            showTooltip(ItemStack.EMPTY, Component.translatable("npc_assembler.editor.hole_takes", hole.setting().type().displayName()));
            return;
        }
    }

    // True when another block lies over the hole's owner at this point (e.g. a loose block dropped on top).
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

    private static boolean isValueStack(List<Program> stack) {
        return stack != null && stack.size() == 1 && stack.get(0) instanceof ValueBlock<?>;
    }

    // Where a dragged value block would snap: a hole (fits = it takes the value's type; a filled hole's value would be
    // replaced), or for an empty Not, in front of a Logic block (wrap).
    record ValueSnap(EditorLayout.HoleNode hole, EditorLayout.BlockNode wrap, boolean fits) {
    }

    private Optional<ValueSnap> findHole(double mouseX, double mouseY) {
        if (dragStack == null || mouseX < PALETTE_W || overTrash(mouseX, mouseY)) {
            return Optional.empty();
        }
        return findHole(mouseX, mouseY, dragStack);
    }

    // The hole nearest to the dragged value block's top-left corner (of any type: one of another type comes out red),
    // or the Logic block an empty Not would go in front of, whichever is nearer.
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
            // a hole that fits wins over one that doesn't at the same distance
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

    // Puts a dropped Not in front of a Logic block: Not takes the Logic block's place (its hole, or its spot on the
    // canvas) and holds it.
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

    /**
     * Turns settings of a block external or back (the coin button in the settings panel). The value carries over:
     * a setting turned external gets a value block holding its value in its hole, and a setting turned back takes
     * the value of the block that was in its hole.
     */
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
                    // the Entity choice starts with NPC UUID / Player UUID / a Text block holding the custom UUID
                    block.setInput(setting.key(), entity ? TargetHolder.externalBlock((TargetHolder) block)
                            : valueBlockFor(setting, block.ownValue(setting)));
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
        markEdited();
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
        setStatus(Component.translatable(pinned ? "npc_assembler.editor.pinned" : "npc_assembler.editor.unpinned"), false);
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
                setStatus(KeyIcons.translate("npc_assembler.editor.deleted"), false);
                return;
            }
        }
    }

    private void save() {
        if (narratorBlocked()) {
            return;
        }
        program.info.boxHeight = DialogHud.measure(program, isNarrator());
        ClientPacketDistributor.sendProgram(false, entityId, narrator, program.save());
        dirty = false;
        saving = true;
        setStatus(Component.translatable("npc_assembler.editor.saving"), false);
    }

    private void test() {
        if (narratorBlocked()) {
            return;
        }
        program.info.boxHeight = DialogHud.measure(program, isNarrator());
        ClientPacketDistributor.sendProgram(true, entityId, narrator, program.save());
    }

    void removeNpc() {
        ClientPacketDistributor.sendToServer(new ServerboundRemoveNpc(entityId));
        dirty = false;
        onClose();
    }

    private static final String FILE_EXTENSION = ".npcassembler.json";

    private void toggleFileMenu() {
        menuOpen = !menuOpen;
        templatesOpen = false;
    }

    // Runs replace after a warning popup (still undoable). No warning when nothing was built yet.
    private void confirmReplace(Runnable replace) {
        if (program.isBlankOrDefault()) {
            replace.run();
            return;
        }
        showPopup(Popup.of(Component.translatable("npc_assembler.editor.replace_warning"))
                .danger(Component.translatable("npc_assembler.editor.replace"), replace)
                .button(Component.translatable("npc_assembler.editor.cancel"), null));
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
            closeInspector();
            markDirty();
            setStatus(KeyIcons.translate("npc_assembler.editor.template_loaded", name.getString()), false);
        });
    }

    private Path filesFolder() throws IOException {
        Path dir = minecraft.gameDirectory.toPath().resolve("npc_assembler");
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
            // no filter patterns: on macOS tinyfd turns them into "of type" extensions and then
            // no file can be selected. The extension is appended below anyway
            String chosen = TinyFileDialogs.tinyfd_saveFileDialog(
                    Component.translatable("npc_assembler.editor.save_file").getString(), suggested.toString(),
                    null, null);
            if (chosen == null) {
                return;
            }
            if (!chosen.toLowerCase(Locale.ROOT).endsWith(FILE_EXTENSION)) {
                if (chosen.toLowerCase(Locale.ROOT).endsWith(".json")) {
                    chosen = chosen.substring(0, chosen.length() - 5);
                }
                chosen += FILE_EXTENSION;
            }
            Path path = Path.of(chosen);
            Files.writeString(path, program.toJson());
            setStatus(Component.translatable("npc_assembler.editor.file_saved", path.getFileName().toString()), false);
        } catch (Exception | LinkageError e) {
            NpcAssembler.LOGGER.warn("Could not save the NPC file", e);
            setStatus(Component.translatable("npc_assembler.editor.file_save_failed"), true);
        }
    }

    private void loadFile() {
        if (minecraft == null) {
            return;
        }
        try {
            // no filter patterns: on macOS tinyfd turns them into "of type" extensions and then
            // no file can be selected at all, so any file stays selectable here
            String chosen = TinyFileDialogs.tinyfd_openFileDialog(
                    Component.translatable("npc_assembler.editor.load_file").getString(),
                    filesFolder() + File.separator, null, null, false);
            if (chosen == null) {
                return;
            }
            Path path = Path.of(chosen);
            NpcProgram loaded = NpcProgram.fromJson(Files.readString(path));
            confirmReplace(() -> {
                pushUndo();
                program = loaded;
                closeInspector();
                markDirty();
                setStatus(KeyIcons.translate("npc_assembler.editor.file_loaded", path.getFileName().toString()), false);
            });
        } catch (Exception | LinkageError e) {
            NpcAssembler.LOGGER.warn("Could not load the NPC file", e);
            setStatus(Component.translatable("npc_assembler.editor.file_load_failed"), true);
        }
    }

    private void undo() {
        if (undo.isEmpty()) {
            return;
        }
        redo.push(program.toJson());
        closeBlockMenu();
        program = NpcProgram.fromJson(undo.pop());
        closeInspector();
        setFocused(null);
        markDirty();
    }

    private void redo() {
        if (redo.isEmpty()) {
            return;
        }
        undo.push(program.toJson());
        closeBlockMenu();
        program = NpcProgram.fromJson(redo.pop());
        closeInspector();
        setFocused(null);
        markDirty();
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
            showPopup(Popup.of(Component.translatable("npc_assembler.editor.unsaved"))
                    .danger(Component.translatable("npc_assembler.editor.discard_close"), this::onClose)
                    .button(Component.translatable("npc_assembler.editor.cancel"), null));
            return;
        }
        onClose();
    }

    void showPopup(Popup next) {
        popup = next;
        menuOpen = false;
        setFocused(null);
        next.onClose(() -> popup = null);
        next.layout(font, width, height);
    }

    private void setStatus(Component text, boolean warning) {
        status = text;
        statusWarning = warning;
        statusTime = Util.getMillis();
    }
}
