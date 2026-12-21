package com.nexus.studio

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.nexus.studio.feature.editor.EditorController
import com.nexus.studio.feature.editor.EditorScreen
import com.nexus.studio.feature.home.HomeController
import com.nexus.studio.feature.home.HomeScreen

/**
 * Navegación de la app: la biblioteca de proyectos o el editor de uno de ellos.
 * Qué proyecto está abierto se recuerda (también tras cambios de configuración),
 * y cada pantalla crea su controlador al entrar y lo cierra al salir.
 */
@Composable
fun NexusApp(container: AppContainer) {
    var openProjectId by rememberSaveable { mutableStateOf<String?>(null) }
    val projectId = openProjectId

    if (projectId == null) {
        val controller = remember {
            HomeController(container.projectRepository, container.capabilityProbe)
        }
        DisposableEffect(controller) { onDispose { controller.close() } }
        HomeScreen(controller = controller, onOpenProject = { openProjectId = it })
    } else {
        BackHandler { openProjectId = null }
        val controller = remember(projectId) {
            EditorController(
                projectId = projectId,
                repository = container.projectRepository,
                importer = container.assetImporter,
                files = container.fileAccess,
                thumbnails = container.thumbnails,
                engine = container.createPlaybackEngine(),
                appScope = container.appScope,
            )
        }
        DisposableEffect(controller) { onDispose { controller.close() } }
        EditorScreen(controller = controller, onBack = { openProjectId = null })
    }
}
