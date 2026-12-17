import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import java.util.zip.ZipFile

plugins {
    java
    alias(libs.plugins.shadow)
}

description = "Velocity proxy platform adapter for BetterLANBroadcasterX (BLBX)"

repositories {
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    implementation(project(":blbx-core"))
    implementation(libs.bstats.velocity)
    compileOnly(libs.velocity.api)
    annotationProcessor(libs.velocity.api)

    testImplementation(libs.velocity.api)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.mockito.core)
    testRuntimeOnly(libs.junit.platform.launcher)
}

abstract class GenerateVelocityBuildMetadataTask : DefaultTask() {
    @get:Input
    abstract val pluginVersion: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val version = pluginVersion.get()
        val targetFile = outputDir.get().file("com/betterlanbroadcasterx/velocity/VelocityBuildMetadata.java").asFile
        targetFile.parentFile.mkdirs()
        targetFile.writeText(
            """
            package com.betterlanbroadcasterx.velocity;

            /**
             * Build-generated compile-time constants consumed by Velocity's {@code @Plugin} annotation processor.
             */
            public final class VelocityBuildMetadata {
                public static final String PLUGIN_ID = "betterlanbroadcasterx";
                public static final String PLUGIN_NAME = "BetterLANBroadcasterX";
                public static final String VERSION = "$version";
                public static final String DESCRIPTION = "One broadcaster. Every platform. Native Minecraft LAN multicast discovery for Velocity proxies.";

                private VelocityBuildMetadata() {
                }
            }
            """.trimIndent() + "\n",
            Charsets.UTF_8
        )
    }
}

val generatedBuildMetadataDir = layout.buildDirectory.dir("generated/sources/blbxMetadata/java/main")

val generateVelocityBuildMetadata = tasks.register<GenerateVelocityBuildMetadataTask>("generateVelocityBuildMetadata") {
    pluginVersion.set(project.version.toString())
    outputDir.set(generatedBuildMetadataDir)
}

sourceSets.named("main") {
    java.srcDir(generateVelocityBuildMetadata.flatMap { it.outputDir })
}

tasks.named("sourcesJar") {
    dependsOn(generateVelocityBuildMetadata)
}

tasks.jar {
    archiveBaseName.set("BetterLANBroadcasterX-Velocity")
    archiveClassifier.set("thin")
}

val velocityShadowJar = tasks.named<ShadowJar>("shadowJar") {
    archiveBaseName.set("BetterLANBroadcasterX-Velocity")
    archiveClassifier.set("")
    relocate("dev.dejvokep.boostedyaml", "com.betterlanbroadcasterx.libs.boostedyaml")
    relocate("org.bstats", "com.betterlanbroadcasterx.libs.bstats")
    exclude(
        "META-INF/*.SF",
        "META-INF/*.DSA",
        "META-INF/*.RSA",
        "META-INF/versions/*/module-info.class",
        "META-INF/maven/**"
    )
}

abstract class VerifyVelocityArtifactTask : DefaultTask() {
    @get:InputFile
    abstract val shadowJarFile: RegularFileProperty

    @get:Input
    abstract val expectedVersion: Property<String>

    @TaskAction
    fun verify() {
        val jarFile = shadowJarFile.get().asFile
        require(jarFile.isFile) { "Velocity Shadow JAR missing: $jarFile" }

        val seen = LinkedHashSet<String>()
        ZipFile(jarFile).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val name = entries.nextElement().name
                require(seen.add(name)) { "Duplicate entry '$name' found in ${jarFile.name}" }
                require(!name.startsWith("dev/dejvokep/")) { "Unrelocated BoostedYAML entry '$name' in ${jarFile.name}" }
                require(!name.startsWith("org/bstats/")) { "Unrelocated bStats entry '$name' in ${jarFile.name}" }
                require(
                    !name.startsWith("com/velocitypowered/") &&
                        !name.startsWith("org/bukkit/") &&
                        !name.startsWith("io/papermc/") &&
                        !name.startsWith("net/kyori/") &&
                        !name.startsWith("org/slf4j/") &&
                        !name.startsWith("com/google/inject/") &&
                        !name.startsWith("org/spongepowered/")
                ) { "Proxy/server API class '$name' shaded into ${jarFile.name}" }
                require(!name.startsWith("META-INF/maven/")) { "Maven metadata '$name' leaked into ${jarFile.name}" }
            }

            val descriptorEntry = zip.getEntry("velocity-plugin.json")
                ?: error("Missing velocity-plugin.json in ${jarFile.name}")
            val descriptorText = zip.getInputStream(descriptorEntry).bufferedReader(Charsets.UTF_8).readText()
            require(descriptorText.contains("\"id\":\"betterlanbroadcasterx\"") || descriptorText.contains("\"id\": \"betterlanbroadcasterx\"")) {
                "velocity-plugin.json missing plugin id: $descriptorText"
            }
            require(descriptorText.contains("\"main\":\"com.betterlanbroadcasterx.velocity.BetterLANBroadcasterXVelocityPlugin\"")
                || descriptorText.contains("\"main\": \"com.betterlanbroadcasterx.velocity.BetterLANBroadcasterXVelocityPlugin\"")) {
                "velocity-plugin.json missing expected entrypoint: $descriptorText"
            }
            require(descriptorText.contains(expectedVersion.get())) {
                "velocity-plugin.json missing expected version '${expectedVersion.get()}': $descriptorText"
            }
            require(seen.any { it.startsWith("com/betterlanbroadcasterx/libs/boostedyaml/") }) {
                "Relocated BoostedYAML classes missing from ${jarFile.name}"
            }
            require(seen.any { it.startsWith("com/betterlanbroadcasterx/libs/bstats/") }) {
                "Relocated bStats classes missing from ${jarFile.name}"
            }
            val languageCount = seen.count { it.startsWith("languages/") && it.endsWith(".yml") }
            require(languageCount == 18) {
                "Expected 18 bundled language catalogs in ${jarFile.name}, found $languageCount"
            }
            require(seen.contains("velocity-default-config.yml")) {
                "Missing velocity-default-config.yml in ${jarFile.name}"
            }
        }
    }
}

val verifyVelocityArtifact = tasks.register<VerifyVelocityArtifactTask>("verifyVelocityArtifact") {
    group = "verification"
    description = "Verifies Velocity Shadow JAR descriptor, relocation, languages, and absence of shaded proxy APIs."
    dependsOn(velocityShadowJar)
    shadowJarFile.set(velocityShadowJar.flatMap { it.archiveFile })
    expectedVersion.set(project.version.toString())
}

tasks.assemble {
    dependsOn(velocityShadowJar)
}

tasks.check {
    dependsOn(verifyVelocityArtifact)
}
