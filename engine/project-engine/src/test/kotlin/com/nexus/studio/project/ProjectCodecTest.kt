package com.nexus.studio.project

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ProjectCodecTest {

    private val codec = ProjectCodec()

    private inline fun <reified T : Throwable> assertThrows(block: () -> Unit): T {
        try {
            block()
        } catch (e: Throwable) {
            if (e is T) return e
            throw e
        }
        fail("Se esperaba ${T::class.simpleName}")
        throw IllegalStateException()
    }

    /** Cambia el JSON del proyecto con [edit] y devuelve el texto nuevo (sin comprobar la suma). */
    private fun tamper(payload: String, edit: (JsonObject) -> JsonObject): String =
        Json.encodeToString(JsonObject.serializer(), edit(Json.parseToJsonElement(payload).jsonObject))

    @Test
    fun `un proyecto completo sobrevive a guardar y leer`() {
        val original = Samples.project()
        val encoded = codec.encode(original)
        assertEquals(original, codec.decode(encoded.payload, encoded.checksum))
    }

    @Test
    fun `los medios sin datos de video se conservan sin inventar valores`() {
        val encoded = codec.encode(Samples.project())
        val decoded = codec.decode(encoded.payload, encoded.checksum)
        val audio = decoded.asset("asset-2")!!
        assertEquals(null, audio.width)
        assertEquals(null, audio.frameRate)
        assertEquals(false, audio.hasVideo)
        assertEquals(true, audio.hasAudio)
    }

    @Test
    fun `la fraccion de fotogramas se guarda exacta`() {
        val encoded = codec.encode(Samples.project())
        val decoded = codec.decode(encoded.payload, encoded.checksum)
        assertEquals(com.nexus.studio.core.common.FrameRate.FPS_29_97, decoded.asset("asset-1")!!.frameRate)
    }

    @Test
    fun `un texto alterado se detecta por la suma de verificacion`() {
        val encoded = codec.encode(Samples.project())
        val altered = encoded.payload.replace("Mi proyecto", "Otro nombre")
        assertThrows<CorruptProjectException> { codec.decode(altered, encoded.checksum) }
    }

    @Test
    fun `un texto que no es JSON se rechaza`() {
        assertThrows<CorruptProjectException> { codec.decode("esto no es json {{{", null) }
        assertThrows<CorruptProjectException> { codec.decode("[1,2,3]", null) }
        assertThrows<CorruptProjectException> { codec.decode("", null) }
    }

    @Test
    fun `un proyecto sin version de formato se rechaza`() {
        val payload = tamper(codec.encode(Samples.project()).payload) { JsonObject(it - "formatVersion") }
        assertThrows<CorruptProjectException> { codec.decode(payload, null) }
    }

    @Test
    fun `un proyecto de una version futura no se toca`() {
        val payload = tamper(codec.encode(Samples.project()).payload) {
            JsonObject(it + ("formatVersion" to JsonPrimitive(CURRENT_FORMAT_VERSION + 5)))
        }
        val error = assertThrows<UnsupportedFormatVersionException> { codec.decode(payload, null) }
        assertEquals(CURRENT_FORMAT_VERSION + 5, error.found)
        assertEquals(CURRENT_FORMAT_VERSION, error.supported)
    }

    @Test
    fun `un clip que apunta a un medio inexistente se considera dañado`() {
        val payload = tamper(codec.encode(Samples.project()).payload) { root ->
            val tracks = root["tracks"]!!.jsonArray.map { track ->
                val obj = track.jsonObject
                val clips = obj["clips"]!!.jsonArray.map { clip ->
                    val c = clip.jsonObject
                    if (c["id"] == JsonPrimitive("c1")) JsonObject(c + ("assetId" to JsonPrimitive("no-existe"))) else c
                }
                JsonObject(obj + ("clips" to JsonArray(clips)))
            }
            JsonObject(root + ("tracks" to JsonArray(tracks)))
        }
        assertThrows<CorruptProjectException> { codec.decode(payload, null) }
    }

    @Test
    fun `un rango de tiempo invertido se considera dañado`() {
        val payload = tamper(codec.encode(Samples.project()).payload) { root ->
            val tracks = root["tracks"]!!.jsonArray.map { track ->
                val obj = track.jsonObject
                val clips = obj["clips"]!!.jsonArray.map { clip ->
                    val c = clip.jsonObject
                    if (c["id"] == JsonPrimitive("c1")) JsonObject(c + ("endUs" to JsonPrimitive(-1L))) else c
                }
                JsonObject(obj + ("clips" to JsonArray(clips)))
            }
            JsonObject(root + ("tracks" to JsonArray(tracks)))
        }
        assertThrows<CorruptProjectException> { codec.decode(payload, null) }
    }

    @Test
    fun `una resolucion invalida se considera dañada`() {
        val payload = tamper(codec.encode(Samples.project()).payload) {
            JsonObject(it + ("width" to JsonPrimitive(0)))
        }
        assertThrows<CorruptProjectException> { codec.decode(payload, null) }
    }

    @Test
    fun `un tipo de pista desconocido se considera dañado`() {
        val payload = codec.encode(Samples.project()).payload.replace("\"type\":\"AUDIO\"", "\"type\":\"HOLOGRAMA\"")
        assertThrows<CorruptProjectException> { codec.decode(payload, null) }
    }

    @Test
    fun `los campos desconocidos se ignoran`() {
        val payload = tamper(codec.encode(Samples.project()).payload) {
            JsonObject(it + ("campoNuevo" to JsonPrimitive("hola")))
        }
        assertEquals(Samples.project(), codec.decode(payload, null))
    }

    @Test
    fun `las migraciones se aplican en cadena hasta la version actual`() {
        // Un proyecto guardado con la version 1...
        val v1 = ProjectCodec(currentVersion = 1).encode(Samples.project(name = "Viejo"))

        // ...se lee con una app que ya esta en la version 3 y sabe pasar de 1 a 2 y de 2 a 3.
        val migrations = listOf(
            ProjectMigration(1, 2) { JsonObject(it + ("name" to JsonPrimitive(it["name"]!!.toString().trim('"') + " +v2"))) },
            ProjectMigration(2, 3) { JsonObject(it + ("name" to JsonPrimitive(it["name"]!!.toString().trim('"') + " +v3"))) },
        )
        val newer = ProjectCodec(migrations, currentVersion = 3)
        val decoded = newer.decode(v1.payload, v1.checksum)
        assertEquals("Viejo +v2 +v3", decoded.name)
    }

    @Test
    fun `si falta un paso de migracion el proyecto se considera dañado`() {
        val v1 = ProjectCodec(currentVersion = 1).encode(Samples.project())
        val newer = ProjectCodec(emptyList(), currentVersion = 2)
        assertThrows<CorruptProjectException> { newer.decode(v1.payload, v1.checksum) }
    }

    @Test
    fun `una migracion que falla se considera dañado en vez de cerrar la app`() {
        val v1 = ProjectCodec(currentVersion = 1).encode(Samples.project())
        val newer = ProjectCodec(listOf(ProjectMigration(1, 2) { error("bug") }), currentVersion = 2)
        assertThrows<CorruptProjectException> { newer.decode(v1.payload, v1.checksum) }
    }

    @Test
    fun `una migracion debe subir la version`() {
        try {
            ProjectMigration(2, 2) { it }
            fail("Debía rechazarse")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("subir"))
        }
    }

    @Test
    fun `la composicion se guarda y se recupera`() {
        val original = Samples.project()
        val timeline = original.timeline.copy(
            backgroundColor = -1,
            tracks = original.timeline.tracks.map { track ->
                track.copy(clips = track.clips.map {
                    it.copy(transform = com.nexus.studio.timeline.ClipTransform(positionX = 0.25f, scale = 0.5f, rotation = 90f, blend = com.nexus.studio.timeline.BlendMode.SCREEN))
                })
            },
        )
        val project = original.copy(timeline = timeline)
        val encoded = codec.encode(project)
        assertEquals(project, codec.decode(encoded.payload, encoded.checksum))
    }

    @Test
    fun `un proyecto de formato 1 se abre con la composicion por defecto`() {
        val v1 = ProjectCodec(currentVersion = 1).encode(Samples.project())
        assertEquals(Samples.project(), codec.decode(v1.payload, v1.checksum))
    }
}
