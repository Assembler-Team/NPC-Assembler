import me.modmuss50.mpp.ReleaseType
import dev.kikugie.stonecutter.controller.task.StonecutterTaskMutexService

plugins {
    id("net.neoforged.moddev")
    id("me.modmuss50.mod-publish-plugin")
    `maven-publish`
    id("com.macuguita.mod-assembler")
    alias(ft.plugins.default)
    alias(ft.plugins.neoforge)
}

// DO NOT set group = ...!
version = "${sc.properties["mod.version"]}+${sc.current.version}"
base.archivesName = "${sc.properties["mod.id"]}-neoforge"

val requiredJava: JavaVersion = when {
    sc.current.parsed >= "26.1" -> JavaVersion.VERSION_25
    sc.current.parsed >= "1.20.5" -> JavaVersion.VERSION_21
    else -> JavaVersion.VERSION_17
}

// This can be used for publishing on Modrinth and Curseforge
val compatibleVersions: List<String> = sc.properties.rawOrNull("mod", "mc_releases")
    ?.asList().orEmpty().map { it.toString() }

dependencies {
    compileOnly("org.jspecify:jspecify:1.0.0")

    api("com.macuguita:assembler_core-neoforge:${sc.properties["deps.assembler_core"]}")

    // pure Java bytecode VM & assembler, bundled in the jar
    jarJar(api("com.macuguita:npcasm")!!)


    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.11.4")
    testCompileOnly("org.jspecify:jspecify:1.0.0")
}

// Adds the `client` source set used by Fabric to the main sources.
// NeoForge doesn't support split sources, so this option only mimics them, and relies on Fabric to verify the code.
sourceSets {
    main {
        java.srcDir("src/client/java")
        resources.srcDir("src/client/resources")
        resources.srcDir(rootProject.file("versions/${sc.current.version}-fabric/src/main/generated"))
        resources.exclude(".cache/**")
    }
}

neoForge {
    version = sc.properties["deps.neo_loader"]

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

modAssembler {
    modId = sc.properties["mod.id"]
    name = sc.properties["mod.name"]
    version = sc.properties["mod.version"]
    description = sc.properties["mod.description"]
    license(sc.properties["mod.license"])
    icon = "assets/npc_assembler/icon.png"
    author("To0pa", mapOf("homepage" to "https://to0pa.net/"))
    author("macuguita", mapOf("homepage" to "https://macuguita.com"))

    neoForge {
        loaderVersion = sc.properties["mod.loader_range"]
        depends("neoforge", "[21.1,)")
        depends("minecraft", sc.properties["mod.mc_compat"])
        depends("assembler_core", "[1.0.2,)")
    }
}

fletchingTable {
    // Registers classes annotated with `@Mixin` in the mixin config
    mixins.configure(sourceSets.main) {
        mixin("npc_assembler.mixins.json")
        mixin("npc_assembler.client.mixins.json", "client") { env("CLIENT") }
    }

    // Converts language files in `assets/*/lang/` to Json
    lang.configure(sourceSets.main) {}
    // classtweaker to accesstransformer
    neoforge.configure(sourceSets.main) {
        accessTransformer = "META-INF/neoforge.cfg"
        validateWith(":${sc.current.parsed}-fabric:validateAccessWidener")
    }
}

// the configuration only exists once neoForge is enabled above, and 26.1+ runs from the normal runtime classpath
if (sc.current.parsed < "26.1") dependencies {
    "additionalRuntimeClasspath"("com.macuguita:npcasm")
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
        val mixinJava = "JAVA_${requiredJava.majorVersion}"
        filesMatching("*.mixins.json") { expand("java" to mixinJava) }

        exclude("*.ct", "pack.mcmeta")
    }

    jar {
        val licenseName = "${sc.properties["mod.name"]}_LICENSE.md"
        from(rootProject.file("LICENSE.md")) { rename { licenseName } }
    }

    named("createMinecraftArtifacts") {
        dependsOn("stonecutterGenerate")

        // NeoForge recompiling multiple versions in parallel can slow down the system
        usesService(StonecutterTaskMutexService.create(gradle, name))
    }

    register<Copy>("buildAndCollect") {
        group = "build"
        description = "Builds mod jars and copies results to `build/libs/{mod version}/`"

        inputs.property("version", sc.properties["mod.version"])
        from(jar.flatMap { it.archiveFile }, named<Jar>("sourcesJar").flatMap { it.archiveFile })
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
    file = tasks.jar.flatMap { it.archiveFile }
    additionalFiles.from(tasks.named<Jar>("sourcesJar").flatMap { it.archiveFile })
    displayName = "${sc.properties["mod.name"]} NeoForge ${sc.properties["mod.version"]} for ${sc.current.version}"
    changelog = providers.fileContents(rootProject.layout.projectDirectory.file("CHANGELOG-latest.md")).asText
    modLoaders.add("neoforge")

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
            artifactId = "${sc.properties["mod.id"]}-neoforge"
            from(components["java"])
            // npcasm comes from an included build and is declared without a version, so publish the one built here
            versionMapping {
                allVariants { fromResolutionResult() }
            }
        }
    }
}
