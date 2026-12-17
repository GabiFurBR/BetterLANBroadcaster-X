plugins {
    `java-library`
}

description = "Platform-independent core for BetterLANBroadcasterX (BLBX)"

tasks.test {
    // Same setting NeoForge uses, so IPv4 sockets are always tested under the strictest conditions.
    jvmArgs("-Djava.net.preferIPv6Addresses=system")
}

dependencies {
    implementation(libs.boosted.yaml)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}
