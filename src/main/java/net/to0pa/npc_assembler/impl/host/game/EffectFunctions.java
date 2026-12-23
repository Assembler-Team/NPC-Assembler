package net.to0pa.npc_assembler.impl.host.game;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.to0pa.npc_assembler.impl.block.Command;
import net.to0pa.npc_assembler.impl.block.Particle;
import net.to0pa.npc_assembler.impl.block.Sound;
import net.to0pa.npc_assembler.impl.host.MinecraftHostContext;
import com.macuguita.assembler_core.api.text.RichText;
import com.macuguita.npcasm.host.Effect;
import com.macuguita.npcasm.host.HostRegistry;
import com.macuguita.npcasm.host.HostResult;
import com.macuguita.npcasm.host.Type;
//? if >=1.21.2 {
/*import net.minecraft.network.chat.contents.TranslatableContents;
*///?}
import org.jetbrains.annotations.ApiStatus;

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

    // a block id that exists (air included)
    private static Optional<ResourceLocation> blockId(String value) {
        ResourceLocation id = ResourceLocation.tryParse(value.trim());
        return id != null && BuiltInRegistries.BLOCK.containsKey(id) ? Optional.of(id) : Optional.empty();
    }

    public static void register(HostRegistry<MinecraftHostContext> registry) {
        // dialog text without its formatting
        registry.register(function("text.plain", Effect.PURE)
                .description("The text without its formatting.")
                .param("text", Type.STR).returns(Type.STR)
                .impl((context, args) -> HostResult.value(RichText.plain(args.string(0)))));
        // "Get item name" / "Get block name": a $<translation key> of the dialog markup, so each player reads the name
        // in their own language
        registry.register(function("item.translated_name", Effect.READ)
                .description("The name of an item as $<translation key> markup, translated where the text is shown.")
                .param("item", Functions.ITEM.orNil()).returns(Type.STR.orNil())
                .impl((context, args) -> Functions.item(args.raw(0))
                        .map(item -> item.stack(context.blockContext().level().registryAccess()))
                        .filter(stack -> !stack.isEmpty())
                        .map(stack -> HostResult.value("$<" + translationKey(stack) + ">"))
                        .orElseGet(HostResult::nil)));
        registry.register(function("block.translated_name", Effect.PURE)
                .description("The name of a block (by id) as $<translation key> markup, translated where the text is shown.")
                .param("block", Type.STR.orNil()).returns(Type.STR.orNil())
                .impl((context, args) -> args.optionalString(0)
                        .flatMap(EffectFunctions::blockId)
                        .map(id -> HostResult.value("$<" + BuiltInRegistries.BLOCK.get(id).getDescriptionId() + ">"))
                        .orElseGet(HostResult::nil)));
        // "ID to block" / "ID to item"
        registry.register(function("block.by_id", Effect.PURE)
                .description("The block with this id (\"stone\" or \"minecraft:stone\"), nil when there is none.")
                .param("id", Type.STR.orNil()).returns(Type.STR.orNil())
                .impl((context, args) -> args.optionalString(0)
                        .flatMap(EffectFunctions::blockId)
                        .map(id -> HostResult.value(id.toString()))
                        .orElseGet(HostResult::nil)));
        registry.register(function("item.by_id", Effect.PURE)
                .description("One of the item with this id (\"diamond\" or \"minecraft:diamond\"), nil when there is none.")
                .param("id", Type.STR.orNil()).returns(Functions.ITEM.orNil())
                .impl((context, args) -> {
                    ResourceLocation id = args.optionalString(0)
                            .map(text -> ResourceLocation.tryParse(text.trim()))
                            .orElse(null);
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
                    args.optionalInteger(1).ifPresent(amount -> variables.put("amount", Long.toString(amount)));
                    args.optionalString(2).ifPresent(item -> variables.put("item", item));
                    return HostResult.value(context.formatText(args.string(0), variables));
                }));
        registry.register(function("command.run", Effect.PRIVILEGED)
                .description("Runs commands, one per line, as the server or as the player.")
                .param("commands", Type.STR).param("as_player", Type.BOOL)
                .impl((context, args) -> {
                    Command.perform(context.blockContext(), args.string(0),
                            args.bool(1) ? Command.RunAs.PLAYER : Command.RunAs.SERVER);
                    return HostResult.nil();
                }));
        registry.register(function("sound.play", Effect.WRITE)
                .description("Plays a sound at the NPC, for the player or for everyone.")
                .param("sound", Type.STR).param("volume", Type.NUM).param("pitch", Type.NUM)
                .param("everyone", Type.BOOL)
                .impl((context, args) -> {
                    Sound.play(context.blockContext(), args.string(0), (float) args.number(1),
                            (float) args.number(2), args.bool(3) ? Sound.Target.EVERYONE : Sound.Target.PLAYER);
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
                    Particle.spawn(context.blockContext(), args.string(0), args.number(1), args.number(2),
                            args.number(3), args.number(4), args.number(5), args.number(6),
                            args.optionalNumber(7).orElse(Double.NaN));
                    return HostResult.nil();
                }));
    }

    // The key of the stack's own name, so potions and the like keep their variant's name.
    private static String translationKey(ItemStack stack) {
        //? if >=1.21.2 {
        /*return stack.getItemName().getContents() instanceof TranslatableContents name
                ? name.getKey() : stack.getItem().getDescriptionId();
        *///?} else {
        return stack.getDescriptionId();
        //?}
    }
}
