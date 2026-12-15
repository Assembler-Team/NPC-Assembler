package net.to0pa.npc_assembler.impl.host;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.macuguita.npcasm.host.HostDescription;
import com.macuguita.npcasm.host.HostRegistry;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.jetbrains.annotations.ApiStatus;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Serializes a {@link HostDescription} to JSON for {@code /npc_assembler host-api} (external / non-Java tooling).
 * Java callers should inspect {@link HostDescription} directly via {@code NpcModules.hostApi()}.
 */
@ApiStatus.Internal
public final class HostApi {
    private record ParamJson(String name, String type, boolean optional) {
        static final Codec<ParamJson> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("name").forGetter(ParamJson::name),
                Codec.STRING.fieldOf("type").forGetter(ParamJson::type),
                Codec.BOOL.fieldOf("optional").forGetter(ParamJson::optional)
        ).apply(instance, ParamJson::new));
    }

    private record SignatureJson(String name, int version, String description, List<ParamJson> params, String returns,
                                 String effect) {
        static final Codec<SignatureJson> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("name").forGetter(SignatureJson::name),
                Codec.INT.fieldOf("version").forGetter(SignatureJson::version),
                Codec.STRING.fieldOf("description").forGetter(SignatureJson::description),
                ParamJson.CODEC.listOf().fieldOf("params").forGetter(SignatureJson::params),
                Codec.STRING.fieldOf("returns").forGetter(SignatureJson::returns),
                Codec.STRING.fieldOf("effect").forGetter(SignatureJson::effect)
        ).apply(instance, SignatureJson::new));
    }

    private record DescriptionJson(List<SignatureJson> functions, Map<String, String> globals, List<String> constantTypes) {
        static final Codec<DescriptionJson> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                SignatureJson.CODEC.listOf().fieldOf("functions").forGetter(DescriptionJson::functions),
                Codec.unboundedMap(Codec.STRING, Codec.STRING).fieldOf("globals").forGetter(DescriptionJson::globals),
                Codec.STRING.listOf().fieldOf("constant_types").forGetter(DescriptionJson::constantTypes)
        ).apply(instance, DescriptionJson::new));
    }

    private HostApi() {}

    public static <C> String json(HostRegistry<C> registry) {
        return json(registry.describe());
    }

    public static String json(HostDescription description) {
        List<SignatureJson> functions = description.functions().stream()
                .map(HostApi::signature)
                .toList();
        Map<String, String> globals = new LinkedHashMap<>();
        description.globals().forEach((name, type) -> globals.put(name, type.name()));
        DescriptionJson wire = new DescriptionJson(functions, globals, description.constantTypes());
        JsonElement json = DescriptionJson.CODEC.encodeStart(JsonOps.INSTANCE, wire).result().orElseThrow();
        return new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(json);
    }

    private static SignatureJson signature(HostDescription.FunctionSignature function) {
        List<ParamJson> params = function.params().stream()
                .map(param -> new ParamJson(param.name(), param.type().name(), param.optional()))
                .toList();
        return new SignatureJson(function.name(), function.version(), function.description(), params,
                function.returns().name(), function.effect().name().toLowerCase(Locale.ROOT));
    }
}
