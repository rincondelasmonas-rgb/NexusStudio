plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(project(":core:core-common"))
    api(project(":engine:animation-engine"))
    testImplementation(libs.junit)
}
