// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Planet Archives

package io.github.thestickybullgod.randomring.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class ClipLengthTest {
    @Test
    fun `off keeps the user's length`() {
        assertEquals(30_000L, ClipLength.forSong(30, 45_000, fitToSong = false, minSec = 10))
    }

    @Test
    fun `short song gets a third of its length`() {
        assertEquals(15_000L, ClipLength.forSong(30, 45_000, fitToSong = true, minSec = 10))
    }

    @Test
    fun `long song is capped at the user's length`() {
        assertEquals(60_000L, ClipLength.forSong(60, 300_000, fitToSong = true, minSec = 10))
    }

    @Test
    fun `very short song stays at the minimum`() {
        assertEquals(10_000L, ClipLength.forSong(30, 12_000, fitToSong = true, minSec = 10))
    }

    @Test
    fun `unknown song length keeps the user's length`() {
        assertEquals(30_000L, ClipLength.forSong(30, 0, fitToSong = true, minSec = 10))
    }
}
