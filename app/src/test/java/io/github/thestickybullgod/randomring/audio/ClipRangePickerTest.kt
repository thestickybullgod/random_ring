// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Planet Archives

package io.github.thestickybullgod.randomring.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ClipRangePickerTest {

    private val duration = 215_000_000L
    private val clip = 30_000_000L

    @Test
    fun clipHasRequestedLengthAndStaysInsideSong() {
        val random = Random(42)
        repeat(1000) {
            val plan = ClipRangePicker.pick(duration, clip, random)
            assertEquals(clip, plan.durationUs)
            plan.segments.forEach { r ->
                assertTrue(r.startUs >= 0)
                assertTrue(r.endUs <= duration)
                assertTrue(r.durationUs > 0)
            }
        }
    }

    @Test
    fun anyPointCanBeTheStartAndTheEndLoopsToTheBeginning() {
        val random = Random(7)
        val plans = List(5000) { ClipRangePicker.pick(duration, clip, random) }
        assertTrue("starts should vary", plans.map { it.startUs }.toSet().size > 4900)
        // Starts in the last 30 s are possible, and those clips loop.
        val late = plans.filter { it.startUs > duration - clip }
        assertTrue("some clips should start in the last 30 s", late.isNotEmpty())
        late.forEach { plan ->
            assertTrue(plan.loops)
            assertEquals(duration, plan.segments[0].endUs)
            assertEquals(0L, plan.segments[1].startUs)
        }
        plans.filter { it.startUs <= duration - clip }.forEach { assertEquals(1, it.segments.size) }
    }

    @Test
    fun shortSongUsesWholeSongOnce() {
        assertEquals(listOf(ClipRange(0, 8_000_000L)), ClipRangePicker.pick(8_000_000L, clip).segments)
    }

    @Test
    fun exactLengthSongUsesWholeSongOnce() {
        assertEquals(listOf(ClipRange(0, clip)), ClipRangePicker.pick(clip, clip).segments)
    }

    @Test
    fun fromStartAlwaysStartsAtTheBeginning() {
        val random = Random(11)
        repeat(100) {
            assertEquals(listOf(ClipRange(0, clip)), ClipRangePicker.pick(200_000_000L, clip, random, fromStart = true).segments)
        }
    }
}
