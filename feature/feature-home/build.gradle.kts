plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.nexus.studio.feature.home"
}

dependencies {
    implementation(project(":core:core-common"))
    implementation(project(":core:core-design"))
    implementation(project(":engine:export-engine"))
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.coroutines.core)
}
