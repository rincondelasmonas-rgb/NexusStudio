plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.nexus.studio.feature.editor"
}

dependencies {
    implementation(project(":core:core-common"))
    implementation(project(":core:core-design"))
    implementation(project(":core:core-files"))
    implementation(project(":engine:project-engine"))
    implementation(project(":engine:media-engine"))
    implementation(project(":engine:timeline-engine"))
    implementation(project(":engine:playback-engine"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.coroutines.core)
    implementation(libs.coroutines.android)
}
