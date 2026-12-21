package com.nexus.studio.feature.editor

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexus.studio.core.common.FileAvailability
import com.nexus.studio.core.common.Formatters
import com.nexus.studio.core.design.NexusButton
import com.nexus.studio.core.design.NexusCard
import com.nexus.studio.core.design.NexusIcon
import com.nexus.studio.core.design.NexusIconButton
import com.nexus.studio.core.design.NexusOutlinedButton
import com.nexus.studio.core.design.NoticeBanner
import com.nexus.studio.core.design.SectionTitle
import com.nexus.studio.core.design.Spacing
import com.nexus.studio.core.design.StatusPill
import com.nexus.studio.media.ThumbnailProvider
import com.nexus.studio.project.Asset

/** Avisos al principio de la lista, cada uno con su botón para cerrarlo. */
internal fun LazyListScope.noticeItems(state: EditorUiState, onDismiss: (Long) -> Unit) {
    items(state.notices, key = { "notice-${it.id}" }) { notice ->
        NoticeBanner(text = notice.text, isError = notice.isError, onDismiss = { onDismiss(notice.id) })
    }
}

/** Biblioteca de medios del proyecto: importar, elegir para ver, relocalizar y quitar. */
internal fun LazyListScope.mediaBinItems(
    state: EditorUiState,
    thumbnails: ThumbnailProvider,
    onImport: () -> Unit,
    onSelect: (String) -> Unit,
    onRelink: (String) -> Unit,
    onAddToTimeline: (String) -> Unit,
    onAddAsLayer: (String) -> Unit,
    onRemove: (Asset) -> Unit,
) {
    item(key = "bin-header") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Spacing.Small),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
        ) {
            SectionTitle("Medios", modifier = Modifier.weight(1f))
            if (state.importing) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Text(
                    text = "Importando…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            NexusButton(text = "Importar", onClick = onImport, enabled = !state.importing)
        }
    }

    val assets = state.project?.assets.orEmpty()
    if (assets.isEmpty()) {
        item(key = "bin-empty") {
            NexusCard {
                Text(
                    text = "Todavía no hay medios",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Toca Importar y elige videos o audios de tu teléfono. Los archivos originales no se copian ni se modifican.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    items(assets, key = { "asset-${it.id}" }) { asset ->
        AssetRow(
            asset = asset,
            availability = state.availability[asset.id],
            selected = asset.id == state.selectedAssetId,
            thumbnails = thumbnails,
            onSelect = { onSelect(asset.id) },
            onRelink = { onRelink(asset.id) },
            onAddToTimeline = { onAddToTimeline(asset.id) },
            onAddAsLayer = { onAddAsLayer(asset.id) },
            onRemove = { onRemove(asset) },
        )
    }
}

@Composable
private fun AssetRow(
    asset: Asset,
    availability: FileAvailability?,
    selected: Boolean,
    thumbnails: ThumbnailProvider,
    onSelect: () -> Unit,
    onRelink: () -> Unit,
    onAddToTimeline: () -> Unit,
    onAddAsLayer: () -> Unit,
    onRemove: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val problem = availability != null && availability != FileAvailability.AVAILABLE

    Surface(
        onClick = onSelect,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        ),
    ) {
        Row(
            modifier = Modifier.padding(Spacing.Small),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.Small),
        ) {
            Thumbnail(asset, thumbnails)

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = asset.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = details(asset),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.Small), verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(
                        text = if (asset.hasVideo) "Video" else "Audio",
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (problem) {
                        StatusPill(
                            text = if (availability == FileAvailability.NO_PERMISSION) "Sin permiso" else "Archivo ausente",
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                if (problem) {
                    NexusOutlinedButton(text = "Relocalizar", onClick = onRelink)
                } else {
                    NexusOutlinedButton(text = "Añadir a la línea", onClick = onAddToTimeline)
                    if (asset.hasVideo) NexusOutlinedButton(text = "Añadir como capa", onClick = onAddAsLayer)
                }
            }

            Box {
                NexusIconButton(
                    icon = NexusIcon.More,
                    description = "Más opciones de ${asset.displayName}",
                    onClick = { menuOpen = true },
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Añadir a la línea de tiempo") },
                        enabled = !problem,
                        onClick = {
                            menuOpen = false
                            onAddToTimeline()
                        },
                    )
                    if (asset.hasVideo) {
                        DropdownMenuItem(
                            text = { Text("Añadir como capa encima") },
                            enabled = !problem,
                            onClick = {
                                menuOpen = false
                                onAddAsLayer()
                            },
                        )
                    }
                    DropdownMenuItem(text = { Text("Relocalizar archivo") }, onClick = {
                        menuOpen = false
                        onRelink()
                    })
                    DropdownMenuItem(
                        text = { Text("Quitar del proyecto", color = MaterialTheme.colorScheme.error) },
                        onClick = {
                            menuOpen = false
                            onRemove()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun Thumbnail(asset: Asset, thumbnails: ThumbnailProvider) {
    val bitmap by produceState<Bitmap?>(initialValue = null, asset.id, asset.fingerprint, asset.uri) {
        value = thumbnails.thumbnail(asset)
    }
    Box(
        modifier = Modifier
            .width(96.dp)
            .height(54.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = "Miniatura de ${asset.displayName}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        } else {
            Text(
                text = if (asset.hasVideo) "VIDEO" else "AUDIO",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.6f),
            )
        }
    }
}

private fun details(asset: Asset): String {
    val parts = mutableListOf<String>()
    if (asset.hasVideo && asset.width != null && asset.height != null) {
        parts += "${asset.width}×${asset.height}"
    }
    asset.frameRate?.let { parts += Formatters.frameRate(it) }
    parts += Formatters.duration(asset.duration)
    if (asset.sizeBytes > 0) parts += Formatters.bytes(asset.sizeBytes)
    return parts.joinToString(" · ")
}
