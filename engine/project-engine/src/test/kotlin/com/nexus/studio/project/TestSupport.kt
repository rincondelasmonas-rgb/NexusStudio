package com.nexus.studio.project

import com.nexus.studio.core.common.FrameRate
import com.nexus.studio.core.common.IdGenerator
import com.nexus.studio.core.common.TimeRange
import com.nexus.studio.core.common.TimeUs
import com.nexus.studio.core.common.WallClock
import com.nexus.studio.timeline.Clip
import com.nexus.studio.timeline.Timeline
import com.nexus.studio.timeline.Track
import com.nexus.studio.timeline.TrackType

/** Reloj controlado a mano. */
class FakeClock(var now: Long = 1_000_000L) : WallClock {
    override fun nowMillis(): Long = now
    fun advance(millis: Long) {
        now += millis
    }
}

/** Ids predecibles: p1, p2, ... */
class SequentialIds(private val prefix: String = "p") : IdGenerator {
    private var next = 1
    override fun newId(): String = "$prefix${next++}"
}

/** Almacén en memoria con el mismo contrato que el de Room. */
class InMemoryStore : ProjectDocumentStore {
    val documents = linkedMapOf<String, StoredDocument>()
    val snapshotsById = linkedMapOf<String, MutableList<StoredSnapshot>>()
    var failPuts = false

    override suspend fun put(document: StoredDocument) {
        if (failPuts) throw IllegalStateException("disco lleno")
        documents[document.summary.id] = document
    }

    override suspend fun get(id: String): StoredDocument? = documents[id]

    override suspend fun list(): List<ProjectSummary> = documents.values.map { it.summary }

    override suspend fun delete(id: String) {
        documents.remove(id)
        snapshotsById.remove(id)
    }

    override suspend fun addSnapshot(snapshot: StoredSnapshot, keepLast: Int) {
        val list = snapshotsById.getOrPut(snapshot.projectId) { mutableListOf() }
        list.add(snapshot)
        list.sortByDescending { it.createdAtMillis }
        while (list.size > keepLast) list.removeAt(list.lastIndex)
    }

    override suspend fun snapshots(projectId: String): List<StoredSnapshot> =
        snapshotsById[projectId].orEmpty().sortedByDescending { it.createdAtMillis }
}

object Samples {
    val video = Asset(
        id = "asset-1",
        uri = "content://media/video1.mp4",
        displayName = "video1.mp4",
        sizeBytes = 12_345_678,
        kind = AssetKind.VIDEO,
        duration = TimeUs.fromSeconds(10),
        width = 1920,
        height = 1080,
        frameRate = FrameRate.FPS_29_97,
        videoMime = "video/avc",
        audioMime = "audio/mp4a-latm",
        audioSampleRate = 48_000,
        fingerprint = "abc123",
    )

    val audio = Asset(
        id = "asset-2",
        uri = "content://media/musica.m4a",
        displayName = "musica.m4a",
        sizeBytes = 2_000_000,
        kind = AssetKind.AUDIO,
        duration = TimeUs.fromSeconds(60),
        audioMime = "audio/mp4a-latm",
        audioSampleRate = 44_100,
    )

    fun project(id: String = "proj-1", name: String = "Mi proyecto"): Project {
        val rate = FrameRate.FPS_30
        val timeline = Timeline(
            frameRate = rate,
            tracks = listOf(
                Track(
                    "v1",
                    TrackType.VIDEO,
                    listOf(
                        Clip("c1", "asset-1", TimeRange(TimeUs.ZERO, TimeUs.fromSeconds(5)), TimeUs.fromSeconds(2)),
                        Clip("c2", "asset-1", TimeRange(TimeUs.fromSeconds(5), TimeUs.fromSeconds(8))),
                    ),
                    locked = true,
                ),
                Track("a1", TrackType.AUDIO, listOf(Clip("c3", "asset-2", TimeRange(TimeUs.ZERO, TimeUs.fromSeconds(8)))), muted = true),
                Track("t1", TrackType.TEXT, listOf(Clip("c4", null, TimeRange(TimeUs.fromSeconds(1), TimeUs.fromSeconds(2)))), hidden = true),
            ),
        )
        return Project(
            id = id,
            name = name,
            resolution = Resolution(1920, 1080),
            frameRate = rate,
            timeline = timeline,
            assets = listOf(video, audio),
            createdAtMillis = 111L,
            updatedAtMillis = 222L,
        )
    }
}
