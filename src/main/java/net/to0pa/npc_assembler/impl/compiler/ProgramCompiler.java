package net.to0pa.npc_assembler.impl.compiler;

import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.api.block.Program;
import com.macuguita.npcasm.BytecodeModule;
import net.to0pa.npc_assembler.impl.block.*;
import com.macuguita.npcasm.Op;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

import static net.to0pa.npc_assembler.impl.compiler.ValueCompiler.setting;

/**
 * Compiles a program's script into a module with the entry {@link #ENTRY}, and one more for each Trigger block's stack.
 * Appendices are compiled too; other loose stacks are not. The blocks run one after the other, a block with outputs
 * jumps into one of them and back, and Skip to dialog is a plain jump.
 */
@ApiStatus.Internal
public final class ProgramCompiler {
    public static final String ENTRY = Code.ENTRY;

    private final Code code = new Code();
    // by the id of the block they are at: the blocks something can jump to
    private final Map<String, Code.Label> targets = new HashMap<>();
    private final Code.Label end = code.label();
    // where every block is in the script, and the block whose code is being written
    private final Map<Program, List<Integer>> places = new IdentityHashMap<>();
    private List<Integer> current = List.of();
    // whether nothing is left to do in the chain after the block whose code is being written
    private boolean tail = true;

    // see "Appendices" below. By the id of their Appendix start block
    private final Map<String, Appendix> appendices = new LinkedHashMap<>();
    // the appendix each block of an appendix is in, by the block's id
    private final Map<String, Appendix> inside = new HashMap<>();
    // the blocks in the main and trigger chains
    private final Set<String> outside = new HashSet<>();
    // where each Execute appendix block goes on
    private final List<Code.Label> returns = new ArrayList<>();
    // the jumps from an appendix to a block outside, by its id
    private final Map<String, Code.Label> exits = new LinkedHashMap<>();
    private boolean inAppendix;
    // register holding where the running appendix comes back to
    private int frame = -1;

    private static final class Appendix {
        final List<Program> body;
        final Code.Label start;
        // whether the player sees something after it, for at least one block that goes to it
        boolean visibleAfter;

        Appendix(List<Program> body, Code.Label start) {
            this.body = body;
            this.start = start;
        }
    }

    private ProgramCompiler() {}

    /**
     * The entry point of the {@code index}th Trigger block stack of the program (see {@link #triggerStacks}).
     */
    public static String triggerEntry(int index) {
        return "trigger." + index;
    }

    /**
     * The loose stacks headed by a Trigger block, in the order their entry points are numbered.
     */
    public static List<NpcProgram.LooseStack> triggerStacks(NpcProgram program) {
        List<NpcProgram.LooseStack> stacks = new ArrayList<>();
        for (NpcProgram.LooseStack stack : program.loose) {
            if (!stack.blocks.isEmpty() && stack.blocks.get(0) instanceof TriggerBlock) {
                stacks.add(stack);
            }
        }
        return stacks;
    }

