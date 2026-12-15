import java.util.Properties

plugins {
    alias(libs.plugins.liferpg.android.application)
    alias(libs.plugins.liferpg.android.compose)
    alias(libs.plugins.liferpg.hilt)
    alias(libs.plugins.kotlin.serialization)
}

val versionProps = Properties().apply { rootProject.file("version.properties").inputStream().use { load(it) } }
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

/** Signing secrets: local.properties locally, environment variables on CI. Never committed. */
fun secret(localKey: String, envKey: String): String? =
    localProps.getProperty(localKey)?.takeIf { it.isNotBlank() } ?: System.getenv(envKey)?.takeIf { it.isNotBlank() }

val keystorePath = secret("liferpg.keystore.path", "LIFERPG_KEYSTORE_PATH")
val hasReleaseSigning = keystorePath != null && rootProject.file(keystorePath).exists()

android {
    namespace = "app.liferpg"

    defaultConfig {
        // Second app ("Neon" build): installs next to the original app.liferpg (DECISIONS 0.7, N1).
        applicationId = "app.liferpg.neon"
        versionCode = versionProps.getProperty("versionCode").toInt()
        versionName = versionProps.getProperty("versionName")
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = rootProject.file(keystorePath!!)
                storePassword = secret("liferpg.keystore.password", "LIFERPG_KEYSTORE_PASSWORD")
                keyAlias = secret("liferpg.key.alias", "LIFERPG_KEY_ALIAS")
                keyPassword = secret("liferpg.key.password", "LIFERPG_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = if (hasReleaseSigning) signingConfigs.getByName("release") else null
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    buildFeatures { buildConfig = true }

    androidResources {
        generateLocaleConfig = true
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/versions/9/OSGI-INF/MANIFEST.MF")
    }
}

dependencies {
    implementation(project(":core:design"))
    implementation(project(":core:data"))
    implementation(project(":feature:hub"))
    implementation(project(":feature:hero"))
    implementation(project(":feature:game"))
    implementation(project(":feature:debug"))
    implementation(project(":feature:habits"))
    implementation(project(":feature:tasks"))
    implementation(project(":feature:finance"))
    implementation(project(":feature:notes"))
    implementation(project(":feature:reminders"))
    implementation(project(":feature:widgets"))
    implementation(project(":feature:stats"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:external_app"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)

    testImplementation(libs.junit)
    testImplementation(libs.truth)
}
