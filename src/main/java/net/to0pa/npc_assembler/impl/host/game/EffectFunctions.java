package net.to0pa.npc_assembler.impl.host.game;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.to0pa.npc_assembler.impl.block.Command;
import net.to0pa.npc_assembler.impl.block.Particle;
import net.to0pa.npc_assembler.impl.block.Sound;
import net.to0pa.npc_assembler.impl.host.ItemHandle;
import net.to0pa.npc_assembler.impl.host.MinecraftHostContext;
import net.to0pa.npc_assembler.impl.util.RichText;
import net.to0pa.npc_assembler.impl.vm.Values;
import net.to0pa.npc_assembler.impl.vm.host.Effect;
import net.to0pa.npc_assembler.impl.vm.host.HostRegistry;
import net.to0pa.npc_assembler.impl.vm.host.HostResult;
import net.to0pa.npc_assembler.impl.vm.host.Type;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static net.to0pa.npc_assembler.impl.host.game.Functions.function;

/**
 * Text, commands, sounds and particles.
 */
@ApiStatus.Internal
public final class EffectFunctions {
    private EffectFunctions() {}

    private static String textOf(MinecraftHostContext context, @Nullable Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof ItemHandle) {
            return Functions.item(value).map(item -> item.id).orElse("");
        }
        if (value instanceof String || value instanceof Double || value instanceof Long || value instanceof Boolean) {
            return Values.text(value);
        }
        return "";
    }

    // a block id that exists (air included)
    private static Optional<ResourceLocation> blockId(@Nullable Object value) {
        ResourceLocation id = value instanceof String text ? ResourceLocation.tryParse(text.trim()) : null;
        return id != null && BuiltInRegistries.BLOCK.containsKey(id) ? Optional.of(id) : Optional.empty();
    }

    public static void register(HostRegistry<MinecraftHostContext> registry) {
        // dialog text without its formatting
        registry.register(function("text.plain", Effect.PURE)
                .description("The text without its formatting.")
                .param("text", Type.STR).returns(Type.STR)
                .impl((context, args) -> HostResult.value(RichText.plain((String) args[0]))));
        // "Convert to text": any value as text
        registry.register(function("text.of", Effect.READ)
                .description("A value as text: a whole number without .0, true or false, an item's name; nil gives an empty text.")
                .param("value", Type.ANY).returns(Type.STR)
                .impl((context, args) -> HostResult.value(textOf(context, args[0]))));
        // "Get item name" / "Get block name": a $<translation key> of the dialog markup, so each player reads the name
        // in their own language
        registry.register(function("item.translated_name", Effect.READ)
                .description("The name of an item as $<translation key> markup, translated where the text is shown.")
                .param("item", Functions.ITEM.orNil()).returns(Type.STR.orNil())
                .impl((context, args) -> Functions.item(args[0])
                        .map(item -> item.stack(context.blockContext().level().registryAccess()))
                        .filter(stack -> !stack.isEmpty())
                        .map(stack -> HostResult.value("$<" + stack.getDescriptionId() + ">"))
                        .orElseGet(HostResult::nil)));
        registry.register(function("block.translated_name", Effect.PURE)
                .description("The name of a block (by id) as $<translation key> markup, translated where the text is shown.")
                .param("block", Type.STR.orNil()).returns(Type.STR.orNil())
                .impl((context, args) -> blockId(args[0])
                        .map(id -> HostResult.value("$<" + BuiltInRegistries.BLOCK.get(id).getDescriptionId() + ">"))
                        .orElseGet(HostResult::nil)));
        // "ID to block" / "ID to item"
        registry.register(function("block.by_id", Effect.PURE)
                .description("The block with this id (\"stone\" or \"minecraft:stone\"), nil when there is none.")
                .param("id", Type.STR.orNil()).returns(Type.STR.orNil())
                .impl((context, args) -> blockId(args[0])
                        .map(id -> HostResult.value(id.toString()))
                        .orElseGet(HostResult::nil)));
        registry.register(function("item.by_id", Effect.READ)
                .description("One of the item with this id (\"diamond\" or \"minecraft:diamond\"), nil when there is none.")
                .param("id", Type.STR.orNil()).returns(Functions.ITEM.orNil())
                .impl((context, args) -> {
                    ResourceLocation id = args[0] instanceof String text ? ResourceLocation.tryParse(text.trim()) : null;
                    if (id == null || !BuiltInRegistries.ITEM.containsKey(id) || BuiltInRegistries.ITEM.get(id) == Items.AIR) {
                        return HostResult.nil();
                    }
                    return HostResult.value(context.item(id.toString(), 1));
                }));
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
