package net.to0pa.npc_assembler.impl.block;

import net.to0pa.npc_assembler.api.block.BlockKind;
import net.to0pa.npc_assembler.api.block.ValueBlock;
import net.to0pa.npc_assembler.api.value.ValueType;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import org.jetbrains.annotations.ApiStatus;

// Text value blocks "NPC UUID" and "Player UUID": the UUID of the NPC running the program or of the player talking
// to it, as text (e.g. for the UUID hole of a block whose entity is "Custom UUID"). No NPC (a program tested without
// one): no value, so the setting uses its menu value.
@ApiStatus.Internal
public final class EntityUuidValue extends ValueBlock<String> {
    // the player's, else the NPC's
    public final boolean player;

    private EntityUuidValue(String id, boolean player) {
        super(id);
        this.player = player;
    }

    public static EntityUuidValue npc(String id) {
        return new EntityUuidValue(id, false);
    }

    public static EntityUuidValue player(String id) {
        return new EntityUuidValue(id, true);
    }

    static EntityUuidValue readNpc(String id, ValueInput input) {
        return npc(id);
    }

    static EntityUuidValue readPlayer(String id, ValueInput input) {
        return player(id);
    }

    public static EntityUuidValue createNpc() {
        return npc(null);
    }

    public static EntityUuidValue createPlayer() {
        return player(null);
    }

    @Override
    public ValueType<String> valueType() {
        return ValueType.TEXT;
    }

    @Override
    public BlockKind kind() {
        return player ? BlockKinds.PLAYER_UUID_VALUE : BlockKinds.NPC_UUID_VALUE;
    }

    @Override
    protected void write(ValueOutput output) {}

    @Override
    public EntityUuidValue copy() {
        return new EntityUuidValue(id, player);
    }
}
