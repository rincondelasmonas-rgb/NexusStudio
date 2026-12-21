package com.nexus.studio.feature.editor

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexus.studio.core.design.NexusButton
import com.nexus.studio.core.design.NexusIcon
import com.nexus.studio.core.design.NexusIconButton
import com.nexus.studio.core.design.NexusTextButton
import com.nexus.studio.core.design.Spacing
import com.nexus.studio.project.Asset
import com.nexus.studio.project.SaveState

private val mediaTypes = arrayOf("video/*", "audio/*")

@Composable
fun EditorScreen(controller: EditorController, onBack: () -> Unit) {
    val state by controller.state.collectAsStateWithLifecycle()
    val playback by controller.playback.collectAsStateWithLifecycle()

    var renaming by remember { mutableStateOf(false) }
    var removeTarget by remember { mutableStateOf<Asset?>(null) }
    var relinkTarget by rememberSaveable { mutableStateOf<String?>(null) }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { controller.onBackground() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { controller.refreshAvailability() }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        controller.importFiles(uris.map { it.toString() })
    }
    val relinkLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        val assetId = relinkTarget
        relinkTarget = null
        if (uri != null && assetId != null) controller.relink(assetId, uri.toString())
    }
    val startImport = { importLauncher.launch(mediaTypes) }
    val startRelink = { assetId: String ->
        relinkTarget = assetId
        relinkLauncher.launch(mediaTypes)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        EditorTopBar(
            name = state.project?.name ?: "Proyecto",
            saveState = state.saveState,
            canRename = state.project != null,
            onBack = onBack,
            onRename = { renaming = true },
            onRetrySave = controller::retrySave,
        )

        when {
            state.loading -> CenteredColumn {
                CircularProgressIndicator()
                Text(
                    text = "Abriendo proyecto…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            state.fatalError != null -> CenteredColumn {
                Text(
                    text = state.fatalError.orEmpty(),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                NexusButton(text = "Volver a proyectos", onClick = onBack)
            }

            else -> BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val landscape = maxWidth > maxHeight
                if (landscape) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .weight(1.25f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState())
                                .padding(Spacing.Page),
                        ) {
                            PlayerPanel(state, playback, controller)
                            Spacer(Modifier.height(Spacing.Card))
                            TimelinePanel(state, playback, controller)
                            Spacer(Modifier.height(Spacing.Card))
                            CompositionPanel(state, playback, controller)
                        }
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            contentPadding = PaddingValues(Spacing.Page),
                            verticalArrangement = Arrangement.spacedBy(Spacing.Small),
                        ) {
                            noticeItems(state, controller::dismissNotice)
                            mediaBinItems(state, controller.thumbnails, { startImport() }, controller::select, startRelink, controller::addToTimeline, controller::addAsLayer, { removeTarget = it })
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(Spacing.Page),
                        verticalArrangement = Arrangement.spacedBy(Spacing.Small),
                    ) {
                        noticeItems(state, controller::dismissNotice)
                        item(key = "player") { PlayerPanel(state, playback, controller) }
                        item(key = "timeline") { TimelinePanel(state, playback, controller) }
                        item(key = "composition") { CompositionPanel(state, playback, controller) }
                        mediaBinItems(state, controller.thumbnails, { startImport() }, controller::select, startRelink, controller::addToTimeline, controller::addAsLayer, { removeTarget = it })
                    }
                }
            }
        }
    }

    if (renaming) {
        RenameDialog(
            initialName = state.project?.name.orEmpty(),
            onDismiss = { renaming = false },
            onConfirm = {
                renaming = false
                controller.rename(it)
            },
        )
    }

    removeTarget?.let { asset ->
        val clips = state.project?.clipCountFor(asset.id) ?: 0
        AlertDialog(
            onDismissRequest = { removeTarget = null },
            shape = MaterialTheme.shapes.medium,
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("¿Quitar \"${asset.displayName}\"?") },
            text = {
                Text(
                    buildString {
                        append("Se quita del proyecto. El archivo original no se borra.")
                        if (clips > 0) append(" También se quitarán $clips clips de la línea de tiempo que lo usan.")
                    },
                )
            },
            confirmButton = {
                NexusTextButton(text = "Quitar", destructive = true, onClick = {
                    removeTarget = null
                    controller.removeAsset(asset.id)
                })
            },
            dismissButton = { NexusTextButton(text = "Cancelar", onClick = { removeTarget = null }) },
        )
    }
}

@Composable
private fun EditorTopBar(
    name: String,
    saveState: SaveState,
    canRename: Boolean,
    onBack: () -> Unit,
    onRename: () -> Unit,
    onRetrySave: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NexusIconButton(
            icon = NexusIcon.Back,
            description = "Volver a proyectos",
            onClick = onBack,
            tint = MaterialTheme.colorScheme.onSurface,
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(enabled = canRename, onClick = onRename)
                .padding(vertical = 6.dp),
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val failed = saveState is SaveState.Failed
            Text(
                text = when (saveState) {
                    SaveState.Saved -> "Guardado"
                    SaveState.Pending -> "Cambios sin guardar…"
                    SaveState.Saving -> "Guardando…"
                    is SaveState.Failed -> "No se pudo guardar · toca para reintentar"
                },
                modifier = if (failed) Modifier.clickable(onClick = onRetrySave) else Modifier,
                style = MaterialTheme.typography.bodySmall,
                color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CenteredColumn(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(Spacing.Page),
        verticalArrangement = Arrangement.spacedBy(Spacing.Card, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        content()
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
