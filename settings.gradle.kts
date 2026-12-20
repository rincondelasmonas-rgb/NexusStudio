pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "NexusStudio"

include(":app")

// Núcleo compartido
include(":core:core-common")
include(":core:core-design")
include(":core:core-database")
include(":core:core-files")

// Motores (cada uno con una responsabilidad única)
include(":engine:media-engine")
include(":engine:playback-engine")
include(":engine:timeline-engine")
include(":engine:rendering-engine")
include(":engine:audio-engine")
include(":engine:effects-engine")
include(":engine:color-engine")
include(":engine:animation-engine")
include(":engine:export-engine")
include(":engine:project-engine")

// Funciones de cara al usuario
include(":feature:feature-home")
include(":feature:feature-editor")
include(":feature:feature-color")
include(":feature:feature-audio")
include(":feature:feature-export")

// Utilidades de prueba compartidas
include(":testing")
