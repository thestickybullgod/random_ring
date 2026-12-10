// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Planet Archives

package io.github.thestickybullgod.randomring.audio

import kotlin.random.Random

/** A time range in microseconds, start inclusive, end exclusive. */
data class ClipRange(val startUs: Long, val endUs: Long) {
    val durationUs: Long get() = endUs - startUs
}

object ClipRangePicker {
    /**
     * Picks a random [clipLengthUs]-long range inside a song of [durationUs].
     * If the song is shorter than the clip, the whole song is used.
     * The range never runs past the end of the song.
     */
    fun pick(durationUs: Long, clipLengthUs: Long, random: Random = Random.Default): ClipRange {
        require(durationUs > 0) { "Song duration unknown" }
        require(clipLengthUs > 0) { "Clip length must be positive" }
        if (durationUs <= clipLengthUs) return ClipRange(0, durationUs)
        val start = random.nextLong(0, durationUs - clipLengthUs + 1)
        return ClipRange(start, start + clipLengthUs)
    }
}