    public static BytecodeModule compile(NpcProgram program) {
        ProgramCompiler compiler = new ProgramCompiler();
        List<NpcProgram.LooseStack> triggers = triggerStacks(program);
        List<NpcProgram.LooseStack> appendices = AppendixStart.stacks(program);
        // every chain that can run: the one under the NPC block, then those under Trigger blocks and the appendices
        List<Program> all = new ArrayList<>(program.script);
        for (NpcProgram.LooseStack stack : triggers) {
            all.addAll(stack.blocks.subList(1, stack.blocks.size()));
        }
        compiler.readAppendices(appendices, all);
        for (NpcProgram.LooseStack stack : appendices) {
            all.addAll(stack.blocks.subList(1, stack.blocks.size()));
        }
        compiler.code.remember(Variables.rememberedNames(all), Variables.hasExternalRemember(all));
        if (Variables.hasExternalChatName(all)) {
            compiler.code.reserveVarsMap();
        } else {
            compiler.code.reserveVariables(Variables.chatNames(all));
        }
        if (!appendices.isEmpty()) {
            compiler.frame = compiler.code.allocate();
        }
        compiler.place(program.script, List.of());
        for (NpcProgram.LooseStack stack : triggers) {
            // a negative first step: the loose stack, counted from -1 (see EditorScreen#blockAt)
            compiler.place(stack.blocks, List.of(-1 - program.loose.indexOf(stack)));
        }
        for (NpcProgram.LooseStack stack : appendices) {
            compiler.place(stack.blocks, List.of(-1 - program.loose.indexOf(stack)));
        }
        List<Code.Label> starts = new ArrayList<>();
        if (!triggers.isEmpty()) {
            for (int i = 0; i < triggers.size(); i++) {
                compiler.code.triggerEntry(triggerEntry(i), i);
                starts.add(compiler.code.label());
            }
            // started by a Trigger block: jump to its blocks (the main entry point leaves the index nil)
            int index = compiler.code.allocate();
            Code.Label main = compiler.code.label();
            compiler.code.readTrigger(index);
            compiler.code.jumpUnless(index, main);
            compiler.code.switchOn(index, starts);
            compiler.code.bind(main);
            compiler.code.release(index);
        }
        compiler.blocks(program.script, false);
        for (int i = 0; i < triggers.size(); i++) {
            compiler.code.jump(compiler.end);
            compiler.code.bind(starts.get(i));
            List<Program> body = triggers.get(i).blocks;
            compiler.blocks(body.subList(1, body.size()), false);
        }
        compiler.compileAppendices();
        return compiler.finish();
    }

    private void place(List<Program> blocks, List<Integer> prefix) {
        for (int i = 0; i < blocks.size(); i++) {
            List<Integer> place = new ArrayList<>(prefix);
            place.add(i);
            Program block = blocks.get(i);
            places.put(block, List.copyOf(place));
            for (int branch = 0; branch < block.branchCount(); branch++) {
                List<Integer> inside = new ArrayList<>(place);
                inside.add(branch);
                place(block.branch(branch), inside);
            }
        }
    }

    private BytecodeModule finish() {
        code.bind(end);
        // a jump to a block that is not in the script ends the program
        for (Code.Label label : targets.values()) {
            if (Code.isUnbound(label)) {
                code.bind(label);
            }
        }
        code.halt();
        return code.build();
    }

    private Code.Label target(String id) {
        return targets.computeIfAbsent(id, added -> code.label());
    }

    /**
     * @param visibleAfter whether the player sees something after the last of these blocks
     */
    private void blocks(List<Program> blocks, boolean visibleAfter) {
        boolean last = tail;
        for (int i = 0; i < blocks.size(); i++) {
            tail = last && i == blocks.size() - 1;
            Program block = blocks.get(i);
            Code.Label here = target(block.id);
            if (Code.isUnbound(here)) {
                code.bind(here);
            }
            int free = code.allocate();
            code.release(free);
            List<Integer> outer = current;
            current = places.getOrDefault(block, outer);
            code.mark(current);
            block(block, isVisible(blocks.subList(i + 1, blocks.size()), visibleAfter));
            current = outer;
            // what follows the outputs of the block around these belongs to it again
            code.mark(current);
            code.release(free);
        }
        tail = last;
    }

    // whether another dialog, jump, trade or block with outputs comes before the program ends
    private boolean isVisible(List<Program> blocks, boolean visibleAfter) {
        return isVisible(blocks, new HashSet<>()).orElse(visibleAfter);
    }

    // empty: none does, and the program does not end in these blocks either
    private Optional<Boolean> isVisible(List<Program> blocks, Set<Appendix> entered) {
        for (Program block : blocks) {
            if (block instanceof End) {
                return Optional.of(false);
            }
            if (block instanceof Dialog || block instanceof Trade || block instanceof Goto || block.branchCount() > 0) {
                return Optional.of(true);
            }
            if (block instanceof GotoAppendix jump) {
                Appendix appendix = appendices.get(jump.target);
                if (appendix != null && entered.add(appendix)) {
                    Optional<Boolean> found = isVisible(appendix.body, entered);
                    if (found.isPresent()) {
                        return found;
                    }
                }
            }
        }
        return Optional.empty();
    }

    // ---- Appendices ----
    //
    // An appendix is compiled once, in the main function like every chain, so it shares the chat variables and Skip to
    // dialog can jump in and out of it. Execute appendix puts where to come back in the frame register, a list:
    // [the Execute appendix block's index in returns, the frame before it, the registers in use there (a Loop's
    // counters)...], and jumps. The end of an appendix comes back to the block its frame names. In the main and
    // trigger chains the frame is nil, so an appendix reached with a jump from there ends the chat.

