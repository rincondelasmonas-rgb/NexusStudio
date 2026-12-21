plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.nexus.studio.rendering"
}

dependencies {
    api(project(":core:core-common"))
    api(project(":engine:timeline-engine"))
    api(project(":engine:effects-engine"))
}
