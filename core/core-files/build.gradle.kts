plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.nexus.studio.core.files"
}

dependencies {
    api(project(":core:core-common"))
    api(libs.coroutines.core)

    testImplementation(libs.junit)
}
