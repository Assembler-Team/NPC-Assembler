import me.modmuss50.mpp.ReleaseType

plugins {
    id("net.neoforged.moddev") version "2.0.148" apply false
    id("net.neoforged.moddev.legacyforge") version "2.0.148" apply false
    id("me.modmuss50.mod-publish-plugin") version "2.2.1"
    id("co.uzzu.dotenv.gradle") version "4.0.0"
}

// The version the source files in src/ are written for (the Stonecutter comments
// are in this version's state). Change it with the "Set active project to ..." tasks
// in the Gradle tool window (group "stonecutter"), never by hand.
stonecutter active "1.21.1-fabric"

// See https://stonecutter.kikugie.dev/wiki/config/params
stonecutter parameters {
    val (version, loader) = current.project.split('-', limit = 2)

    // Makes version- and loader-specific properties apply from `stonecutter.properties.toml`
    properties {
        tags(version, loader)
    }

    // Adds constants to Stonecutter comments (i.e. for `//? if fabric {...`)
    constants {
        match(loader, "fabric", "neoforge", "forge")
    }

    swaps["mod_version"] = "\"${properties["mod.version"]}\";"
    swaps["minecraft"] = "\"${current.version}\";"
    // Applies to every version subproject (all loaders), since this shared script runs for each
    // of them; only the version check differs per project.
    replacements {
        string {
            direction = eval(current.version, ">1.21.10")
            replace("ResourceLocation", "Identifier")
        }

        // The backported ValueInput/ValueOutput API: on versions that ship it in vanilla, the
        // backport FQCNs are rewritten to the vanilla ones. The direction must match the
        // `//? if <1.21.6` mask on the files in impl/backport/valueio.
        string {
            direction = eval(current.version, ">=1.21.6")
            replace("net.to0pa.npc_assembler.impl.backport.valueio.ValueInputContextHelper", "net.minecraft.world.level.storage.ValueInputContextHelper")
            replace("net.to0pa.npc_assembler.impl.backport.valueio.ValueInput", "net.minecraft.world.level.storage.ValueInput")
            replace("net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput", "net.minecraft.world.level.storage.ValueOutput")
            replace("net.to0pa.npc_assembler.impl.backport.valueio.TagValueInput", "net.minecraft.world.level.storage.TagValueInput")
            replace("net.to0pa.npc_assembler.impl.backport.valueio.TagValueOutput", "net.minecraft.world.level.storage.TagValueOutput")
            // ProblemReporter lives in net.minecraft.util in vanilla, not in world.level.storage
            replace("net.to0pa.npc_assembler.impl.backport.valueio.ProblemReporter", "net.minecraft.util.ProblemReporter")
        }

        // The backported packet API (StreamCodec etc.): rewritten to vanilla on 1.20.5+.
        // Direction matches the `//? if <1.20.5` mask on the files in impl/backport/net.
        string {
            direction = eval(current.version, ">=1.20.5")
            replace("net.to0pa.npc_assembler.impl.backport.net.StreamMemberEncoder", "net.minecraft.network.codec.StreamMemberEncoder")
            replace("net.to0pa.npc_assembler.impl.backport.net.StreamDecoder", "net.minecraft.network.codec.StreamDecoder")
            replace("net.to0pa.npc_assembler.impl.backport.net.StreamEncoder", "net.minecraft.network.codec.StreamEncoder")
            replace("net.to0pa.npc_assembler.impl.backport.net.StreamCodec", "net.minecraft.network.codec.StreamCodec")
            replace("net.to0pa.npc_assembler.impl.backport.net.ByteBufCodecs", "net.minecraft.network.codec.ByteBufCodecs")
            replace("net.to0pa.npc_assembler.impl.backport.net.CustomPacketPayload", "net.minecraft.network.protocol.common.custom.CustomPacketPayload")
            replace("net.to0pa.npc_assembler.impl.backport.net.RegistryFriendlyByteBuf", "net.minecraft.network.RegistryFriendlyByteBuf")
        }

        // ResourceLocation.STREAM_CODEC only exists on 1.20.5+; on older versions the backport
        // ByteBufCodecs.RESOURCE_LOCATION field is used instead.
        string {
            direction = eval(current.version, "<1.20.5")
            replace("ResourceLocation.STREAM_CODEC", "net.to0pa.npc_assembler.impl.backport.net.ByteBufCodecs.RESOURCE_LOCATION")
        }

        // The backported Mannequin entity: rewritten to vanilla's classes on 1.21.9+.
        // Direction matches the `//? if <1.21.9` mask on the files in impl/backport/mannequin.
        string {
            direction = eval(current.version, ">=1.21.9")
            replace("net.to0pa.npc_assembler.impl.backport.mannequin.Mannequin", "net.minecraft.world.entity.decoration.Mannequin")
            replace("net.to0pa.npc_assembler.impl.backport.mannequin.ClientMannequin", "net.minecraft.client.entity.ClientMannequin")
        }
    }
}

publishMods {
    val token: String? = env.fetchOrNull("GITHUB_TOKEN")
    dryRun = token == null || sc.properties.getAs<Boolean>("publish.dry_run")

    type = ReleaseType.STABLE
    version = sc.properties["mod.version"]
    displayName = "${sc.properties["mod.name"]} ${sc.properties["mod.version"]}"
    changelog = providers.fileContents(layout.projectDirectory.file("CHANGELOG-latest.md")).asText

    github {
        accessToken = token
        repository = "To0pa/NPC-Assembler"
        commitish = "main"
        tagName = "v${sc.properties["mod.version"]}"
        allowEmptyFiles = true
    }
}

stonecutter tasks {
    order("publishModrinth")
    order("publishCurseforge")
}

// ./gradlew buildAll -> builds every version and copies the jars to build/libs/<mod version>/
if (project == rootProject) {
    tasks.register("buildAll") {
        group = "npc assembler"
        description = "Builds the mod for every Minecraft version and loader."
        dependsOn(":npcasm:test")
        subprojects.filter { it.name != "npcasm" }.forEach { dependsOn("${it.path}:buildAndCollect") }
    }
}
