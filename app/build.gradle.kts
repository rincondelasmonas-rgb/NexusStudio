plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.nexus.studio"

    defaultConfig {
        applicationId = "com.nexus.studio"
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
}

dependencies {
    implementation(project(":core:core-common"))
    implementation(project(":core:core-design"))
    implementation(project(":core:core-database"))
    implementation(project(":core:core-files"))

    implementation(project(":engine:media-engine"))
    implementation(project(":engine:playback-engine"))
    implementation(project(":engine:timeline-engine"))
    implementation(project(":engine:rendering-engine"))
    implementation(project(":engine:audio-engine"))
    implementation(project(":engine:effects-engine"))
    implementation(project(":engine:color-engine"))
    implementation(project(":engine:animation-engine"))
    implementation(project(":engine:export-engine"))
    implementation(project(":engine:project-engine"))

    implementation(project(":feature:feature-home"))
    implementation(project(":feature:feature-editor"))
    implementation(project(":feature:feature-color"))
    implementation(project(":feature:feature-audio"))
    implementation(project(":feature:feature-export"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
}
