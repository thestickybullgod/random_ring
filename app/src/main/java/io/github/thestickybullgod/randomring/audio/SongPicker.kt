// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Planet Archives

package io.github.thestickybullgod.randomring.audio

import kotlin.random.Random

object SongPicker {
    /**
     * The order in which to try the songs for one shuffle: a random order, with the song the
     * current clip came from ([lastIndex]) moved to the end, so a list of two or more songs
     * never plays the same song twice in a row unless every other song fails.
     *
     * With [keepLast], that song comes first instead (the same song, a new part), and the
     * others follow only in case it can't be read.
     */
    fun order(count: Int, lastIndex: Int?, random: Random = Random.Default, keepLast: Boolean = false): List<Int> {
        val order = (0 until count).shuffled(random).toMutableList()
        if (count > 1 && lastIndex != null && order.remove(lastIndex)) {
            if (keepLast) order.add(0, lastIndex) else order.add(lastIndex)
        }
        return order
    }
}
