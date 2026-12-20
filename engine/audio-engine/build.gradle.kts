plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.nexus.studio.audio"
}

dependencies {
    api(project(":core:core-common"))
}
