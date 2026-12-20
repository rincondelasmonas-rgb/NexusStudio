plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.nexus.studio.feature.color"
}

dependencies {
    implementation(project(":core:core-design"))
    implementation(project(":engine:color-engine"))
}
