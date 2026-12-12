package net.to0pa.npc_assembler.impl.host;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.to0pa.npc_assembler.impl.vm.host.HostFunction;
import net.to0pa.npc_assembler.impl.vm.host.HostRegistry;
import org.jetbrains.annotations.ApiStatus;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Describes everything a program can use, as JSON: what another language compiling to modules reads.
 */
@ApiStatus.Internal
public final class HostApi {
    private record Param(String name, String type, boolean optional) {
        static final Codec<Param> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("name").forGetter(Param::name),
                Codec.STRING.fieldOf("type").forGetter(Param::type),
                Codec.BOOL.fieldOf("optional").forGetter(Param::optional)
        ).apply(instance, Param::new));
    }

    private record Signature(String name, int version, String description, List<Param> params, String returns,
                             String effect) {
        static final Codec<Signature> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("name").forGetter(Signature::name),
                Codec.INT.fieldOf("version").forGetter(Signature::version),
                Codec.STRING.fieldOf("description").forGetter(Signature::description),
                Param.CODEC.listOf().fieldOf("params").forGetter(Signature::params),
                Codec.STRING.fieldOf("returns").forGetter(Signature::returns),
                Codec.STRING.fieldOf("effect").forGetter(Signature::effect)
        ).apply(instance, Signature::new));
    }

    private record Description(List<Signature> functions, Map<String, String> globals, List<String> constantTypes) {
        static final Codec<Description> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Signature.CODEC.listOf().fieldOf("functions").forGetter(Description::functions),
                Codec.unboundedMap(Codec.STRING, Codec.STRING).fieldOf("globals").forGetter(Description::globals),
                Codec.STRING.listOf().fieldOf("constant_types").forGetter(Description::constantTypes)
        ).apply(instance, Description::new));
    }

    private HostApi() {}

    public static <C> String json(HostRegistry<C> registry) {
        List<Signature> functions = registry.functions().stream()
                .map(HostApi::signature)
                .sorted(Comparator.comparing(Signature::name))
                .toList();
        Description description = new Description(functions, registry.globalTypes(), registry.constantTypes());
        JsonElement json = Description.CODEC.encodeStart(JsonOps.INSTANCE, description).result().orElseThrow();
        return new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(json);
    }

    private static <C> Signature signature(HostFunction<C> function) {
        List<Param> params = function.params().stream()
                .map(param -> new Param(param.name(), param.type().name(), param.optional()))
                .toList();
        return new Signature(function.name(), function.version(), function.description(), params, function.returns().name(),
                function.effect().name().toLowerCase(Locale.ROOT));
    }
}
