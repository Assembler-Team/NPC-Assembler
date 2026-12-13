package net.to0pa.npc_assembler.impl.npc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.api.block.NpcProgram;
import net.to0pa.npc_assembler.impl.block.NpcInfo;
import net.to0pa.npc_assembler.impl.compiler.DebugMarks;
import net.to0pa.npc_assembler.impl.compiler.ProgramCompiler;
import net.to0pa.npc_assembler.impl.config.NpcConfig;
import net.to0pa.npc_assembler.impl.host.MinecraftHost;
import net.to0pa.npc_assembler.impl.host.MinecraftHostContext;
import net.to0pa.npc_assembler.impl.network.Packets;
import net.to0pa.npc_assembler.api.bytecode.BytecodeModule;
import net.to0pa.npc_assembler.impl.vm.Limits;
import net.to0pa.npc_assembler.impl.vm.ModuleCodec;
import net.to0pa.npc_assembler.api.bytecode.ModuleException;
import net.to0pa.npc_assembler.impl.vm.asm.Disassembler;
import net.to0pa.npc_assembler.impl.vm.host.Effect;
import net.to0pa.npc_assembler.impl.vm.host.LinkedModule;
import org.jetbrains.annotations.ApiStatus;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/**
 * An NPC as it is saved and sent: its settings, and the module that runs when someone talks to it. The blocks it
 * was built from travel inside the module, in a section only the editor reads.
 */
@ApiStatus.Internal
public final class CompiledNpc {
    private static final int FORMAT = 2;
    private static final String SOURCE_SECTION = "source.blocks";
    // the blocks must stay readable, whatever limits the server is set to by now
    private static final Limits SOURCE_LIMITS = Limits.builder().maxModuleBytes(1 << 26).build();

