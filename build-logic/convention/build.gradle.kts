plugins {
    `kotlin-dsl`
}

group = "liferpg.buildlogic"

dependencies {
    compileOnly(libs.android.gradle.plugin)
    compileOnly(libs.kotlin.gradle.plugin)
    compileOnly(libs.compose.gradle.plugin)
    compileOnly(libs.ksp.gradle.plugin)
    compileOnly(libs.hilt.gradle.plugin)
}

gradlePlugin {
    plugins {
        register("androidApplication") {
            id = "liferpg.android.application"
            implementationClass = "liferpg.AndroidApplicationConventionPlugin"
        }
        register("androidLibrary") {
            id = "liferpg.android.library"
            implementationClass = "liferpg.AndroidLibraryConventionPlugin"
        }
        register("androidCompose") {
            id = "liferpg.android.compose"
            implementationClass = "liferpg.AndroidComposeConventionPlugin"
        }
        register("androidFeature") {
            id = "liferpg.android.feature"
            implementationClass = "liferpg.AndroidFeatureConventionPlugin"
        }
        register("hilt") {
            id = "liferpg.hilt"
            implementationClass = "liferpg.HiltConventionPlugin"
        }
        register("jvmLibrary") {
            id = "liferpg.jvm.library"
            implementationClass = "liferpg.JvmLibraryConventionPlugin"
        }
    }
}
