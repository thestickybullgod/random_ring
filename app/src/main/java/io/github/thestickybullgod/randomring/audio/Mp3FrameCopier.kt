// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Planet Archives

package io.github.thestickybullgod.randomring.audio

import java.io.IOException
import java.io.OutputStream
import java.nio.ByteBuffer

/**
 * Cuts MP3 (MPEG-1/2/2.5 Layer I/II/III) audio by copying whole frames, with no re-encoding.
 *
 * MediaMuxer can't write MP3, but MP3 frames are self-contained, so writing the raw frames of
 * the wanted range one after another gives a valid, playable .mp3 file. The parser works on
 * the raw file bytes so the result doesn't depend on how a given phone's MediaExtractor
 * presents MP3 samples. ID3 tags and the Xing/Info/VBRI header frame are left out: that frame
 * describes the whole song, and copying it would make players think the clip is song-length.
 *
 * Pure Kotlin (no Android APIs) so it's covered by JVM unit tests.
 */
object Mp3FrameCopier {

    class Header(
        /** 1 = MPEG-1, 2 = MPEG-2, 25 = MPEG-2.5 */
        val version: Int,
        val layer: Int,
        val bitrateKbps: Int,
        val sampleRate: Int,
        val padding: Int,
        val hasCrc: Boolean,
        val isMono: Boolean,
    ) {
        val samplesPerFrame: Int = when {
            layer == 1 -> 384
            layer == 2 -> 1152
            version == 1 -> 1152
            else -> 576
        }

        val frameLength: Int = when {
            layer == 1 -> (12 * bitrateKbps * 1000 / sampleRate + padding) * 4
            layer == 3 && version != 1 -> 72 * bitrateKbps * 1000 / sampleRate + padding
            else -> 144 * bitrateKbps * 1000 / sampleRate + padding
        }

        /** Frames in one stream share version, layer and sample rate. */
        fun compatibleWith(other: Header) =
            version == other.version && layer == other.layer && sampleRate == other.sampleRate
    }

    class Index(
        private val offsets: IntArray,
        private val lengths: IntArray,
        val frameCount: Int,
        val sampleRate: Int,
        val samplesPerFrame: Int,
    ) {
        val durationUs: Long get() = frameStartUs(frameCount)
        val maxFrameLength: Int = (0 until frameCount).maxOfOrNull { lengths[it] } ?: 0

        fun frameStartUs(i: Int): Long = i.toLong() * samplesPerFrame * 1_000_000L / sampleRate
        fun offset(i: Int) = offsets[i]
        fun length(i: Int) = lengths[i]
    }

    private val BITRATES_V1 = arrayOf(
        intArrayOf(0, 32, 64, 96, 128, 160, 192, 224, 256, 288, 320, 352, 384, 416, 448), // L1
        intArrayOf(0, 32, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 384), // L2
        intArrayOf(0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320), // L3
    )
    private val BITRATES_V2 = arrayOf(
        intArrayOf(0, 32, 48, 56, 64, 80, 96, 112, 128, 144, 160, 176, 192, 224, 256), // L1
        intArrayOf(0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160), // L2
        intArrayOf(0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160), // L3
    )
    private val SAMPLE_RATES_V1 = intArrayOf(44100, 48000, 32000)

    /** Parses a frame header at [pos], or returns null if there isn't a valid one. */
    fun parseHeader(data: ByteBuffer, pos: Int): Header? {
        if (pos < 0 || pos + 4 > data.limit()) return null
        val b0 = data.get(pos).toInt() and 0xFF
        val b1 = data.get(pos + 1).toInt() and 0xFF
        val b2 = data.get(pos + 2).toInt() and 0xFF
        val b3 = data.get(pos + 3).toInt() and 0xFF
        if (b0 != 0xFF || (b1 and 0xE0) != 0xE0) return null

        val version = when ((b1 shr 3) and 3) {
            0 -> 25
            2 -> 2
            3 -> 1
            else -> return null
        }
        val layer = when ((b1 shr 1) and 3) {
            1 -> 3
            2 -> 2
            3 -> 1
            else -> return null
        }
        val bitrateIndex = (b2 shr 4) and 0xF
        val sampleRateIndex = (b2 shr 2) and 3
        // Free-format (0) and invalid (15) bitrates are not supported.
        if (bitrateIndex == 0 || bitrateIndex == 15 || sampleRateIndex == 3) return null

        val bitrate = (if (version == 1) BITRATES_V1 else BITRATES_V2)[layer - 1][bitrateIndex]
        val sampleRate = when (version) {
            1 -> SAMPLE_RATES_V1[sampleRateIndex]
            2 -> SAMPLE_RATES_V1[sampleRateIndex] / 2
            else -> SAMPLE_RATES_V1[sampleRateIndex] / 4
        }
        return Header(
            version = version,
            layer = layer,
            bitrateKbps = bitrate,
            sampleRate = sampleRate,
            padding = (b2 shr 1) and 1,
            hasCrc = (b1 and 1) == 0,
            isMono = ((b3 shr 6) and 3) == 3,
        )
    }

