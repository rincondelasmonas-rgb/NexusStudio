plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(project(":core:core-common"))
    testImplementation(libs.junit)
}
