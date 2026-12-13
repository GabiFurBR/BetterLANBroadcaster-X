import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import org.gradle.api.DefaultTask
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import java.util.zip.ZipFile

plugins {
    java
    alias(libs.plugins.shadow)
}

description = "Paper and Purpur platform adapter (with experimental Folia scheduler) for BetterLANBroadcasterX (BLBX)"

repositories {
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    implementation(project(":blbx-core"))
    compileOnly(libs.paper.api)

    testImplementation(libs.paper.api)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.mockito.core)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.processResources {
    val props = mapOf("version" to project.version.toString())
    inputs.properties(props)
    filteringCharset = "UTF-8"
    filesMatching("plugin.yml") {
        expand(props)
    }
}

tasks.jar {
    archiveBaseName.set("BetterLANBroadcasterX-Paper")
    archiveClassifier.set("thin")
}

val officialShadowJar = tasks.named<ShadowJar>("shadowJar") {
    archiveBaseName.set("BetterLANBroadcasterX-Paper")
    archiveClassifier.set("")
    relocate("dev.dejvokep.boostedyaml", "com.betterlanbroadcasterx.libs.boostedyaml")
    exclude(
        "META-INF/*.SF",
        "META-INF/*.DSA",
        "META-INF/*.RSA",
        "META-INF/versions/*/module-info.class",
        "META-INF/maven/**"
    )
}

// A-03: Dedicated, reproducible experimental Folia homologation artifact.
// Preserves the official Paper/Purpur artifact untouched (without folia-supported: true).
abstract class GenerateFoliaExperimentalPluginYmlTask : DefaultTask() {
    @get:InputFile
    abstract val sourcePluginYml: RegularFileProperty

    @get:Input
    abstract val pluginVersion: Property<String>

    @get:OutputFile
    abstract val outputPluginYml: RegularFileProperty

    @TaskAction
    fun generate() {
        val raw = sourcePluginYml.get().asFile.readText(Charsets.UTF_8)
        val expanded = raw.replace("\${version}", pluginVersion.get())
        val updatedLines = expanded.lines().map { line ->
            if (line.startsWith("description:")) {
                "description: One broadcaster. Every platform. Experimental Folia homologation build — not officially supported or production-certified."
            } else {
                line
            }
        }
        val body = updatedLines.joinToString("\n").trimEnd()
        val withFolia = if (body.contains("folia-supported:")) body + "\n" else body + "\nfolia-supported: true\n"
        val outFile = outputPluginYml.get().asFile
        outFile.parentFile.mkdirs()
        outFile.writeText(withFolia, Charsets.UTF_8)
    }
}

val foliaExperimentalResourcesDir = layout.buildDirectory.dir("generated/folia-experimental-resources")

val generateFoliaExperimentalPluginYml = tasks.register<GenerateFoliaExperimentalPluginYmlTask>("generateFoliaExperimentalPluginYml") {
    sourcePluginYml.set(layout.projectDirectory.file("src/main/resources/plugin.yml"))
    pluginVersion.set(project.version.toString())
    outputPluginYml.set(foliaExperimentalResourcesDir.map { it.file("plugin.yml") })
}

val shadowJarFoliaExperimental = tasks.register<ShadowJar>("shadowJarFoliaExperimental") {
    group = "build"
    description = "Builds the experimental Folia homologation Shadow JAR (Experimental — not officially supported or production-certified)."
    dependsOn(generateFoliaExperimentalPluginYml, tasks.classes)

    archiveBaseName.set("BetterLANBroadcasterX-Paper-Folia-Experimental")
    archiveClassifier.set("")

    from(sourceSets.main.get().output) {
        exclude("plugin.yml")
    }
    from(foliaExperimentalResourcesDir)
    configurations = listOf(project.configurations.runtimeClasspath.get())

    relocate("dev.dejvokep.boostedyaml", "com.betterlanbroadcasterx.libs.boostedyaml")
    exclude(
        "META-INF/*.SF",
        "META-INF/*.DSA",
        "META-INF/*.RSA",
        "META-INF/versions/*/module-info.class",
        "META-INF/maven/**"
    )
}

abstract class VerifyPaperArtifactsTask : DefaultTask() {
    @get:InputFile
    abstract val officialJar: RegularFileProperty

    @get:InputFile
    abstract val foliaExperimentalJar: RegularFileProperty

    @TaskAction
    fun verify() {
        val officialFile = officialJar.get().asFile
        val foliaFile = foliaExperimentalJar.get().asFile
        require(officialFile.isFile) { "Official Paper JAR missing: $officialFile" }
        require(foliaFile.isFile) { "Experimental Folia JAR missing: $foliaFile" }

        val officialEntries = inspectJar(officialFile, expectFoliaFlag = false)
        val foliaEntries = inspectJar(foliaFile, expectFoliaFlag = true)

        require(officialEntries == foliaEntries) {
            val onlyOfficial = officialEntries - foliaEntries
            val onlyFolia = foliaEntries - officialEntries
            "Official and experimental Folia JAR entry sets diverged. onlyOfficial=$onlyOfficial, onlyFolia=$onlyFolia"
        }
    }

    private fun inspectJar(jarFile: java.io.File, expectFoliaFlag: Boolean): Set<String> {
        val seen = LinkedHashSet<String>()
        ZipFile(jarFile).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                val name = entry.name
                require(seen.add(name)) { "Duplicate entry '$name' found in ${jarFile.name}" }
                require(!name.startsWith("dev/dejvokep/")) { "Unrelocated BoostedYAML entry '$name' in ${jarFile.name}" }
                require(
                    !name.startsWith("org/bukkit/") &&
                        !name.startsWith("io/papermc/") &&
                        !name.startsWith("net/kyori/") &&
                        !name.startsWith("org/spigotmc/")
                ) { "Server API class '$name' shaded into ${jarFile.name}" }
            }

            val pluginYmlEntry = zip.getEntry("plugin.yml")
                ?: error("Missing plugin.yml in ${jarFile.name}")
            val pluginYmlText = zip.getInputStream(pluginYmlEntry).bufferedReader(Charsets.UTF_8).readText()
            val hasFoliaFlag = pluginYmlText.lines().any { it.trim() == "folia-supported: true" }
            if (expectFoliaFlag) {
                require(hasFoliaFlag) { "Experimental Folia JAR must declare folia-supported: true in plugin.yml" }
            } else {
                require(!hasFoliaFlag) { "Official Paper JAR must NOT declare folia-supported: true in plugin.yml" }
            }
            require(seen.any { it.startsWith("com/betterlanbroadcasterx/libs/boostedyaml/") }) {
                "Relocated BoostedYAML classes missing from ${jarFile.name}"
            }
        }
        return seen
    }
}

val verifyPaperArtifacts = tasks.register<VerifyPaperArtifactsTask>("verifyPaperArtifacts") {
    group = "verification"
    description = "Verifies official Paper JAR and experimental Folia JAR metadata, relocation, and structural equivalence."
    dependsOn(officialShadowJar, shadowJarFoliaExperimental)
    officialJar.set(officialShadowJar.flatMap { it.archiveFile })
    foliaExperimentalJar.set(shadowJarFoliaExperimental.flatMap { it.archiveFile })
}

tasks.assemble {
    dependsOn(officialShadowJar, shadowJarFoliaExperimental)
}

tasks.check {
    dependsOn(verifyPaperArtifacts)
}
