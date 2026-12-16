// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Planet Archives

package io.github.thestickybullgod.randomring.work

import android.content.Context
import android.net.Uri
import android.util.Log
import io.github.thestickybullgod.randomring.R
import io.github.thestickybullgod.randomring.audio.ClipGenerator
import io.github.thestickybullgod.randomring.audio.ClipLength
import io.github.thestickybullgod.randomring.audio.SongPicker
import io.github.thestickybullgod.randomring.data.Lines
import io.github.thestickybullgod.randomring.data.Settings
import io.github.thestickybullgod.randomring.data.SettingsStore
import io.github.thestickybullgod.randomring.data.ShuffleMode
import io.github.thestickybullgod.randomring.data.Sim2Method
import io.github.thestickybullgod.randomring.data.Track
import io.github.thestickybullgod.randomring.ringtone.RingtoneSetter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.FileNotFoundException

/** A phone line whose ringtone Random Ring shuffles. */
enum class Line { SIM1, SIM2 }

/** Makes new clips and sets them as ringtones. Runs are serialized. */
object Shuffler {
    private const val TAG = "RandomRing"
    private val mutex = Mutex()

    /** Songs tried per clip before giving up, when some can't be read. */
    private const val MAX_TRIES = 3

    sealed interface Outcome {
        data object Success : Outcome
        data class Failed(val message: String) : Outcome
    }

    private class Made(val clip: ClipGenerator.Clip, val track: Track, val skipped: List<Pair<Track, String>>)

