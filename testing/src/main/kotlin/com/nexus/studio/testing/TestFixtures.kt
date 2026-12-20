package com.nexus.studio.testing

import com.nexus.studio.core.common.FrameRate
import com.nexus.studio.core.common.TimeRange
import com.nexus.studio.core.common.TimeUs
import com.nexus.studio.timeline.Clip
import com.nexus.studio.timeline.Timeline
import com.nexus.studio.timeline.Track
import com.nexus.studio.timeline.TrackType

/** Datos de ejemplo reutilizables en las pruebas de todos los módulos. */
object TestFixtures {

    fun clip(id: String, startSeconds: Long, durationSeconds: Long, assetId: String? = "asset-$id"): Clip =
        Clip(
            id = id,
            assetId = assetId,
            timelineRange = TimeRange(
                TimeUs.fromSeconds(startSeconds),
                TimeUs.fromSeconds(startSeconds + durationSeconds),
            ),
        )

    fun sampleTimeline(frameRate: FrameRate = FrameRate.FPS_30): Timeline =
        Timeline(
            frameRate = frameRate,
            tracks = listOf(
                Track("v1", TrackType.VIDEO, listOf(clip("c1", 0, 5), clip("c2", 5, 5))),
                Track("a1", TrackType.AUDIO, listOf(clip("c3", 0, 10))),
            ),
        )
}
