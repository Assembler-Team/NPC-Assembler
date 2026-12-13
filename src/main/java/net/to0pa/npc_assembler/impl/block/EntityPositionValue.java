package net.to0pa.npc_assembler.impl.block;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.Entity;
import net.to0pa.npc_assembler.api.runtime.BlockContext;
import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ExternalSetting;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.api.block.Program;
import net.to0pa.npc_assembler.api.block.ValueBlock;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import net.minecraft.network.chat.Component;
import java.util.List;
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
public final class EntityPositionValue extends InlineValue<Double> implements TargetHolder {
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
    // the entity's UUID when target is UUID
    public String uuid = "";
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

    /**
     * The block an entity is at, along an axis.
     */
    public static int coordinate(Entity entity, Direction.Axis axis) {
        return entity.blockPosition().get(axis);
    }

    /**
     * The same as a position of the program: with relative positions, the offset from the anchor they are added to.
     */
    public static int offset(BlockContext context, Entity entity, Direction.Axis axis) {
        NpcInfo info = context.program().info;
        if (!info.relative) {
            return coordinate(entity, axis);
        }
        BlockPos anchor = info.hasHome ? new BlockPos(info.homeX, info.homeY, info.homeZ) : context.source().blockPosition();
        return coordinate(entity, axis) - anchor.get(axis);
    }

    @Override
    public List<ExternalSetting<?>> externalSettings() {
        return DataCondition.TARGET_SETTINGS;
    }

    // the Entity hole, while the Entity choice is external (otherwise it is drawn as a plain value block)
    @Override
    public List<ExternalSetting<?>> holes() {
        return DataCondition.targetHoles(this);
    }

    @Override
    public DataCondition.Target target() {
        return target;
    }

    @Override
    public void setTarget(DataCondition.Target target) {
        this.target = target;
    }

    @Override
    public String uuid() {
        return uuid;
    }

    @Override
    public void setUuid(String uuid) {
        this.uuid = DataCondition.clampUuid(uuid);
    }

    @Override
    public @Nullable Object ownValue(ExternalSetting<?> setting) {
        return TargetHolder.ownValue(this, setting);
    }

    @Override
    public void setOwnValue(ExternalSetting<?> setting, Object value) {
        TargetHolder.setOwnValue(this, setting, value);
    }

    @Override
    public Component prefix() {
        return DataCondition.targetPrefix(Component.translatable(
                "npc_assembler.editor.entity_position_of." + coordinate.getSerializedName()));
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.ENTITY_POSITION_VALUE;
    }

    @Override
    protected void write(ValueOutput output) {
        DataCondition.writeTarget(output, target, DataCondition.Target.NPC, uuid);
        if (coordinate != Coordinate.AUTO) {
            output.store("coordinate", Coordinate.CODEC, coordinate);
        }
    }

    static EntityPositionValue read(String id, ValueInput input) {
        EntityPositionValue block = new EntityPositionValue(id,
                DataCondition.readTarget(input, DataCondition.Target.NPC),
                input.read("coordinate", Coordinate.CODEC).orElse(Coordinate.AUTO));
        block.uuid = DataCondition.readUuid(input);
        return block;
    }

    @Override
    public EntityPositionValue copy() {
        EntityPositionValue copy = copyExternals(new EntityPositionValue(id, target, coordinate));
        copy.uuid = uuid;
        return copy;
    }
}
