plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.nexus.studio.core.database"
}

ksp {
    // Room guarda aquí una copia del esquema de cada versión; sirve para probar las migraciones.
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    api(project(":engine:project-engine"))
    implementation(libs.room.runtime)
    ksp(libs.room.compiler)

    testImplementation(libs.junit)
}
