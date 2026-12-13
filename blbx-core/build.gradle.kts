plugins {
    `java-library`
}

description = "Platform-independent core for BetterLANBroadcasterX (BLBX)"

dependencies {
    implementation(libs.boosted.yaml)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}
