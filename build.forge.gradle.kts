import me.modmuss50.mpp.ReleaseType
import dev.kikugie.stonecutter.controller.task.StonecutterTaskMutexService

plugins {
    id("net.neoforged.moddev.legacyforge")
    id("me.modmuss50.mod-publish-plugin")
    `maven-publish`
    alias(ft.plugins.default)
}

// DO NOT set group = ...!
version = "${sc.properties["mod.version"]}+${sc.current.version}"
base.archivesName = "${sc.properties["mod.id"]}-forge"

val requiredJava: JavaVersion = when {
    sc.current.parsed >= "1.18" -> JavaVersion.VERSION_17
    else -> JavaVersion.VERSION_16
}

// This can be used for publishing on Modrinth and Curseforge
val compatibleVersions: List<String> = sc.properties.rawOrNull("mod", "mc_releases")
    ?.asList().orEmpty().map { it.toString() }

dependencies {
    annotationProcessor("org.spongepowered:mixin:${sc.properties["deps.mixin"]}:processor")
    compileOnly(annotationProcessor("io.github.llamalad7:mixinextras-common:${sc.properties["deps.mixinextras"]}")!!)
    implementation(jarJar("io.github.llamalad7:mixinextras-forge:${sc.properties["deps.mixinextras"]}:slim")!!)
    compileOnly("org.jspecify:jspecify:1.0.0")

    // pure Java bytecode VM & assembler, bundled in the jar
    // api, as the addon API exposes its types
    jarJar(api("com.macuguita:npcasm")!!)

    // the config library, bundled in the jar
    jarJar(implementation("folk.sisby:kaleido-config:${sc.properties["deps.kaleido_config"]}")!!)

    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.11.4")
    testCompileOnly("org.jspecify:jspecify:1.0.0")
}

// Adds the `client` source set used by Fabric to the main sources.
// Forge doesn't support split sources, so this option only mimics them, and relies on Fabric to verify the code.
sourceSets {
    main {
        java.srcDir("src/client/java")
        resources.srcDir("src/client/resources")
        resources.srcDir(rootProject.file("versions/${sc.current.version}-fabric/src/main/generated"))
        resources.exclude(".cache/**")
    }
}

legacyForge {
    enable {
        forgeVersion = sc.properties["deps.forge_loader"]
    }

    // tests use the game's classes too
    addModdingDependenciesTo(sourceSets.test.get())

    mods {
        register(sc.properties["mod.id"]) {
            sourceSet(sourceSets.main.get())
        }
    }

    runs {
        register("client") {
            gameDirectory = rootProject.file("run") // Shares the run directory between versions
            client()
        }

        register("server") {
            gameDirectory = rootProject.file("run")
            server()
        }
    }
}

mixin {
    add(sourceSets.main.get(), "npc_assembler.refmap.json")
    config("npc_assembler.mixins.json")
    config("npc_assembler.client.mixins.json")
}

fletchingTable {
    // Registers classes annotated with `@Mixin` in the mixin config
    mixins.configure(sourceSets.main) {
        mixin("npc_assembler.mixins.json")
        mixin("npc_assembler.client.mixins.json", "client") { env("CLIENT") }
    }

    // Converts language files in `assets/*/lang/` to Json
    lang.configure(sourceSets.main) {}
}

// LegacyForge publishes its variants without any dependencies, so these are the ones addons get
val publishedApi = configurations.dependencyScope("publishedApi")
val publishedRuntime = configurations.dependencyScope("publishedRuntime")
configurations.named("reobfApiElements") { extendsFrom(publishedApi.get()) }
configurations.named("reobfRuntimeElements") { extendsFrom(publishedApi.get(), publishedRuntime.get()) }

