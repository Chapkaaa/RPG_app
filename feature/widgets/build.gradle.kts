plugins {
    alias(libs.plugins.liferpg.android.feature)
}

dependencies {
    implementation(project(":feature:hero"))
    implementation(libs.glance.appwidget)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
}
