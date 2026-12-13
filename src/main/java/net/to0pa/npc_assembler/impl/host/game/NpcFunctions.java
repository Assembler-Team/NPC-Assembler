package net.to0pa.npc_assembler.impl.host.game;

import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.to0pa.npc_assembler.impl.block.EditEquipment;
import net.to0pa.npc_assembler.impl.block.EntityPositionValue;
import net.to0pa.npc_assembler.impl.block.Equipment;
import net.to0pa.npc_assembler.impl.block.Walk;
import net.to0pa.npc_assembler.impl.host.EntityObject;
import net.to0pa.npc_assembler.impl.host.MinecraftHostContext;
import net.to0pa.npc_assembler.impl.host.Suspension;
import net.to0pa.npc_assembler.impl.vm.VmFault;
import net.to0pa.npc_assembler.impl.vm.host.Effect;
import net.to0pa.npc_assembler.impl.vm.host.HostFunction;
import net.to0pa.npc_assembler.impl.vm.host.HostRegistry;
import net.to0pa.npc_assembler.impl.vm.host.HostResult;
import net.to0pa.npc_assembler.impl.vm.host.Type;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.function.BooleanSupplier;

import static net.to0pa.npc_assembler.impl.host.game.Functions.ENTITY;
import static net.to0pa.npc_assembler.impl.host.game.Functions.ITEM;
import static net.to0pa.npc_assembler.impl.host.game.Functions.function;
import java.util.Optional;
import java.util.UUID;

@ApiStatus.Internal
public final class NpcFunctions {
    private NpcFunctions() {}

    public static void register(HostRegistry<MinecraftHostContext> registry) {
        // x, y and z are relative to the NPC's home when the program uses relative positions
        registry.register(function("npc.walk", Effect.WRITE)
                .description("Walks the NPC to a position, relative to its home when the program uses relative positions.")
                .param("x", Type.NUM).param("y", Type.NUM).param("z", Type.NUM)
                .param("follow_player", Type.BOOL).param("speed", Type.NUM).param("teleport", Type.BOOL)
                .param("wait", Type.BOOL).param("return_after", Type.BOOL)
                .impl((context, args) -> {
                    boolean follow = (Boolean) args[3];
                    Optional<BooleanSupplier> arrived = Walk.walk(context.blockContext(), new Walk.Order(
                            (Double) args[0], (Double) args[1], (Double) args[2], (Double) args[4], follow,
                            (Boolean) args[5], (Boolean) args[6], (Boolean) args[7]));
                    if (arrived.isEmpty()) {
                        return HostResult.nil();
                    }
                    // following: the player has to move, so the dialog pauses. Otherwise only the box is hidden,
                    // like a cinematic: the player stays frozen and looking at the NPC (when those are on)
                    context.hideDialog(!follow);
                    return HostResult.suspend(new Suspension.Until(arrived.get()));
                }));
        registry.register(function("entity.coordinate", Effect.READ)
                .description("One coordinate of an entity, on the x, y or z axis. from_anchor counts from the NPC's home.")
                .param("entity", ENTITY).param("axis", Type.STR).param("from_anchor", Type.BOOL)
                .returns(Type.NUM.orNil())
                .impl((context, args) -> {
                    Optional<Entity> entity = Functions.entity(args[0]);
                    Direction.Axis axis = Direction.Axis.byName((String) args[1]);
                    if (axis == null) {
                        throw new VmFault("unknown axis " + args[1]);
                    }
                    if (entity.isEmpty()) {
                        return HostResult.nil();
                    }
                    int coordinate = (Boolean) args[2]
                            ? EntityPositionValue.offset(context.blockContext(), entity.get(), axis)
                            : EntityPositionValue.coordinate(entity.get(), axis);
                    return HostResult.value((double) coordinate);
                }));
        registry.register(function("entity.by_uuid", Effect.READ)
                .description("The loaded entity with this UUID (or the online player with this name), else nil.")
                .param("uuid", Type.STR.orNil())
                .returns(ENTITY)
                .impl((context, args) -> {
                    Optional<Entity> found = byUuid(context.blockContext().server(), (String) args[0]);
                    return found.isEmpty() ? HostResult.nil() : HostResult.value(new EntityObject(found.get()));
                }));
        registry.register(function("entity.uuid", Effect.READ)
                .description("The UUID of an entity, as text.")
                .param("entity", ENTITY)
                .returns(Type.STR.orNil())
                .impl((context, args) -> {
                    Optional<Entity> entity = Functions.entity(args[0]);
                    return entity.isEmpty() ? HostResult.nil() : HostResult.value(entity.get().getStringUUID());
                }));
        registry.register(equip());
    }

    // the entity with this UUID in any loaded world, or the online player with this name
    private static Optional<Entity> byUuid(MinecraftServer server, @Nullable String text) {
        if (text == null || text.isBlank()) {
            return Optional.empty();
        }
        String trimmed = text.trim();
        UUID uuid;
        try {
            uuid = UUID.fromString(trimmed);
        } catch (IllegalArgumentException e) {
            return Optional.ofNullable(server.getPlayerList().getPlayerByName(trimmed));
        }
        for (ServerLevel level : server.getAllLevels()) {
            Entity entity = level.getEntity(uuid);
            if (entity != null) {
                return Optional.of(entity);
            }
        }
        return Optional.empty();
    }

    // everything the NPC wears, in the order of Equipment.SLOTS; nil empties a slot
    private static HostFunction<MinecraftHostContext> equip() {
        HostFunction.Builder<MinecraftHostContext> equip = function("npc.equip", Effect.WRITE)
                .description("Sets what the NPC wears and holds; nil empties a slot.");
        for (EquipmentSlot slot : Equipment.SLOTS) {
            equip.param(slot.getName(), ITEM.orNil());
        }
        return equip.param("restore_at_end", Type.BOOL).impl((context, args) -> {
            if (context.blockContext().npc() instanceof LivingEntity npc) {
                Equipment worn = new Equipment();
                for (int i = 0; i < Equipment.SLOTS.size(); i++) {
                    EquipmentSlot slot = Equipment.SLOTS.get(i);
                    Functions.item(args[i]).ifPresent(item -> worn.set(slot, item));
                }
                if ((Boolean) args[Equipment.SLOTS.size()]) {
                    EditEquipment.equipUntilEnd(context.blockContext(), npc, worn);
                } else {
                    EditEquipment.equip(context.blockContext(), npc, worn);
                }
            }
            return HostResult.nil();
        });
    }
}
