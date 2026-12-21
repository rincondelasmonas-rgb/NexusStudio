package com.nexus.studio.core.database

import com.nexus.studio.core.common.FrameRate
import com.nexus.studio.core.common.TimeUs
import com.nexus.studio.project.ProjectSummary
import com.nexus.studio.project.Resolution
import com.nexus.studio.project.SnapshotKind
import com.nexus.studio.project.StoredDocument
import com.nexus.studio.project.StoredSnapshot
import org.junit.Assert.assertEquals
import org.junit.Test

/** Comprueba que la traducción entre filas de Room y documentos no pierde ni cambia datos. */
class RowMappingTest {

    private val summary = ProjectSummary(
        id = "p1",
        name = "Mi proyecto",
        resolution = Resolution(1920, 1080),
        frameRate = FrameRate.FPS_29_97,
        duration = TimeUs.fromSeconds(42),
        assetCount = 3,
        createdAtMillis = 100L,
        updatedAtMillis = 200L,
    )

    @Test
    fun `un documento sobrevive a ir a la base de datos y volver`() {
        val document = StoredDocument(summary, formatVersion = 1, payload = "{\"a\":1}", checksum = 123456789012L)
        assertEquals(document, document.toRow().toDocument())
    }

    @Test
    fun `la fila de resumen coincide con la del documento`() {
        val document = StoredDocument(summary, 1, "x", 1L)
        val row = document.toRow()
        val light = SummaryRow(
            row.id, row.name, row.width, row.height, row.fpsNum, row.fpsDen,
            row.durationUs, row.assetCount, row.createdAtMillis, row.updatedAtMillis,
        )
        assertEquals(summary, light.toSummary())
    }

    @Test
    fun `una copia de seguridad sobrevive a ir a la base de datos y volver`() {
        val snapshot = StoredSnapshot("p1", 555L, SnapshotKind.BACKUP, 1, "{}", 99L)
        assertEquals(snapshot, snapshot.toRow().toSnapshot())
    }

    @Test
    fun `un tipo de copia desconocido no rompe la lectura`() {
        val row = StoredSnapshot("p1", 1L, SnapshotKind.AUTO, 1, "{}", 1L).toRow().copy(kind = "FUTURO")
        assertEquals(SnapshotKind.AUTO, row.toSnapshot().kind)
    }
}
