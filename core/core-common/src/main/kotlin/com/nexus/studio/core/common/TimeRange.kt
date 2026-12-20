package com.nexus.studio.core.common

/** Intervalo de tiempo [start, end): incluye el inicio y excluye el final. */
data class TimeRange(val start: TimeUs, val end: TimeUs) {

    init {
        require(end >= start) { "TimeRange inválido: $start > $end" }
    }

    val duration: TimeUs get() = end - start

    val isEmpty: Boolean get() = end == start

    operator fun contains(time: TimeUs): Boolean = time >= start && time < end

    fun overlaps(other: TimeRange): Boolean = start < other.end && other.start < end

    fun shiftedBy(delta: TimeUs): TimeRange = TimeRange(start + delta, end + delta)
}
