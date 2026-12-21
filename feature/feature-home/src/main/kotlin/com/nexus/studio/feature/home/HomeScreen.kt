package com.nexus.studio.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexus.studio.core.common.Formatters
import com.nexus.studio.core.design.KeyValueRow
import com.nexus.studio.core.design.NexusButton
import com.nexus.studio.core.design.NexusCard
import com.nexus.studio.core.design.NexusChoiceChip
import com.nexus.studio.core.design.NexusIcon
import com.nexus.studio.core.design.NexusIconButton
import com.nexus.studio.core.design.NexusTextButton
import com.nexus.studio.core.design.NoticeBanner
import com.nexus.studio.core.design.SectionTitle
import com.nexus.studio.core.design.Spacing
import com.nexus.studio.export.EncoderSupport
import com.nexus.studio.project.ProjectPresets
import com.nexus.studio.project.ProjectSummary

@Composable
fun HomeScreen(controller: HomeController, onOpenProject: (String) -> Unit) {
    val state by controller.state.collectAsStateWithLifecycle()
    var showCreate by rememberSaveable { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<ProjectSummary?>(null) }
    var deleteTarget by remember { mutableStateOf<ProjectSummary?>(null) }
    val now = remember(state.projects) { System.currentTimeMillis() }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentPadding = PaddingValues(Spacing.Page),
        verticalArrangement = Arrangement.spacedBy(Spacing.Small),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "NEXUS Studio",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Editor de video profesional",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        state.message?.let { message ->
            item { NoticeBanner(text = message, isError = true, onDismiss = controller::dismissMessage) }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.Small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionTitle("Proyectos", modifier = Modifier.weight(1f))
                NexusButton(text = "Nuevo proyecto", onClick = { showCreate = true })
            }
        }

        if (!state.loading && state.projects.isEmpty()) {
            item {
                NexusCard {
                    Text(
                        text = "Aún no hay proyectos",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Crea tu primer proyecto para importar videos y audios y verlos en el reproductor.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        items(state.projects, key = { it.id }) { project ->
            ProjectCard(
                project = project,
                nowMillis = now,
                onOpen = { onOpenProject(project.id) },
                onRename = { renameTarget = project },
                onDelete = { deleteTarget = project },
            )
        }

        item {
            Column(
                modifier = Modifier.padding(top = Spacing.Section),
                verticalArrangement = Arrangement.spacedBy(Spacing.Small),
            ) {
                SectionTitle("Este dispositivo")
                DeviceCard(state)
            }
        }
    }

    if (showCreate) {
        CreateProjectDialog(
            onDismiss = { showCreate = false },
            onCreate = { name, resolution, frameRate ->
                showCreate = false
                controller.create(name, resolution, frameRate, onOpenProject)
            },
        )
    }

    renameTarget?.let { target ->
        RenameDialog(
            initialName = target.name,
            onDismiss = { renameTarget = null },
            onConfirm = { newName ->
                renameTarget = null
                controller.rename(target.id, newName)
            },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            shape = MaterialTheme.shapes.medium,
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("¿Eliminar \"${target.name}\"?") },
            text = {
                Text(
                    "Se borra el proyecto y sus copias de seguridad. Tus videos y audios originales no se tocan.",
                )
            },
            confirmButton = {
                NexusTextButton(
                    text = "Eliminar",
                    destructive = true,
                    onClick = {
                        deleteTarget = null
                        controller.delete(target.id)
                    },
                )
            },
            dismissButton = { NexusTextButton(text = "Cancelar", onClick = { deleteTarget = null }) },
        )
    }
}

@Composable
private fun ProjectCard(
    project: ProjectSummary,
    nowMillis: Long,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Surface(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            modifier = Modifier.padding(start = Spacing.Card, top = 4.dp, bottom = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = project.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = listOf(
                        project.resolution.toString(),
                        Formatters.frameRate(project.frameRate),
                        if (project.assetCount == 1) "1 medio" else "${project.assetCount} medios",
                        Formatters.duration(project.duration),
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Modificado " + Formatters.relative(project.updatedAtMillis, nowMillis),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box {
                NexusIconButton(
                    icon = NexusIcon.More,
                    description = "Más opciones de ${project.name}",
                    onClick = { menuOpen = true },
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("Renombrar") }, onClick = {
                        menuOpen = false
                        onRename()
                    })
                    DropdownMenuItem(text = { Text("Eliminar", color = MaterialTheme.colorScheme.error) }, onClick = {
                        menuOpen = false
                        onDelete()
                    })
                }
            }
        }
    }
}

@Composable
private fun DeviceCard(state: HomeUiState) {
    NexusCard {
        val device = state.device
        if (device == null) {
            Text(
                text = "Detectando capacidades…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            KeyValueRow("Equipo", device.model)
            KeyValueRow("Sistema", device.androidVersion)
            state.encoders.forEach { support ->
                KeyValueRow(label = "Exportar ${support.codec.label}", value = describe(support))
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

@Composable
private fun CreateProjectDialog(
    onDismiss: () -> Unit,
    onCreate: (String, com.nexus.studio.project.Resolution, com.nexus.studio.core.common.FrameRate) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("Mi proyecto") }
    var sizeIndex by rememberSaveable { mutableStateOf(ProjectPresets.shortSides.indexOf(ProjectPresets.defaultShortSide)) }
    var orientationIndex by rememberSaveable { mutableStateOf(0) }
    var fpsIndex by rememberSaveable { mutableStateOf(ProjectPresets.frameRates.indexOf(ProjectPresets.defaultFrameRate)) }

    val orientations = ProjectPresets.Orientation.entries
    val resolution = ProjectPresets.resolution(ProjectPresets.shortSides[sizeIndex], orientations[orientationIndex])
    val frameRate = ProjectPresets.frameRates[fpsIndex]

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.medium,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Nuevo proyecto") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.Card)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(80) },
                    label = { Text("Nombre") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                ChipGroup("Tamaño") {
                    ProjectPresets.shortSides.forEachIndexed { index, side ->
                        NexusChoiceChip(ProjectPresets.shortSideLabel(side), index == sizeIndex, { sizeIndex = index })
                    }
                }
                ChipGroup("Orientación") {
                    orientations.forEachIndexed { index, orientation ->
                        NexusChoiceChip(orientation.label, index == orientationIndex, { orientationIndex = index })
                    }
                }
                ChipGroup("Fotogramas por segundo") {
                    ProjectPresets.frameRates.forEachIndexed { index, rate ->
                        NexusChoiceChip("${rate.num}", index == fpsIndex, { fpsIndex = index })
                    }
                }
                Text(
                    text = "Lienzo $resolution · ${Formatters.frameRate(frameRate)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            NexusTextButton(
                text = "Crear",
                enabled = name.isNotBlank(),
                onClick = { onCreate(name, resolution, frameRate) },
            )
        },
        dismissButton = { NexusTextButton(text = "Cancelar", onClick = onDismiss) },
    )
}

@Composable
private fun ChipGroup(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
        ) {
            content()
        }
    }
}

@Composable
private fun RenameDialog(initialName: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.medium,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Renombrar proyecto") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(80) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            NexusTextButton(text = "Guardar", enabled = name.isNotBlank(), onClick = { onConfirm(name) })
        },
        dismissButton = { NexusTextButton(text = "Cancelar", onClick = onDismiss) },
    )
}
