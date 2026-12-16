// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Planet Archives

package io.github.thestickybullgod.randomring.audio

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.min
import kotlin.random.Random

/**
 * Cuts a random clip out of a song, using only platform media APIs.
 *
 *  - MP3: raw frames copied with [Mp3FrameCopier] (no re-encoding).
 *  - AAC (M4A/MP4/ADTS): samples remuxed into an .m4a with [MediaMuxer] (no re-encoding).
 *  - Anything else the phone can decode (FLAC, OGG/Vorbis, Opus, WAV, ALAC, ...): decoded with
 *    [MediaCodec] and re-encoded to AAC in an .m4a. Slower, but still only a few seconds.
 */
class ClipGenerator(private val context: Context) {

    class UnsupportedFormatException(val mime: String?) :
        IOException("Unsupported audio format: ${mime ?: "unknown"}")

    data class Clip(
        val file: File,
        val mimeType: String,
        val extension: String,
        val startMs: Long,
        val endMs: Long,
    )

    /**
     * Cuts a random clip from [source]. With [forceM4a], the result is always an .m4a (MP3 songs
     * are re-encoded), for a file whose format must stay the same from clip to clip. With
     * [fromStart], the clip is the beginning of the song instead of a random part.
     */
    suspend fun generate(
        source: Uri,
        clipLengthMs: Long,
        random: Random = Random.Default,
        forceM4a: Boolean = false,
        fromStart: Boolean = false,
    ): Clip =
        withContext(Dispatchers.IO) {
            val outDir = File(context.cacheDir, "clips").apply { mkdirs() }
            outDir.listFiles()?.forEach { it.delete() }
            val clipLengthUs = clipLengthMs * 1000

            val extractor = MediaExtractor()
            var localCopy: File? = null
            try {
                // Cloud apps (OneDrive, Drive...) often serve a song as a stream the extractor
                // can't seek in. Then work from a temporary copy of the whole file instead.
                val source = try {
                    extractor.setDataSource(context, source, null)
                    source
                } catch (e: IOException) {
                    val copy = File(context.cacheDir, "song.tmp").also { localCopy = it }
                    context.contentResolver.openInputStream(source)?.use { input ->
                        copy.outputStream().use { input.copyTo(it) }
                    } ?: throw e
                    extractor.setDataSource(copy.path)
                    Uri.fromFile(copy)
                }
                val track = (0 until extractor.trackCount).firstOrNull {
                    extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)
                        ?.startsWith("audio/") == true
                } ?: throw UnsupportedFormatException(null)
                val format = extractor.getTrackFormat(track)
                when (val mime = format.getString(MediaFormat.KEY_MIME)) {
                    MediaFormat.MIMETYPE_AUDIO_MPEG if !forceM4a ->
                        copyMp3(source, clipLengthUs, random, fromStart, File(outDir, "clip.mp3"))
                    MediaFormat.MIMETYPE_AUDIO_AAC ->
                        remuxAac(extractor, track, format, source, clipLengthUs, random, fromStart, File(outDir, "clip.m4a"))
                    else ->
                        Transcoder(extractor, track, format, mime ?: "", File(outDir, "clip.m4a"))
                            .run(pickPlan(format, source, clipLengthUs, random, fromStart))
                }
            } finally {
                extractor.release()
                localCopy?.delete()
            }
        }

    // ---- MP3 ----------------------------------------------------------------------------

    private fun copyMp3(source: Uri, clipLengthUs: Long, random: Random, fromStart: Boolean, out: File): Clip {
        val data = readAll(source)
        val index = Mp3FrameCopier.index(data)
        val plan = ClipRangePicker.pick(index.durationUs, clipLengthUs, random, fromStart)
        // A clip that loops is the end of the song followed by its start, frame after frame.
        val written = out.outputStream().buffered().use { stream ->
            plan.segments.mapNotNull { Mp3FrameCopier.copy(data, index, it, stream) }
        }
        if (written.isEmpty()) throw IOException("No MP3 frames in the chosen range")
        return Clip(out, "audio/mpeg", "mp3", written.first().startUs / 1000, written.last().endUs / 1000)
    }

    /** Maps the file into memory when possible; falls back to reading a stream. */
    private fun readAll(source: Uri): ByteBuffer {
        val resolver = context.contentResolver
        runCatching {
            resolver.openFileDescriptor(source, "r")?.use { pfd ->
                FileInputStream(pfd.fileDescriptor).channel.use { ch ->
                    val size = ch.size()
                    if (size in 1..Int.MAX_VALUE) return ch.map(FileChannel.MapMode.READ_ONLY, 0, size)
                }
            }
        }
        val bytes = resolver.openInputStream(source)?.use { it.readBytes() }
            ?: throw IOException("Can't open song")
        return ByteBuffer.wrap(bytes)
    }

    // ---- AAC remux ------------------------------------------------------------------------

    private fun remuxAac(
        extractor: MediaExtractor,
        track: Int,
        format: MediaFormat,
        source: Uri,
        clipLengthUs: Long,
        random: Random,
        fromStart: Boolean,
        out: File,
    ): Clip {
        val plan = pickPlan(format, source, clipLengthUs, random, fromStart)
        extractor.selectTrack(track)

        val sampleRate = format.getIntegerOr(MediaFormat.KEY_SAMPLE_RATE, 44100)
        val frameUs = 1024L * 1_000_000L / sampleRate
        val bufferSize = format.getIntegerOr(MediaFormat.KEY_MAX_INPUT_SIZE, 256 * 1024)
        val buffer = ByteBuffer.allocateDirect(bufferSize)
        val info = MediaCodec.BufferInfo()

        val muxer = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var clipStartUs = -1L
        var clipEndUs = -1L
        var outputUs = 0L // where the next segment starts in the clip's own timeline
        try {
            val dst = muxer.addTrack(format)
            muxer.start()
            for (range in plan.segments) {
                extractor.seekTo(range.startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                var firstUs = -1L
                var lastUs = -1L
                while (true) {
                    buffer.clear()
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0) break
                    val t = extractor.sampleTime
                    if (t >= range.endUs) break
                    // Every AAC frame is a sync frame, so dropping ones before the start is safe.
                    if (t >= range.startUs) {
                        if (firstUs < 0) firstUs = t
                        val flags = if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) {
                            MediaCodec.BUFFER_FLAG_KEY_FRAME
                        } else 0
                        info.set(0, size, outputUs + t - firstUs, flags)
                        muxer.writeSampleData(dst, buffer, info)
                        lastUs = t
                    }
                    extractor.advance()
                }
                if (firstUs < 0) continue // segment shorter than one frame
                if (clipStartUs < 0) clipStartUs = firstUs
                clipEndUs = lastUs + frameUs
                outputUs += clipEndUs - firstUs
            }
            if (clipStartUs < 0) throw IOException("No audio in the chosen range")
            muxer.stop()
        } finally {
            runCatching { muxer.release() }
        }
        return Clip(out, "audio/mp4", "m4a", clipStartUs / 1000, clipEndUs / 1000)
    }

    // ---- Decode + re-encode ---------------------------------------------------------------

    private inner class Transcoder(
        private val extractor: MediaExtractor,
        private val track: Int,
        private val inFormat: MediaFormat,
        private val mime: String,
        private val out: File,
    ) {
        private val timeoutUs = 5_000L
        private val pending = PcmQueue()
        private val info = MediaCodec.BufferInfo()

        // Decoder output (input to our resampler).
        private var inRate = 0
        private var inChannels = 0
        private var pcmFloat = false

        // Encoder input.
        private var outRate = 0
        private var outChannels = 0
        private var decimation = 1

        // Encoder and muxer: one continuous stream for the whole clip, across segments.
        private var encoder: MediaCodec? = null
        private lateinit var muxer: MediaMuxer
        private var muxTrack = -1
        private var muxerStarted = false
        private var written = 0
        private var encodedOutFrames = 0L
        private var encoderEosSent = false
        private var encoderDone = false

        /** Where one decoded segment started in the song, and how many frames it gave. */
        private inner class SegmentResult(val firstPcmUs: Long, val inFrames: Long)

        fun run(plan: ClipPlan): Clip {
            extractor.selectTrack(track)
            inFormat.setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
            muxer = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            try {
                // A looping clip is the end of the song, then its start, as one AAC stream.
                val results = plan.segments.map { decodeSegment(it) }.filter { it.inFrames > 0 }
                if (encoder == null || results.isEmpty()) throw IOException("No audio in the chosen range")
                while (!encoderDone) pumpEncoder(finishing = true)
                if (written == 0) throw IOException("No audio in the chosen range")
                muxer.stop()

                val first = results.first()
                val last = results.last()
                return Clip(
                    out,
                    "audio/mp4",
                    "m4a",
                    first.firstPcmUs / 1000,
                    (last.firstPcmUs + last.inFrames * 1_000_000L / inRate) / 1000,
                )
            } finally {
                encoder?.let {
                    runCatching { it.stop() }
                    runCatching { it.release() }
                }
                runCatching { muxer.release() }
            }
        }

        /** Decodes [range] with a fresh decoder, queueing its PCM for the shared encoder. */
        private fun decodeSegment(range: ClipRange): SegmentResult {
            extractor.seekTo(range.startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val decoder = try {
                MediaCodec.createDecoderByType(mime).apply { configure(inFormat, null, null, 0) }
            } catch (e: Exception) {
                throw UnsupportedFormatException(mime)
            }
            try {
                decoder.start()
                val wantedInFrames = { range.durationUs * inRate / 1_000_000L }
                var acceptedInFrames = 0L
                var firstPcmUs = -1L
                var inputDone = false
                var decoderDone = false

                while (!decoderDone) {
                    // 1. Feed the decoder.
                    if (!inputDone) {
                        val idx = decoder.dequeueInputBuffer(timeoutUs)
                        if (idx >= 0) {
                            val buf = decoder.getInputBuffer(idx)!!
                            val size = extractor.readSampleData(buf, 0)
                            val t = extractor.sampleTime
                            val haveEnough = inRate > 0 && acceptedInFrames >= wantedInFrames()
                            if (size < 0 || t >= range.endUs || haveEnough) {
                                decoder.queueInputBuffer(idx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                decoder.queueInputBuffer(idx, 0, size, t, 0)
                                extractor.advance()
                            }
                        }
                    }

                    // 2. Drain the decoder, trim to the range, queue PCM for the encoder.
                    val idx = decoder.dequeueOutputBuffer(info, timeoutUs)
                    if (idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        readDecoderFormat(decoder.outputFormat)
                    } else if (idx >= 0) {
                        if (info.size > 0) {
                            if (inRate == 0) readDecoderFormat(decoder.outputFormat)
                            val buf = decoder.getOutputBuffer(idx)!!
                            buf.position(info.offset).limit(info.offset + info.size)
                            val samples = readPcm(buf)
                            val frames = samples.size / inChannels
                            val skip = if (info.presentationTimeUs < range.startUs) {
                                ((range.startUs - info.presentationTimeUs) * inRate / 1_000_000L)
                                    .toInt().coerceIn(0, frames)
                            } else 0
                            val take = min((frames - skip).toLong(), wantedInFrames() - acceptedInFrames)
                                .coerceAtLeast(0).toInt()
                            if (take > 0) {
                                if (firstPcmUs < 0) {
                                    firstPcmUs = info.presentationTimeUs + skip * 1_000_000L / inRate
                                }
                                pending.add(convert(samples, skip, take))
                                acceptedInFrames += take
                            }
                        }
                        decoder.releaseOutputBuffer(idx, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) decoderDone = true
                    }

                    // 3. Keep the encoder moving while decoding.
                    if (encoder == null && outRate > 0) encoder = createEncoder()
                    pumpEncoder(finishing = false)
                }
                return SegmentResult(firstPcmUs, acceptedInFrames)
            } finally {
                runCatching { decoder.stop() }
                runCatching { decoder.release() }
            }
        }

        /** Feeds queued PCM to the encoder and moves one encoded buffer into the muxer. */
        private fun pumpEncoder(finishing: Boolean) {
            val enc = encoder ?: return
            if (!encoderEosSent && (!pending.isEmpty() || finishing)) {
                val idx = enc.dequeueInputBuffer(timeoutUs)
                if (idx >= 0) {
                    val buf = enc.getInputBuffer(idx)!!
                    buf.clear()
                    val bytes = pending.drainInto(buf, outChannels)
                    val pts = encodedOutFrames * 1_000_000L / outRate
                    if (bytes == 0 && finishing) {
                        enc.queueInputBuffer(idx, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        encoderEosSent = true
                    } else {
                        enc.queueInputBuffer(idx, 0, bytes, pts, 0)
                        encodedOutFrames += bytes / (2 * outChannels)
                    }
                }
            }

            val idx = enc.dequeueOutputBuffer(info, timeoutUs)
            if (idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                muxTrack = muxer.addTrack(enc.outputFormat)
                muxer.start()
                muxerStarted = true
            } else if (idx >= 0) {
                val buf = enc.getOutputBuffer(idx)!!
                val isConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                if (!isConfig && info.size > 0 && muxerStarted) {
                    buf.position(info.offset).limit(info.offset + info.size)
                    muxer.writeSampleData(muxTrack, buf, info)
                    written++
                }
                enc.releaseOutputBuffer(idx, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) encoderDone = true
            }
        }

        private fun readDecoderFormat(f: MediaFormat) {
            inRate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            inChannels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val encoding = f.getIntegerOr(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
            pcmFloat = when (encoding) {
                AudioFormat.ENCODING_PCM_16BIT -> false
                AudioFormat.ENCODING_PCM_FLOAT -> true
                else -> throw UnsupportedFormatException("$mime (PCM encoding $encoding)")
            }
            // The AAC encoder takes at most 48 kHz; halve hi-res audio as needed.
            decimation = 1
            while (inRate / decimation > 48_000) decimation *= 2
            outRate = inRate / decimation
            outChannels = min(inChannels, 2)
        }

        private fun readPcm(buf: ByteBuffer): ShortArray {
            buf.order(ByteOrder.nativeOrder())
            return if (pcmFloat) {
                val fb = buf.asFloatBuffer()
                ShortArray(fb.remaining()) { (fb.get(it).coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort() }
            } else {
                val sb = buf.asShortBuffer()
                ShortArray(sb.remaining()).also { sb.get(it) }
            }
        }

        /** Keeps frames [skip, skip+take), drops channels beyond stereo and decimates. */
        private fun convert(samples: ShortArray, skip: Int, take: Int): ShortArray {
            if (decimation == 1 && outChannels == inChannels) {
                return samples.copyOfRange(skip * inChannels, (skip + take) * inChannels)
            }
            val outFrames = take / decimation
            val result = ShortArray(outFrames * outChannels)
            for (f in 0 until outFrames) {
                for (c in 0 until outChannels) {
                    var sum = 0
                    for (d in 0 until decimation) {
                        sum += samples[(skip + f * decimation + d) * inChannels + c]
                    }
                    result[f * outChannels + c] = (sum / decimation).toShort()
                }
            }
            return result
        }

        private fun createEncoder(): MediaCodec {
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, outRate, outChannels).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, if (outChannels == 1) 128_000 else 192_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
            }
            return MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }
        }
    }

    /** Interleaved 16-bit PCM waiting for the encoder. */
    private class PcmQueue {
        private val chunks = ArrayDeque<ShortArray>()
        private var headPos = 0

        fun isEmpty() = chunks.isEmpty()

        fun add(samples: ShortArray) {
            if (samples.isNotEmpty()) chunks.addLast(samples)
        }

        /** Copies whole frames into [dst]; returns the number of bytes written. */
        fun drainInto(dst: ByteBuffer, channels: Int): Int {
            val sb = dst.order(ByteOrder.nativeOrder()).asShortBuffer()
            val max = (sb.remaining() / channels) * channels
            var written = 0
            while (chunks.isNotEmpty() && written < max) {
                val head = chunks.first()
                val n = min(head.size - headPos, max - written)
                sb.put(head, headPos, n)
                headPos += n
                written += n
                if (headPos == head.size) {
                    chunks.removeFirst()
                    headPos = 0
                }
            }
            return written * 2
        }
    }

    // ---- Helpers --------------------------------------------------------------------------

    private fun pickPlan(
        format: MediaFormat,
        source: Uri,
        clipLengthUs: Long,
        random: Random,
        fromStart: Boolean,
    ): ClipPlan {
        val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
            format.getLong(MediaFormat.KEY_DURATION)
        } else 0L
        val resolved = if (durationUs > 0) durationUs else TrackInfoReader.durationMs(context, source) * 1000
        return ClipRangePicker.pick(resolved, clipLengthUs, random, fromStart)
    }

    private fun MediaFormat.getIntegerOr(key: String, default: Int): Int =
        if (containsKey(key)) getInteger(key) else default
}
