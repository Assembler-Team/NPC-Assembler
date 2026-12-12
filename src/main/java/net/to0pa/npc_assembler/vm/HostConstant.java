package net.to0pa.npc_assembler.vm;

/**
 * A constant only the host understands: it is decoded into a {@link HostObject} once, when the module is loaded.
 */
public record HostConstant(String type, String payload) {}
