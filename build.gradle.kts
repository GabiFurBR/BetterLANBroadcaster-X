import org.gradle.api.tasks.bundling.AbstractArchiveTask
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.api.tasks.testing.Test
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.gradle.api.tasks.testing.logging.TestLogEvent

plugins {
    base
    alias(libs.plugins.shadow) apply false
}

val mods = setOf("blbx-platform-fabric", "blbx-platform-neoforge")

allprojects {
    group = "com.betterlanbroadcasterx"
    // The mods can be released on their own, because only they have features for the game itself.
    version = if (name in mods) "2.4.1" else "2.4.0"
}

subprojects {
    // Minecraft 26.1+ requires Java 25; everything else supports servers that still run on Java 17.
    val targetJava = if (name in mods) 25 else 17

    repositories {
        mavenCentral()
    }

    plugins.withType<JavaPlugin> {
        // CI uses -PtestJava to run the plugin tests on each Java version that servers still use.
        val testJava = providers.gradleProperty("testJava").map { JavaLanguageVersion.of(it) }
        val toolchains = extensions.getByType<JavaToolchainService>()

        extensions.configure<JavaPluginExtension> {
            sourceCompatibility = JavaVersion.toVersion(targetJava)
            targetCompatibility = JavaVersion.toVersion(targetJava)
            withSourcesJar()
        }

        tasks.withType<JavaCompile>().configureEach {
            options.encoding = "UTF-8"
            options.release.set(targetJava)
            options.compilerArgs.addAll(
                listOf(
                    "-Xlint:all",
                    "-Xlint:-processing"
                )
            )
        }

        tasks.withType<Javadoc>().configureEach {
            options.encoding = "UTF-8"
        }

        tasks.withType<Test>().configureEach {
            useJUnitPlatform()
            if (targetJava == 17 && testJava.isPresent) {
                javaLauncher.set(toolchains.launcherFor { languageVersion.set(testJava) })
            }
            testLogging {
                events(
                    TestLogEvent.PASSED,
                    TestLogEvent.SKIPPED,
                    TestLogEvent.FAILED
                )
                exceptionFormat = TestExceptionFormat.FULL
                showStandardStreams = false
            }
        }

        tasks.withType<AbstractArchiveTask>().configureEach {
            isPreserveFileTimestamps = false
            isReproducibleFileOrder = true
        }
    }
}
