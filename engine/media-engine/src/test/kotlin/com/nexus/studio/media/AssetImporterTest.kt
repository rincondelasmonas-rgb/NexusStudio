package com.nexus.studio.media

import com.nexus.studio.core.common.FileAvailability
import com.nexus.studio.core.common.FrameRate
import com.nexus.studio.core.common.IdGenerator
import com.nexus.studio.core.common.TimeUs
import com.nexus.studio.core.files.FileAccess
import com.nexus.studio.core.files.FileRef
import com.nexus.studio.project.AssetKind
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AssetImporterTest {

    private class FakeFiles(
        private val files: Map<String, FileRef>,
        private val canPersist: Boolean = true,
        private val fingerprints: Map<String, String> = emptyMap(),
    ) : FileAccess {
        val persisted = mutableListOf<String>()
        override suspend fun describe(uri: String): FileRef? = files[uri]
        override fun takePersistablePermission(uri: String): Boolean {
            persisted += uri
            return canPersist
        }
        override suspend fun availability(uri: String): FileAvailability =
            if (uri in files) FileAvailability.AVAILABLE else FileAvailability.MISSING
        override suspend fun fingerprint(uri: String): String? = fingerprints[uri]
    }

    private class FakeProbe(private val result: () -> MediaInfo) : MediaProbe {
        var calls = 0
        override suspend fun probe(file: FileRef): MediaInfo {
            calls++
            return result()
        }
    }

    private val videoInfo = MediaInfo(
        duration = TimeUs.fromSeconds(12),
        videoWidth = 1920,
        videoHeight = 1080,
        frameRate = FrameRate.FPS_29_97,
        videoMime = "video/avc",
        audioMime = "audio/mp4a-latm",
        audioSampleRate = 48_000,
    )

    private val audioInfo = MediaInfo(TimeUs.fromSeconds(30), null, null, null, null, "audio/mpeg", 44_100)

    private val videoFile = FileRef("content://v/1", "clip.mp4", 5_000_000, "video/mp4")
    private val audioFile = FileRef("content://a/1", "tema.mp3", 3_000_000, "audio/mpeg")

    private fun importer(
        files: FakeFiles,
        probe: FakeProbe,
    ) = AssetImporter(files, probe, IdGenerator { "nuevo-id" })

    @Test
    fun `un video valido se importa con todos sus datos`() = runTest {
        val files = FakeFiles(mapOf(videoFile.uri to videoFile), fingerprints = mapOf(videoFile.uri to "5000000:abc"))
        val outcome = importer(files, FakeProbe { videoInfo }).import(videoFile.uri)

        outcome as ImportOutcome.Imported
        val asset = outcome.asset
        assertEquals("nuevo-id", asset.id)
        assertEquals(AssetKind.VIDEO, asset.kind)
        assertEquals("clip.mp4", asset.displayName)
        assertEquals(5_000_000L, asset.sizeBytes)
        assertEquals(TimeUs.fromSeconds(12), asset.duration)
        assertEquals(1920, asset.width)
        assertEquals(FrameRate.FPS_29_97, asset.frameRate)
        assertEquals("5000000:abc", asset.fingerprint)
        assertTrue(outcome.warnings.isEmpty())
        assertEquals(listOf(videoFile.uri), files.persisted)
    }

    @Test
    fun `un audio se importa como audio y sin datos de video`() = runTest {
        val files = FakeFiles(mapOf(audioFile.uri to audioFile), fingerprints = mapOf(audioFile.uri to "x"))
        val outcome = importer(files, FakeProbe { audioInfo }).import(audioFile.uri) as ImportOutcome.Imported
        assertEquals(AssetKind.AUDIO, outcome.asset.kind)
        assertEquals(null, outcome.asset.width)
        assertEquals(false, outcome.asset.hasVideo)
        assertEquals(true, outcome.asset.hasAudio)
    }

    @Test
    fun `un archivo ilegible se rechaza sin leer sus metadatos`() = runTest {
        val probe = FakeProbe { videoInfo }
        val outcome = importer(FakeFiles(emptyMap()), probe).import("content://no/existe")
        assertTrue(outcome is ImportOutcome.Rejected)
        assertEquals(0, probe.calls)
    }

    @Test
    fun `una imagen se rechaza antes de leerla`() = runTest {
        val image = FileRef("content://i/1", "foto.jpg", 1000, "image/jpeg")
        val probe = FakeProbe { videoInfo }
        val outcome = importer(FakeFiles(mapOf(image.uri to image)), probe).import(image.uri)
        outcome as ImportOutcome.Rejected
        assertEquals("foto.jpg", outcome.displayName)
        assertEquals(0, probe.calls)
    }

    @Test
    fun `si la lectura falla se devuelve el motivo para el usuario`() = runTest {
        val probe = FakeProbe {
            throw MediaProbeException(MediaProbeException.Reason.UNREADABLE, "Archivo dañado")
        }
        val outcome = importer(FakeFiles(mapOf(videoFile.uri to videoFile)), probe).import(videoFile.uri)
        outcome as ImportOutcome.Rejected
        assertEquals("Archivo dañado", outcome.reason)
    }

    @Test
    fun `si no se puede recordar el permiso se importa pero con aviso`() = runTest {
        val files = FakeFiles(mapOf(videoFile.uri to videoFile), canPersist = false, fingerprints = mapOf(videoFile.uri to "f"))
        val outcome = importer(files, FakeProbe { videoInfo }).import(videoFile.uri) as ImportOutcome.Imported
        assertEquals(1, outcome.warnings.size)
    }

    @Test
    fun `si no hay huella se importa pero con aviso`() = runTest {
        val files = FakeFiles(mapOf(videoFile.uri to videoFile))
        val outcome = importer(files, FakeProbe { videoInfo }).import(videoFile.uri) as ImportOutcome.Imported
        assertEquals(null, outcome.asset.fingerprint)
        assertEquals(1, outcome.warnings.size)
    }

    @Test
    fun `al relocalizar se conserva el id del medio`() = runTest {
        val files = FakeFiles(mapOf(videoFile.uri to videoFile), fingerprints = mapOf(videoFile.uri to "f"))
        val outcome = importer(files, FakeProbe { videoInfo }).import(videoFile.uri, assetId = "id-original")
        assertEquals("id-original", (outcome as ImportOutcome.Imported).asset.id)
    }

    @Test
    fun `sin nombre se usa el final de la direccion`() = runTest {
        val nameless = FileRef("content://provider/archivo123", null, 100, "video/mp4")
        val files = FakeFiles(mapOf(nameless.uri to nameless), fingerprints = mapOf(nameless.uri to "f"))
        val outcome = importer(files, FakeProbe { videoInfo }).import(nameless.uri) as ImportOutcome.Imported
        assertEquals("archivo123", outcome.asset.displayName)
    }
}
