pluginManagement {
    repositories {
        gradlePluginPortal()
        maven("https://maven.fabricmc.net/") {
            content { includeGroupByRegex("net\\.fabricmc.*") }
        }
    }
}

rootProject.name = "BetterLANBroadcasterX"

include(":blbx-core")
include(":blbx-platform-bukkit")
include(":blbx-platform-velocity")
include(":blbx-platform-bungeecord")
include(":blbx-platform-sponge")
include(":blbx-platform-fabric")
include(":blbx-platform-neoforge")
