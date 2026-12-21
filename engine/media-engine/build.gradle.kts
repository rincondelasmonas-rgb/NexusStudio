plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.nexus.studio.media"
}

dependencies {
    api(project(":core:core-common"))
    api(project(":core:core-files"))
    api(project(":engine:project-engine"))
    implementation(libs.coroutines.core)

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
}
