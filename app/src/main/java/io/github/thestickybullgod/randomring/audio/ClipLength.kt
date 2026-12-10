// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Planet Archives

package io.github.thestickybullgod.randomring.audio

/** How long a clip of a given song should be. */
object ClipLength {
    /** With fitting, a clip is at most this share of the song, so clips differ audibly. */
    const val SONG_SHARE = 3

    /**
     * The clip length in milliseconds for a song of [songMs]: [maxSec] as the user set it, or
     * with [fitToSong], at most a third of the song but never under [minSec]. An unknown song
     * length (0) leaves [maxSec] as it is.
     */
    fun forSong(maxSec: Int, songMs: Long, fitToSong: Boolean, minSec: Int): Long {
        val maxMs = maxSec * 1000L
        if (!fitToSong || songMs <= 0) return maxMs
        return (songMs / SONG_SHARE).coerceIn(minOf(minSec * 1000L, maxMs), maxMs)
    }
}
