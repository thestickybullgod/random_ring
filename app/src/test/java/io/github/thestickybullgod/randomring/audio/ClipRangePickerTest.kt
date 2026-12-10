// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Planet Archives

package io.github.thestickybullgod.randomring.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ClipRangePickerTest {

    @Test
    fun clipStaysInsideSongAndHasRequestedLength() {
        val random = Random(42)
        val duration = 215_000_000L
        val clip = 30_000_000L
        val starts = mutableSetOf<Long>()
        repeat(1000) {
            val r = ClipRangePicker.pick(duration, clip, random)
            assertTrue(r.startUs >= 0)
            assertTrue(r.endUs <= duration)
            assertEquals(clip, r.durationUs)
            starts += r.startUs
        }
        assertTrue("starts should vary", starts.size > 900)
    }

    @Test
    fun shortSongUsesWholeSong() {
        assertEquals(ClipRange(0, 8_000_000L), ClipRangePicker.pick(8_000_000L, 30_000_000L))
    }

    @Test
    fun exactLengthSongUsesWholeSong() {
        assertEquals(ClipRange(0, 30_000_000L), ClipRangePicker.pick(30_000_000L, 30_000_000L))
    }
}
