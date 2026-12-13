package net.to0pa.npc_assembler.impl.compiler;

import net.to0pa.npc_assembler.api.block.BlockOutput;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.impl.block.*;
import net.to0pa.npc_assembler.api.bytecode.BytecodeModule;
import net.to0pa.npc_assembler.impl.vm.Op;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;

import static net.to0pa.npc_assembler.impl.compiler.ValueCompiler.setting;

/**
 * Compiles a program's script (not its loose stacks) into a module with one entry, {@link #ENTRY}. The blocks run
 * one after the other, a block with outputs jumps into one of them and back, and Skip to dialog is a plain jump.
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

    private ProgramCompiler() {}

    public static BytecodeModule compile(NpcProgram program) {
        ProgramCompiler compiler = new ProgramCompiler();
        // the names written in variable blocks first: a name from a hole is checked against all of them
        for (String name : Variables.fixedNames(program.script)) {
            compiler.code.declareVariable(name);
        }
        compiler.place(program.script, List.of());
        compiler.blocks(program.script, false);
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
            if (!Code.isBound(label)) {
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
        for (int i = 0; i < blocks.size(); i++) {
            Program block = blocks.get(i);
            Code.Label here = target(block.id);
            if (!Code.isBound(here)) {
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
    }

    // whether another dialog, jump, trade or block with outputs comes before the program ends
    private static boolean isVisible(List<Program> blocks, boolean visibleAfter) {
        for (Program block : blocks) {
            if (block instanceof End) {
                return false;
            }
            if (block instanceof Dialog || block instanceof Trade || block instanceof Goto || block.branchCount() > 0) {
                return true;
            }
        }
        return visibleAfter;
    }

    private void block(Program block, boolean visibleAfter) {
        if (block instanceof Dialog dialog) {
            dialog(dialog, visibleAfter);
        } else if (block instanceof End) {
            code.halt();
        } else if (block instanceof Goto jump) {
            code.jump(jump.target.isEmpty() ? end : target(jump.target));
        } else if (block instanceof IfCondition condition) {
            conditions(condition, visibleAfter);
        } else if (block instanceof RandomOutput random) {
            int picked = emit(Expr.host("std:random_int", Expr.integer(0), Expr.integer(random.branchCount() - 1L)));
            outputs(picked, random, visibleAfter);
        } else if (block instanceof DataCondition data) {
            int found = emit(Expr.host("npc_assembler:data.test", ValueCompiler.entity(data, data.target, data.uuid),
                    Expr.constant(data.path), Expr.constant(data.check.getSerializedName()), Expr.constant(data.value)));
            either(found, data, DataCondition.Output.TRUE, DataCondition.Output.FALSE, visibleAfter);
        } else if (block instanceof SetVariable set) {
            // an empty hole (or a value block that finds nothing) empties the variable
            int value = emit(setting(set, set.valueSetting(), Expr.constant(null)));
            if (set.global) {
                call(Expr.host("npc_assembler:global.set", ValueCompiler.variableName(set), Expr.register(value)));
            } else if (set.hasExternalName()) {
                ValueCompiler.setNamedVariable(code, ValueCompiler.variableName(set), value);
            } else {
                code.setVariable(set.name, value);
            }
            code.release(value);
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

    // runs the output whose index is in the register, then goes on
    private void outputs(int index, Program block, boolean visibleAfter) {
        outputs(index, block, visibleAfter, code.label());
    }

    private void outputs(int index, Program block, boolean visibleAfter, Code.Label none) {
        if (block.branchCount() > 0) {
            List<Code.Label> starts = labels(block.branchCount());
            code.switchOn(index, starts);
            code.jump(none);
            paths(starts, i -> blocks(block.branch(i), visibleAfter));
        }
        code.bind(none);
    }

    private void either(int condition, Program block, BlockOutput yes, BlockOutput no, boolean visibleAfter) {
        Code.Label otherwise = code.label();
        Code.Label done = code.label();
        code.jumpUnless(condition, otherwise);
        code.release(condition);
        blocks(block.branch(yes.index()), visibleAfter);
        code.jump(done);
        code.bind(otherwise);
        blocks(block.branch(no.index()), visibleAfter);
        code.bind(done);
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
        outputs(picked, dialog, visibleAfter);
    }

    // dialog text: its ${...} variables are filled in when it is shown
    private static Expr shownText(Program block, ExternalSetting<String> setting, String own) {
        Expr text = setting(block, setting, Expr.constant(own));
        boolean plain = block.input(setting.key()) == null && !own.contains("${");
        return plain ? text : Expr.host("npc_assembler:text.format", text);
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

        Code.Label enough = code.label();
        int missing = emit(Expr.binary(Op.LT, Expr.host("npc_assembler:inv.count", held),
                Expr.host("npc_assembler:item.count", held)));
        code.jumpUnless(missing, enough);
        code.release(missing);
        call(Expr.host("npc_assembler:inv.popup", held, Expr.constant("missing")));
        code.jump(refused);
        code.bind(enough);
        call(Expr.host("npc_assembler:inv.popup", held, Expr.constant("has_items")));

        Code.Label ask = code.label();
        int consume = emit(setting(request, ItemRequest.CONSUME_SETTING, Expr.constant(request.consume)));
        code.jumpIf(consume, ask);
        code.release(consume);
        code.jump(accepted);

        code.bind(ask);
        Expr question = Expr.host("npc_assembler:text.format",
                setting(request, ItemRequest.CONFIRM_SETTING, Expr.constant(request.confirmText)),
                Expr.host("npc_assembler:item.count", held), Expr.host("npc_assembler:item.name", held));
        Expr yes = Expr.host("npc_assembler:text.format",
                setting(request, ItemRequest.YES_SETTING, Expr.constant(request.confirmYes)));
        Expr no = Expr.host("npc_assembler:text.format",
                setting(request, ItemRequest.NO_SETTING, Expr.constant(request.confirmNo)));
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

    // counted for the player and for everyone: the block's limit can be either
    private void countUse(Program block) {
        call(Expr.host("npc_assembler:memory.add", Expr.constant(useKey(block))));
        call(Expr.host("npc_assembler:memory.add_shared", Expr.constant(useKey(block))));
    }

    private static String useKey(Program block) {
        return "limit:" + block.id;
    }

    private static Expr limitReached(Program block, ExternalSetting<Double> setting,
                                     UseLimit limit) {
        String counter = limit.scope == UseLimit.Scope.PER_PLAYER
                ? "npc_assembler:memory.get" : "npc_assembler:memory.get_shared";
        return Expr.host("std:limit_reached", Expr.host(counter, Expr.constant(useKey(block))),
                setting(block, setting, Expr.number(limit.max)));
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
                outputs(register, block, visibleAfter, none);
            }

            @Override
            public Code.Label target(String id) {
                return id.isEmpty() ? end : ProgramCompiler.this.target(id);
            }
        };
    }
}
