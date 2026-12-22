package net.to0pa.npc_assembler.client.impl.editor;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.block.ValueBlock;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.client.api.BlockEditor;
import net.to0pa.npc_assembler.impl.block.BlockKinds;
import net.to0pa.npc_assembler.impl.block.DataValue;
import net.to0pa.npc_assembler.impl.block.GetVariable;
import net.to0pa.npc_assembler.impl.block.HeadBlock;
import net.to0pa.npc_assembler.impl.block.IfCondition;
import net.to0pa.npc_assembler.impl.block.Loop;
import net.to0pa.npc_assembler.impl.block.InlineValue;
import net.to0pa.npc_assembler.impl.block.NotValue;
import net.to0pa.npc_assembler.impl.block.ScoreboardValue;
import net.to0pa.npc_assembler.impl.block.SlotValue;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

// Computes block positions on the canvas and drop targets. Rebuilt every frame.
@ApiStatus.Internal
final class EditorLayout {
    static final int BLOCK_W = 170;
    static final int HAT_H = 30;
    // the NPC block has a third line, its trigger. A narrator has none
    static final int NPC_HAT_H = 42;
    static final int ROW_H = 22;
    static final int ANSWER_H = 16;
    static final int ARM_W = 12;
    static final int TEXT_Y = 9;
    // How far right blocks inside an answer start (one pixel less than the arm's inner edge).
    static final int BODY_INDENT = 10;
    static final int OVERLAP = 1;
    static final int FOOTER_H = 8;
    static final int EMPTY_SLOT_H = 14;
    static final int ANSWER_GAP = 3;
    // External settings: one line each under the block's title, with a hole for a value block.
    static final int LINE_H = 20;
    static final int LINES_BOTTOM = 3;
    static final int LINE_TEXT_X = 11;
    static final int LINE_TEXT_Y = 5;
    static final int HOLE_GAP = 9;
    // the hole texture's width (value_hole.png); an empty hole is drawn as wide as the narrowest value block
    static final int HOLE_TEX_W = 37;
    static final int HOLE_W = 39;
    // between two holes on the same line (after the first one's bump)
    static final int SLOT_GAP = 4;
    // on an output's bar: where its text starts, and the top of its holes from the bar's top
    static final int BAR_TEXT_X = 8;
    // (3 px between the bar's edges and its holes: BAR_LINE_TOP above, BAR_LINES_EXTRA - 1 more below the line)
    static final int BAR_LINE_TOP = 3;
    static final int BAR_LINES_EXTRA = 4;
    static final int HOLE_H = 18;
    static final int VALUE_H = 16;
    // value blocks with an item slot (Block, Item): fixed size, the 16x16 item at (SLOT_ITEM_X, SLOT_ITEM_Y);
    static final int SLOT_VALUE_W = 36;
    static final int SLOT_VALUE_H = 24;
    static final int SLOT_ITEM_X = 10;
    static final int SLOT_ITEM_Y = 4;
    // their holes are taller by SLOT_EXTRA_H (the hole's straight parts above and below the notch stretched),
    // and so are the lines with such a hole
    static final int SLOT_EXTRA_H = SLOT_VALUE_H - VALUE_H;
    static final int VALUE_TEXT_X = 9;
    // Check entity data value: its text starts after the coloured strip on its left (and its rivets)
    static final int DATA_VALUE_TEXT_X = 14;
    // Logic (true/false) value blocks and their holes are pointy (To0pa's texture): 18 and 20 tall, fixed height
    static final int LOGIC_VALUE_H = 18;
    static final int LOGIC_HOLE_H = 20;
    static final int LOGIC_VALUE_MIN_W = 40;
    // between a value block's icon and its text
    static final int VALUE_ICON_GAP = 3;
    // Calculation / Compare: [hole] op [hole], the holes this far from the block's left and right edges (more for
    // Compare's pointy ends) and from the operator, and CALC_PAD_Y above and below the taller hole
    static final int CALC_PAD_LEFT = 7;
    static final int CALC_PAD_RIGHT = 9;
    static final int POINTY_PAD_LEFT = 8;
    static final int POINTY_PAD_RIGHT = 8;
    static final int CALC_GAP = 3;
    static final int CALC_PAD_Y = 3;

