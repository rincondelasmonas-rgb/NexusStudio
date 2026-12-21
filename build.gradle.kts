import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.LibraryExtension

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
}

// Configuración común de todos los módulos Android: un solo lugar para SDK y Java.
// compileSdk 37.1: lo exigen Compose 1.13, core 1.20 y lifecycle 2.11.
val nexusMinSdk = 26

subprojects {
    plugins.withId("com.android.library") {
        extensions.configure(LibraryExtension::class.java) {
            compileSdk {
                version = release(37) { minorApiLevel = 1 }
            }
            defaultConfig {
                minSdk = nexusMinSdk
            }
            compileOptions {
                sourceCompatibility = JavaVersion.VERSION_17
                targetCompatibility = JavaVersion.VERSION_17
            }
        }
    }
    plugins.withId("com.android.application") {
        extensions.configure(ApplicationExtension::class.java) {
            compileSdk {
                version = release(37) { minorApiLevel = 1 }
            }
            defaultConfig {
                minSdk = nexusMinSdk
            }
            compileOptions {
                sourceCompatibility = JavaVersion.VERSION_17
                targetCompatibility = JavaVersion.VERSION_17
            }
        }
    }
}
