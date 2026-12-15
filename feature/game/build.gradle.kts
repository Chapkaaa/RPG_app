plugins {
    alias(libs.plugins.liferpg.android.feature)
}

// Neon City: the Game section (character, Dossier, later city, quests, campaign).
dependencies {
    implementation(project(":feature:hero"))
}