    private void readAppendices(List<NpcProgram.LooseStack> stacks, List<Program> chains) {
        for (NpcProgram.LooseStack stack : stacks) {
            List<Program> body = stack.blocks.subList(1, stack.blocks.size());
            appendices.putIfAbsent(stack.blocks.get(0).id, new Appendix(body, code.label()));
        }
        if (appendices.isEmpty()) {
            return;
        }
        forEachBlock(chains, block -> outside.add(block.id));
        for (Appendix appendix : appendices.values()) {
            forEachBlock(appendix.body, block -> inside.put(block.id, appendix));
        }
        // what the player sees after an appendix depends on the blocks that go to it, which can be in another one
        boolean changed = true;
        while (changed) {
            changed = findVisibleAfter(chains, null, false);
            for (Appendix appendix : appendices.values()) {
                changed |= findVisibleAfter(appendix.body, appendix, appendix.visibleAfter);
            }
        }
    }

    private static void forEachBlock(List<Program> blocks, Consumer<Program> visitor) {
        for (Program block : blocks) {
            visitor.accept(block);
            for (int i = 0; i < block.branchCount(); i++) {
                forEachBlock(block.branch(i), visitor);
            }
        }
    }

    // in: the appendix the blocks are in, if any
    private boolean findVisibleAfter(List<Program> blocks, @Nullable Appendix in, boolean visibleAfter) {
        boolean changed = false;
        for (int i = 0; i < blocks.size(); i++) {
            Program block = blocks.get(i);
            boolean visible = isVisible(blocks.subList(i + 1, blocks.size()), visibleAfter);
            Appendix next = null;
            if (block instanceof GotoAppendix jump && visible) {
                next = appendices.get(jump.target);
            } else if (block instanceof Goto jump && in != null && in.visibleAfter) {
                // a dialog in another appendix: that one then comes back to where this one would have
                next = inside.get(jump.target);
            }
            if (next != null && !next.visibleAfter) {
                next.visibleAfter = true;
                changed = true;
            }
            for (int branch = 0; branch < block.branchCount(); branch++) {
                List<Program> body = block.branch(branch);
                changed |= findVisibleAfter(body, in, block instanceof Loop ? isVisible(body, visible) : visible);
            }
        }
        return changed;
    }

    private void compileAppendices() {
        if (appendices.isEmpty()) {
            return;
        }
        inAppendix = true;
        Code.Label comeBack = code.label();
        code.jump(end);
        for (Appendix appendix : appendices.values()) {
            code.bind(appendix.start);
            blocks(appendix.body, appendix.visibleAfter);
            code.jump(comeBack);
        }
        inAppendix = false;
        for (Map.Entry<String, Code.Label> exit : exits.entrySet()) {
            code.bind(exit.getValue());
            code.load(frame, null);
            code.jump(target(exit.getKey()));
        }
        code.bind(comeBack);
        code.jumpUnless(frame, end);
        int index = code.allocate();
        code.load(index, 0L);
        code.abc(Op.INDEX, index, frame, index);
        code.switchOn(index, returns);
        code.release(index);
    }

    private void gotoAppendix(GotoAppendix jump) {
        Appendix appendix = appendices.get(jump.target);
        if (appendix == null) {
            return;
        }
        if (tail) {
            // nothing left to do here: the appendix comes back to where this chain does. An appendix can go to itself
            // again and again this way
            code.jump(appendix.start);
            return;
        }
        int free = code.allocate();
        code.release(free);
        int firstUsed = frame + 1;
        int used = free - firstUsed;
        int list = code.allocate();
        code.load(list, (long) returns.size());
        code.abc(Op.MOVE, code.allocate(), frame, 0);
        for (int i = 0; i < used; i++) {
            code.abc(Op.MOVE, code.allocate(), firstUsed + i, 0);
        }
        code.abc(Op.PACK, frame, list, used + 2);
        code.release(list);
        code.jump(appendix.start);

        Code.Label back = code.label();
        returns.add(back);
        code.bind(back);
        int key = code.allocate();
        for (int i = 0; i < used; i++) {
            code.load(key, i + 2L);
            code.abc(Op.INDEX, firstUsed + i, frame, key);
        }
        code.load(key, 1L);
        code.abc(Op.INDEX, frame, frame, key);
        code.release(key);
    }

