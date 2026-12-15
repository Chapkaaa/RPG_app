package liferpg

import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

class AndroidLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.android.library")
        extensions.configure<LibraryExtension> {
            namespace = androidNamespace()
            compileSdk = Sdk.COMPILE
            defaultConfig {
                minSdk = Sdk.MIN
                consumerProguardFiles("consumer-rules.pro")
            }
            compileOptions {
                sourceCompatibility = Sdk.JAVA
                targetCompatibility = Sdk.JAVA
            }
            testOptions { unitTests.isReturnDefaultValues = true }
            lint {
                targetSdk = Sdk.TARGET
                // androidx lint jars built against an older lint API; not our code.
                disable += "ObsoleteLintCustomCheck"
                // "a newer version exists" checks go red whenever a library ships, with no code change:
                // upgrades are a deliberate step of their own, not a lint failure.
                disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
                warningsAsErrors = true
                abortOnError = true
            }
        }
        configureKotlin()
        dependencies {
            add("testImplementation", libs.lib("junit"))
            add("testImplementation", libs.lib("truth"))
            add("testImplementation", libs.lib("kotlinx-coroutines-test"))
        }
    }
}
