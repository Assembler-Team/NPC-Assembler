package net.to0pa.npc_assembler.client.impl.editor;

import com.macuguita.assembler_core.client.api.ImGuiScaling;
import com.macuguita.assembler_core.client.api.ImGuiScreen;
import com.macuguita.assembler_core.client.api.anim.SmoothScroll;
import com.macuguita.assembler_core.client.api.render.ImGuiItems;
import com.macuguita.assembler_core.client.api.render.ImGuiSprite;
import com.macuguita.assembler_core.client.api.render.ImGuiText;
import com.macuguita.assembler_core.client.api.theme.ImGuiTheme;
import com.macuguita.assembler_core.client.api.widget.ImGuiButton;
import com.macuguita.assembler_core.client.api.widget.ImGuiPanel;
import com.macuguita.assembler_core.client.api.widget.ImGuiWidgets;
import com.macuguita.imgui.ImDrawList;
import com.macuguita.imgui.ImGui;
import com.macuguita.imgui.ImGuiListClipper;
import com.macuguita.imgui.callback.ImListClipperCallback;
import com.macuguita.imgui.flag.ImGuiCol;
import com.macuguita.imgui.flag.ImGuiCond;
import com.macuguita.imgui.flag.ImGuiStyleVar;
import com.macuguita.imgui.flag.ImGuiWindowFlags;
import com.macuguita.imgui.type.ImString;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.to0pa.npc_assembler.impl.block.ItemData;
import net.to0pa.npc_assembler.impl.theme.Theme;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

// Picks an item like the creative inventory, plus a tab with the player's inventory (or blocks-only mode).
@ApiStatus.Internal
public final class ItemPickerScreen extends ImGuiScreen {
    private static final float SLOT = 18.0F;
    private static final int COLS = 13;
    private static final float TAB_GAP = 2.0F;
    private static final float BUTTON_H = 18.0F;

    static boolean lastPickFromInventory;
    static @Nullable Block lastPickedBlock;
    private static int lastTab;

    private record Tab(Component name, ItemStack icon, Supplier<List<ItemStack>> items, boolean inventory) {}

    private final EditorScreen parent;
    private final Consumer<ItemStack> onPick;
    private final boolean blocks;
    private final Predicate<ItemStack> filter;
    private final Map<ItemStack, Block> itemless = new IdentityHashMap<>();
    private final List<Tab> tabs = new ArrayList<>();
    private final ImString search = new ImString(50);
    private final SmoothScroll scroll = SmoothScroll.create();
    private int tab;
    private List<ItemStack> shown = List.of();
    private @Nullable Runnable pendingClose;

    public ItemPickerScreen(EditorScreen parent, Consumer<ItemStack> onPick) {
        this(parent, false, onPick);
    }

    public ItemPickerScreen(EditorScreen parent, boolean blocks, Consumer<ItemStack> onPick) {
        super(Component.translatable(blocks ? "npc_assembler.picker.block_title" : "npc_assembler.picker.title"));
        this.parent = parent;
        this.onPick = onPick;
        this.blocks = blocks;
        this.filter = blocks ? stack -> stack.getItem() instanceof BlockItem || itemless.containsKey(stack) : stack -> true;
    }