    // where a jump to a block goes: leaving an appendix for a chain that is not one, it forgets where to come back
    private Code.Label jumpTarget(String id) {
        if (id.isEmpty()) {
            return end;
        }
        return inAppendix && outside.contains(id) ? exits.computeIfAbsent(id, added -> code.label()) : target(id);
    }

    private void block(Program block, boolean visibleAfter) {
        // the other blocks with outputs run code of their own after them
        tail &= block instanceof GotoAppendix || block instanceof Dialog || block instanceof IfCondition
                || block instanceof RandomOutput;
        if (block instanceof Dialog dialog) {
            dialog(dialog, visibleAfter);
        } else if (block instanceof End) {
            code.halt();
        } else if (block instanceof Goto jump) {
            code.jump(jumpTarget(jump.target));
        } else if (block instanceof GotoAppendix jump) {
            gotoAppendix(jump);
        } else if (block instanceof IfCondition condition) {
            conditions(condition, visibleAfter);
        } else if (block instanceof Loop loop) {
            loop(loop, visibleAfter);
        } else if (block instanceof RandomOutput random) {
            int picked = emit(Expr.host("std:random_int", Expr.integer(0), Expr.integer(random.branchCount() - 1L)));
            outputsAndRelease(picked, random, visibleAfter);
        } else if (block instanceof SetVariable set) {
            // an empty hole (or a value block that finds nothing) empties the variable
            Expr valueExpr = setting(set, set.valueSetting(), Expr.constant(null));
            if (set.global) {
                int value = emit(valueExpr);
                call(Expr.host("npc_assembler:global.set", ValueCompiler.variableName(set), Expr.register(value)));
                code.release(value);
            } else if (set.remember || !set.hasExternalName() && code.isRemembered(set.name)) {
                // remembered after the chat: kept in the NPC's memory of the player (an empty hole forgets it)
                int value = emit(valueExpr);
                call(Expr.host("npc_assembler:var.remember", ValueCompiler.variableName(set), Expr.register(value)));
                code.release(value);
            } else if (code.varsMapRegister().isPresent()) {
                int map = code.varsMapRegister().getAsInt();
                int value = emit(valueExpr);
                Expr nameExpr = ValueCompiler.variableName(set);
                int name = emit(nameExpr);
                if (Expr.staticString(nameExpr).isPresent()) {
                    code.abc(Op.SETIDX, map, name, value);
                } else {
                    int isNil = code.allocate();
                    code.load(isNil, null);
                    code.abc(Op.EQ, isNil, name, isNil);
                    Code.Label done = code.label();
                    code.jumpIf(isNil, done);
                    code.abc(Op.SETIDX, map, name, value);
                    code.bind(done);
                }
                code.release(value);
            } else {
                OptionalInt reserved = code.variableRegister(set.name);
                if (reserved.isPresent()) {
                    valueExpr.into(code, reserved.getAsInt());
                } else {
                    int value = emit(valueExpr);
                    code.setVariable(set.name, value);
                    code.release(value);
                }
            }
        } else if (block instanceof Reward reward) {
            reward(reward, visibleAfter);
        } else if (block instanceof ItemRequest request) {
            itemRequest(request, visibleAfter);
        } else if (ActionCompiler.isAction(block)) {
            ActionCompiler.compile(code, block);
        } else if (!(block instanceof Unknown)) {
            block.compile(AddonCompiler.forBlock(code, block, flow(block, visibleAfter)));
        }
    }

    private int emit(Expr value) {
        int register = code.allocate();
        value.into(code, register);
        return register;
    }

    private void call(Expr call) {
        int register = emit(call);
        code.release(register);
    }

    // emits one piece of code per output, only one of which runs, and binds where each starts
    private void paths(List<Code.Label> starts, IntConsumer body) {
        Code.Label done = code.label();
        for (int i = 0; i < starts.size(); i++) {
            code.bind(starts.get(i));
            body.accept(i);
            if (i < starts.size() - 1) {
                code.jump(done);
            }
        }
        code.bind(done);
    }

