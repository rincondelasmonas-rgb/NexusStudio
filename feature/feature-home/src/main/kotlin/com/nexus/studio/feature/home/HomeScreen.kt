package com.nexus.studio.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexus.studio.core.design.KeyValueRow
import com.nexus.studio.core.design.NexusCard
import com.nexus.studio.core.design.SectionTitle
import com.nexus.studio.core.design.Spacing
import com.nexus.studio.export.EncoderSupport

@Composable
fun HomeScreen(viewModel: HomeViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    HomeContent(state)
}

@Composable
internal fun HomeContent(state: HomeUiState) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(Spacing.Page),
        verticalArrangement = Arrangement.spacedBy(Spacing.Section),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "NEXUS Studio",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "Editor de video profesional · Fase 1",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(Spacing.Small)) {
            SectionTitle("Proyectos")
            NexusCard {
                Text(
                    text = "Aún no hay proyectos",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "La creación de proyectos y la importación de archivos llegan en la Fase 2.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(Spacing.Small)) {
            SectionTitle("Este dispositivo")
            NexusCard {
                val device = state.device
                if (state.loading || device == null) {
                    Text(
                        text = "Detectando capacidades…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    KeyValueRow("Equipo", device.model)
                    KeyValueRow("Sistema", device.androidVersion)
                    state.encoders.forEach { support ->
                        KeyValueRow(
                            label = "Exportar ${support.codec.label}",
                            value = describe(support),
                        )
                    }
                }
            }
        }
    }
}

private fun describe(support: EncoderSupport): String =
    if (support.isAvailable) {
        support.resolutions.joinToString(" · ") { it.label }
    } else {
        "No disponible por hardware"
    }
