# NPC Assembler contributing guidelines

Refer to this when contributing; it can change at any time. These aren't hard rules. They describe how a maintainer thinks about a contribution during design, implementation and review.

Old code doesn't always follow these guidelines. Follow them when you touch old code, but don't reformat legacy code just to match.

> **Status: alpha (0.0.1).** Nothing is stable yet: NBT/save formats, packet wire formats, `theme.json`, sound-pack files and data-pack templates may all break between releases. Don't write migration code for old formats. Just keep things working on the current version.

## Scope

NPC Assembler builds talking NPCs with a block-programming editor, for Fabric, Forge and NeoForge across Minecraft 1.20.1, 1.21.1 and 26.1.2. To keep the mod maintainable and discoverable, it only takes features that fit that purpose. Whether an addition fits is a balance between its
- usefulness,
- complexity,
- inherent necessity for compatibility,
- performance impact,
- continued support by the authors or other interested parties.

Open an issue to discuss whether a feature is in scope before designing or implementing it. Some design choices warrant discussion too, to avoid wasted work.

## Structure of the guidelines

The rest of this document is split into the following categories:

- [**Building and project layout**](#building-and-project-layout): how to build and run the mod, and how the repository is organized.
- [**Multiloader architecture**](#multiloader-architecture): how code is shared across loaders and versions, and the rules that come with it.
- [**General design considerations**](#general-design-considerations): broad guidelines to keep in mind when designing features.
- [**API conventions**](#api-conventions): guidelines for the addon-facing API in `api/`.
- [**Coding rules**](#coding-rules): house rules for all Java code.
- [**Implementation guidelines**](#implementation-guidelines): guidelines for implementation code.
- [**Mixins**](#mixins): when and how to use mixins.
- [**Documentation**](#documentation): guidelines for javadoc.
- [**Code formatting**](#code-formatting): specific Java code formatting standards.
- [**Testing**](#testing): how to verify your changes.
- [**Adding a new Minecraft version or loader**](#adding-a-new-minecraft-version-or-loader): maintainer steps for expanding the version matrix.
- [**Checklist before submitting a pull request**](#checklist-before-submitting-a-pull-request): smaller things to keep in mind when submitting a PR.

## Building and project layout

- **Java 25+ to run Gradle itself** (Stonecutter 0.10 requires it). Compile toolchains (Java 17 for 1.20.1, Java 21 for 1.21.1, Java 25 for 26.1.2) are auto-provisioned by the foojay resolver.
- `./gradlew buildAll` builds every Minecraft version + loader and collects the jars into `build/libs/<mod version>/`.
- `./gradlew :1.21.1-fabric:runClient` / `:1.20.1-forge:runServer` etc. run the game for a given version + loader.
- `./gradlew :1.20.1-fabric:runDatagen :1.21.1-fabric:runDatagen :26.1.2-fabric:runDatagen` regenerates the JSON files that differ between versions (`WandModelProvider`) into `versions/<mc>-fabric/src/main/generated/`. Commit them: the Forge and NeoForge builds of that version read the same folder.
- CI (`.github/workflows/build.yml`) runs `buildAll` on every push and PR.

```
settings.gradle.kts          plugins + stonecutter { create(rootProject) { match("26.1.2","fabric","neoforge"); match("1.21.1","fabric","neoforge"); match("1.20.1","fabric","forge") } }
stonecutter.gradle.kts       active version, constants/tags/swaps, publishMods, buildAll task
stonecutter.properties.toml  structured properties: mod.*, deps.*, publish.*, plus per-version and per-loader sections
build.fabric.gradle.kts      per-loader build scripts, applied via match(...).buildscript(...)
build.forge.gradle.kts
build.neoforge.gradle.kts
src/main/java/net/to0pa/npc_assembler/   shared sources (see "Multiloader architecture" below)
src/client/java/...          client-only sources, mirroring main: client/api/ + client/impl/ + client/mixin/
src/main/resources/          fabric.mod.json, META-INF/{mods,neoforge.mods}.toml, mixin configs, pack.mcmeta, assets/, data/
npcasm/                      pure Java 17 bytecode VM & assembler subproject (com.macuguita.npcasm), jar-in-jar bundled into every loader
versions/<mc>-<loader>/      one Stonecutter subproject per version+loader; generated sources land in
                             versions/<name>/build/generated/stonecutter/...
tools/make_placeholders.py   regenerates placeholder textures
```

Metadata files use `${id}`, `${version}`, `${name}`, `${description}`, `${license}`, `${loader_range}`, `${minecraft}`, `${pack_format}`, `${java}`, expanded by `processResources` in each `build.<loader>.gradle.kts` from `stonecutter.properties.toml`. The mixins json uses `${java}` → `JAVA_17`/`JAVA_21`/`JAVA_25`.

### Stonecutter

The project is maintained with [Stonecutter](https://stonecutter.kikugie.dev/wiki/): one `src/` tree, preprocessed into a subproject per Minecraft version + loader under `versions/`. `src/` itself is never compiled directly; it's written in the **active version's** comment state (currently `1.21.1-fabric`). Change the active version only via the *Set active project to …* Gradle tasks (group "stonecutter"), never by hand, so the comment state in `src/` always matches. See the [Stonecutter wiki](https://stonecutter.kikugie.dev/wiki/) for the comment syntax, swaps (`/*$ name */`) and structured properties.

## Multiloader architecture

Common code must never call loader-specific APIs directly. Instead:

- The shared contract lives on the `net.to0pa.npc_assembler.Platform` interface; the implementation is picked at build time as `Platform.INSTANCE`. Call it from common code as `Platform.INSTANCE.<method>(...)`.
- Loader implementations live in `impl/fabric/`, `impl/forge/`, `impl/neoforge/` packages (`FabricPlatformImpl`, `ForgePlatformImpl`, `NeoForgePlatformImpl`, entry classes), each whole file wrapped in a loader conditional block so only one loader compiles per version.
- Fabric entrypoints are annotated `@Entrypoint` / `@Entrypoint("client")`; fletching-table injects them into `fabric.mod.json` at build time, so don't add an `entrypoints` block to the json. Forge/NeoForge entrypoints are `@Mod` classes.
- On NeoForge, mod-bus registrations (payload handlers) go through `addLateAction(...)` and are drained by `runLateActions()` after init; game-bus events are wired in `NeoForgePlatformImpl.registerEvents()` via `NeoForge.EVENT_BUS.addListener(EventClass.class, ...)`.

### Packets

- Packets are records in `impl/network/clientbound/` / `impl/network/serverbound/` implementing `NpcPacket`, each with a static `TYPE` + `STREAM_CODEC` that self-registers via `PacketRegistry.registerClientbound/registerServerbound` at class-load; `Packets.init()` just class-loads them all. Send with `PacketDistributor.sendToServer(...)` / `sendToPlayer(...)`.
- Large packets: a packet that may exceed vanilla's payload limit (32767 bytes serverbound, which disconnects the player) registers with `PacketRegistry.registerLargeClientbound/registerLargeServerbound`, giving its max size, mirroring Fabric API's `registerLarge`. Other packets are never split. These go through `Platform.registerLarge*Packet`, whose default splits with `impl/network/LargePayloads` (over 32000 bytes, into 30000-byte `ClientboundLargePart`/`ServerboundLargePart` chunks); a loader with a native splitter overrides it. Our splitter only accepts serverbound parts from players who can edit NPCs. NBT-carrying packet codecs use `impl/network/PacketCodecs.fromCodecWithRegistries`.
- Clientbound handlers are passed as `Supplier<Consumer<T>>` and only resolved on the client (see the classloading rule below).

### Registries and attachments

- Custom registries live in `api/NpcAssemblerRegistries` as vanilla `Registry<BlockKind>`/`Registry<BlockCategory>` created via `Platform.createRegistry(key)`. They are deliberately NOT synced, so both sides register the same ids locally and nothing crosses the network. Entries are registered with plain vanilla `Registry.register(...)`, so addons can use any registration method. Block kinds unknown to one side decode as `impl/block/Unknown` (raw data preserved through NBT).
- Data attachments: `impl/attachment/Attachment` + `impl/attachment/Attachments.persistent(id, codec)` → `Platform.createAttachment`.

### Save format

JSON and NBT storage share one format via the ops-backed `impl/util/OpsValueOutput`/`OpsValueInput`: mandatory `"format": 1`, sparse (defaults not written), named branch keys per block (`"if"`/`"else"`, `"ok"`/...), enums via `StringRepresentable`, booleans as `true`/`false` in JSON (NBT storage still `1b`). `NpcProgram.save()/load()` go through NBT directly. The mod is alpha: formats may change between releases, so don't write migration code.

NPCs themselves are saved compiled (`impl/npc/CompiledNpc`, `"format": 2`): their settings plus a bytecode module that carries the blocks (see `docs/BYTECODE.md`). The one exception to the rule above is `impl/npc/LegacyProgramImport`, which reads NPCs saved before that; delete it for 1.0.0.

### Version differences

Write the **modern** vanilla name and let the build handle old versions: the bidirectional string replacements in `stonecutter.gradle.kts` rewrite them to `impl/backport` shims on 1.20.1 (e.g. `RegistryFriendlyByteBuf`/`ByteBufCodecs`/`StreamCodec` → `impl.backport.net.*`). You don't need conditional blocks around those imports. Other gotchas:

- 1.20.1 = DFU 6.0.8 (`DataResult.error` returns `Optional<PartialResult>`, use `resultOrPartial`); 1.21.1 = DFU 8.0.16.
- For a rename on a single line, put a local replacement above it instead of an inline conditional: `//~ if >=26.1 'getTimer' -> 'getDeltaTracker'`.
- Read NBT through `impl/util/NbtAccess` and save or load entities through `impl/util/EntityAccess`: vanilla's methods for both differ between versions.
- `NbtAccounter.create(long)` on ≥1.21 vs `new NbtAccounter(long)` on 1.20.1.
- Backports under `impl/backport/` are **fidelity-locked to their modern vanilla counterpart**: never add or remove features from a backport, only fix breakage or re-sync changes vanilla made to the counterpart (check the vanilla sources of the target version rather than guessing).

### Client vs server classloading

Never name a client class (`net.minecraft.client.*`) in a common class's fields, signatures or locals: dedicated servers crash at class verification. Client-only things are registered from client entrypoints via setters/suppliers on common classes (see `PacketRegistry.setClientBufferFactory`, called from `client/ClientHooks.init`). `runServer` works on all loaders; use it to verify.

## General design considerations

When designing a feature, keep these goals in mind:
- Simplicity: features should be
    - easy to use,
    - hard to misuse, or protected against misuse,
    - reasonably self contained,
    - sufficiently capable, yet not loaded with niche features,
    - not overly abstract.
- Familiarity: reuse or extend existing designs/patterns in the mod or vanilla.
- Extensibility: open for future expansion without needing to break anything.
- Portability across loaders: additions shouldn't be closely coupled with one loader's API; put loader-specific code behind the `Platform` facade.
- Performance: additions should
    - be fast to initialize and execute,
    - have low or zero allocation rate,
    - keep extreme uses in mind (spamming, bulk operations etc.).

Think about the addon-facing API in isolation, without influence from the underlying implementation, the way a regular user of the API would see it. This helps find missing coverage, bad return values or parts that could be improved.

## API conventions

This section covers the addon-facing API: the classes in `api/` and `client/api/` (the only classes not marked `@ApiStatus.Internal`).

`api/` is split by what an addon is doing:

| Package | Holds |
|---|---|
| `api/` | the registries (`NpcAssemblerRegistries`) |
| `api/block/` | making blocks, and the block tree the editor works on |
| `api/function/` | functions that programs call |
| `api/runtime/` | what code gets while a program runs |
| `api/value/` | the types of values |
| `api/bytecode/` | modules, for other ways of writing programs than blocks |

### Using it from an addon

Releases are published to `https://maven.macuguita.com/snapshots` as `net.to0pa:npc_assembler-<loader>:<mod version>+<minecraft version>`. Assembler Core and npcasm come with it, so it is the only dependency an addon declares:

```kotlin
modImplementation("net.to0pa:npc_assembler-fabric:<version>+1.21.1")
```

npcasm is published on its own, and a release leaves a version that is already on the maven as it is. Raise `version` in `npcasm/gradle.properties` whenever npcasm changes.

### Backwards compatibility

The mod is alpha, so formats and APIs may break between releases. Once 1.0 is released, strong backwards compatibility guarantees apply: **addon authors shouldn't need to update their source code when they update NPC Assembler**, with these exceptions:

- Minecraft updates may force related API breaks. We'll preserve compatibility where possible; deprecated code that needs non-trivial updates will usually be removed.
- Experimental APIs might be broken if necessary.
- Some breaking changes can't be avoided. Discuss these with the team beforehand; deprecating is always an option.

### Targeted Minecraft versions

- Currently supported: **1.20.1** (Fabric, Forge), **1.21.1** (Fabric, NeoForge) and **26.1.2** (Fabric, NeoForge). See `settings.gradle.kts` for the exact matrix.
- New features should target the newest supported version; maintainers cherry-pick to the other version+loader combinations when applicable.
- Backport PRs for older versions will generally be accepted, depending on how many changes were required.

### Discouraged API design patterns

- Avoid the old `Api.INSTANCE` pattern in favor of static methods. (The internal `Platform.INSTANCE` facade is not public API and is fine.)
- Avoid unnecessary use of generics, unless vanilla mandates them or there is a good reason.
- Avoid optionals in return values, fields and parameters; prefer `@Nullable` (see [coding rules](#coding-rules)). If vanilla exposes optionals in return types, returning an optional is fine.
- Avoid requiring the user to cast to a subtype if possible.
- Avoid exposing java `record`s as public API: records expose more than necessary and are hard to evolve. Prefer an interface implemented by an impl record.
- Always make constructors `private` in utility classes (final class, private constructor).
- Avoid constant interfaces (an interface never meant to be implemented, only holding `static final` fields); use a utility class instead.
- Builders can be used instead of constructors or factory methods with large amounts of parameters.

### Annotations

- Nullable members, parameters or return values must be annotated with `@Nullable` (JSpecify). Anything not marked nullable can be assumed nonnull; never use `@NotNull`, it's implicit.
- Deprecated API members should have the `@Deprecated` annotation plus a javadoc `@deprecated` comment with migration instructions. Avoid `forRemoval = true` unless the API is experimental.
- Experimental API classes should be marked `@ApiStatus.Experimental`.
- `@ApiStatus.Internal` marks implementation packages (`impl/`, `mixin/`, ...). Classes in `api/` and `client/api/` are addon-facing and stay free of it.

### Naming

- Names must be readable on their own (see [coding rules](#coding-rules)). Match the Mojang-mapped vanilla names and the surrounding code.
- If a class only contains getter methods, the `get` prefix may be omitted where appropriate.

### Events

- Prefer the loaders' own event buses (Fabric API events, NeoForge/Forge event buses) over mixins for anything event-shaped (see [mixins](#mixins)).
- Events should use dedicated callback interfaces: `@FunctionalInterface`s with uniquely named methods, so a handler can implement several at once. Pass the most specific type and the context the listener is expected to use, without excess.

## Coding rules

These house rules apply to all Java code in the mod:

- **No reflection.** Never use `java.lang.reflect.*` or introspect classes at runtime; pass values explicitly (constructors, builders, records) or use Mojang's `Codec` system. The only allowed `.class` uses are the ones the frameworks require: `@Mixin(TargetClass.class)`, event class tokens passed to a loader's event bus, and `Class<T>` parameters of class-keyed registration APIs.
- **Mojang codecs for all JSON/NBT (de)serialization.** Use `Codec`/`MapCodec`/`RecordCodecBuilder` with `JsonOps.INSTANCE`/`NbtOps.INSTANCE`; never walk `JsonObject`/`JsonElement` trees manually, never `fromJson`/`toJson` string round-trips, no other JSON libraries. `JsonParser.parseReader/parseString` is allowed only as transport, to obtain the `JsonElement` you immediately hand to `codec.parse(JsonOps.INSTANCE, json)`.
- **No `null` returns.** A missing value must be expressed in the type system: return `Optional<T>`. Only when `Optional` is genuinely impossible (e.g. an override of a fixed platform signature), annotate the method `@Nullable` (JSpecify), and don't touch its other annotations.
- **No boolean flag parameters.** Don't write methods whose `boolean` parameter changes what the method does; callers can't tell what `true` means. Use separate well-named methods or an enum/record parameter. Booleans as *data* (fields, record components, constructor parameters that are just stored) are fine.
- **No inline fully-qualified names.** Always add an `import` and use the simple name in signatures, bodies, casts, `instanceof`, generics. Exceptions: when two types share a simple name, qualify only the clashing one; and javadoc `{@link}`/`{@linkplain}` references may be fully qualified when the class isn't imported (don't add an import just to make a javadoc link resolve).
- **Readable variable names.** Names must be understandable regardless of context: `packet`, not `p`; `graphics`, not `g`. Well-known modding abbreviations are fine: `mc`, `ctx`, `buf`, `id`, `pos`, coordinates `x`/`y`/`z`/`w`/`h`/`u`/`v` in GUI and math code, catch parameter `e`, loop counters `i`/`j`/`k` in tiny obvious loops, single-letter generic type parameters.
- **Prefer method references over forwarding lambdas.** If a lambda only forwards its arguments unchanged, use a method reference; use a lambda only when it transforms, filters, captures or wraps the arguments.

## Implementation guidelines

### Simplicity

- Prefer simple code that's easy to debug and reason about over the shortest possible implementation.
- Limited duplication can be better than indirection, unless the code is complex or used several times.
- Indirections (lambda methods, method splitting, recursion, complex class hierarchies) can make code harder to read; weigh them against their benefits.
- Functional interfaces should be designed for maximal readability and only used when necessary: ask for concrete objects, don't include superfluous methods, and consider having the user implement a larger interface as a class.
- The overall complexity of a module shouldn't be ignored in favor of the simplicity of each individual piece, and vice versa.

### Code quality

- Strongly validate inputs to detect misuse. Throw in the first method that can reasonably detect misuse; precondition assertions such as `Objects.requireNonNull` for non-null parameters are strongly encouraged.
- Use the weakest suitable interface or class when exposing anything without harming expected uses, but prefer `Collection` over `Iterable`.
- Non-trivial reused (directly or derived) inline constants should be moved to `static final` fields.
- Don't introduce new javac warnings.

### Thread safety

Minecraft has two primary threads, the render and server threads, so code dealing with shared state needs to consider thread safety on a case-by-case basis:

- A registry shared between the render and server threads may wish to use locking for infrequent accesses, or a copy-on-write strategy for lock-free reads and thread-safe writes.
- Lazily initialized caches accessed from multiple threads require `volatile`, and an intermediate variable to only have one volatile read:
```java
private volatile Stuff cachedStuff = null;

private Stuff stuff() {
    Stuff stuff = this.cachedStuff;

    if (stuff == null) {
        this.cachedStuff = stuff = compute();
    }

    return stuff;
}
```
- Read-only access from multiple threads does not need synchronization.

## Mixins

When a feature needs to touch vanilla code, decide in this order:

1. **Loader/platform API first**: if Fabric API events/registries/networking or the NeoForge/Forge equivalents can do it, use those instead of a mixin. Put the shared contract behind the `Platform` facade (see [multiloader architecture](#multiloader-architecture)).
2. **Subclass**: if your code creates (or can create) the object itself, prefer a plain Java subclass; no mixin at all.
3. **MixinExtras**: if a mixin is truly needed, wrap or modify **one** call or value (`@WrapOperation`, `@WrapWithCondition`, `@ModifyExpressionValue`, `@ModifyReturnValue`, `@ModifyReceiver`, `@ModifyArg`, `@ModifyArgs`, `@ModifyConstant`, `@Local`) instead of `@Inject` + `ci.cancel()` at `HEAD`/`TAIL`/`RETURN`. See the [MixinExtras wiki](https://github.com/LlamaLad7/MixinExtras/wiki).

Targeting and house style:

- The house style for pinpointing a call is MixinExtras' `@Expression`/`@Definition` + `@At("MIXINEXTRAS:EXPRESSION")`. Keep expressions free of constant literals (they are parsed as signed ints and can silently fail to match); use `?` wildcards for arguments that don't matter and check the value inside the handler. Never use `@ModifyConstant` to match a constant by value (a vanilla shade change silently disables it); wrap the call site instead. Remember `@WrapWithCondition` can only target logically void instructions (void method invocations, field assignments); to veto a branch, use `@ModifyExpressionValue` on the value feeding the jump.
- Mixin visibility and naming:

|            | Accessors          | Mixin                                                                      |
|------------|--------------------|----------------------------------------------------------------------------|
| Naming     | **Target**Accessor | **Target**Mixin (may include a `Client`/`Server` prefix if needed)         |
| Visibility | public             | package-private*                                                           |

\* A mixin may be public if a subclass extends a super mixin in a different package.

- Keep mixins small, and prefix injected members with the mod id: `npc_assembler$...`.
- Registration is automatic: fletching-table scans each source set for `@Mixin` classes and registers them in `npc_assembler.mixins.json` / `npc_assembler.client.mixins.json` at build time. **Never edit the `*.mixins.json` files.** Client-only mixins must be annotated `@MixinEnvironment(type = MixinEnvironment.Env.CLIENT)` so they land in the `client` array, not `mixins`.
- Client-only mixins go in the `client/mixin/` package of the client source set; common mixins in `mixin/`.

## Documentation

- Every class in `api/`/`client/api/` should carry a javadoc comment explaining its purpose and referencing related classes. Example code in the primary class of any major feature should outline the use as pseudocode with a checklist of the process, written for developers that know Java and the basics of the Minecraft codebase.
- A brief description belongs in the 1st paragraph, further paragraphs separated by blank lines and starting with `<p>`. Method javadoc follows after another blank line, with the appropriate `@param`/`@return`/`@throws` tags. All accessible members should be described.
- Good documentation doesn't only explain what something is, but (as appropriate) why it exists, the intended use cases, what it is not suitable for, and semantics to keep in mind. Tricky implementation details deserve a few comments.
- Direct references to classes or members should use `@link`/`@linkplain` (fully qualified when the class isn't imported); unspecific further reading may use `@see`.
- Deprecated elements should describe the replacement in javadoc `@deprecated`, with the tag last.

## Code formatting

Formatting should be consistent with the rest of the codebase:

- 4 spaces per indentation level, 8 spaces for continued lines.
- Blank line between block statements within the same indentation level (unless adjacent to `if`, `else`, `do` etc).
- No blank lines at the start or end of a block: no blank line after `{` or before `}`.
- Blank line after input (parameter) validation, if present.
- New line after `{` unless empty (`{}` or `{ }`), never before.
- Line length usually below 120 columns, sometimes more if beneficial for readability.
- Single space after `if`, `for`, `do`, `break` unless followed by `;`.
- No space after `(` or before `)`.
- Statements should use the block form except for single-line `if` statements with a short condition and nothing else.
- Ternary operator use only within a single line total.

Style guidelines (less strict, but generally obey them):

- No redundant static access qualifiers: inside `ClassHere`, call `staticThing()`, not `ClassHere.staticThing()`.
- The `this` qualifier is optional; use it to avoid shadowing, and stay consistent with the class you are editing.

## Testing

Verify your changes before submitting:

- Run the game in the dev environment for each affected version + loader, e.g. `./gradlew :1.21.1-fabric:runClient`. `runServer` works on all loaders; use it to check that common code doesn't accidentally touch client-only classes.
- `./gradlew buildAll` must pass; CI runs it on every PR.
- If something can be checked automatically (registered content present, packet round-trips), prefer an automatically failing check (throw an `AssertionError` saying what wasn't met) over a manual one.

## Adding a new Minecraft version or loader

1. `settings.gradle.kts`: add `match("1.x.y", "fabric", ...)`, which creates the `versions/1.x.y-<loader>` subprojects with `build.<loader>.gradle.kts`.
2. `stonecutter.properties.toml`: add a `["1.x.y"]` section (`mod.mc_releases`, `mod.pack_format`) and a `[<loader>."1.x.y"]` section (`mod.mc_compat`, `mod.loader_range`, `deps.*`).
3. Build with `./gradlew :1.x.y-<loader>:build`.

## Checklist before submitting a pull request

- `./gradlew buildAll` passes.
- You tested in the dev environment (client and dedicated server) for the affected version + loader combinations, and described how you tested in the PR body.
- New code follows the [coding rules](#coding-rules), [mixins](#mixins) and [formatting](#code-formatting) sections; the diff is focused: no bulk reformatting of legacy code, no unrelated changes.
