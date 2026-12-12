package net.to0pa.npc_assembler.impl.host;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HostApiTest {
    @Test
    void listsFunctionsGlobalsAndConstantTypes() {
        JsonObject api = JsonParser.parseString(HostApi.json(MinecraftHost.registry())).getAsJsonObject();

        Map<String, String> effects = new HashMap<>();
        for (JsonElement function : api.getAsJsonArray("functions")) {
            JsonObject signature = function.getAsJsonObject();
            effects.put(signature.get("name").getAsString(), signature.get("effect").getAsString());
        }
        assertEquals("privileged", effects.get("npc_assembler:command.run"));
        for (JsonElement function : api.getAsJsonArray("functions")) {
            JsonObject signature = function.getAsJsonObject();
            String name = signature.get("name").getAsString();
            // the test addon functions of other tests share the registry
            if (!name.startsWith("npc_assembler:test_")) {
                assertFalse(signature.get("description").getAsString().isEmpty(), name);
            }
        }
        assertTrue(api.getAsJsonObject("globals").has("npc:player"));
        assertTrue(api.getAsJsonArray("constant_types").toString().contains("npc:item"));
    }
}
