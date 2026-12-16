// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Planet Archives

package io.github.thestickybullgod.randomring.audio

import kotlin.random.Random

/** A time range in microseconds, start inclusive, end exclusive. */
data class ClipRange(val startUs: Long, val endUs: Long) {
    val durationUs: Long get() = endUs - startUs
}

/**
 * The parts of the song that make up one clip, played in order. Usually one range; two when
 * the clip reaches the end of the song and loops round to its beginning.
 */
data class ClipPlan(val segments: List<ClipRange>) {
    init {
        require(segments.isNotEmpty())
    }

    val startUs: Long get() = segments.first().startUs
    val endUs: Long get() = segments.last().endUs
    val durationUs: Long get() = segments.sumOf { it.durationUs }
    val loops: Boolean get() = segments.size > 1
}

object ClipRangePicker {
    /**
     * Picks a random [clipLengthUs]-long clip from a song of [durationUs]. Any point of the
     * song can be the start; a clip that reaches the end of the song continues from its
     * beginning. If the song is shorter than the clip, the whole song is used once.
     * With [fromStart], the clip is the song's first [clipLengthUs] instead.
     */
    fun pick(
        durationUs: Long,
        clipLengthUs: Long,
        random: Random = Random.Default,
        fromStart: Boolean = false,
    ): ClipPlan {
        require(durationUs > 0) { "Song duration unknown" }
        require(clipLengthUs > 0) { "Clip length must be positive" }
        if (durationUs <= clipLengthUs) return ClipPlan(listOf(ClipRange(0, durationUs)))

        val start = if (fromStart) 0 else random.nextLong(0, durationUs)
        val end = start + clipLengthUs
        if (end <= durationUs) return ClipPlan(listOf(ClipRange(start, end)))
        return ClipPlan(listOf(ClipRange(start, durationUs), ClipRange(0, end - durationUs)))
    }
}
