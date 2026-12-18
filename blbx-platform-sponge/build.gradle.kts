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

description = "SpongeAPI 10 platform adapter for BetterLANBroadcasterX (BLBX)"

repositories {
    maven("https://repo.spongepowered.org/repository/maven-public/")
}

dependencies {
    implementation(project(":blbx-core"))
    implementation(libs.bstats.sponge)
    compileOnly(libs.sponge.api)

    testImplementation(libs.sponge.api)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.mockito.core)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.processResources {
    val props = mapOf("version" to project.version.toString())
    inputs.properties(props)
    filteringCharset = "UTF-8"
    filesMatching("META-INF/sponge_plugins.json") {
        expand(props)
    }
}

tasks.jar {
    archiveBaseName.set("BetterLANBroadcasterX-Sponge")
    archiveClassifier.set("thin")
}

val spongeShadowJar = tasks.named<ShadowJar>("shadowJar") {
    archiveBaseName.set("BetterLANBroadcasterX-Sponge")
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

abstract class VerifySpongeArtifactTask : DefaultTask() {
    @get:InputFile
    abstract val shadowJarFile: RegularFileProperty

    @get:Input
    abstract val expectedVersion: Property<String>

    @TaskAction
    fun verify() {
        val jarFile = shadowJarFile.get().asFile
        require(jarFile.isFile) { "Sponge Shadow JAR missing: $jarFile" }

        val seen = LinkedHashSet<String>()
        ZipFile(jarFile).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val name = entries.nextElement().name
                require(seen.add(name)) { "Duplicate entry '$name' in ${jarFile.name}" }
                require(!name.startsWith("dev/dejvokep/")) { "Unrelocated BoostedYAML entry '$name' in ${jarFile.name}" }
                require(!name.startsWith("org/bstats/")) { "Unrelocated bStats entry '$name' in ${jarFile.name}" }
                require(
                    !name.startsWith("org/spongepowered/") &&
                        !name.startsWith("org/bukkit/") &&
                        !name.startsWith("io/papermc/") &&
                        !name.startsWith("com/velocitypowered/") &&
                        !name.startsWith("net/md_5/") &&
                        !name.startsWith("net/kyori/") &&
                        !name.startsWith("org/apache/logging/")
                ) { "Server/platform API class '$name' shaded into ${jarFile.name}" }
                require(!name.startsWith("META-INF/maven/")) { "Maven metadata '$name' leaked into ${jarFile.name}" }
            }

            val descriptorEntry = zip.getEntry("META-INF/sponge_plugins.json")
                ?: error("Missing META-INF/sponge_plugins.json in ${jarFile.name}")
            val descriptorText = zip.getInputStream(descriptorEntry).bufferedReader(Charsets.UTF_8).readText()
            require(descriptorText.contains("\"id\": \"betterlanbroadcasterx\"")) {
                "META-INF/sponge_plugins.json missing plugin id"
            }
            require(descriptorText.contains("com.betterlanbroadcasterx.sponge.BetterLANBroadcasterXSpongePlugin")) {
                "META-INF/sponge_plugins.json missing entrypoint"
            }
            require(descriptorText.contains(expectedVersion.get())) {
                "META-INF/sponge_plugins.json missing expected version '${expectedVersion.get()}'"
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
            require(seen.contains("sponge-default-config.yml")) {
                "Missing sponge-default-config.yml in ${jarFile.name}"
            }
        }
    }
}

val verifySpongeArtifact = tasks.register<VerifySpongeArtifactTask>("verifySpongeArtifact") {
    group = "verification"
    description = "Verifies Sponge Shadow JAR metadata, relocation, languages, and absence of Sponge/server APIs."
    dependsOn(spongeShadowJar)
    shadowJarFile.set(spongeShadowJar.flatMap { it.archiveFile })
    expectedVersion.set(project.version.toString())
}

tasks.assemble {
    dependsOn(spongeShadowJar)
}

tasks.check {
    dependsOn(verifySpongeArtifact)
}
