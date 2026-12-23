package net.to0pa.npc_assembler.impl.block;

import com.mojang.serialization.Codec;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
//? if >=1.21.11 {
/*import net.minecraft.server.permissions.LevelBasedPermissionSet;
*///?}
import net.minecraft.util.StringRepresentable;
import net.to0pa.npc_assembler.api.runtime.BlockContext;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

@ApiStatus.Internal
public final class Command extends Program {
    public enum RunAs implements StringRepresentable {
        PLAYER,
        SERVER;

        public static final Codec<RunAs> CODEC = StringRepresentable.fromEnum(RunAs::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }

        public String translationKey() {
            return "npc_assembler.run_as." + getSerializedName();
        }
    }

    // a Text value block gives the commands, one per line (Run as is a choice no value block gives)
    public static final ExternalSetting<String> COMMANDS_SETTING =
            new ExternalSetting<>("commands", "npc_assembler.editor.line.commands", ValueType.TEXT);
    private static final List<ExternalSetting<?>> EXTERNAL_SETTINGS = List.of(COMMANDS_SETTING);

    public List<String> commands;
    public RunAs runAs;

    public Command(String id, List<String> commands, RunAs runAs) {
        super(id);
        this.commands = commands;
        this.runAs = runAs;
    }

    @Override
    public List<ExternalSetting<?>> externalSettings() {
        return EXTERNAL_SETTINGS;
    }

    @Override
    public Object ownValue(ExternalSetting<?> setting) {
        return setting == COMMANDS_SETTING ? String.join("\n", commands) : null;
    }

    @Override
    public void setOwnValue(ExternalSetting<?> setting, Object value) {
        if (setting == COMMANDS_SETTING && value instanceof String text) {
            commands = lines(text);
        }
    }

    private static List<String> lines(String text) {
        return new ArrayList<>(Arrays.asList(text.split("\n", -1)));
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.COMMAND;
    }

    @Override
    protected void write(ValueOutput output) {
        writeStrings(output, "commands", commands);
        if (runAs != RunAs.SERVER) {
            output.store("run_as", RunAs.CODEC, runAs);
        }
    }

    static Command read(String id, ValueInput input) {
        RunAs runAs = input.read("run_as", RunAs.CODEC).orElse(RunAs.SERVER);
        return new Command(id, readStrings(input, "commands"), runAs);
    }

    @Override
    public Command copy() {
        return copyExternals(new Command(id, new ArrayList<>(commands), runAs));
    }

    public static Command createDefault() {
        return new Command(null, new ArrayList<>(List.of("say Hello ${player}")), RunAs.SERVER);
    }

    /**
     * Runs commands, one per line, with full permissions. Stops when one of them ends the dialog.
     */
    public static void perform(BlockContext context, String commands, RunAs runAs) {
        MinecraftServer server = context.server();
        CommandSourceStack source = runAs == RunAs.PLAYER
                ? context.player().createCommandSourceStack()
                : server.createCommandSourceStack().withPosition(context.source().position()).withLevel(context.level());
        //~ if >=1.21.11 'withPermission(4)' -> 'withPermission(LevelBasedPermissionSet.OWNER)'
        source = source.withPermission(4).withSuppressedOutput();
        for (String raw : lines(commands)) {
            String command = raw.trim();
            if (command.isEmpty()) {
                continue;
            }
            if (command.startsWith("/")) {
                command = command.substring(1);
            }
            server.getCommands().performPrefixedCommand(source, context.fill(command));
            if (context.isFinished()) {
                break; // a command ended the dialog (for example /npc_assembler dialog end)
            }
        }
    }

}
