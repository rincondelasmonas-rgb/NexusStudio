package com.nexus.studio.feature.home

import android.os.Build
import com.nexus.studio.core.common.FrameRate
import com.nexus.studio.export.CapabilityProbe
import com.nexus.studio.export.EncoderSupport
import com.nexus.studio.project.OpenResult
import com.nexus.studio.project.ProjectRepository
import com.nexus.studio.project.ProjectSummary
import com.nexus.studio.project.Resolution
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DeviceInfo(val model: String, val androidVersion: String)

data class HomeUiState(
    val loading: Boolean = true,
    val projects: List<ProjectSummary> = emptyList(),
    val device: DeviceInfo? = null,
    val encoders: List<EncoderSupport> = emptyList(),
    /** Aviso para mostrar una vez (errores, confirmaciones). */
    val message: String? = null,
)

/**
 * Lógica de la pantalla de inicio: biblioteca de proyectos y datos del dispositivo.
 * Debe crearse y usarse desde el hilo principal; el trabajo pesado va a [workDispatcher].
 */
class HomeController(
    private val repository: ProjectRepository,
    private val capabilityProbe: CapabilityProbe,
    private val workDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    init {
        refresh()
        scope.launch {
            val encoders = withContext(workDispatcher) {
                runCatching { capabilityProbe.probe() }.getOrDefault(emptyList())
            }
            _state.update { it.copy(device = readDeviceInfo(), encoders = encoders) }
        }
    }

    fun refresh() {
        scope.launch {
            try {
                val projects = withContext(workDispatcher) { repository.list() }
                _state.update { it.copy(loading = false, projects = projects) }
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, message = "No se pudo leer la lista de proyectos") }
            }
        }
    }

    /** Crea el proyecto y avisa con su id para abrirlo. */
    fun create(name: String, resolution: Resolution, frameRate: FrameRate, onCreated: (String) -> Unit) {
        scope.launch {
            try {
                val project = withContext(workDispatcher) { repository.create(name, resolution, frameRate) }
                onCreated(project.id)
            } catch (e: Exception) {
                _state.update { it.copy(message = "No se pudo crear el proyecto") }
            }
        }
    }

    fun rename(id: String, newName: String) {
        scope.launch {
            val result = withContext(workDispatcher) {
                try {
                    when (val opened = repository.open(id)) {
                        is OpenResult.Opened -> {
                            repository.save(opened.project.copy(name = newName))
                            null
                        }
                        is OpenResult.Recovered -> {
                            repository.save(opened.project.copy(name = newName))
                            null
                        }
                        else -> "No se pudo renombrar: el proyecto no se puede abrir"
                    }
                } catch (e: Exception) {
                    "No se pudo renombrar el proyecto"
                }
            }
            if (result != null) _state.update { it.copy(message = result) }
            refresh()
        }
    }

    fun delete(id: String) {
        scope.launch {
            try {
                withContext(workDispatcher) { repository.delete(id) }
            } catch (e: Exception) {
                _state.update { it.copy(message = "No se pudo eliminar el proyecto") }
            }
            refresh()
        }
    }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    fun close() = scope.cancel()

    private fun readDeviceInfo(): DeviceInfo {
        val maker = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
        return DeviceInfo(
            model = "$maker ${Build.MODEL}",
            androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        )
    }
}
