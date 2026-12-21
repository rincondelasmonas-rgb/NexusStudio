package com.nexus.studio.project

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProjectSessionTest {

    private val clock = FakeClock()
    private val store = InMemoryStore()
    private val repository = DefaultProjectRepository(store, ProjectCodec(), clock, SequentialIds())

    private suspend fun newProject(): Project =
        repository.create("Base", Resolution(1280, 720), com.nexus.studio.core.common.FrameRate.FPS_30)

    private fun savedName(id: String): String =
        (ProjectCodec().decode(store.documents.getValue(id).payload, null)).name

    @Test
    fun `un cambio se guarda solo despues de la pausa`() = runTest {
        val session = ProjectSession(newProject(), repository, backgroundScope, clock, debounceMillis = 1_500)

        session.update { it.copy(name = "Cambiado") }
        assertEquals(SaveState.Pending, session.saveState.value)

        advanceTimeBy(1_400)
        runCurrent()
        assertEquals("Base", savedName("p1"))

        advanceTimeBy(200)
        runCurrent()
        assertEquals("Cambiado", savedName("p1"))
        assertEquals(SaveState.Saved, session.saveState.value)
    }

    @Test
    fun `muchos cambios seguidos producen un solo guardado`() = runTest {
        var puts = 0
        val countingStore = object : ProjectDocumentStore by store {
            override suspend fun put(document: StoredDocument) {
                puts++
                store.put(document)
            }
        }
        val repo = DefaultProjectRepository(countingStore, ProjectCodec(), clock, SequentialIds())
        val project = repo.create("Base", Resolution(1280, 720), com.nexus.studio.core.common.FrameRate.FPS_30)
        val putsAfterCreate = puts

        val session = ProjectSession(project, repo, backgroundScope, clock, debounceMillis = 1_000)
        repeat(10) { i ->
            session.update { it.copy(name = "Cambio $i") }
            advanceTimeBy(300)
            runCurrent()
        }
        assertEquals(putsAfterCreate, puts)

        advanceTimeBy(1_100)
        runCurrent()
        assertEquals(putsAfterCreate + 1, puts)
        assertEquals("Cambio 9", savedName("p1"))
    }

    @Test
    fun `flush guarda de inmediato`() = runTest {
        val session = ProjectSession(newProject(), repository, backgroundScope, clock, debounceMillis = 60_000)
        session.update { it.copy(name = "Urgente") }
        assertTrue(session.flush())
        assertEquals("Urgente", savedName("p1"))
        assertEquals(SaveState.Saved, session.saveState.value)
    }

    @Test
    fun `flush sin cambios no escribe nada`() = runTest {
        val session = ProjectSession(newProject(), repository, backgroundScope, clock)
        val before = store.documents.getValue("p1")
        assertTrue(session.flush())
        assertEquals(before, store.documents.getValue("p1"))
    }

    @Test
    fun `un fallo de guardado se informa y se reintenta con flush`() = runTest {
        val session = ProjectSession(newProject(), repository, backgroundScope, clock, debounceMillis = 100)
        store.failPuts = true
        session.update { it.copy(name = "Con fallo") }
        advanceTimeBy(200)
        runCurrent()
        assertTrue(session.saveState.value is SaveState.Failed)
        assertEquals("Base", savedName("p1"))

        store.failPuts = false
        assertTrue(session.flush())
        assertEquals("Con fallo", savedName("p1"))
        assertEquals(SaveState.Saved, session.saveState.value)
    }

    @Test
    fun `backup guarda y crea una copia de seguridad`() = runTest {
        val session = ProjectSession(newProject(), repository, backgroundScope, clock)
        session.update { it.copy(name = "Con copia") }
        clock.advance(10)
        assertTrue(session.backup())
        assertEquals(1, store.snapshots("p1").size)
        assertEquals(SnapshotKind.BACKUP, store.snapshots("p1").single().kind)
    }

    @Test
    fun `backup sin cambios no escribe nada ni cambia la fecha`() = runTest {
        val session = ProjectSession(newProject(), repository, backgroundScope, clock)
        val before = store.documents.getValue("p1")
        clock.advance(10_000)
        assertTrue(session.backup())
        assertEquals(before, store.documents.getValue("p1"))
        assertTrue(store.snapshots("p1").isEmpty())
    }

    @Test
    fun `pasado el intervalo se crea una copia automatica`() = runTest {
        val session = ProjectSession(
            newProject(), repository, backgroundScope, clock,
            debounceMillis = 100, autoSnapshotEveryMillis = 10_000,
        )
        session.update { it.copy(name = "Uno") }
        advanceTimeBy(150)
        runCurrent()
        assertTrue(store.snapshots("p1").isEmpty())

        clock.advance(11_000)
        session.update { it.copy(name = "Dos") }
        advanceTimeBy(150)
        runCurrent()
        assertEquals(SnapshotKind.AUTO, store.snapshots("p1").single().kind)
    }

    @Test
    fun `la fecha de modificacion visible se actualiza tras guardar`() = runTest {
        val session = ProjectSession(newProject(), repository, backgroundScope, clock)
        clock.advance(7_000)
        session.update { it.copy(name = "Nuevo") }
        session.flush()
        assertEquals(clock.now, session.project.value.updatedAtMillis)
    }
}
