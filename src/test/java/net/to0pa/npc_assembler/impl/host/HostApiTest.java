package net.to0pa.npc_assembler.impl.host;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.macuguita.npcasm.host.Effect;
import com.macuguita.npcasm.host.HostDescription;
import com.macuguita.npcasm.host.Type;
import net.to0pa.npc_assembler.api.bytecode.NpcModules;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HostApiTest {
    @Test
    void describesFunctionsGlobalsAndConstantTypesWithStaticTypes() {
        HostDescription api = NpcModules.hostApi();

        HostDescription.FunctionSignature command = api.function("npc_assembler:command.run", 1).orElseThrow();
        assertEquals(Effect.PRIVILEGED, command.effect());
        assertEquals(Type.STR, command.params().get(0).type());
        assertEquals(Type.BOOL, command.params().get(1).type());
        assertEquals(Type.NIL, command.returns());

        for (HostDescription.FunctionSignature function : api.functions()) {
            // the test addon functions of other tests share the registry
            if (!function.name().startsWith("npc_assembler:test_")) {
                assertFalse(function.description().isEmpty(), function.name());
            }
        }
        assertEquals(Type.obj(BuiltinHost.ENTITY), api.global(BuiltinHost.PLAYER).orElseThrow());
        assertEquals(Type.obj(BuiltinHost.ENTITY).orNil(), api.global(BuiltinHost.SELF).orElseThrow());
        assertTrue(api.constantTypes().contains(ItemHandle.KIND));
    }

    @Test
    void serializesHostDescriptionToJsonForExternalTooling() {
        JsonObject api = JsonParser.parseString(HostApi.json(MinecraftHost.registry())).getAsJsonObject();

        Map<String, String> effects = new HashMap<>();
        for (JsonElement function : api.getAsJsonArray("functions")) {
            JsonObject signature = function.getAsJsonObject();
            effects.put(signature.get("name").getAsString(), signature.get("effect").getAsString());
        }
        assertEquals("privileged", effects.get("npc_assembler:command.run"));
        assertEquals(BuiltinHost.ENTITY, api.getAsJsonObject("globals").get(BuiltinHost.PLAYER).getAsString());
        assertEquals(BuiltinHost.ENTITY + "?", api.getAsJsonObject("globals").get(BuiltinHost.SELF).getAsString());
        assertTrue(api.getAsJsonArray("constant_types").toString().contains(ItemHandle.KIND));
    }
}
