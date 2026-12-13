package net.to0pa.npc_assembler.impl.item;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;
import org.jetbrains.annotations.ApiStatus;

import java.util.Arrays;
import java.util.Optional;

// What the wand does, picked with the modes key + wheel. Each mode has its own item model (npc_wand.json overrides).
@ApiStatus.Internal
public enum WandMode implements StringRepresentable {
    EDIT("edit", Optional.empty()),
    SUMMON("summon", Optional.empty()),
    MOVE("move", Optional.of(new MoveNpcTool())),
    COPY("copy", Optional.of(new CopyNpcTool())),
    COPY_PROGRAM("copy_program", Optional.empty()),
    REMOVE("remove", Optional.empty()),
    // opens the Narrators screen wherever it is used
    NARRATORS("narrators", Optional.empty());

    public static final StreamCodec<ByteBuf, WandMode> STREAM_CODEC = ByteBufCodecs.idMapper(WandMode::byIndex, WandMode::ordinal);

    private final String name;
    private final Optional<NpcTool> tool;

    WandMode(String name, Optional<NpcTool> tool) {
        this.name = name;
        this.tool = tool;
    }

    @Override
    public String getSerializedName() {
        return name;
    }

    public Optional<NpcTool> tool() {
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
