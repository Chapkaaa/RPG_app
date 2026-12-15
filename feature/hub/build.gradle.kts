plugins {
    alias(libs.plugins.liferpg.android.feature)
}

dependencies {
    implementation(project(":feature:hero"))
    implementation(project(":feature:tasks"))
}
