plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.nexus.studio.media"
}

dependencies {
    api(project(":core:core-common"))
    api(project(":core:core-files"))
}
