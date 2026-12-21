package com.nexus.studio.project

import com.nexus.studio.core.common.FrameRate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultProjectRepositoryTest {

    private val clock = FakeClock()
    private val store = InMemoryStore()
    private val repository = DefaultProjectRepository(store, ProjectCodec(), clock, SequentialIds(), keepSnapshots = 3)

    private suspend fun createSample(name: String = "Prueba"): Project =
        repository.create(name, Resolution(1920, 1080), FrameRate.FPS_30)

    @Test
    fun `un proyecto nuevo se guarda con una pista de video y una de audio`() = runTest {
        val project = createSample()
        assertEquals("p1", project.id)
        assertEquals(listOf("v1", "a1"), project.timeline.tracks.map { it.id })
        assertEquals(1, repository.list().size)
    }

    @Test
    fun `abrir devuelve exactamente lo guardado`() = runTest {
        val project = createSample()
        val opened = repository.open(project.id)
        assertTrue(opened is OpenResult.Opened)
        assertEquals(project, (opened as OpenResult.Opened).project)
    }

    @Test
    fun `abrir un id que no existe devuelve NotFound`() = runTest {
        assertEquals(OpenResult.NotFound, repository.open("nada"))
    }

    @Test
    fun `el nombre vacio o con espacios se limpia`() = runTest {
        assertEquals("Proyecto sin nombre", createSample("   ").name)
        assertEquals("Hola", createSample("  Hola  ").name)
        assertEquals(80, createSample("x".repeat(200)).name.length)
    }

    @Test
    fun `guardar actualiza la fecha de modificacion`() = runTest {
        val project = createSample()
        clock.advance(5_000)
        val saved = repository.save(project.copy(name = "Cambiado"))
        assertEquals(clock.now, saved.updatedAtMillis)
        assertEquals("Cambiado", (repository.open(project.id) as OpenResult.Opened).project.name)
    }

    @Test
    fun `la biblioteca muestra primero lo ultimo modificado`() = runTest {
        val a = createSample("A")
        clock.advance(1_000)
        val b = createSample("B")
        clock.advance(1_000)
        repository.save(a)
        assertEquals(listOf(a.id, b.id), repository.list().map { it.id })
    }

    @Test
    fun `el resumen refleja medios y duracion`() = runTest {
        val project = Samples.project(id = "x")
        repository.save(project)
        val summary = repository.list().single()
        assertEquals(2, summary.assetCount)
        assertEquals(project.timeline.duration, summary.duration)
        assertEquals(Resolution(1920, 1080), summary.resolution)
    }

    @Test
    fun `si el guardado principal esta dañado se recupera la copia de seguridad`() = runTest {
        val project = createSample()
        clock.advance(1_000)
        val good = repository.save(project.copy(name = "Version buena"), SnapshotKind.BACKUP)
        clock.advance(1_000)
        repository.save(project.copy(name = "Version rota"))

        // Se daña el guardado principal, no la copia.
        val doc = store.documents.getValue(project.id)
        store.documents[project.id] = doc.copy(payload = doc.payload.replace("Version rota", "Version ROTA"))

        val result = repository.open(project.id)
        assertTrue(result is OpenResult.Recovered)
        result as OpenResult.Recovered
        assertEquals("Version buena", result.project.name)
        assertEquals(good.updatedAtMillis, result.backupAtMillis)

        // Quedó reparado: la siguiente apertura ya es normal.
        assertTrue(repository.open(project.id) is OpenResult.Opened)
    }

    @Test
    fun `se salta una copia dañada y se usa la siguiente valida`() = runTest {
        val project = createSample()
        clock.advance(1_000)
        repository.save(project.copy(name = "Vieja buena"), SnapshotKind.BACKUP)
        clock.advance(1_000)
        repository.save(project.copy(name = "Nueva rota"), SnapshotKind.AUTO)
        clock.advance(1_000)
        repository.save(project.copy(name = "Principal"))

        val snaps = store.snapshotsById.getValue(project.id)
        val newest = snaps.first()
        snaps[0] = newest.copy(payload = "basura")
        val doc = store.documents.getValue(project.id)
        store.documents[project.id] = doc.copy(payload = "{}")

        val result = repository.open(project.id) as OpenResult.Recovered
        assertEquals("Vieja buena", result.project.name)
    }

    @Test
    fun `sin copias validas se informa que no se puede recuperar`() = runTest {
        val project = createSample()
        val doc = store.documents.getValue(project.id)
        store.documents[project.id] = doc.copy(payload = "esto no es json")
        assertTrue(repository.open(project.id) is OpenResult.Unrecoverable)
    }

    @Test
    fun `un proyecto de version futura no se repara ni se toca`() = runTest {
        val project = createSample()
        val future = ProjectCodec(currentVersion = CURRENT_FORMAT_VERSION + 1).encode(project)
        val doc = store.documents.getValue(project.id)
        store.documents[project.id] = doc.copy(formatVersion = future.formatVersion, payload = future.payload, checksum = future.checksum)

        val result = repository.open(project.id)
        assertEquals(OpenResult.Unsupported(CURRENT_FORMAT_VERSION + 1, CURRENT_FORMAT_VERSION), result)
        assertEquals(future.payload, store.documents.getValue(project.id).payload)
    }

    @Test
    fun `solo se conservan las ultimas copias de seguridad`() = runTest {
        val project = createSample()
        repeat(6) {
            clock.advance(1_000)
            repository.save(project, SnapshotKind.AUTO)
        }
        assertEquals(3, store.snapshots(project.id).size)
    }

    @Test
    fun `borrar elimina el proyecto y sus copias`() = runTest {
        val project = createSample()
        repository.save(project, SnapshotKind.BACKUP)
        repository.delete(project.id)
        assertNull(store.documents[project.id])
        assertTrue(store.snapshots(project.id).isEmpty())
        assertTrue(repository.list().isEmpty())
    }
}
