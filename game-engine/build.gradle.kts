plugins {
    alias(libs.plugins.liferpg.jvm.library)
    alias(libs.plugins.kotlin.serialization)
}

// Pure Kotlin: no Android dependencies allowed here (HANDOFF / spec §4).
dependencies {
    api(libs.kotlinx.serialization.json)
}
