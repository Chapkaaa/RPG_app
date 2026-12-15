plugins {
    alias(libs.plugins.liferpg.android.library)
    alias(libs.plugins.liferpg.android.compose)
}

dependencies {
    api(platform(libs.compose.bom))
    api(libs.compose.material3)
    api(libs.compose.foundation)
    api(libs.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    testImplementation(libs.kotlinx.serialization.json)
}