    /**
     * Makes a new clip for each line the user shuffles, or only for [only] (the line that just
     * rang) when it's one of them. Succeeds if at least one line got a new clip.
     */
    suspend fun shuffle(context: Context, only: Line? = null): Outcome = mutex.withLock {
        val app = context.applicationContext
        val store = SettingsStore(app)
        val settings = store.current()
        val setter = RingtoneSetter(app)

        suspend fun fail(message: String): Outcome {
            store.recordError(message)
            return Outcome.Failed(message)
        }

        if (!setter.canWriteSettings()) return fail(app.getString(R.string.error_no_settings_permission))
        if (setter.needsLegacyStoragePermission()) return fail(app.getString(R.string.error_no_storage_permission))

        val lines = buildList {
            if (settings.lines.includesSim1 && (only == null || only == Line.SIM1)) add(Line.SIM1)
            if (settings.lines.includesSim2 && (only == null || only == Line.SIM2)) add(Line.SIM2)
        }.ifEmpty {
            // The line that rang isn't one Random Ring shuffles.
            return Outcome.Success
        }
        // Prefix messages with the line when there are two.
        fun label(line: Line, message: String) = if (settings.lines != Lines.BOTH) message else app.getString(
            if (line == Line.SIM1) R.string.line_sim1_message else R.string.line_sim2_message,
            message,
        )

        val notes = mutableListOf<String>()
        var succeeded = 0
        for (line in lines) {
            val tracks = if (line == Line.SIM1) settings.tracks else settings.sim2List
            if (tracks.isEmpty()) {
                // With Both, an empty list leaves that line's ringtone alone, so one SIM can be
                // shuffled on its own. It's only a problem when no line has songs.
                val otherHasSongs = settings.lines == Lines.BOTH &&
                    (if (line == Line.SIM1) settings.sim2List else settings.tracks).isNotEmpty()
                if (!otherHasSongs) {
                    notes += label(line, app.getString(if (line == Line.SIM1) R.string.error_no_song else R.string.error_no_sim2_song))
                }
                continue
            }
            val fixedFile = line == Line.SIM2 && settings.sim2Method == Sim2Method.FIXED_FILE
            val made = try {
                makeClip(
                    app,
                    tracks,
                    if (line == Line.SIM1) settings.lastTrackUri else settings.sim2TrackUri,
                    settings.clipLengthSec,
                    settings.fitToSong,
                    settings.shuffleMode,
                    fixedFile,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: ClipFailure) {
                notes += label(line, e.message!!)
                continue
            }
            try {
                if (made.skipped.isNotEmpty()) notes += label(line, app.getString(R.string.error_skipped, describe(made.skipped)))
                val now = System.currentTimeMillis()
                when {
                    line == Line.SIM1 -> {
                        // Remember the ringtone being replaced, so "Stop and restore" can put it back.
                        // A ringtone the user picked after Random Ring took over replaces the saved one.
                        if (!setter.isDefaultRingtone(settings.activeClipUri) &&
                            !setter.isOwnClip(setter.currentDefaultRingtone())
                        ) {
                            store.savePreviousRingtone(setter.snapshot())
                        }
                        val slot = settings.activeSlot.other()
                        val uri = setter.publish(made.clip, slot.name.lowercase())
                        try {
                            setter.setDefault(uri)
                        } catch (e: Exception) {
                            setter.delete(uri)
                            throw e
                        }
                        store.recordClip(slot, uri, made.track, made.clip.startMs, made.clip.endMs, now)
                        succeeded++
                    }
                    fixedFile -> {
                        val uri = setter.writeFixedFile(settings.sim2FileUri, made.clip)
                        store.recordSim2Clip(uri, fixedFile = true, made.track, made.clip.startMs, made.clip.endMs, now)
                        if (settings.sim2FileUri != null && uri != settings.sim2FileUri) {
                            notes += label(line, app.getString(R.string.error_sim2_file_recreated))
                        }
                        succeeded++
                    }
                    else -> {
                        val uri = setter.publish(made.clip, "sim2", RingtoneSetter.FIXED_SIM2_TITLE)
                        if (setter.setSecondLine(uri)) {
                            store.recordSim2Clip(uri, fixedFile = false, made.track, made.clip.startMs, made.clip.endMs, now)
                            succeeded++
                        } else {
                            setter.delete(uri)
                            notes += label(line, app.getString(R.string.error_sim2_setting_refused))
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: RingtoneSetter.MissingPermissionException) {
                notes += label(line, app.getString(R.string.error_no_settings_permission))
            } catch (e: Exception) {
                Log.w(TAG, "Setting the $line ringtone failed", e)
                notes += label(line, app.getString(R.string.error_generic, e.message ?: e.javaClass.simpleName))
            } finally {
                made.clip.file.delete()
            }
        }

        // Delete old clips, keeping the ones in use on either line and the fixed SIM 2 file.
        val now = store.current()
        setter.deleteOtherClips(setOfNotNull(now.activeClipUri, now.sim2ClipUri, now.sim2FileUri))

        val message = notes.joinToString("\n").ifEmpty { null }
        store.recordError(message)
        return if (succeeded > 0 || message == null) Outcome.Success else Outcome.Failed(message)
    }

    private class ClipFailure(message: String) : Exception(message)

    /**
     * A clip for one line, as [mode] says: from a random song of [tracks] (not [lastUri] if
     * there's a choice), or from [lastUri] again; from a random point, or from the beginning.
     */
    private suspend fun makeClip(
        app: Context,
        tracks: List<Track>,
        lastUri: Uri?,
        clipLengthSec: Int,
        fitToSong: Boolean,
        mode: ShuffleMode,
        forceM4a: Boolean,
    ): Made {
        val lastIndex = tracks.indexOfFirst { it.uri == lastUri }.takeIf { it >= 0 }
        val generator = ClipGenerator(app)
        val skipped = mutableListOf<Pair<Track, String>>()
        for (i in SongPicker.order(tracks.size, lastIndex, keepLast = !mode.changesSong).take(MAX_TRIES)) {
            val track = tracks[i]
            try {
                val clip = generator.generate(
                    track.uri,
                    ClipLength.forSong(clipLengthSec, track.durationMs, fitToSong, Settings.MIN_CLIP_SEC),
                    forceM4a = forceM4a,
                    fromStart = !mode.changesPart,
                )
                return Made(clip, track, skipped)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Can't use ${track.title}", e)
                skipped += track to (cloudReason(app, track.uri) ?: reason(app, e))
            }
        }
        throw ClipFailure(
            if (tracks.size == 1) {
                app.getString(R.string.error_single_song, skipped.first().second)
            } else {
                app.getString(R.string.error_all_songs, describe(skipped))
            },
        )
    }

    /** Why a song couldn't be used, in words. */
    private fun reason(app: Context, e: Exception): String = when (e) {
        is ClipGenerator.UnsupportedFormatException -> app.getString(R.string.reason_unsupported, e.mime ?: "?")
        // A moved or deleted file, or read access that Android took back.
        is FileNotFoundException, is SecurityException -> app.getString(R.string.reason_unreadable)
        else -> e.message ?: e.javaClass.simpleName
    }

    /** Providers that serve files stored on the phone itself. */
    private val LOCAL_AUTHORITIES = setOf(
        "media",
        "com.android.externalstorage.documents",
        "com.android.providers.downloads.documents",
        "com.android.providers.media.documents",
    )

    /**
     * For a song from a cloud app (OneDrive, Drive, Dropbox...), a reason that names the app and
     * says what to do; null for a song stored on the phone.
     */
    private fun cloudReason(app: Context, uri: Uri): String? {
        if (uri.scheme != "content" || uri.authority in LOCAL_AUTHORITIES) return null
        val pm = app.packageManager
        val name = runCatching {
            pm.resolveContentProvider(uri.authority!!, 0)?.applicationInfo?.loadLabel(pm)?.toString()
        }.getOrNull() ?: app.getString(R.string.reason_cloud_app)
        return app.getString(R.string.reason_cloud, name)
    }

    private fun describe(skipped: List<Pair<Track, String>>) =
        skipped.joinToString("; ") { (track, why) -> "${track.title} ($why)" }
}
