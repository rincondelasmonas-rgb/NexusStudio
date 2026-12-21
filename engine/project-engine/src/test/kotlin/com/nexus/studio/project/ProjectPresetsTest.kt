package com.nexus.studio.project

import com.nexus.studio.project.ProjectPresets.Orientation
import org.junit.Assert.assertEquals
import org.junit.Test

class ProjectPresetsTest {

    @Test
    fun `las resoluciones horizontales son las de siempre`() {
        assertEquals(Resolution(1280, 720), ProjectPresets.resolution(720, Orientation.HORIZONTAL))
        assertEquals(Resolution(1920, 1080), ProjectPresets.resolution(1080, Orientation.HORIZONTAL))
        assertEquals(Resolution(2560, 1440), ProjectPresets.resolution(1440, Orientation.HORIZONTAL))
        assertEquals(Resolution(3840, 2160), ProjectPresets.resolution(2160, Orientation.HORIZONTAL))
    }

    @Test
    fun `vertical y cuadrado`() {
        assertEquals(Resolution(1080, 1920), ProjectPresets.resolution(1080, Orientation.VERTICAL))
        assertEquals(Resolution(1080, 1080), ProjectPresets.resolution(1080, Orientation.SQUARE))
    }

    @Test
    fun `las etiquetas`() {
        assertEquals("720p", ProjectPresets.shortSideLabel(720))
        assertEquals("4K", ProjectPresets.shortSideLabel(2160))
    }
}
