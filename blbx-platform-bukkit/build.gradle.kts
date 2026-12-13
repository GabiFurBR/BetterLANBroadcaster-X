import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import org.gradle.api.DefaultTask
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.TaskAction
import java.util.zip.ZipFile

plugins {
    java
    alias(libs.plugins.shadow)
}

description = "Bukkit and Spigot platform adapter for BetterLANBroadcasterX (BLBX)"

repositories {
    maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
}

dependencies {
    implementation(project(":blbx-core"))
    compileOnly(libs.spigot.api)
    compileOnly(libs.jetbrains.annotations)

    testImplementation(libs.spigot.api)
    testCompileOnly(libs.jetbrains.annotations)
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
    archiveBaseName.set("BetterLANBroadcasterX-Bukkit-Spigot")
    archiveClassifier.set("thin")
}

val bukkitShadowJar = tasks.named<ShadowJar>("shadowJar") {
    archiveBaseName.set("BetterLANBroadcasterX-Bukkit-Spigot")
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

abstract class VerifyBukkitArtifactTask : DefaultTask() {
    @get:InputFile
    abstract val shadowJarFile: RegularFileProperty

    @TaskAction
    fun verify() {
        val jarFile = shadowJarFile.get().asFile
        require(jarFile.isFile) { "Bukkit/Spigot Shadow JAR missing: $jarFile" }

        val seen = LinkedHashSet<String>()
        ZipFile(jarFile).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val name = entries.nextElement().name
                require(seen.add(name)) { "Duplicate entry '$name' in ${jarFile.name}" }
                require(!name.startsWith("dev/dejvokep/")) { "Unrelocated BoostedYAML entry '$name' in ${jarFile.name}" }
                require(
                    !name.startsWith("org/bukkit/") &&
                        !name.startsWith("org/spigotmc/") &&
                        !name.startsWith("io/papermc/") &&
                        !name.startsWith("net/kyori/") &&
                        !name.startsWith("com/velocitypowered/") &&
                        !name.startsWith("net/md_5/")
                ) { "Server/platform API class '$name' shaded into ${jarFile.name}" }
                require(!name.startsWith("META-INF/maven/")) { "Maven metadata '$name' leaked into ${jarFile.name}" }
            }

            val pluginYmlEntry = zip.getEntry("plugin.yml")
                ?: error("Missing plugin.yml in ${jarFile.name}")
            val pluginYmlText = zip.getInputStream(pluginYmlEntry).bufferedReader(Charsets.UTF_8).readText()
            require(!pluginYmlText.contains("folia-supported")) {
                "Bukkit/Spigot JAR must NEVER declare folia-supported in plugin.yml"
            }
            require(pluginYmlText.contains("com.betterlanbroadcasterx.bukkit.BetterLANBroadcasterXBukkitPlugin")) {
                "plugin.yml missing expected Bukkit entrypoint"
            }
            require(seen.any { it.startsWith("com/betterlanbroadcasterx/libs/boostedyaml/") }) {
                "Relocated BoostedYAML classes missing from ${jarFile.name}"
            }
            val languageCount = seen.count { it.startsWith("languages/") && it.endsWith(".yml") }
            require(languageCount == 18) {
                "Expected 18 bundled language catalogs in ${jarFile.name}, found $languageCount"
            }
            require(seen.contains("bukkit-default-config.yml")) {
                "Missing bukkit-default-config.yml in ${jarFile.name}"
            }
        }
    }
}

val verifyBukkitArtifact = tasks.register<VerifyBukkitArtifactTask>("verifyBukkitArtifact") {
    group = "verification"
    description = "Verifies Bukkit/Spigot Shadow JAR metadata, relocation, languages, and absence of Paper/server APIs."
    dependsOn(bukkitShadowJar)
    shadowJarFile.set(bukkitShadowJar.flatMap { it.archiveFile })
}

tasks.assemble {
    dependsOn(bukkitShadowJar)
}

tasks.check {
    dependsOn(verifyBukkitArtifact)
}
