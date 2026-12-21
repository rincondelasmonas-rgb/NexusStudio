package com.nexus.studio

import android.content.Context
import com.nexus.studio.core.database.NexusDatabase
import com.nexus.studio.core.database.RoomProjectDocumentStore
import com.nexus.studio.core.files.ContentResolverFileAccess
import com.nexus.studio.core.files.FileAccess
import com.nexus.studio.export.CapabilityProbe
import com.nexus.studio.export.MediaCodecCapabilityProbe
import com.nexus.studio.media.AndroidMediaProbe
import com.nexus.studio.media.AssetImporter
import com.nexus.studio.media.CachedThumbnailProvider
import com.nexus.studio.media.MediaProbe
import com.nexus.studio.media.ThumbnailProvider
import com.nexus.studio.playback.CompositionPlaybackEngine
import com.nexus.studio.playback.PlaybackEngine
import com.nexus.studio.project.DefaultProjectRepository
import com.nexus.studio.project.ProjectRepository
import com.nexus.studio.rendering.GlCompositor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Contenedor de dependencias de la app. Es el único lugar donde se eligen las
 * implementaciones concretas de las interfaces de los motores; el resto del
 * código solo conoce las interfaces. Se amplía fase a fase.
 */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    /** Ámbito de toda la app: para terminar de guardar aunque la pantalla ya se haya cerrado. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val database: NexusDatabase by lazy { NexusDatabase.create(appContext) }

    val projectRepository: ProjectRepository by lazy {
        DefaultProjectRepository(RoomProjectDocumentStore(database.projectDao()))
    }

    val fileAccess: FileAccess by lazy { ContentResolverFileAccess(appContext) }
    private val mediaProbe: MediaProbe by lazy { AndroidMediaProbe(appContext) }
    val assetImporter: AssetImporter by lazy { AssetImporter(fileAccess, mediaProbe) }
    val thumbnails: ThumbnailProvider by lazy { CachedThumbnailProvider(appContext) }

    val capabilityProbe: CapabilityProbe by lazy { MediaCodecCapabilityProbe() }

    /** Cada pantalla de edición tiene su propio reproductor, que libera al cerrarse. */
    fun createPlaybackEngine(): PlaybackEngine = CompositionPlaybackEngine(appContext, GlCompositor())
}