    private List<Code.Label> labels(int count) {
        List<Code.Label> labels = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            labels.add(code.label());
        }
        return labels;
    }

    // runs the output whose index is in the register (releasing the register before the branches), then goes on
    private void outputsAndRelease(int index, Program block, boolean visibleAfter) {
        if (block.branchCount() > 0) {
            Code.Label none = code.label();
            List<Code.Label> starts = labels(block.branchCount());
            code.switchOn(index, starts);
            code.release(index);
            code.jump(none);
            paths(starts, i -> blocks(block.branch(i), visibleAfter));
            code.bind(none);
        } else {
            code.release(index);
        }
    }

    // runs the output whose index is in the register without releasing the caller's register
    private void outputs(int index, Program block, boolean visibleAfter, Code.Label none) {
        if (block.branchCount() > 0) {
            List<Code.Label> starts = labels(block.branchCount());
            code.switchOn(index, starts);
            code.jump(none);
            paths(starts, i -> blocks(block.branch(i), visibleAfter));
        }
        code.bind(none);
    }

    private void conditions(IfCondition block, boolean visibleAfter) {
        Code.Label done = code.label();
        for (int i = 0; i < block.conditionCount(); i++) {
            Code.Label next = code.label();
            int condition = emit(setting(block, IfCondition.condition(i), Expr.constant(false)));
            code.jumpUnless(condition, next);
            code.release(condition);
            blocks(block.branch(i), visibleAfter);
            code.jump(done);
            code.bind(next);
        }
        blocks(block.branch(block.conditionCount()), visibleAfter);
        code.bind(done);
    }

    // Loop: done = 0; while done + 1 <= times { body; done += 1 }, so 2.5 runs twice. times (the block's own count,
    // or the value in its hole when external) is read once, before the first run. At most Loop.MAX_TIMES runs.
    private void loop(Loop block, boolean visibleAfter) {
        int times = emit(setting(block, Loop.TIMES_SETTING, Expr.integer(block.times)));
        int max = code.allocate();
        code.load(max, (long) Loop.MAX_TIMES);
        int tooMany = code.allocate();
        Code.Label capped = code.label();
        code.abc(Op.LT, tooMany, max, times);
        code.jumpUnless(tooMany, capped);
        code.abc(Op.MOVE, times, max, 0);
        code.bind(capped);
        code.release(max);
        int done = code.allocate();
        code.load(done, 0L);
        int one = code.allocate();
        code.load(one, 1L);
        int next = code.allocate();
        int more = code.allocate();
        Code.Label top = code.label();
        Code.Label finished = code.label();
        code.bind(top);
        code.abc(Op.ADD, next, done, one);
        code.abc(Op.LE, more, next, times);
        code.jumpUnless(more, finished);
        // what the player sees after a run: the next run's blocks, or what comes after the loop
        blocks(block.body, isVisible(block.body, visibleAfter));
        code.abc(Op.MOVE, done, next, 0);
        code.jump(top);
        code.bind(finished);
        code.release(times);
    }

    private void dialog(Dialog dialog, boolean visibleAfter) {
        List<Expr> pages = new ArrayList<>();
        for (int i = 0; i < Math.min(dialog.pages.size(), Dialog.MAX_PAGES); i++) {
            pages.add(shownText(dialog, Dialog.pageSetting(i), dialog.pages.get(i)));
        }
        int answerCount = Math.min(dialog.answers.size(), Dialog.MAX_ANSWERS);
        List<Expr> answers = new ArrayList<>();
        List<Expr> keys = new ArrayList<>();
        for (int i = 0; i < answerCount; i++) {
            answers.add(shownText(dialog, Dialog.answerSetting(i), dialog.answers.get(i).text));
            keys.add(Expr.constant(dialog.answers.get(i).key.getSerializedName()));
        }
        int picked = emit(Expr.host("npc_assembler:dialog.show", Expr.list(pages),
                answers.isEmpty() ? Expr.constant(null) : Expr.list(answers),
                keys.isEmpty() ? Expr.constant(null) : Expr.list(keys),
                Expr.constant(answers.isEmpty() && visibleAfter)));
        outputsAndRelease(picked, dialog, visibleAfter);
    }

    // dialog text: its ${...} variables are filled in when it is shown
    private static Expr shownText(Program block, ExternalSetting<String> setting, String own) {
        Expr text = setting(block, setting, Expr.constant(own));
        return Expr.isPlainText(text) ? text : Expr.host("npc_assembler:text.format", text);
    }

    private void reward(Reward reward, boolean visibleAfter) {
        boolean limited = reward.limit.max > 0 || reward.isExternal(Reward.LIMIT_SETTING.key());
        Code.Label claimed = code.label();
        Code.Label done = code.label();
        if (limited) {
            int reached = emit(limitReached(reward, Reward.LIMIT_SETTING, reward.limit));
            code.jumpIf(reached, claimed);
            code.release(reached);
        }
        Expr item = ActionCompiler.item(reward, Reward.ITEM_SETTING, Reward.COUNT_SETTING, reward.item);
        call(Expr.host("npc_assembler:inv.give", item));
        if (limited) {
            countUse(reward);
        }
        blocks(reward.branch(Reward.Output.GIVEN.index()), visibleAfter);
        if (limited) {
            code.jump(done);
            code.bind(claimed);
            blocks(reward.branch(Reward.Output.CLAIMED.index()), visibleAfter);
        }
        code.bind(done);
    }

    private void itemRequest(ItemRequest request, boolean visibleAfter) {
        boolean limited = request.limit.max > 0 || request.isExternal(ItemRequest.LIMIT_SETTING.key());
        Code.Label accepted = code.label();
        Code.Label refused = code.label();
        Code.Label used = code.label();
        Code.Label done = code.label();
        if (limited) {
            int reached = emit(limitReached(request, ItemRequest.LIMIT_SETTING, request.limit));
            code.jumpIf(reached, used);
            code.release(reached);
        }
        // computed once: a random amount must stay the same from the check to the taking
        int item = emit(ActionCompiler.item(request, ItemRequest.ITEM_SETTING, ItemRequest.COUNT_SETTING, request.item));
        Expr held = Expr.register(item);
        boolean staticItem = request.input(ItemRequest.ITEM_SETTING.key()) == null
                && request.input(ItemRequest.COUNT_SETTING.key()) == null;
        Expr itemCount = staticItem ? Expr.integer(request.item.count) : Expr.host("npc_assembler:item.count", held);

        Code.Label enough = code.label();
        int missing = emit(Expr.binary(Op.LT, Expr.host("npc_assembler:inv.count", held), itemCount));
        code.jumpUnless(missing, enough);
        code.release(missing);
        call(Expr.host("npc_assembler:inv.popup", held, Expr.constant("missing")));
        code.jump(refused);
        code.bind(enough);
        call(Expr.host("npc_assembler:inv.popup", held, Expr.constant("has_items")));

        Expr consumeExpr = setting(request, ItemRequest.CONSUME_SETTING, Expr.constant(request.consume));
        Optional<Boolean> staticConsume = Expr.staticBoolean(consumeExpr);
        if (staticConsume.isEmpty() || staticConsume.get()) {
            if (staticConsume.isEmpty()) {
                int consume = emit(consumeExpr);
                code.jumpUnless(consume, accepted);
                code.release(consume);
            }
            Expr question = confirmQuestion(request, held, itemCount);
            Expr yes = shownText(request, ItemRequest.YES_SETTING, request.confirmYes);
            Expr no = shownText(request, ItemRequest.NO_SETTING, request.confirmNo);
            int answer = emit(Expr.host("npc_assembler:dialog.show", Expr.list(List.of(question)), Expr.list(List.of(yes, no))));
            int isYes = emit(Expr.binary(Op.EQ, Expr.register(answer), Expr.integer(0)));
            code.jumpUnless(isYes, refused);
            code.release(answer);
            // checked again: the items may have moved since the question was asked
            int taken = emit(Expr.host("npc_assembler:inv.take", held));
            code.jumpIf(taken, accepted);
            code.release(taken);
            call(Expr.host("npc_assembler:inv.popup", held, Expr.constant("missing")));
            code.jump(refused);
        }

        code.release(item);
        code.bind(accepted);
        if (limited) {
            countUse(request);
        }
        blocks(request.branch(ItemRequest.Output.OK.index()), visibleAfter);
        code.jump(done);
        code.bind(refused);
        blocks(request.branch(ItemRequest.Output.NOT_OK.index()), visibleAfter);
        if (limited) {
            code.jump(done);
            code.bind(used);
            blocks(request.branch(ItemRequest.Output.DONE.index()), visibleAfter);
        }
        code.bind(done);
    }

    private static Expr confirmQuestion(ItemRequest request, Expr held, Expr itemCount) {
        Expr text = setting(request, ItemRequest.CONFIRM_SETTING, Expr.constant(request.confirmText));
        if (Expr.isPlainText(text)) {
            return text;
        }
        Optional<String> constant = Expr.staticString(text);
        if (constant.isPresent()) {
            String raw = constant.get();
            boolean needsAmount = raw.contains("${amount}");
            boolean needsItem = raw.contains("${item}");
            if (!needsAmount && !needsItem) {
                return Expr.host("npc_assembler:text.format", text);
            }
            if (!needsItem) {
                return Expr.host("npc_assembler:text.format", text, itemCount);
            }
            return Expr.host("npc_assembler:text.format", text,
                    needsAmount ? itemCount : Expr.constant(null), Expr.host("npc_assembler:item.name", held));
        }
        return Expr.host("npc_assembler:text.format", text, itemCount, Expr.host("npc_assembler:item.name", held));
    }

    // counted for the player and for everyone: the block's limit can be either
    private void countUse(Program block) {
        call(Expr.host("npc_assembler:memory.add", Expr.constant(useKey(block))));
        call(Expr.host("npc_assembler:memory.add_shared", Expr.constant(useKey(block))));
    }

    private static String useKey(Program block) {
        return "limit:" + block.id;
    }

    // whether uses reached the maximum; a maximum of 0 is no limit (computed inside the VM)
    private static Expr limitReached(Program block, ExternalSetting<Double> setting, UseLimit limit) {
        String counter = limit.scope == UseLimit.Scope.PER_PLAYER
                ? "npc_assembler:memory.get" : "npc_assembler:memory.get_shared";
        Expr uses = Expr.host(counter, Expr.constant(useKey(block)));
        Expr max = Expr.roundBounded(Expr.clampRange(setting(block, setting, Expr.number(limit.max)),
                0.0, UseLimit.MAX, 0.0));
        Optional<Long> staticMax = Expr.staticInteger(max);
        if (staticMax.isPresent()) {
            long cap = staticMax.get();
            if (cap <= 0) {
                return Expr.constant(false);
            }
            return (code, register) -> {
                int count = code.allocate();
                uses.into(code, count);
                code.load(register, null);
                code.abc(Op.EQ, register, count, register);
                Code.Label missing = code.label();
                Code.Label done = code.label();
                code.jumpIf(register, missing);
                code.load(register, cap);
                code.abc(Op.LE, register, register, count);
                code.jump(done);
                code.bind(missing);
                code.load(register, false);
                code.bind(done);
                code.release(count);
            };
        }
        return (code, register) -> {
            int cap = code.allocate();
            max.into(code, cap);
            code.load(register, 0L);
            code.abc(Op.LT, register, register, cap);
            Code.Label done = code.label();
            code.jumpUnless(register, done);
            int count = code.allocate();
            uses.into(code, count);
            code.load(register, null);
            code.abc(Op.EQ, register, count, register);
            Code.Label missing = code.label();
            code.jumpIf(register, missing);
            code.abc(Op.LE, register, cap, count);
            code.jump(done);
            code.bind(missing);
            code.load(register, false);
            code.bind(done);
            code.release(cap);
        };
    }

    private AddonCompiler.Flow flow(Program block, boolean visibleAfter) {
        return new AddonCompiler.Flow() {
            @Override
            public void output(int index) {
                blocks(block.branch(index), visibleAfter);
            }

            @Override
            public void outputAt(int register) {
                Code.Label none = code.label();
                int isNil = emit(Expr.binary(Op.EQ, Expr.register(register), Expr.constant(null)));
                code.jumpIf(isNil, none);
                code.release(isNil);
                outputs(register, block, visibleAfter, none);
            }

            @Override
            public Code.Label target(String id) {
                return jumpTarget(id);
            }
        };
    }
}
