import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import java.util.zip.ZipFile

plugins {
    java
    alias(libs.plugins.moddev)
    alias(libs.plugins.shadow)
}

description = "NeoForge adapter for BetterLANBroadcasterX (BLBX)"

val bundled: Configuration by configurations.creating

neoForge {
    version = libs.versions.neoforge.get()
}

dependencies {
    implementation(project(":blbx-core"))
    bundled(project(":blbx-core"))
}

// Fabric and NeoForge run on the same unobfuscated Minecraft code, so they compile the same sources.
sourceSets.main {
    java.srcDir("../blbx-modded-common/src/main/java")
    resources.srcDir("../blbx-modded-common/src/main/resources")
}

tasks.processResources {
    val props = mapOf("version" to project.version.toString())
    inputs.properties(props)
    filteringCharset = "UTF-8"
    filesMatching("META-INF/neoforge.mods.toml") {
        expand(props)
    }
}

tasks.jar {
    archiveBaseName.set("BetterLANBroadcasterX-NeoForge")
    archiveClassifier.set("thin")
}

val modShadowJar = tasks.named<ShadowJar>("shadowJar") {
    archiveBaseName.set("BetterLANBroadcasterX-NeoForge")
    archiveClassifier.set("")
    // The loader already provides Minecraft and its libraries; only BLBX's own code is bundled.
    configurations = listOf(bundled)
    relocate("dev.dejvokep.boostedyaml", "com.betterlanbroadcasterx.libs.boostedyaml")
    exclude(
        "META-INF/*.SF",
        "META-INF/*.DSA",
        "META-INF/*.RSA",
        "META-INF/versions/*/module-info.class",
        "META-INF/maven/**"
    )
}

abstract class VerifyModArtifactTask : DefaultTask() {
    @get:InputFile
    abstract val shadowJarFile: RegularFileProperty

    @get:Input
    abstract val expectedVersion: Property<String>

    @TaskAction
    fun verify() {
        val jarFile = shadowJarFile.get().asFile
        ZipFile(jarFile).use { zip ->
            val names = zip.entries().asSequence().map { it.name }.toList()
            require(names.size == names.toSet().size) { "Duplicate entries in ${jarFile.name}" }
            val foreign = names.filter { it.endsWith(".class") && !it.startsWith("com/betterlanbroadcasterx/") }
            require(foreign.isEmpty()) { "Unexpected classes in ${jarFile.name}: ${foreign.take(5)}" }
            for (required in listOf(
                "com/betterlanbroadcasterx/libs/boostedyaml/YamlDocument.class",
                "com/betterlanbroadcasterx/modded/ModLifecycle.class",
                "com/betterlanbroadcasterx/modded/LanWorldClient.class",
                "com/betterlanbroadcasterx/modded/LanWorldMixinPlugin.class",
                "com/betterlanbroadcasterx/neoforge/BetterLANBroadcasterXNeoForge.class",
                "com/betterlanbroadcasterx/neoforge/BetterLANBroadcasterXNeoForgeClient.class",
                "betterlanbroadcasterx.mixins.json",
                "lan-world-default-config.yml",
                "modded-default-config.yml"
            )) {
                require(required in names) { "Missing $required in ${jarFile.name}" }
            }
            require(names.count { it.startsWith("languages/") && it.endsWith(".yml") } == 18) {
                "Expected 18 bundled language catalogs in ${jarFile.name}"
            }
            require(names.count { it.startsWith("assets/betterlanbroadcasterx/lang/") && it.endsWith(".json") } == 18) {
                "Expected 18 in-game translations in ${jarFile.name}"
            }
            val descriptor = zip.getInputStream(zip.getEntry("META-INF/neoforge.mods.toml")).bufferedReader().readText()
            require(expectedVersion.get() in descriptor) {
                "META-INF/neoforge.mods.toml is missing version ${expectedVersion.get()}"
            }
        }
    }
}

val verifyModArtifact = tasks.register<VerifyModArtifactTask>("verifyNeoForgeArtifact") {
    group = "verification"
    description = "Verifies the NeoForge JAR descriptor, bundled classes, and languages."
    shadowJarFile.set(modShadowJar.flatMap { it.archiveFile })
    expectedVersion.set(project.version.toString())
}

tasks.assemble {
    dependsOn(modShadowJar)
}

tasks.check {
    dependsOn(verifyModArtifact)
}