    @Override
    protected void init() {
        if (tabs.isEmpty()) {
            buildTabs();
            tab = Mth.clamp(lastTab, 0, Math.max(0, tabs.size() - 1));
        }
        refresh();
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

    private void buildTabs() {
        if (minecraft == null || minecraft.level == null) {
            return;
        }
        var level = minecraft.level;
        CreativeModeTabs.tryRebuildTabContents(level.enabledFeatures(), true, level.registryAccess());
        CreativeModeTab all = CreativeModeTabs.searchTab();
        List<ItemStack> others = blocks ? BlockIcons.itemlessBlocks(itemless) : List.of();
        tabs.add(new Tab(Component.translatable("npc_assembler.picker.all"), new ItemStack(Items.COMPASS), () -> {
            List<ItemStack> items = new ArrayList<>(all.getDisplayItems());
            items.addAll(others);
            return items;
        }, false));
        for (CreativeModeTab creative : CreativeModeTabs.tabs()) {
            if (creative.getType() == CreativeModeTab.Type.CATEGORY && creative.shouldDisplay()) {
                List<ItemStack> items = new ArrayList<>(creative.getDisplayItems());
                items.removeIf(filter.negate());
                if (items.isEmpty()) {
                    continue;
                }
                tabs.add(new Tab(creative.getDisplayName(), creative.getIconItem(), () -> items, false));
            }
        }
        if (blocks) {
            tabs.add(new Tab(Component.translatable("npc_assembler.picker.other_blocks"), new ItemStack(Items.BARRIER),
                    () -> others, false));
        }
        tabs.add(new Tab(Component.translatable("npc_assembler.picker.inventory"), new ItemStack(Items.CHEST), () -> {
            List<ItemStack> items = new ArrayList<>();
            if (minecraft != null && minecraft.player != null) {
                Inventory inventory = minecraft.player.getInventory();
                for (int i = 0; i < inventory.getContainerSize(); i++) {
                    ItemStack stack = inventory.getItem(i);
                    if (!stack.isEmpty()) {
                        items.add(stack.copy());
                    }
                }
            }
            return items;
        }, true));
    }

    private void refresh() {
        if (tabs.isEmpty()) {
            shown = List.of();
            return;
        }
        String query = search.get().trim().toLowerCase(Locale.ROOT);
        Tab current = tabs.get(tab);
        List<ItemStack> source = query.isEmpty() || current.inventory ? current.items.get() : tabs.get(0).items.get();
        List<ItemStack> result = new ArrayList<>();
        for (ItemStack stack : source) {
            if (!filter.test(stack)) {
                continue;
            }
            if (query.isEmpty() || stack.getHoverName().getString().toLowerCase(Locale.ROOT).contains(query)
                    || ItemData.itemId(stack).contains(query)) {
                result.add(stack);
            }
        }
        shown = result;
    }

    @Override
    public void renderImGui() {
        NpcImGui.renderBackdrop(parent);
        if (tabs.isEmpty()) {
            return;
        }

        float unit = ImGuiScaling.guiPixel();
        float displayW = ImGui.getIO().getDisplaySizeX();
        float displayH = ImGui.getIO().getDisplaySizeY();
        float slotPx = SLOT * unit;
        float gridW = COLS * slotPx + 8.0F * unit;
        int tabsPerRow = Math.max(1, (int) ((COLS * SLOT + TAB_GAP) / (SLOT + TAB_GAP)));
        int tabRows = (tabs.size() + tabsPerRow - 1) / tabsPerRow;
        int visibleRows = Mth.clamp((int) ((displayH / unit - 105.0F - tabRows * (SLOT + TAB_GAP)) / SLOT), 3, 9);
        float gridH = visibleRows * slotPx;

        NpcImGui.pushPickerStyle(unit);
        ImGui.setNextWindowPos(displayW / 2.0F, displayH / 2.0F, ImGuiCond.Always, 0.5F, 0.5F);
        if (ImGuiPanel.LIGHT.begin("##item_picker", ImGuiWindowFlags.AlwaysAutoResize | ImGuiWindowFlags.NoMove)) {
            int panelText = Theme.get().panelText & 0xFFFFFF;
            ImGuiText.of(title.copy().withStyle(ChatFormatting.BOLD)).withColor(panelText).submit();
            ImGuiText tabName = ImGuiText.of(tabs.get(tab).name()).withColor(panelText);
            ImGui.sameLine(Math.max(0.0F, gridW - tabName.width()));
            tabName.submit();

            // Category tabs, rows TAB_GAP apart
            ImGui.pushStyleVar(ImGuiStyleVar.ItemSpacing, TAB_GAP * unit, TAB_GAP * unit);
            ImDrawList drawList = ImGui.getWindowDrawList();
            ImGuiSprite slotSprite = ImGuiSprite.of(NpcImGui.SPRITE_ITEM_SLOT);
            for (int i = 0; i < tabs.size(); i++) {
                if (i % tabsPerRow != 0) {
                    ImGui.sameLine(0.0F, TAB_GAP * unit);
                }
                float tx = ImGui.getCursorScreenPosX();
                float ty = ImGui.getCursorScreenPosY();
                ImGui.pushID(i);
                boolean clicked = ImGui.invisibleButton("##tab", slotPx, slotPx);
                boolean hovered = ImGui.isItemHovered();
                slotSprite.draw(drawList, tx, ty, slotPx, slotPx);
                ImGuiItems.draw(drawList, tabs.get(i).icon(), tx + unit, ty + unit, 16.0F * unit);
                if (i == tab) {
                    drawList.addRect(tx - unit, ty - unit, tx + slotPx + unit, ty + slotPx + unit,
                            NpcImGui.colorU32(0xFFFFFFFF), 0.0F, 0, unit);
                }
                if (hovered) {
                    ImGuiWidgets.tooltip(tabs.get(i).name());
                }
                if (clicked) {
                    tab = i;
                    lastTab = i;
                    search.set("");
                    refresh();
                    scroll.reset();
                }
                ImGui.popID();
            }
            ImGui.popStyleVar();
            NpcImGui.gap(unit, 2.0F - TAB_GAP);

            ImGui.setNextItemWidth(gridW);
            if (TextFields.field("item_search", Component.translatable("npc_assembler.picker.search").getString(), search)) {
                refresh();
                scroll.reset();
            }

            NpcImGui.gap(unit, 2.0F);

            ImGui.pushStyleColor(ImGuiCol.ChildBg, 0);
            if (ImGui.beginChild("##item_grid", gridW, gridH, false, ImGuiWindowFlags.NoScrollWithMouse)) {
                scroll.apply();
                if (shown.isEmpty()) {
                    ImGuiText.of(Component.translatable("npc_assembler.picker.nothing")).withColor(panelText).submit();
                } else {
                    int totalRows = (shown.size() + COLS - 1) / COLS;
                    ImDrawList gridDraw = ImGui.getWindowDrawList();
                    ImGuiListClipper.forEach(totalRows, Math.round(slotPx), new ImListClipperCallback() {
                        @Override
                        public void accept(int row) {
                            float rowY = ImGui.getCursorScreenPosY();
                            float rowX = ImGui.getCursorScreenPosX();
                            ImGui.dummy(COLS * slotPx, slotPx);
                            for (int col = 0; col < COLS; col++) {
                                int index = row * COLS + col;
                                float sx = rowX + col * slotPx;
                                float sy = rowY + 0;
                                if (index >= shown.size()) {
                                    slotSprite.draw(gridDraw, sx, sy, slotPx, slotPx);
                                    continue;
                                }
                                ItemStack stack = shown.get(index);
                                ImGui.setCursorScreenPos(sx, sy);
                                ImGui.pushID(index);
                                boolean clicked = ImGui.invisibleButton("##item", slotPx, slotPx);
                                boolean hovered = ImGui.isItemHovered();
                                slotSprite.draw(gridDraw, sx, sy, slotPx, slotPx);
                                ImGuiItems.draw(gridDraw, stack, sx + unit, sy + unit, 16.0F * unit);
                                if (hovered) {
                                    gridDraw.addRectFilled(sx + unit, sy + unit, sx + slotPx - unit, sy + slotPx - unit,
                                            NpcImGui.colorU32(0x60FFFFFF));
                                    ImGuiItems.tooltip(stack);
                                }
                                if (clicked) {
                                    ItemStack picked = stack.copy();
                                    boolean fromInv = tabs.get(tab).inventory();
                                    Block pickedBlock = blocks ? resolveBlock(stack) : null;
                                    pendingClose = () -> {
                                        lastPickFromInventory = fromInv;
                                        lastPickedBlock = pickedBlock;
                                        onClose();
                                        onPick.accept(picked);
                                        parent.rebuildInspector();
                                    };
                                }
                                ImGui.popID();
                            }
                            ImGui.setCursorScreenPos(rowX, rowY + slotPx);
                        }
                    });
                }
            }
            ImGui.endChild();
            ImGui.popStyleColor();

            NpcImGui.gap(unit, 2.0F);
            float cancelW = 56.0F * unit;
            ImGui.setCursorPosX(ImGui.getCursorPosX() + Math.max(0.0F, gridW - cancelW));
            if (ImGuiButton.of(Component.translatable("gui.cancel")).withSize(cancelW, BUTTON_H * unit).submit()) {
                pendingClose = this::onClose;
            }
        }
        ImGuiPanel.LIGHT.end();
        NpcImGui.popPickerStyle();

        if (pendingClose != null) {
            Runnable action = pendingClose;
            pendingClose = null;
            action.run();
        }
    }

    private @Nullable Block resolveBlock(ItemStack stack) {
        Block special = itemless.get(stack);
        if (special != null) {
            return special;
        }
        return stack.getItem() instanceof BlockItem blockItem ? blockItem.getBlock() : null;
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }
}
