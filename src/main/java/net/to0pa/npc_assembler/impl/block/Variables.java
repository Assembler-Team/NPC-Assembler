package net.to0pa.npc_assembler.impl.block;

import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.block.ValueBlock;
import net.to0pa.npc_assembler.api.value.ValueType;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

// The variables of a program (Set variable / Get variable blocks). They are the VM's session variables: each chat
// session starts with all of them empty (nil), and they are gone when it ends.
//
// Global variables (Set / Get global variable) work the same in the editor, as variables of their own: they live
// in the world's command storage (GlobalVariables), shared by every NPC and chat.
//
// Type lock: a variable takes any value at first (Set variable's hole is ValueType.ANY). The first value put in a
// Set variable hole of that name locks the variable to that value's type: from then on every Set variable hole of
// that name takes only that type and every Get variable of that name gives it. The lock lasts while at least one
// Set variable block of that name (in the script or loose on the canvas) holds a value; once none does, the
// variable takes anything again. The editor calls sync after each change. Blocks whose name is external (a Text
// hole) are left out: their variable is only known while the program runs.
@ApiStatus.Internal
public final class Variables {
    public static final int MAX_NAME_LENGTH = 32;

    private Variables() {}

    public static String cleanName(String name) {
        String trimmed = name.strip();
        return trimmed.length() > MAX_NAME_LENGTH ? trimmed.substring(0, MAX_NAME_LENGTH) : trimmed;
    }

    /**
     * Locks or frees the variables of {@code program} and gives every Set / Get variable block its variable's type.
     *
     * @param previous the locks of the last sync (they win when still possible), may be empty
     * @return the locks now, by {@link #key} (unlocked variables are left out)
     */
    public static Map<String, ValueType<?>> sync(NpcProgram program, Map<String, ValueType<?>> previous) {
        List<SetVariable> sets = new ArrayList<>();
        List<GetVariable> gets = new ArrayList<>();
        forEachBlock(program, block -> {
            if (block instanceof SetVariable set) {
                sets.add(set);
            } else if (block instanceof GetVariable get) {
                gets.add(get);
            }
        });
        // the types held by the Set variable blocks of each name, in program order
        Map<String, List<ValueType<?>>> held = new LinkedHashMap<>();
        for (SetVariable set : sets) {
            ValueBlock<?> value = set.input(SetVariable.VALUE_KEY);
            // a name from a hole is only known while the program runs: it locks nothing
            if (value != null && !set.hasExternalName() && ValueType.ANY.accepts(value.valueType())) {
                held.computeIfAbsent(key(set.global, set.name), name -> new ArrayList<>()).add(value.valueType());
            }
        }
        Map<String, ValueType<?>> locks = new HashMap<>();
        for (Map.Entry<String, List<ValueType<?>>> entry : held.entrySet()) {
            ValueType<?> before = previous.get(entry.getKey());
            locks.put(entry.getKey(), before != null && entry.getValue().contains(before) ? before : entry.getValue().get(0));
        }
        for (SetVariable set : sets) {
            set.type = set.hasExternalName() ? ValueType.ANY : locks.getOrDefault(key(set.global, set.name), ValueType.ANY);
        }
        for (GetVariable get : gets) {
            get.type = get.hasExternalName() ? ValueType.ANY : locks.getOrDefault(key(get.global, get.name), ValueType.ANY);
        }
        return locks;
    }

    /**
     * The locks the blocks of {@code program} were saved with, to start from when it is opened.
     */
    public static Map<String, ValueType<?>> savedLocks(NpcProgram program) {
        Map<String, ValueType<?>> locks = new HashMap<>();
        forEachBlock(program, block -> {
            if (block instanceof SetVariable set && set.type != ValueType.ANY && !set.hasExternalName()) {
                locks.putIfAbsent(key(set.global, set.name), set.type);
            }
        });
        return locks;
    }

    /**
     * The key of a variable in the lock maps: chat and global variables of one name are different variables.
     */
    public static String key(boolean global, String name) {
        return (global ? "global:" : "chat:") + name;
    }

    /**
     * The names of the chat (or global) variables set somewhere in {@code program}, in program order.
     */
    public static List<String> names(@Nullable NpcProgram program, boolean global) {
        Set<String> names = new LinkedHashSet<>();
        if (program != null) {
            forEachBlock(program, block -> {
                if (block instanceof SetVariable set && set.global == global && !set.name.isEmpty() && !set.hasExternalName()) {
                    names.add(set.name);
                }
            });
        }
        return new ArrayList<>(names);
    }

    /**
     * The distinct names of the chat Set / Get variable blocks in {@code blocks}, in program order.
     */
    public static List<String> chatNames(List<Program> blocks) {
        Set<String> names = new LinkedHashSet<>();
        NpcProgram program = new NpcProgram();
        program.script = blocks;
        forEachBlock(program, block -> {
            if (block instanceof SetVariable set && !set.global && !set.hasExternalName()) {
                names.add(set.name);
            } else if (block instanceof GetVariable get && !get.global && !get.hasExternalName()) {
                names.add(get.name);
            }
        });
        return new ArrayList<>(names);
    }

    /**
     * Whether any chat Set / Get variable block in {@code blocks} gets its name from a hole at run time.
     */
    public static boolean hasExternalChatName(List<Program> blocks) {
        boolean[] found = {false};
        NpcProgram program = new NpcProgram();
        program.script = blocks;
        forEachBlock(program, block -> {
            if (block instanceof SetVariable set && !set.global && set.hasExternalName()
                    || block instanceof GetVariable get && !get.global && get.hasExternalName()) {
                found[0] = true;
            }
        });
        return found[0];
    }

    // every block, value blocks in holes included
    private static void forEachBlock(NpcProgram program, Consumer<Program> visitor) {
        program.forEachBlock(block -> visitWithValues(block, visitor));
    }

    private static void visitWithValues(Program block, Consumer<Program> visitor) {
        visitor.accept(block);
        for (ExternalSetting<?> setting : block.externalSettings()) {
            ValueBlock<?> value = block.input(setting.key());
            if (value != null) {
                visitWithValues(value, visitor);
            }
        }
    }
}
