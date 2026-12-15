package liferpg

import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

class AndroidApplicationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.android.application")
        extensions.configure<ApplicationExtension> {
            compileSdk = Sdk.COMPILE
            defaultConfig {
                minSdk = Sdk.MIN
                targetSdk = Sdk.TARGET
                testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
            }
            compileOptions {
                sourceCompatibility = Sdk.JAVA
                targetCompatibility = Sdk.JAVA
            }
            testOptions { unitTests.isReturnDefaultValues = true }
            lint {
                disable += "ObsoleteLintCustomCheck"
                // "a newer version exists" checks go red whenever a library ships, with no code change:
                // upgrades are a deliberate step of their own, not a lint failure.
                disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
                warningsAsErrors = true
                abortOnError = true
            }
        }
        configureKotlin()
    }
}