// the configuration only exists once legacyForge is enabled above
dependencies {
    "publishedApi"("com.macuguita:assembler_core-forge:${sc.properties["deps.assembler_core"]}")
    "publishedApi"("com.macuguita:npcasm")
    "publishedRuntime"("folk.sisby:kaleido-config:${sc.properties["deps.kaleido_config"]}")
    modApi("com.macuguita:assembler_core-forge:${sc.properties["deps.assembler_core"]}")
    // ModDevGradle leaves out the dependencies of mod* dependencies, so those of Assembler Core have to be repeated
    compileOnly("com.macuguita:assembler-imgui-binding:1.90.0+assembler.1") { isTransitive = false }
    compileOnly("dev.yumi.commons:yumi-commons-core:1.0.0") { isTransitive = false }
    compileOnly("dev.yumi.commons:yumi-commons-event:1.0.0") { isTransitive = false }
    "additionalRuntimeClasspath"("com.macuguita:npcasm")
    "additionalRuntimeClasspath"("folk.sisby:kaleido-config:${sc.properties["deps.kaleido_config"]}")
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

java {
    withSourcesJar()
    targetCompatibility = requiredJava
    sourceCompatibility = requiredJava

    toolchain {
        vendor = JvmVendorSpec.ADOPTIUM
        languageVersion = JavaLanguageVersion.of(requiredJava.majorVersion)
    }
}

tasks {
    processResources {
        fun MutableMap<String, String>.register(key: String, property: String) {
            val value: String = sc.properties[property]
            inputs.property(key, value)
            set(key, value)
        }

        val props = buildMap {
            register("id", "mod.id")
            register("name", "mod.name")
            register("version", "mod.version")
            register("description", "mod.description")
            register("license", "mod.license")
            register("loader_range", "mod.loader_range")
            register("minecraft", "mod.mc_compat")
            register("pack_format", "mod.pack_format")
            register("assembler_core", "deps.assembler_core")
        }

        filesMatching(listOf("META-INF/mods.toml", "pack.mcmeta")) { expand(props) }

        val mixinJava = "JAVA_${requiredJava.majorVersion}"
        filesMatching("*.mixins.json") {
            expand("java" to mixinJava)
            filter { if (it == "{") """{ "refmap": "npc_assembler.refmap.json",""" else it }
        }

        exclude("fabric.mod.json", "*.ct", "META-INF/neoforge.mods.toml")
    }

    jar {
        val licenseName = "${sc.properties["mod.name"]}_LICENSE.md"
        from(rootProject.file("LICENSE.md")) { rename { licenseName } }
        manifest.attributes("MixinConfigs" to "npc_assembler.mixins.json,npc_assembler.client.mixins.json")
    }

    named("createMinecraftArtifacts") {
        dependsOn("stonecutterGenerate")

        // Forge recompiling multiple versions in parallel can slow down the system
        usesService(StonecutterTaskMutexService.create(gradle, name))
    }

    register<Copy>("buildAndCollect") {
        group = "build"
        description = "Builds mod jars and copies results to `build/libs/{mod version}/`"

        inputs.property("version", sc.properties["mod.version"])
        from(named<Jar>("reobfJar").flatMap { it.archiveFile }, named<Jar>("sourcesJar").flatMap { it.archiveFile })
        into(rootProject.layout.buildDirectory.file("libs/${sc.properties["mod.version"]}"))
    }

    withType<AbstractPublishToMaven>().configureEach {
        usesService(StonecutterTaskMutexService.create(gradle, name))
    }
}

publishMods {
    val modrinthToken: String? = env.fetchOrNull("MODRINTH_TOKEN")
    val publishMr: Boolean = sc.properties.getAs("publish.modrinth")
    val curseforgeToken: String? = env.fetchOrNull("CURSEFORGE_TOKEN")
    val publishCf: Boolean = sc.properties.getAs("publish.curseforge")
    val releaseToken: String? = env.fetchOrNull("GITHUB_TOKEN")
    val publishRelease: Boolean = sc.properties.getAs("publish.github")

    dryRun = sc.properties.getAs<Boolean>("publish.dry_run")
        || (publishMr && modrinthToken == null)
        || (publishCf && curseforgeToken == null)
        || (publishRelease && releaseToken == null)
    type = ReleaseType.of(sc.properties["publish.status"])
    file = tasks.named<Jar>("reobfJar").flatMap { it.archiveFile }
    additionalFiles.from(tasks.named<Jar>("sourcesJar").flatMap { it.archiveFile })
    displayName = "${sc.properties["mod.name"]} Forge ${sc.properties["mod.version"]} for ${sc.current.version}"
    changelog = providers.fileContents(rootProject.layout.projectDirectory.file("CHANGELOG-latest.md")).asText
    modLoaders.add("forge")

    if (publishMr) modrinth {
        projectId = sc.properties["publish.modrinth_id"]
        accessToken = modrinthToken
        minecraftVersions.addAll(compatibleVersions)
        requires("assembler-core")
    }

    if (publishCf) curseforge {
        projectId = sc.properties["publish.curseforge_id"]
        accessToken = curseforgeToken
        minecraftVersions.addAll(compatibleVersions)
        client = true
        server = true
        requires("assembler-core")
    }

    if (publishRelease) github {
        accessToken = releaseToken
        parent(rootProject.tasks.named("publishGithub"))
    }
}

publishing {
    repositories {
        val mavenUsername: String? = env.fetchOrNull("MAVEN_USERNAME")
        val mavenPassword: String? = env.fetchOrNull("MAVEN_PASSWORD")
        if (sc.properties.getAs<Boolean>("publish.maven") && mavenUsername != null && mavenPassword != null) maven(sc.properties["publish.maven_url"]) {
            name = "Maven"
            credentials {
                username = mavenUsername
                password = mavenPassword
            }
        }
    }

    publications {
        register<MavenPublication>("maven") {
            groupId = "net.to0pa"
            artifactId = "${sc.properties["mod.id"]}-forge"
            from(components["java"])
            // npcasm comes from an included build and is declared without a version, so publish the one built here
            versionMapping {
                allVariants { fromResolutionResult() }
            }
        }
    }
}
