package com.nexus.studio.project

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProjectTest {

    @Test
    fun `quitar un medio tambien quita los clips que lo usaban`() {
        val project = Samples.project()
        assertEquals(2, project.clipCountFor("asset-1"))

        val result = project.withoutAsset("asset-1")

        assertNull(result.asset("asset-1"))
        assertEquals(0, result.clipCountFor("asset-1"))
        assertEquals(1, result.clipCountFor("asset-2"))
        assertEquals(1, result.assets.size)
        // Las pistas se conservan aunque queden vacias.
        assertEquals(3, result.timeline.tracks.size)
    }

    @Test
    fun `withAsset reemplaza por id y conserva el orden`() {
        val project = Samples.project()
        val relinked = Samples.video.copy(uri = "content://otro/lugar.mp4")
        val result = project.withAsset(relinked)
        assertEquals(listOf("asset-1", "asset-2"), result.assets.map { it.id })
        assertEquals("content://otro/lugar.mp4", result.asset("asset-1")!!.uri)
    }

    @Test
    fun `withAsset añade un medio nuevo al final`() {
        val project = Samples.project()
        val extra = Samples.audio.copy(id = "asset-3")
        assertEquals(listOf("asset-1", "asset-2", "asset-3"), project.withAsset(extra).assets.map { it.id })
    }
}
