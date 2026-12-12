package net.to0pa.npc_assembler.impl.host.game;

import net.to0pa.npc_assembler.impl.block.Command;
import net.to0pa.npc_assembler.impl.block.Particle;
import net.to0pa.npc_assembler.impl.block.Sound;
import net.to0pa.npc_assembler.impl.host.MinecraftHostContext;
import net.to0pa.npc_assembler.impl.util.RichText;
import net.to0pa.npc_assembler.impl.vm.host.Effect;
import net.to0pa.npc_assembler.impl.vm.host.HostRegistry;
import net.to0pa.npc_assembler.impl.vm.host.HostResult;
import net.to0pa.npc_assembler.impl.vm.host.Type;
import org.jetbrains.annotations.ApiStatus;

import java.util.HashMap;
import java.util.Map;

import static net.to0pa.npc_assembler.impl.host.game.Functions.function;

/**
 * Text, commands, sounds and particles.
 */
@ApiStatus.Internal
public final class EffectFunctions {
    private EffectFunctions() {}

    public static void register(HostRegistry<MinecraftHostContext> registry) {
        // dialog text without its formatting
        registry.register(function("text.plain", Effect.PURE)
                .description("The text without its formatting.")
                .param("text", Type.STR).returns(Type.STR)
                .impl((context, args) -> HostResult.value(RichText.plain((String) args[0]))));
        // fills the variables of dialog text: ${player}, and ${amount} and ${item} when given
        registry.register(function("text.format", Effect.READ)
                .description("The text with the dialog variables filled in, ${amount} and ${item} when given.")
                .param("text", Type.STR)
                .optionalParam("amount", Type.INT.orNil(), null)
                .optionalParam("item", Type.STR.orNil(), null)
                .returns(Type.STR)
                .impl((context, args) -> {
                    Map<String, String> variables = new HashMap<>();
                    if (args[1] != null) {
                        variables.put("amount", args[1].toString());
                    }
                    if (args[2] != null) {
                        variables.put("item", (String) args[2]);
                    }
                    return HostResult.value(context.formatText((String) args[0], variables));
                }));
        registry.register(function("command.run", Effect.PRIVILEGED)
                .description("Runs commands, one per line, as the server or as the player.")
                .param("commands", Type.STR).param("as_player", Type.BOOL)
                .impl((context, args) -> {
                    Command.perform(context.blockContext(), (String) args[0],
                            (Boolean) args[1] ? Command.RunAs.PLAYER : Command.RunAs.SERVER);
                    return HostResult.nil();
                }));
        registry.register(function("sound.play", Effect.WRITE)
                .description("Plays a sound at the NPC, for the player or for everyone.")
                .param("sound", Type.STR).param("volume", Type.NUM).param("pitch", Type.NUM)
                .param("everyone", Type.BOOL)
                .impl((context, args) -> {
                    Sound.play(context.blockContext(), (String) args[0], ((Double) args[1]).floatValue(),
                            ((Double) args[2]).floatValue(), (Boolean) args[3] ? Sound.Target.EVERYONE : Sound.Target.PLAYER);
                    return HostResult.nil();
                }));
        // x, y and z are relative to the NPC; no gravity leaves the particle's own
        registry.register(function("particle.spawn", Effect.WRITE)
                .description("Spawns particles at a position relative to the NPC. No gravity leaves the particle's own.")
                .param("particle", Type.STR)
                .param("x", Type.NUM).param("y", Type.NUM).param("z", Type.NUM)
                .param("amount", Type.NUM).param("radius", Type.NUM).param("speed", Type.NUM)
                .optionalParam("gravity", Type.NUM.orNil(), null)
                .impl((context, args) -> {
                    Particle.spawn(context.blockContext(), (String) args[0], (Double) args[1], (Double) args[2],
                            (Double) args[3], (Double) args[4], (Double) args[5], (Double) args[6],
                            args[7] == null ? Double.NaN : (Double) args[7]);
                    return HostResult.nil();
                }));
    }
}
