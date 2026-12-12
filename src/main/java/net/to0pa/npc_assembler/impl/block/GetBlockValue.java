package net.to0pa.npc_assembler.impl.block;

import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.to0pa.npc_assembler.api.BlockContext;
import net.to0pa.npc_assembler.api.BlockKind;
import net.to0pa.npc_assembler.api.ExternalSetting;
import net.to0pa.npc_assembler.api.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.List;

// Block value block "Get block at": the block at x y z (relative to the NPC's home when the program uses relative
// positions, like the World blocks). Its x, y and z share one coin: turned external, the block shows three Number
// holes inside it (block at [x] [y] [z]); otherwise it shows the position as text. Air counts as a block
// (minecraft:air). Outside a running program, or in a chunk that isn't loaded, it has no value.
@ApiStatus.Internal
public final class GetBlockValue extends InlineValue<ItemSpec> {
    public static final ExternalSetting<Double> X_SETTING =
            ExternalSetting.coordinate("x", "npc_assembler.editor.line.walk_position", "position", Direction.Axis.X);
    public static final ExternalSetting<Double> Y_SETTING =
            ExternalSetting.coordinate("y", "npc_assembler.editor.line.walk_position", "position", Direction.Axis.Y);
    public static final ExternalSetting<Double> Z_SETTING =
            ExternalSetting.coordinate("z", "npc_assembler.editor.line.walk_position", "position", Direction.Axis.Z);
    private static final List<ExternalSetting<?>> SETTINGS = List.of(X_SETTING, Y_SETTING, Z_SETTING);

    public int x;
    public int y;
    public int z;

    public GetBlockValue(String id, int x, int y, int z) {
        super(id);
        this.x = x;
        this.y = y;
        this.z = z;
    }

    @Override
    public List<ExternalSetting<?>> externalSettings() {
        return SETTINGS;
    }

    // only the coordinates turned external have holes (all three or none: they share a coin)
    @Override
    public List<ExternalSetting<?>> holes() {
        return isExternal(X_SETTING.key()) || isExternal(Y_SETTING.key()) || isExternal(Z_SETTING.key())
                ? SETTINGS.stream().filter(setting -> isExternal(setting.key())).toList() : List.of();
    }

    @Override
    public String prefixKey() {
        return "npc_assembler.editor.get_block_value";
    }

    @Override
    public ValueType<ItemSpec> valueType() {
        return BlockValue.TYPE;
    }

    @Override
    public @Nullable Object ownValue(ExternalSetting<?> setting) {
        if (setting == X_SETTING) {
            return (double) x;
        } else if (setting == Y_SETTING) {
            return (double) y;
        } else if (setting == Z_SETTING) {
            return (double) z;
        }
        return null;
    }

    @Override
    public void setOwnValue(ExternalSetting<?> setting, Object value) {
        if (value instanceof Double number) {
            if (setting == X_SETTING) {
                x = WorldBlock.toCoordinate(number);
            } else if (setting == Y_SETTING) {
                y = WorldBlock.toCoordinate(number);
            } else if (setting == Z_SETTING) {
                z = WorldBlock.toCoordinate(number);
            }
        }
    }

    @Override
    public @Nullable ItemSpec value(@Nullable BlockContext context) {
        if (context == null) {
            return null; // no world to look at outside a running program
        }
        int bx = WorldBlock.toCoordinate(valueOf(X_SETTING, (double) x, context));
        int by = WorldBlock.toCoordinate(valueOf(Y_SETTING, (double) y, context));
        int bz = WorldBlock.toCoordinate(valueOf(Z_SETTING, (double) z, context));
        BlockPos pos = context.program().info.resolve(bx, by, bz, context.source().blockPosition());
        ServerLevel level = context.level();
        if (!level.isLoaded(pos)) {
            return null; // don't load chunks just to look
        }
        String id = BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).toString();
        return new ItemSpec(id, 1, null);
    }

    @Override
    public BlockKind kind() {
        return BlockKinds.GET_BLOCK_VALUE;
    }

    @Override
    protected void write(ValueOutput output) {
        output.store("pos", BlockPos.CODEC, new BlockPos(x, y, z));
    }

    static GetBlockValue read(String id, ValueInput input) {
        BlockPos pos = input.read("pos", BlockPos.CODEC).orElse(BlockPos.ZERO);
        return new GetBlockValue(id, pos.getX(), pos.getY(), pos.getZ());
    }

    @Override
    public GetBlockValue copy() {
        return copyExternals(new GetBlockValue(id, x, y, z));
    }

    public static GetBlockValue createDefault() {
        return new GetBlockValue(null, 0, 0, 0);
    }
}
