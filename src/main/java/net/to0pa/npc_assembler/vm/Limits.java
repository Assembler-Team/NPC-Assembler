package net.to0pa.npc_assembler.vm;

/**
 * What a program may use.
 *
 * @param fuel         instructions per run, refilled on every resume
 * @param maxDepth     nested calls
 * @param maxListSize  see {@link ValueList#weight()}
 * @param maxCodeSize  instructions per function
 * @param maxModuleBytes size of a saved module
 */
public record Limits(int fuel, int maxDepth, int maxRegisters, int maxStringLength, int maxListSize,
                     int maxCodeSize, int maxConstants, int maxFunctions, int maxVariables, int maxModuleBytes) {
    public static final Limits DEFAULT = new Limits(50_000, 64, 250, 4096, 1024, 16_384, 4096, 256, 256, 1 << 20);
}
