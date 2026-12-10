// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Planet Archives

package io.github.thestickybullgod.randomring.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

class Mp3FrameCopierTest {

    // MPEG-1 Layer III, no CRC, 128 kbps, 44.1 kHz, no padding, stereo -> 417-byte frames.
    private val header = byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x00)
    private val frameLength = 417

    private fun frame(fill: Byte = 0x11, xing: Boolean = false): ByteArray {
        val f = ByteArray(frameLength) { fill }
        header.copyInto(f)
        if (xing) "Xing".toByteArray().copyInto(f, 4 + 32)
        return f
    }

    /** ID3v2 tag + Xing frame + [frames] audio frames + ID3v1 tag. */
    private fun song(frames: Int): ByteBuffer {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf('I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), 3, 0, 0, 0, 0, 0, 20))
        out.write(ByteArray(20))
        out.write(frame(xing = true))
        repeat(frames) { out.write(frame()) }
        out.write("TAG".toByteArray())
        out.write(ByteArray(125))
        return ByteBuffer.wrap(out.toByteArray())
    }

    @Test
    fun parsesHeader() {
        val h = Mp3FrameCopier.parseHeader(ByteBuffer.wrap(frame()), 0)
        assertNotNull(h)
        assertEquals(1, h!!.version)
        assertEquals(3, h.layer)
        assertEquals(128, h.bitrateKbps)
        assertEquals(44100, h.sampleRate)
        assertEquals(frameLength, h.frameLength)
        assertEquals(1152, h.samplesPerFrame)
    }

    @Test
    fun indexSkipsTagsAndXingFrame() {
        val index = Mp3FrameCopier.index(song(1000))
        assertEquals(1000, index.frameCount)
        // 1000 frames * 1152 samples / 44100 Hz = 26.122 s
        assertEquals(26_122_448L, index.durationUs)
    }

    @Test
    fun copiesOnlyFramesInRange() {
        val data = song(2000) // ~52 s
        val index = Mp3FrameCopier.index(data)
        val out = ByteArrayOutputStream()
        val range = ClipRange(10_000_000L, 40_000_000L)
        val actual = Mp3FrameCopier.copy(data, index, range, out)!!

        assertTrue(actual.startUs >= range.startUs)
        assertTrue(actual.endUs <= range.endUs + 26_123) // at most one frame past
        assertTrue(kotlin.math.abs(actual.durationUs - 30_000_000L) < 1_000_000L) // ±1 s
        val bytes = out.toByteArray()
        assertEquals(0, bytes.size % frameLength)
        assertEquals(0xFF.toByte(), bytes[0])
        assertEquals(0xFB.toByte(), bytes[1])
        // No Xing header in the clip.
        assertTrue(String(bytes, Charsets.ISO_8859_1).indexOf("Xing") < 0)
    }

    @Test
    fun loopedClipIsSongEndThenSongStart() {
        val data = song(2000)
        val index = Mp3FrameCopier.index(data)
        val late = ClipPlan(listOf(ClipRange(index.durationUs - 10_000_000L, index.durationUs), ClipRange(0, 20_000_000L)))
        val out = ByteArrayOutputStream()
        val written = late.segments.mapNotNull { Mp3FrameCopier.copy(data, index, it, out) }

        assertEquals(2, written.size)
        assertEquals(index.durationUs, written[0].endUs)
        assertEquals(0L, written[1].startUs)
        val total = written.sumOf { it.durationUs }
        assertTrue(kotlin.math.abs(total - 30_000_000L) < 1_000_000L) // ±1 s
        assertEquals(0, out.size() % frameLength)
    }

    @Test
    fun segmentShorterThanAFrameCopiesNothing() {
        val data = song(100)
        val index = Mp3FrameCopier.index(data)
        val tiny = ClipRange(index.durationUs - 5_000L, index.durationUs)
        assertEquals(null, Mp3FrameCopier.copy(data, index, tiny, ByteArrayOutputStream()))
    }

    @Test
    fun resyncsAfterGarbage() {
        val out = ByteArrayOutputStream()
        repeat(10) { out.write(frame()) }
        out.write(ByteArray(333) { 0x42 })
        repeat(10) { out.write(frame()) }
        assertEquals(20, Mp3FrameCopier.index(ByteBuffer.wrap(out.toByteArray())).frameCount)
    }
}