    // While dragging over a gap, blocks under it move down by the stack's height (drawing only).
    private static List<Program> gapList;
    private static int gapIndex;
    private static int gapHeight;

    // hole: set for a value block sitting in the hole of an external setting (list is null then)
    record BlockNode(Program block, List<Program> list, int index, int x, int y, int w, int h, HoleNode hole) {
        BlockNode(Program block, List<Program> list, int index, int x, int y, int w, int h) {
            this(block, list, index, x, y, w, h, null);
        }

        boolean contains(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }

    // The hole of an external setting, at the top-left of its outline (shading included).
    record HoleNode(Program owner, ExternalSetting<?> setting, int x, int y, int w, int h) {
        // whether the value is of the type the hole takes (a filled hole takes it too: it replaces the one in it)
        boolean accepts(ValueBlock<?> value) {
            return setting.type().accepts(value.valueType());
        }

        boolean contains(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }

    record AnswerNode(Program block, int answer, int x, int y, int w, int h) {
        boolean contains(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }

    // above: set for the top of a loose stack, where a dragged stack snaps by its bottom (the loose stack then moves
    // up by the dragged stack's height, so its blocks stay where they are)
    record DropTarget(List<Program> list, int index, int x, int y, NpcProgram.LooseStack above) {
        DropTarget(List<Program> list, int index, int x, int y) {
            this(list, index, x, y, null);
        }
    }

    final List<BlockNode> blocks = new ArrayList<>();
    final List<AnswerNode> answers = new ArrayList<>();
    final List<DropTarget> targets = new ArrayList<>();
    final List<HoleNode> holes = new ArrayList<>();
    int hatX;
    int hatY;

    // height of the NPC (or narrator) block of the open editor
    static int hatHeight = NPC_HAT_H;

    static EditorLayout of(NpcProgram program) {
        EditorLayout layout = new EditorLayout();
        layout.hatX = program.baseX;
        layout.hatY = program.baseY;
        layout.layoutList(program.script, program.baseX, program.baseY + hatHeight, true);
        for (NpcProgram.LooseStack stack : program.loose) {
            // nothing snaps above a value block, a Trigger block or an Appendix start block
            if (!stack.blocks.isEmpty() && !(stack.blocks.get(0) instanceof ValueBlock<?>)
                    && !(stack.blocks.get(0) instanceof HeadBlock)) {
                layout.targets.add(new DropTarget(stack.blocks, 0, stack.x, stack.y, stack));
            }
            layout.layoutList(stack.blocks, stack.x, stack.y, false);
        }
        return layout;
    }

    static EditorLayout withGap(NpcProgram program, DropTarget target, int height) {
        gapList = target == null ? null : target.list();
        gapIndex = target == null ? 0 : target.index();
        gapHeight = target == null ? 0 : height;
        return of(program);
    }

    static void clearGap() {
        gapList = null;
        gapHeight = 0;
    }

    static int answerTop(int answer) {
        return answer == 0 ? 0 : ANSWER_GAP;
    }

    private static int gapIn(List<Program> list) {
        return list == gapList && gapList != null ? gapHeight : 0;
    }

    boolean hatContains(double px, double py) {
        return px >= hatX && px < hatX + BLOCK_W && py >= hatY && py < hatY + hatHeight;
    }

    private void layoutList(List<Program> list, int x, int y, boolean targetAtStart) {
        if (targetAtStart) {
            targets.add(new DropTarget(list, 0, x, y));
        }
        for (int i = 0; i < list.size(); i++) {
            if (list == gapList && i == gapIndex) {
                y += gapHeight;
            }
            Program block = list.get(i);
            int h = layoutBlock(block, list, i, x, y);
            y += h;
            if (!block.isCap()) {
                targets.add(new DropTarget(list, i + 1, x, y));
            }
        }
    }

    private int layoutBlock(Program block, List<Program> list, int index, int x, int y) {
        int h = height(block);
        int w = width(block);
        blocks.add(new BlockNode(block, list, index, x, y, w, h));
        layoutHoles(block, x, y);
        if (block.branchCount() > 0) {
            int cy = y + headerHeight(block);
            for (int branch = 0; branch < block.branchCount(); branch++) {
                cy += answerTop(branch);
                int barH = barHeight(block, branch);
                answers.add(new AnswerNode(block, branch, x, cy, w, barH));
                layoutLineHoles(block, block.externalLines(branch), x + barHoleColumn(block, branch),
                        barLinesTop(block, branch, y, cy));
                cy += barH;
                List<Program> body = block.branch(branch);
                layoutList(body, x + BODY_INDENT, cy, true);
                cy += bodyHeight(body);
            }
        }
        return h;
    }