    /** Skips any ID3v2 tags at the start; returns the offset of the first byte after them. */
    internal fun skipId3v2(data: ByteBuffer): Int {
        var pos = 0
        while (pos + 10 <= data.limit() &&
            data.get(pos) == 'I'.code.toByte() &&
            data.get(pos + 1) == 'D'.code.toByte() &&
            data.get(pos + 2) == '3'.code.toByte()
        ) {
            val flags = data.get(pos + 5).toInt() and 0xFF
            var size = 0
            for (i in 6..9) size = (size shl 7) or (data.get(pos + i).toInt() and 0x7F)
            pos += 10 + size + if (flags and 0x10 != 0) 10 else 0
        }
        return pos.coerceAtMost(data.limit())
    }

    /** True if the frame at [pos] is a Xing/Info/VBRI header frame rather than audio. */
    internal fun isVbrHeaderFrame(data: ByteBuffer, pos: Int, header: Header): Boolean {
        if (header.layer != 3) return false
        val sideInfo = when {
            header.version == 1 && header.isMono -> 17
            header.version == 1 -> 32
            header.isMono -> 9
            else -> 17
        }
        val xing = pos + 4 + (if (header.hasCrc) 2 else 0) + sideInfo
        return tagAt(data, xing, "Xing") || tagAt(data, xing, "Info") || tagAt(data, pos + 36, "VBRI")
    }

    private fun tagAt(data: ByteBuffer, pos: Int, tag: String): Boolean {
        if (pos < 0 || pos + tag.length > data.limit()) return false
        return tag.indices.all { data.get(pos + it) == tag[it].code.toByte() }
    }

    /** Finds every audio frame in the file. */
    fun index(data: ByteBuffer): Index {
        val limit = data.limit()
        var offsets = IntArray(4096)
        var lengths = IntArray(4096)
        var count = 0
        var first: Header? = null
        var pos = skipId3v2(data)

        while (pos + 4 <= limit) {
            val h = parseHeader(data, pos)
            if (h == null || pos + h.frameLength > limit || (first != null && !h.compatibleWith(first))) {
                pos++ // resync
                continue
            }
            if (first == null) {
                // Lock on only where two consecutive valid frames agree, to avoid false syncs.
                val next = parseHeader(data, pos + h.frameLength)
                if (next == null || !next.compatibleWith(h)) {
                    pos++
                    continue
                }
                first = h
                if (isVbrHeaderFrame(data, pos, h)) {
                    pos += h.frameLength
                    continue
                }
            }
            if (count == offsets.size) {
                offsets = offsets.copyOf(count * 2)
                lengths = lengths.copyOf(count * 2)
            }
            offsets[count] = pos
            lengths[count] = h.frameLength
            count++
            pos += h.frameLength
        }

        if (first == null || count == 0) throw IOException("No MP3 audio frames found")
        return Index(offsets, lengths, count, first.sampleRate, first.samplesPerFrame)
    }

    /**
     * Writes the frames that start inside [range] to [out].
     * Returns the range actually written, aligned to frame boundaries, or null if no frame
     * starts inside [range] (it can be shorter than one frame).
     */
    fun copy(data: ByteBuffer, index: Index, range: ClipRange, out: OutputStream): ClipRange? {
        var firstFrame = -1
        var lastFrame = -1
        for (i in 0 until index.frameCount) {
            val t = index.frameStartUs(i)
            if (t < range.startUs) continue
            if (t >= range.endUs) break
            if (firstFrame < 0) firstFrame = i
            lastFrame = i
        }
        if (firstFrame < 0) return null

        val chunk = ByteArray(index.maxFrameLength)
        val src = data.duplicate()
        for (i in firstFrame..lastFrame) {
            val len = index.length(i)
            src.position(index.offset(i))
            src.get(chunk, 0, len)
            out.write(chunk, 0, len)
        }
        return ClipRange(index.frameStartUs(firstFrame), index.frameStartUs(lastFrame + 1))
    }
}
