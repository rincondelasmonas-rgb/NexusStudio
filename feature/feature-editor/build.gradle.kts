plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.nexus.studio.feature.editor"
}

dependencies {
    implementation(project(":core:core-design"))
    implementation(project(":engine:timeline-engine"))
    implementation(project(":engine:playback-engine"))
}
