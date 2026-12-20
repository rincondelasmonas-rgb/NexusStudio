plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.nexus.studio.playback"
}

dependencies {
    api(project(":core:core-common"))
    api(project(":engine:timeline-engine"))
    api(libs.coroutines.core)
}
