plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(project(":core:core-common"))
    api(project(":engine:timeline-engine"))
    api(libs.coroutines.core)
    testImplementation(libs.junit)
}