    // The holes of the block's external settings, and the value blocks in them (after the block, so they are
    // found first by clicks and drawn on top).
    private void layoutHoles(Program block, int x, int y) {
        if (block instanceof NotValue not) {
            // no visible hole: the Logic block snaps on its right, its notch around Not's point
            layoutHole(block, NotValue.INPUT, x + notChildX(not), y - 1, slotWidth(block, NotValue.INPUT));
            return;
        }
        if (block instanceof InlineValue<?> calc && hasInlineHoles(calc)) {
            // the holes sit inside the block, side by side
            List<ExternalSetting<?>> inline = calc.holes();
            for (int i = 0; i < inline.size(); i++) {
                ExternalSetting<?> setting = inline.get(i);
                if (isTextSlot(calc, setting)) {
                    continue; // shown as its value's text, no hole
                }
                layoutHole(block, setting, x + calcHoleX(calc, i), y + calcHoleY(calc, setting), slotWidth(block, setting));
            }
            return;
        }
        layoutLineHoles(block, block.externalLines(), x + holeColumn(block), y + linesTop());
    }

    // One hole, and the value block in it (and that one's holes).
    private void layoutHole(Program block, ExternalSetting<?> setting, int holeX, int holeY, int w) {
        HoleNode hole = new HoleNode(block, setting, holeX, holeY, w, holeHeight(block, setting));
        holes.add(hole);
        ValueBlock<?> value = block.input(setting.key());
        if (value != null) {
            int valueY = hole.y() + 1;
            blocks.add(new BlockNode(value, null, -1, hole.x(), valueY, w, valueHeight(value), hole));
            layoutHoles(value, hole.x(), valueY);
        }
    }

    // Holes of some lines, the first line at top, each next one below the previous (see lineHeight).
    private void layoutLineHoles(Program block, List<List<ExternalSetting<?>>> lines, int column, int top) {
        int lineY = top;
        for (List<ExternalSetting<?>> line : lines) {
            int holeX = column;
            for (ExternalSetting<?> setting : line) {
                int w = slotWidth(block, setting);
                layoutHole(block, setting, holeX, lineY + holeTop(block, line, setting), w);
                holeX += w + SLOT_GAP;
            }
            lineY += lineHeight(block, line);
        }
    }

    // Height of the bar of output branch: taller while it shows holes (e.g. an external answer).
    static int answerHeight(Program block, int branch) {
        List<List<ExternalSetting<?>>> lines = block.externalLines(branch);
        return lines.isEmpty() ? ANSWER_H : linesSpan(block, lines) + BAR_LINES_EXTRA;
    }

    // Height of a line of holes: its tallest hole plus 2 (taller for an item slot value block, a Logic hole, or a
    // value block that grows, like a Calculation).
    static int lineHeight(Program block, List<ExternalSetting<?>> line) {
        int h = LINE_H;
        for (ExternalSetting<?> setting : line) {
            h = Math.max(h, holeHeight(block, setting) + LINE_H - HOLE_H);
        }
        return h;
    }

    // Where a line's label is, from the line's top: centred on the line's holes.
    static int labelTop(Program block, List<ExternalSetting<?>> line) {
        return LINE_TEXT_Y + (lineHeight(block, line) - LINE_H) / 2;
    }

    // Where a hole is, from its line's top: centred on the line (holes of different heights share a middle).
    static int holeTop(Program block, List<ExternalSetting<?>> line, ExternalSetting<?> setting) {
        return (lineHeight(block, line) - (LINE_H - HOLE_H) - holeHeight(block, setting)) / 2;
    }

