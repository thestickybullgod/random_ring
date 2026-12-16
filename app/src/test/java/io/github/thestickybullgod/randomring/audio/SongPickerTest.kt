// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Planet Archives

package io.github.thestickybullgod.randomring.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SongPickerTest {

    @Test
    fun neverStartsWithTheLastSongWhenThereAreOthers() {
        val random = Random(3)
        repeat(1000) {
            val order = SongPicker.order(5, lastIndex = 2, random = random)
            assertEquals(setOf(0, 1, 2, 3, 4), order.toSet())
            assertNotEquals(2, order.first())
            assertEquals(2, order.last())
        }
    }

    @Test
    fun everySongGetsPicked() {
        val random = Random(9)
        val firsts = List(1000) { SongPicker.order(4, lastIndex = null, random = random).first() }.toSet()
        assertEquals(setOf(0, 1, 2, 3), firsts)
    }

    @Test
    fun singleSongIsAlwaysUsed() {
        assertEquals(listOf(0), SongPicker.order(1, lastIndex = 0))
    }

    @Test
    fun unknownLastSongIsIgnored() {
        assertTrue(SongPicker.order(3, lastIndex = 7).size == 3)
    }

    @Test
    fun keepLastTriesTheSameSongFirst() {
        val random = Random(5)
        repeat(1000) {
            val order = SongPicker.order(5, lastIndex = 2, random = random, keepLast = true)
            assertEquals(setOf(0, 1, 2, 3, 4), order.toSet())
            assertEquals(2, order.first())
        }
    }
}
