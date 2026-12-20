package com.nexus.studio.feature.home

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexus.studio.export.CapabilityProbe
import com.nexus.studio.export.EncoderSupport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DeviceInfo(val model: String, val androidVersion: String)

data class HomeUiState(
    val loading: Boolean = true,
    val device: DeviceInfo? = null,
    val encoders: List<EncoderSupport> = emptyList(),
)

/**
 * Estado de la pantalla de inicio. Detecta las capacidades reales de
 * codificación del dispositivo fuera del hilo principal.
 */
class HomeViewModel(private val capabilityProbe: CapabilityProbe) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val encoders = withContext(Dispatchers.Default) {
                runCatching { capabilityProbe.probe() }.getOrDefault(emptyList())
            }
            _state.value = HomeUiState(
                loading = false,
                device = readDeviceInfo(),
                encoders = encoders,
            )
        }
    }

    private fun readDeviceInfo(): DeviceInfo {
        val maker = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
        return DeviceInfo(
            model = "$maker ${Build.MODEL}",
            androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        )
    }
}