    // Height of a setting's hole: taller for an item slot value block (Block, Item), Logic's pointy hole, and as tall
    // as a taller value block in it (a Calculation) plus its shading.
    static int holeHeight(Program block, ExternalSetting<?> setting) {
        ValueBlock<?> value = block.input(setting.key());
        // a Block hole holding a value block without a slot (Get block at) is as tall as that block needs
        if (SlotValue.isSlotType(setting.type()) && (value == null || value instanceof SlotValue)) {
            return HOLE_H + SLOT_EXTRA_H;
        }
        int min = pointy(holeType(block, setting)) ? LOGIC_HOLE_H : HOLE_H;
        return value != null ? Math.max(min, valueHeight(value) + 2) : min;
    }

    // The type a hole is drawn for: its setting's, or for a hole that takes any value (Convert to text, Set
    // variable not locked yet) the type of the value in it, so it turns pointy around a Logic value.
    static ValueType<?> holeType(Program block, ExternalSetting<?> setting) {
        ValueBlock<?> value = block.input(setting.key());
        return setting.type() == ValueType.ANY && value != null ? value.valueType() : setting.type();
    }

    // Logic values and their holes have the pointy shape.
    static boolean pointy(ValueType<?> type) {
        return type == ValueType.BOOLEAN;
    }

    static int linesSpan(Program block, List<List<ExternalSetting<?>>> lines) {
        int h = 0;
        for (List<ExternalSetting<?>> line : lines) {
            h += lineHeight(block, line);
        }
        return h;
    }

    // Whether an inline value block shows holes (Get block at has none while its position isn't external, and is
    // then drawn like a plain value block).
    static boolean hasInlineHoles(InlineValue<?> calc) {
        return !calc.holes().isEmpty();
    }

    // A setting of an inline value block shown as text instead of a hole (Random number's min or max while the other
    // one is external).
    static boolean isTextSlot(Program block, ExternalSetting<?> setting) {
        return block instanceof InlineValue<?> calc && !block.isExternal(setting.key()) && calc.inlineText(setting) != null;
    }

    // Where an inline value block's hole starts (Calculation, comparisons, Not, Random number, Get block at), from the
    // block's left: [prefix] [hole 0] symbol [hole 1] (symbol [hole 2])
    static int calcHoleX(InlineValue<?> calc, int index) {
        int x = padLeft(calc);
        Component prefix = calc.prefix();
        if (prefix != null) {
            x += Minecraft.getInstance().font.width(prefix) + CALC_GAP;
        }
        List<ExternalSetting<?>> holes = calc.holes();
        for (int i = 0; i < index; i++) {
            x += slotWidth(calc, holes.get(i)) + CALC_GAP + operatorWidth(calc, i + 1) + CALC_GAP;
        }
        return x;
    }

    static boolean hasColorStrip(ValueBlock<?> value) {
        return value instanceof DataValue || value instanceof ScoreboardValue || value instanceof GetVariable;
    }

    static boolean hasColorStrip(BlockKind kind) {
        return kind == BlockKinds.DATA_VALUE || kind == BlockKinds.SCOREBOARD_VALUE
                || kind == BlockKinds.GET_VARIABLE || kind == BlockKinds.GET_GLOBAL_VARIABLE;
    }

    static int padLeft(InlineValue<?> calc) {
        if (hasColorStrip(calc)) {
            return DATA_VALUE_TEXT_X; // after the strip in the colour of the type they give
        }
        return pointy(calc.valueType()) ? POINTY_PAD_LEFT : CALC_PAD_LEFT;
    }

    // An inline value block's hole is centred on the block.
    static int calcHoleY(InlineValue<?> calc, ExternalSetting<?> setting) {
        return (valueHeight(calc) - holeHeight(calc, setting)) / 2;
    }

    // the width of the text before hole `index`
    static int operatorWidth(InlineValue<?> calc, int index) {
        return Minecraft.getInstance().font.width(calc.symbolText(index));
    }

    // Not: the word "not" in a pointy block whose point fits the notch of the Logic block placed after it.
    static final int NOT_TEXT_RIGHT = 9;
    // how far the pointy shape's point sticks out past its body (and its notch goes in)
    static final int POINT_DEPTH = 5;

    static int notOwnWidth(NotValue not) {
        return POINTY_PAD_LEFT + prefixWidth(not) + NOT_TEXT_RIGHT;
    }

    // Where the Logic block after Not starts, from Not's left (its left edge on Not's body's right edge).
    static int notChildX(NotValue not) {
        return notOwnWidth(not) - POINT_DEPTH;
    }

