package net.to0pa.npc_assembler.impl.item;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.Optional;

// What the wand does, picked with the modes key + wheel. Each mode has its own item model (npc_wand.json overrides).
@ApiStatus.Internal
public enum WandMode implements StringRepresentable {
    EDIT("edit", null),
    SUMMON("summon", null),
    MOVE("move", new MoveNpcTool()),
    COPY("copy", new CopyNpcTool()),
    COPY_PROGRAM("copy_program", null),
    REMOVE("remove", null),
    // opens the Narrators screen wherever it is used
    NARRATORS("narrators", null);

    public static final StreamCodec<ByteBuf, WandMode> STREAM_CODEC = ByteBufCodecs.idMapper(WandMode::byIndex, WandMode::ordinal);

    private final String name;
    private final @Nullable NpcTool tool;

    WandMode(String name, @Nullable NpcTool tool) {
        this.name = name;
        this.tool = tool;
    }

    @Override
    public String getSerializedName() {
        return name;
    }

    public @Nullable NpcTool tool() {
        return tool;
    }

    public int modelData() {
        return ordinal();
    }

    public String translationKey() {
        return "item.npc_assembler.npc_wand.mode." + name;
    }

    public WandMode cycle(int steps) {
        WandMode[] modes = values();
        return modes[Math.floorMod(ordinal() + steps, modes.length)];
    }

    public static Optional<WandMode> byName(String name) {
        return Arrays.stream(values()).filter(mode -> mode.name.equals(name)).findFirst();
    }

    public static WandMode byIndex(int index) {
        WandMode[] modes = values();
        return index >= 0 && index < modes.length ? modes[index] : EDIT;
    }
}
