package com.nexus.studio.core.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaFileRulesTest {

    private fun file(name: String?, mime: String?, size: Long? = 1000) =
        FileRef("content://x/$name", name, size, mime)

    @Test
    fun `los tipos de video y audio se aceptan`() {
        assertEquals(MediaFileRules.Verdict.Plausible, MediaFileRules.check(file("a.mp4", "video/mp4")))
        assertEquals(MediaFileRules.Verdict.Plausible, MediaFileRules.check(file("a.m4a", "audio/mp4")))
        assertEquals(MediaFileRules.Verdict.Plausible, MediaFileRules.check(file("a.mp4", "VIDEO/MP4")))
    }

    @Test
    fun `las imagenes y los documentos se rechazan`() {
        assertTrue(MediaFileRules.check(file("foto.jpg", "image/jpeg")) is MediaFileRules.Verdict.Rejected)
        assertTrue(MediaFileRules.check(file("doc.pdf", "application/pdf")) is MediaFileRules.Verdict.Rejected)
    }

    @Test
    fun `un archivo vacio se rechaza aunque el tipo sea valido`() {
        assertTrue(MediaFileRules.check(file("a.mp4", "video/mp4", size = 0)) is MediaFileRules.Verdict.Rejected)
    }

    @Test
    fun `si el proveedor no informa el tipo se mira la extension`() {
        assertEquals(MediaFileRules.Verdict.Plausible, MediaFileRules.check(file("clip.MOV", null)))
        assertEquals(MediaFileRules.Verdict.Plausible, MediaFileRules.check(file("clip.mkv", "application/octet-stream")))
        assertTrue(MediaFileRules.check(file("notas.txt", null)) is MediaFileRules.Verdict.Rejected)
        assertTrue(MediaFileRules.check(file(null, null)) is MediaFileRules.Verdict.Rejected)
    }

    @Test
    fun `un tamaño desconocido no impide importar`() {
        assertEquals(MediaFileRules.Verdict.Plausible, MediaFileRules.check(file("a.mp4", "video/mp4", size = null)))
    }
}
