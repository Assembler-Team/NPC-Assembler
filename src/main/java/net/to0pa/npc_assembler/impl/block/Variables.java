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
// hole) or empty are left out: their variable is not known at edit time.
@ApiStatus.Internal
public final class Variables {
    public enum Scope {
        CHAT("chat:"),
        GLOBAL("global:");

        private final String prefix;

        Scope(String prefix) {
            this.prefix = prefix;
        }
    }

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
            // a name from a hole or an empty name locks nothing
            if (value != null && !set.hasExternalName() && !set.name.isEmpty() && ValueType.ANY.accepts(value.valueType())) {
                held.computeIfAbsent(key(set.scope(), set.name), name -> new ArrayList<>()).add(value.valueType());
            }
        }
        Map<String, ValueType<?>> locks = new HashMap<>();
        for (Map.Entry<String, List<ValueType<?>>> entry : held.entrySet()) {
            ValueType<?> before = previous.get(entry.getKey());
            locks.put(entry.getKey(), before != null && entry.getValue().contains(before) ? before : entry.getValue().get(0));
        }
        for (SetVariable set : sets) {
            set.type = set.hasExternalName() || set.name.isEmpty()
                    ? ValueType.ANY : locks.getOrDefault(key(set.scope(), set.name), ValueType.ANY);
        }
        for (GetVariable get : gets) {
            get.type = get.hasExternalName() || get.name.isEmpty()
                    ? ValueType.ANY : locks.getOrDefault(key(get.scope(), get.name), ValueType.ANY);
        }
        return locks;
    }

    /**
     * The locks the blocks of {@code program} were saved with, to start from when it is opened.
     */
    public static Map<String, ValueType<?>> savedLocks(NpcProgram program) {
        Map<String, ValueType<?>> locks = new HashMap<>();
        forEachBlock(program, block -> {
            if (block instanceof SetVariable set && set.type != ValueType.ANY && !set.hasExternalName() && !set.name.isEmpty()) {
                locks.putIfAbsent(key(set.scope(), set.name), set.type);
            }
        });
        return locks;
    }

    /**
     * The key of a variable in the lock maps: chat and global variables of one name are different variables.
     */
    public static String key(Scope scope, String name) {
        return scope.prefix + name;
    }

    /**
     * The names of the variables in {@code scope} set somewhere in {@code program}, in program order.
     */
    public static List<String> names(@Nullable NpcProgram program, Scope scope) {
        Set<String> names = new LinkedHashSet<>();
        if (program != null) {
            forEachBlock(program, block -> {
                if (block instanceof SetVariable set && set.scope() == scope && !set.name.isEmpty() && !set.hasExternalName()) {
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
        forEachIn(blocks, block -> {
            if (block instanceof SetVariable set && !set.global && !set.hasExternalName()) {
                names.add(set.name);
            } else if (block instanceof GetVariable get && !get.global && !get.hasExternalName()) {
                names.add(get.name);
            }
        });
        return new ArrayList<>(names);
    }

    /**
     * The names of the chat variables in {@code blocks} that are remembered after the chat ends: a Set variable block
     * of that name (with a typed name) has "Remember after the chat" on.
     */
    public static Set<String> rememberedNames(List<Program> blocks) {
        Set<String> names = new LinkedHashSet<>();
        forEachIn(blocks, block -> {
            if (block instanceof SetVariable set && !set.global && set.remember && !set.hasExternalName()
                    && !set.name.isEmpty()) {
                names.add(set.name);
            }
        });
        return names;
    }

    /**
     * Whether a chat Set variable block in {@code blocks} with "Remember after the chat" on gets its name from a hole.
     */
    public static boolean hasExternalRemember(List<Program> blocks) {
        boolean[] found = {false};
        forEachIn(blocks, block -> {
            if (block instanceof SetVariable set && !set.global && set.remember && set.hasExternalName()) {
                found[0] = true;
            }
        });
        return found[0];
    }

    /**
     * Whether any chat Set / Get variable block in {@code blocks} gets its name from a hole at run time.
     */
    public static boolean hasExternalChatName(List<Program> blocks) {
        for (Program block : blocks) {
            if (containsExternalChatName(block)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsExternalChatName(Program block) {
        if (block instanceof SetVariable set && !set.global && set.hasExternalName()
                || block instanceof GetVariable get && !get.global && get.hasExternalName()) {
            return true;
        }
        for (ExternalSetting<?> setting : block.externalSettings()) {
            ValueBlock<?> value = block.input(setting.key());
            if (value != null && containsExternalChatName(value)) {
                return true;
            }
        }
        for (int i = 0; i < block.savedBranchCount(); i++) {
            if (hasExternalChatName(block.branch(i))) {
                return true;
            }
        }
        return false;
    }

    // every block, value blocks in holes included
    private static void forEachBlock(NpcProgram program, Consumer<Program> visitor) {
        program.forEachBlock(block -> visitWithValues(block, visitor));
    }

    private static void forEachIn(List<Program> blocks, Consumer<Program> visitor) {
        for (Program block : blocks) {
            visitTree(block, visitor);
        }
    }

    private static void visitTree(Program block, Consumer<Program> visitor) {
        visitWithValues(block, visitor);
        for (int i = 0; i < block.savedBranchCount(); i++) {
            forEachIn(block.branch(i), visitor);
        }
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