    static int prefixWidth(InlineValue<?> calc) {
        Component prefix = calc.prefix();
        return prefix == null ? 0 : Minecraft.getInstance().font.width(prefix);
    }

    // Where the holes on an output's bar start, from the block's left.
    static int barHoleColumn(Program block, int branch) {
        return BAR_TEXT_X + labelsWidth(block.externalLines(branch)) + HOLE_GAP - 3;
    }

    // How wide a setting's hole is: as wide as the value block in it, so their outlines overlap.
    static int slotWidth(Program block, ExternalSetting<?> setting) {
        if (isTextSlot(block, setting)) {
            return Minecraft.getInstance().font.width(((InlineValue<?>) block).inlineText(setting));
        }
        ValueBlock<?> value = block.input(setting.key());
        if (SlotValue.isSlotType(setting.type()) && (value == null || value instanceof SlotValue)) {
            return SLOT_VALUE_W; // the item slot value blocks have one size
        }
        // a value block's hole is exactly as wide as it (the outlines overlap); an empty one has a set width
        if (value != null) {
            return valueWidth(value);
        }
        return pointy(setting.type()) ? LOGIC_VALUE_MIN_W : HOLE_W;
    }

    // The width of a whole line of holes.
    static int lineWidth(Program block, List<ExternalSetting<?>> line) {
        int w = -SLOT_GAP;
        for (ExternalSetting<?> setting : line) {
            w += slotWidth(block, setting) + SLOT_GAP;
        }
        return w;
    }

    // Top of the first external line, from the block's top.
    static int linesTop() {
        return ROW_H - 1; // the hole's shading reaches 1 px into the title row
    }

    // Height of the external lines (0 when no setting is external).
    static int linesHeight(Program block) {
        List<List<ExternalSetting<?>>> lines = block.externalLines();
        return lines.isEmpty() ? 0 : linesSpan(block, lines) + LINES_BOTTOM;
    }

    // The title row plus the external lines: where the body (or the first output) starts.
    static int headerHeight(Program block) {
        if (block instanceof HeadBlock) {
            return HAT_H; // two lines, like the narrator block
        }
        if (titleless(block)) {
            // a first bar with only text (Loop's count internal) is as tall as other blocks' title row
            return block.externalLines(0).isEmpty() ? ROW_H : answerHeight(block, 0);
        }
        return ROW_H + linesHeight(block);
    }

    // Condition has no title row: its first output's bar (If [hole]) is its top row, drawn on the header piece.
    static boolean titleless(Program block) {
        return block instanceof IfCondition || block instanceof Loop;
    }

    // Height of an output's own bar: 0 for the first output of a block without a title row (its bar is the header).
    static int barHeight(Program block, int branch) {
        return titleless(block) && branch == 0 ? 0 : answerHeight(block, branch);
    }

    // Where an output bar's text (no holes) is drawn, for a block at y whose bar starts at barY: on the header for the
    // first output of a block without a title row (Loop with its count internal).
    static int barTextTop(Program block, int branch, int y, int barY) {
        return titleless(block) && branch == 0 ? y + TEXT_Y : barY + 4;
    }

    // Top of the holes of an output's bar, for a block at y whose bar starts at barY.
    static int barLinesTop(Program block, int branch, int y, int barY) {
        return (titleless(block) && branch == 0 ? y : barY) + BAR_LINE_TOP;
    }

    // A line shows the name of its first setting.
    static Component lineLabel(List<ExternalSetting<?>> line) {
        ExternalSetting<?> first = line.get(0);
        return first.argument() == null ? Component.translatable(first.translationKey())
                : Component.translatable(first.translationKey(), first.argument());
    }

    // Where the holes start, from the block's left: after the longest line label, so the holes line up.
    static int holeColumn(Program block) {
        return LINE_TEXT_X + labelsWidth(block.externalLines()) + HOLE_GAP;
    }

    private static int labelsWidth(List<List<ExternalSetting<?>>> lines) {
        int text = 0;
        for (List<ExternalSetting<?>> line : lines) {
            text = Math.max(text, Minecraft.getInstance().font.width(lineLabel(line)));
        }
        return text;
    }

