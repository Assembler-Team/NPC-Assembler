package net.to0pa.npc_assembler.impl.block;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.Entity;
import net.to0pa.npc_assembler.api.BlockContext;
import net.to0pa.npc_assembler.api.BlockKind;
import net.to0pa.npc_assembler.api.ExternalSetting;
import net.to0pa.npc_assembler.api.NpcProgram;
import net.to0pa.npc_assembler.api.Program;
import net.to0pa.npc_assembler.api.ValueBlock;
import net.to0pa.npc_assembler.api.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;

// Number value block "Entity position": one coordinate of the block the NPC (default) or the player stands on.
// AUTO (the default) gives the coordinate of the hole it is in: X in an x hole, Y in a y hole... (holes made with
// ExternalSetting.coordinate), also through other value blocks (in a Calculation in Walk's x hole it gives X).
// In a hole that ends up in no position, AUTO has no coordinate, so the editor offers only X, Y and Z there
// (and turns AUTO into X when it lands in such a hole).
// In a position hole of a program that uses relative positions, the coordinate is given relative to the NPC's home
// (like the positions typed in the menu), so the block lands on the entity. Everywhere else it is the world coordinate.
@ApiStatus.Internal
public final class EntityPositionValue extends ValueBlock<Double> {
    public enum Coordinate implements StringRepresentable {
        AUTO(null), X(Direction.Axis.X), Y(Direction.Axis.Y), Z(Direction.Axis.Z);

        public static final Codec<Coordinate> CODEC = StringRepresentable.fromEnum(Coordinate::values);

        public final Direction.@Nullable Axis axis;

        Coordinate(Direction.@Nullable Axis axis) {
            this.axis = axis;
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }

        public String translationKey() {
            return "npc_assembler.editor.entity_position_coordinate." + getSerializedName();
        }
    }

    public DataCondition.Target target;
    public Coordinate coordinate;

    public EntityPositionValue(String id, DataCondition.Target target, Coordinate coordinate) {
        super(id);
        this.target = target;
        this.coordinate = coordinate;
    }

    public static EntityPositionValue createDefault() {
        return new EntityPositionValue(null, DataCondition.Target.NPC, Coordinate.AUTO);
    }

    // Where a value block sits: the hole it is in, or, for a hole of a value block, the first position hole found by
    // going up through the value blocks holding it.
    public record Hole(Program owner, ExternalSetting<?> setting) {
        public Direction.@Nullable Axis axis() {
            return setting.axis();
        }

        // whether it ends on a non-position hole of a block (not loose in a value block lying on the canvas)
        public boolean notPosition() {
            return setting.axis() == null && !(owner instanceof ValueBlock<?>);
        }
    }

    // The hole a value block is in, followed up as described on Hole; null when it lies loose on the canvas.
    public static @Nullable Hole holeOf(@Nullable NpcProgram program, ValueBlock<?> block) {
        if (program == null) {
            return null;
        }
        Map<Program, Hole> parents = new IdentityHashMap<>();
        program.forEachBlock(top -> collectHoles(top, parents));
        Hole hole = parents.get(block);
        while (hole != null && hole.axis() == null && hole.owner() instanceof ValueBlock<?> owner && parents.containsKey(owner)) {
            hole = parents.get(owner);
        }
        return hole;
    }

    private static void collectHoles(Program block, Map<Program, Hole> parents) {
        for (ExternalSetting<?> setting : block.externalSettings()) {
            ValueBlock<?> value = block.input(setting.key());
            if (value != null && !parents.containsKey(value)) {
                parents.put(value, new Hole(block, setting));
                collectHoles(value, parents);
            }
        }
    }

    @Override
    public ValueType<Double> valueType() {
        return ValueType.NUMBER;
    }

    // The coordinate given in a hole of `setting` (null: none, AUTO outside a position hole).
    public Direction.@Nullable Axis axisIn(@Nullable ExternalSetting<?> setting) {
        if (coordinate != Coordinate.AUTO) {
            return coordinate.axis;
        }
        return setting == null ? null : setting.axis();
    }

    @Override
    public @Nullable Double value(@Nullable BlockContext context) {
        return value(context, null);
    }

    @Override
    public @Nullable Double value(@Nullable BlockContext context, @Nullable ExternalSetting<?> setting) {
        Direction.Axis axis = axisIn(setting);
        if (context == null || axis == null) {
            return null; // nothing to read outside a running program
        }
        Entity entity = target == DataCondition.Target.PLAYER ? context.player() : context.npc();
        if (entity == null) {
            return null;
        }
        BlockPos pos = entity.blockPosition();
        int value = pos.get(axis);
        NpcInfo info = context.program().info;
        if (setting != null && setting.axis() == axis && info.relative) {
            // a position hole of a relative program: the offset from the anchor NpcInfo.resolve adds it to
            BlockPos anchor = info.hasHome ? new BlockPos(info.homeX, info.homeY, info.homeZ) : context.source().blockPosition();
            value -= anchor.get(axis);
        }
        return (double) value;
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.ENTITY_POSITION_VALUE;
    }

    @Override
    protected void write(ValueOutput output) {
        if (target != DataCondition.Target.NPC) {
            output.store("target", DataCondition.Target.CODEC, target);
        }
        if (coordinate != Coordinate.AUTO) {
            output.store("coordinate", Coordinate.CODEC, coordinate);
        }
    }

    static EntityPositionValue read(String id, ValueInput input) {
        return new EntityPositionValue(id,
                input.read("target", DataCondition.Target.CODEC).orElse(DataCondition.Target.NPC),
                input.read("coordinate", Coordinate.CODEC).orElse(Coordinate.AUTO));
    }

    @Override
    public EntityPositionValue copy() {
        return new EntityPositionValue(id, target, coordinate);
    }
}
