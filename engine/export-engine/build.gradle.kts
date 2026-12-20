plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.nexus.studio.export"
}

dependencies {
    api(project(":core:core-common"))
    api(libs.coroutines.core)
}
