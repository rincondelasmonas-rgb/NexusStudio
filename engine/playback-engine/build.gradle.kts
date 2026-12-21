plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.nexus.studio.playback"
}

dependencies {
    api(project(":core:core-common"))
    api(project(":engine:timeline-engine"))
    api(project(":engine:rendering-engine"))
    api(libs.coroutines.core)
    implementation(libs.coroutines.android)
    implementation(libs.media3.exoplayer)

    testImplementation(libs.junit)
}