    static int valueWidth(ValueBlock<?> value) {
        if (value instanceof SlotValue) {
            return SLOT_VALUE_W;
        }
        if (value instanceof NotValue not) {
            ValueBlock<?> child = not.input(NotValue.INPUT.key());
            return child == null ? notOwnWidth(not) : notChildX(not) + valueWidth(child);
        }
        if (value instanceof InlineValue<?> calc && hasInlineHoles(calc)) {
            List<ExternalSetting<?>> holes = calc.holes();
            int last = holes.size() - 1;
            return calcHoleX(calc, last) + slotWidth(calc, holes.get(last)) + (pointy(calc.valueType()) ? POINTY_PAD_RIGHT : CALC_PAD_RIGHT);
        }
        // the icon (if any), then the text
        int content = Minecraft.getInstance().font.width(BlockPainter.valueText(value));
        Optional<BlockEditor.ValueIcon> icon = BlockPainter.valueIcon(value);
        if (icon.isPresent()) {
            content += icon.get().width() + VALUE_ICON_GAP;
        }
        int textX = valueTextX(value);
        if (pointy(value.valueType())) {
            return Math.max(LOGIC_VALUE_MIN_W, content + textX + VALUE_TEXT_X + 2);
        }
        // as wide as the text needs: the same gap after the text as before it (the right bump is 3 px wider)
        return content + textX + VALUE_TEXT_X + 3;
    }

    // Where a value block's text starts, from its left.
    static int valueTextX(ValueBlock<?> value) {
        return hasColorStrip(value) ? DATA_VALUE_TEXT_X : VALUE_TEXT_X;
    }

    static int valueHeight(ValueBlock<?> value) {
        if (value instanceof SlotValue) {
            return SLOT_VALUE_H;
        }
        if (value instanceof NotValue not) {
            ValueBlock<?> child = not.input(NotValue.INPUT.key());
            return child == null ? LOGIC_VALUE_H : valueHeight(child);
        }
        if (value instanceof InlineValue<?> calc && hasInlineHoles(calc)) {
            // grows with what is in its holes (another Calculation is taller)
            int h = 0;
            for (ExternalSetting<?> setting : calc.holes()) {
                h = Math.max(h, holeHeight(calc, setting));
            }
            return h + CALC_PAD_Y * 2;
        }
        return pointy(value.valueType()) ? LOGIC_VALUE_H : VALUE_H;
    }

    // Where a value block's text is, from its top: on its middle.
    static int valueTextY(ValueBlock<?> value) {
        return (valueHeight(value) - 8) / 2;
    }

    static int height(Program block) {
        if (block instanceof ValueBlock<?> value) {
            return valueHeight(value);
        }
        if (block.branchCount() > 0) {
            // the footer gets the same gap as the answer bars, to clear the bump of the block above
            int h = headerHeight(block) + ANSWER_GAP + FOOTER_H;
            for (int branch = 0; branch < block.branchCount(); branch++) {
                h += answerTop(branch) + barHeight(block, branch) + bodyHeight(block.branch(branch));
            }
            return h;
        }
        return headerHeight(block);
    }

    static int width(Program block) {
        if (block instanceof ValueBlock<?> value) {
            return valueWidth(value);
        }
        int w = BLOCK_W;
        List<List<ExternalSetting<?>>> lines = block.externalLines();
        if (!lines.isEmpty()) {
            int column = holeColumn(block);
            for (List<ExternalSetting<?>> line : lines) {
                w = Math.max(w, column + lineWidth(block, line) + 8);
            }
        }
        for (int branch = 0; branch < block.branchCount(); branch++) {
            List<List<ExternalSetting<?>>> barLines = block.externalLines(branch);
            if (!barLines.isEmpty()) {
                int column = barHoleColumn(block, branch);
                for (List<ExternalSetting<?>> line : barLines) {
                    w = Math.max(w, column + lineWidth(block, line) + 8);
                }
            }
            for (Program child : block.branch(branch)) {
                w = Math.max(w, BODY_INDENT + width(child) + 4);
            }
        }
        return w;
    }

    static int bodyHeight(List<Program> body) {
        int h = 0;
        for (Program block : body) {
            h += height(block);
        }
        return Math.max(EMPTY_SLOT_H, h + gapIn(body));
    }

    static int stackHeight(List<Program> stack) {
        int h = gapIn(stack);
        for (Program block : stack) {
            h += height(block);
        }
        return h;
    }
}