    private static final Codec<CompiledNpc> CURRENT = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("format").forGetter(npc -> FORMAT),
            NpcInfo.CODEC.fieldOf("info").forGetter(npc -> npc.info),
            Codec.BYTE_BUFFER.fieldOf("module").forGetter(npc -> ByteBuffer.wrap(npc.module))
    ).apply(instance, (format, info, module) -> new CompiledNpc(info, bytes(module))));

    public static final Codec<CompiledNpc> CODEC = LegacyProgramImport.orImport(CURRENT);

    /**
     * Why the code stopped, and the block it stopped at, see {@link DebugMarks}.
     */
    public record Failure(List<Integer> block, String message) {}

    private final NpcInfo info;
    // the code's last failure, kept in memory only: copies share it, another program has its own
    private final AtomicReference<Failure> failure;
    // never changed, so copies share it
    private final byte[] module;

    private CompiledNpc(NpcInfo info, byte[] module) {
        this(info, module, new AtomicReference<>());
    }

    private CompiledNpc(NpcInfo info, byte[] module, AtomicReference<Failure> failure) {
        this.info = info;
        this.module = module;
        this.failure = failure;
    }

    /**
     * @throws RuntimeException when the program cannot be run, for example because it is over a limit
     */
    public static CompiledNpc compile(NpcProgram program) {
        byte[] module = checkSize(ModuleCodec.write(withSource(ProgramCompiler.compile(program), program)));
        CompiledNpc npc = new CompiledNpc(program.info, module);
        npc.link();
        return npc;
    }

    /**
     * A program written as bytecode by something other than the block editor. A block source it carries is left
     * out, since the editor could not tell whether the code still does what the blocks say.
     *
     * @throws RuntimeException when the module cannot be run here
     */
    public static CompiledNpc fromModule(NpcInfo info, BytecodeModule module) {
        List<BytecodeModule.Custom> sections = module.customSections().stream()
                .filter(section -> !section.name().equals(SOURCE_SECTION))
                .toList();
        BytecodeModule code = new BytecodeModule(module.imports(), module.globals(), module.constants(),
                module.functions(), module.entries(), module.variables(), sections);
        CompiledNpc npc = new CompiledNpc(info, checkSize(ModuleCodec.write(code)));
        npc.link();
        return npc;
    }

    private static byte[] checkSize(byte[] module) {
        int max = NpcConfig.get().vmLimits().maxModuleBytes();
        if (module.length > max) {
            throw new IllegalArgumentException("the program takes " + module.length + " bytes, more than " + max);
        }
        return module;
    }

    /**
     * Keeps the blocks of a program that cannot be compiled, so they can be fixed in the editor. It does nothing
     * when run.
     */
    static CompiledNpc withoutCode(NpcProgram program) {
        BytecodeModule empty = ProgramCompiler.compile(new NpcProgram());
        return new CompiledNpc(program.info, ModuleCodec.write(withSource(empty, program)));
    }

    // the settings are not part of the blocks: they can change without compiling again
    private static BytecodeModule withSource(BytecodeModule module, NpcProgram program) {
        CompoundTag source = program.save();
        source.remove("info");
        List<BytecodeModule.Custom> sections = new ArrayList<>(module.customSections());
        sections.add(new BytecodeModule.Custom(SOURCE_SECTION, Packets.compress(source)));
        return new BytecodeModule(module.imports(), module.globals(), module.constants(), module.functions(),
                module.entries(), module.variables(), sections);
    }

    public NpcInfo info() {
        return info;
    }

    /**
     * The settings and blocks, as the editor works on them. A new object every time: changing it changes nothing here.
     */
    public NpcProgram program() {
        NpcProgram program = section(SOURCE_SECTION).map(NpcProgram::load).orElseGet(NpcProgram::new);
        program.info = copyOf(info);
        return program;
    }

    /**
     * Whether it was written with blocks, so the editor can show it.
     */
    public boolean hasBlocks() {
        return ModuleCodec.read(module, SOURCE_LIMITS).customSections().stream()
                .anyMatch(section -> section.name().equals(SOURCE_SECTION));
    }

    public BytecodeModule module() {
        return ModuleCodec.read(module, SOURCE_LIMITS);
    }

    private Optional<CompoundTag> section(String name) {
        for (BytecodeModule.Custom section : ModuleCodec.read(module, SOURCE_LIMITS).customSections()) {
            if (section.name().equals(name)) {
                try {
                    return Optional.of(Packets.decompress(section.data()));
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
        }
        return Optional.empty();
    }

    /**
     * The module, ready to run.
     *
     * @throws RuntimeException when this server cannot run it
     */
    public LinkedModule<MinecraftHostContext> link() {
        Limits limits = NpcConfig.get().vmLimits();
        LinkedModule<MinecraftHostContext> linked = LinkedModule.link(ModuleCodec.read(module, limits),
                MinecraftHost.registry(), Effect.PRIVILEGED, limits);
        if (linked.entry(BytecodeModule.INTERACT).isEmpty()) {
            throw new ModuleException("the program has no " + BytecodeModule.INTERACT + " entry point");
        }
        return linked;
    }

    /**
     * Whether it can do what takes more than editing NPCs, like running commands. True too when that cannot be told
     * because this server cannot run it.
     */
    public boolean isPrivileged() {
        try {
            return link().effect() == Effect.PRIVILEGED;
        } catch (RuntimeException e) {
            return true;
        }
    }

    /**
     * The code as text, without the sections only the editor and error reports read.
     */
    public String disassemble() {
        BytecodeModule code = ModuleCodec.read(module, SOURCE_LIMITS);
        return Disassembler.disassemble(new BytecodeModule(code.imports(), code.globals(), code.constants(),
                code.functions(), code.entries(), code.variables(), List.of()), NpcConfig.get().vmLimits());
    }

    /**
     * The place in the script of the block the code at {@code pc} came from, see {@link DebugMarks}.
     */
    public Optional<List<Integer>> blockAt(int pc) {
        // another frontend's debug section is its own business
        return hasBlocks() ? section(DebugMarks.SECTION).flatMap(marks -> DebugMarks.blockAt(marks, pc)) : Optional.empty();
    }

    public Optional<Failure> lastFailure() {
        return Optional.ofNullable(failure.get());
    }

    public void recordFailure(Failure found) {
        failure.set(found);
    }

    /**
     * The same program under other settings.
     */
    public CompiledNpc withInfo(NpcInfo other) {
        return new CompiledNpc(other, module, failure);
    }

    public CompiledNpc copy() {
        return withInfo(copyOf(info));
    }

    public CompoundTag save() {
        return (CompoundTag) CODEC.encodeStart(NbtOps.INSTANCE, this).resultOrPartial(NpcAssembler.LOGGER::warn).orElseThrow();
    }

    public static CompiledNpc load(CompoundTag tag) {
        return CODEC.parse(NbtOps.INSTANCE, tag).resultOrPartial(NpcAssembler.LOGGER::warn).orElseThrow();
    }

    private static NpcInfo copyOf(NpcInfo info) {
        return NpcInfo.CODEC.encodeStart(NbtOps.INSTANCE, info)
                .flatMap(tag -> NpcInfo.CODEC.parse(NbtOps.INSTANCE, tag))
                .resultOrPartial(NpcAssembler.LOGGER::warn).orElseThrow();
    }

    private static byte[] bytes(ByteBuffer buffer) {
        byte[] bytes = new byte[buffer.remaining()];
        buffer.duplicate().get(bytes);
        return bytes;
    }
}
