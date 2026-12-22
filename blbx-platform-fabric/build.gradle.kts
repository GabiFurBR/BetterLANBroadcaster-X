import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import java.util.zip.ZipFile

plugins {
    java
    alias(libs.plugins.fabric.loom)
    alias(libs.plugins.shadow)
}

description = "Fabric adapter for BetterLANBroadcasterX (BLBX)"

val bundled: Configuration by configurations.creating

dependencies {
    minecraft(libs.minecraft)
    implementation(libs.fabric.loader)
    implementation(libs.fabric.api)
    implementation(project(":blbx-core"))
    bundled(project(":blbx-core"))

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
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
    filesMatching("fabric.mod.json") {
        expand(props)
    }
}

tasks.jar {
    archiveBaseName.set("BetterLANBroadcasterX-Fabric")
    archiveClassifier.set("thin")
}

val modShadowJar = tasks.named<ShadowJar>("shadowJar") {
    archiveBaseName.set("BetterLANBroadcasterX-Fabric")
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
                "com/betterlanbroadcasterx/fabric/BetterLANBroadcasterXFabric.class",
                "com/betterlanbroadcasterx/fabric/BetterLANBroadcasterXFabricClient.class",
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
            val descriptor = zip.getInputStream(zip.getEntry("fabric.mod.json")).bufferedReader().readText()
            require(expectedVersion.get() in descriptor) {
                "fabric.mod.json is missing version ${expectedVersion.get()}"
            }
        }
    }
}

val verifyModArtifact = tasks.register<VerifyModArtifactTask>("verifyFabricArtifact") {
    group = "verification"
    description = "Verifies the Fabric JAR descriptor, bundled classes, and languages."
    shadowJarFile.set(modShadowJar.flatMap { it.archiveFile })
    expectedVersion.set(project.version.toString())
}

tasks.assemble {
    dependsOn(modShadowJar)
}

tasks.check {
    dependsOn(verifyModArtifact)
}
