import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import org.gradle.api.DefaultTask
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.TaskAction
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.util.zip.ZipFile

plugins {
    java
    alias(libs.plugins.shadow)
}

description = "Unified Bukkit-ecosystem adapter (Bukkit, CraftBukkit, Spigot, Paper, Purpur, and experimental Folia) for BetterLANBroadcasterX (BLBX)"

repositories {
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.extendedclip.com/releases/") {
        content { includeGroup("me.clip") }
    }
}

dependencies {
    implementation(project(":blbx-core"))
    implementation(libs.bstats.bukkit)
    compileOnly(libs.paper.api)
    compileOnly(libs.placeholderapi) { isTransitive = false }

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
    archiveBaseName.set("BetterLANBroadcasterX")
    archiveClassifier.set("thin")
}

val bukkitShadowJar = tasks.named<ShadowJar>("shadowJar") {
    archiveBaseName.set("BetterLANBroadcasterX")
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

abstract class VerifyBukkitArtifactTask : DefaultTask() {
    @get:InputFile
    abstract val shadowJarFile: RegularFileProperty

    @get:Input
    abstract val expectedVersion: Property<String>

    @TaskAction
    fun verify() {
        val jarFile = shadowJarFile.get().asFile
        require(jarFile.isFile) { "Unified Bukkit Shadow JAR missing: $jarFile" }

        val compatPaperPrefix = "com/betterlanbroadcasterx/bukkit/compat/paper/"
        val forbiddenSpigotLinkageTokens = listOf(
            "io/papermc/",
            "com/destroystokyo/",
            "net/kyori/",
            "org/purpurmc/"
        )

        val seen = LinkedHashSet<String>()
        ZipFile(jarFile).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                val name = entry.name
                require(seen.add(name)) { "Duplicate entry '$name' in ${jarFile.name}" }
                require(!name.startsWith("dev/dejvokep/")) { "Unrelocated BoostedYAML entry '$name' in ${jarFile.name}" }
                require(!name.startsWith("org/bstats/")) { "Unrelocated bStats entry '$name' in ${jarFile.name}" }
                require(
                    !name.startsWith("org/bukkit/") &&
                        !name.startsWith("org/spigotmc/") &&
                        !name.startsWith("io/papermc/") &&
                        !name.startsWith("net/kyori/") &&
                        !name.startsWith("me/clip/") &&
                        !name.startsWith("com/velocitypowered/") &&
                        !name.startsWith("net/md_5/") &&
                        !name.startsWith("org/spongepowered/")
                ) { "Server/platform API class '$name' shaded into ${jarFile.name}" }
                require(!name.startsWith("META-INF/maven/")) { "Maven metadata '$name' leaked into ${jarFile.name}" }

                // Enforce strict bytecode isolation: classes outside compat/paper/ must NEVER link
                // to Paper, Adventure, Purpur, or Folia types so standard Bukkit/Spigot servers can
                // load and run this JAR without NoClassDefFoundError or LinkageError.
                if (name.startsWith("com/betterlanbroadcasterx/bukkit/")
                    && name.endsWith(".class")
                    && !name.startsWith(compatPaperPrefix)
                ) {
                    val bytes = zip.getInputStream(entry).readBytes()
                    val utf8Entries = readConstantPoolUtf8Entries(bytes)
                    for (utf8 in utf8Entries) {
                        for (forbidden in forbiddenSpigotLinkageTokens) {
                            require(!utf8.contains(forbidden)) {
                                "Spigot/Bukkit linkage violation: '$name' references '$utf8' (must stay isolated inside $compatPaperPrefix)."
                            }
                        }
                    }
                }
            }

            val pluginYmlEntry = zip.getEntry("plugin.yml")
                ?: error("Missing plugin.yml in ${jarFile.name}")
            val pluginYmlText = zip.getInputStream(pluginYmlEntry).bufferedReader(Charsets.UTF_8).readText()
            require(pluginYmlText.contains("version: '${expectedVersion.get()}'") || pluginYmlText.contains("version: ${expectedVersion.get()}")) {
                "plugin.yml missing expected version '${expectedVersion.get()}'"
            }
            require(pluginYmlText.contains("api-version: '1.18'") || pluginYmlText.contains("api-version: 1.18")) {
                "plugin.yml must target api-version 1.18 for broad Bukkit/Spigot/Paper/Purpur compatibility"
            }
            require(pluginYmlText.lines().any { it.trim() == "folia-supported: true" }) {
                "plugin.yml must declare folia-supported: true for unified Folia scheduler loading"
            }
            require(pluginYmlText.contains("com.betterlanbroadcasterx.bukkit.BetterLANBroadcasterXBukkitPlugin")) {
                "plugin.yml missing expected unified Bukkit entrypoint"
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
            require(seen.contains("bukkit-default-config.yml")) {
                "Missing bukkit-default-config.yml in ${jarFile.name}"
            }
        }
    }

    private fun readConstantPoolUtf8Entries(classBytes: ByteArray): List<String> {
        val result = ArrayList<String>()
        DataInputStream(ByteArrayInputStream(classBytes)).use { input ->
            val magic = input.readInt()
            require(magic == 0xCAFEBABE.toInt()) { "Invalid class file magic" }
            input.readUnsignedShort() // minor
            input.readUnsignedShort() // major
            val cpCount = input.readUnsignedShort()
            var index = 1
            while (index < cpCount) {
                when (val tag = input.readUnsignedByte()) {
                    1 -> result.add(input.readUTF()) // CONSTANT_Utf8
                    3, 4 -> input.skipBytes(4) // Integer, Float
                    5, 6 -> { // Long, Double (occupy 2 slots)
                        input.skipBytes(8)
                        index++
                    }
                    7, 8, 16, 19, 20 -> input.skipBytes(2) // Class, String, MethodType, Module, Package
                    9, 10, 11, 12, 17, 18 -> input.skipBytes(4) // Fieldref, Methodref, InterfaceMethodref, NameAndType, Dynamic, InvokeDynamic
                    15 -> input.skipBytes(3) // MethodHandle
                    else -> error("Unsupported constant pool tag: $tag")
                }
                index++
            }
        }
        return result
    }
}

val verifyBukkitArtifact = tasks.register<VerifyBukkitArtifactTask>("verifyBukkitArtifact") {
    group = "verification"
    description = "Verifies unified Bukkit-family Shadow JAR metadata, relocation, languages, and strict Spigot/Paper bytecode isolation."
    dependsOn(bukkitShadowJar)
    shadowJarFile.set(bukkitShadowJar.flatMap { it.archiveFile })
    expectedVersion.set(project.version.toString())
}

tasks.assemble {
    dependsOn(bukkitShadowJar)
}

tasks.check {
    dependsOn(verifyBukkitArtifact)
}
