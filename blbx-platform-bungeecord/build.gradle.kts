import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import org.gradle.api.DefaultTask
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.TaskAction
import java.util.zip.ZipFile

plugins {
    java
    alias(libs.plugins.shadow)
}

description = "BungeeCord and Waterfall (legacy) proxy adapter for BetterLANBroadcasterX (BLBX)"

repositories {
    maven("https://libraries.minecraft.net/")
}

dependencies {
    implementation(project(":blbx-core"))
    implementation(libs.bstats.bungeecord)
    compileOnly(libs.bungeecord.api)

    testImplementation(libs.bungeecord.api)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.mockito.core)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.processResources {
    val props = mapOf("version" to project.version.toString())
    inputs.properties(props)
    filteringCharset = "UTF-8"
    filesMatching("bungee.yml") {
        expand(props)
    }
}

tasks.jar {
    archiveBaseName.set("BetterLANBroadcasterX-Bungee")
    archiveClassifier.set("thin")
}

val bungeeShadowJar = tasks.named<ShadowJar>("shadowJar") {
    archiveBaseName.set("BetterLANBroadcasterX-Bungee")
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

abstract class VerifyBungeeArtifactTask : DefaultTask() {
    @get:InputFile
    abstract val shadowJarFile: RegularFileProperty

    @get:Input
    abstract val expectedVersion: Property<String>

    @TaskAction
    fun verify() {
        val jarFile = shadowJarFile.get().asFile
        require(jarFile.isFile) { "BungeeCord Shadow JAR missing: $jarFile" }

        val seen = LinkedHashSet<String>()
        ZipFile(jarFile).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val name = entries.nextElement().name
                require(seen.add(name)) { "Duplicate entry '$name' in ${jarFile.name}" }
                require(!name.startsWith("dev/dejvokep/")) { "Unrelocated BoostedYAML entry '$name' in ${jarFile.name}" }
                require(!name.startsWith("org/bstats/")) { "Unrelocated bStats entry '$name' in ${jarFile.name}" }
                require(
                    !name.startsWith("net/md_5/") &&
                        !name.startsWith("org/bukkit/") &&
                        !name.startsWith("io/papermc/") &&
                        !name.startsWith("com/velocitypowered/") &&
                        !name.startsWith("org/spongepowered/")
                ) { "Proxy/server API class '$name' shaded into ${jarFile.name}" }
                require(!name.startsWith("META-INF/maven/")) { "Maven metadata '$name' leaked into ${jarFile.name}" }
            }

            val bungeeYmlEntry = zip.getEntry("bungee.yml")
                ?: error("Missing bungee.yml in ${jarFile.name}")
            val bungeeYmlText = zip.getInputStream(bungeeYmlEntry).bufferedReader(Charsets.UTF_8).readText()
            require(bungeeYmlText.contains("com.betterlanbroadcasterx.bungee.BetterLANBroadcasterXBungeePlugin")) {
                "bungee.yml missing expected entrypoint"
            }
            require(bungeeYmlText.contains(expectedVersion.get())) {
                "bungee.yml missing expected version '${expectedVersion.get()}'"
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
            require(seen.contains("bungee-default-config.yml")) {
                "Missing bungee-default-config.yml in ${jarFile.name}"
            }
        }
    }
}

val verifyBungeeArtifact = tasks.register<VerifyBungeeArtifactTask>("verifyBungeeArtifact") {
    group = "verification"
    description = "Verifies BungeeCord/Waterfall Shadow JAR descriptor, relocation, languages, and absence of proxy APIs."
    dependsOn(bungeeShadowJar)
    shadowJarFile.set(bungeeShadowJar.flatMap { it.archiveFile })
    expectedVersion.set(project.version.toString())
}

tasks.assemble {
    dependsOn(bungeeShadowJar)
}

tasks.check {
    dependsOn(verifyBungeeArtifact)
}
