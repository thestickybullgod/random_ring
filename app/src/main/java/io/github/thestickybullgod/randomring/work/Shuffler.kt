// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Planet Archives

package io.github.thestickybullgod.randomring.work

import android.content.Context
import android.util.Log
import io.github.thestickybullgod.randomring.R
import io.github.thestickybullgod.randomring.audio.ClipGenerator
import io.github.thestickybullgod.randomring.audio.SongPicker
import io.github.thestickybullgod.randomring.data.Track
import io.github.thestickybullgod.randomring.data.SettingsStore
import io.github.thestickybullgod.randomring.ringtone.RingtoneSetter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.FileNotFoundException

/** Makes one new clip and sets it as the ringtone. Runs are serialized. */
object Shuffler {
    private const val TAG = "RandomRing"
    private val mutex = Mutex()

    /** Songs tried per shuffle before giving up, when some can't be read. */
    private const val MAX_TRIES = 3

    sealed interface Outcome {
        data object Success : Outcome
        data class Failed(val message: String) : Outcome
    }

    suspend fun shuffle(context: Context): Outcome = mutex.withLock {
        val app = context.applicationContext
        val store = SettingsStore(app)
        val settings = store.current()
        val setter = RingtoneSetter(app)

        suspend fun fail(message: String): Outcome {
            store.recordError(message)
            return Outcome.Failed(message)
        }

        val tracks = settings.tracks
        if (tracks.isEmpty()) return fail(app.getString(R.string.error_no_song))
        if (!setter.canWriteSettings()) return fail(app.getString(R.string.error_no_settings_permission))
        if (setter.needsLegacyStoragePermission()) return fail(app.getString(R.string.error_no_storage_permission))

        // Remember the ringtone being replaced, so "Stop and restore" can put it back. A ringtone
        // the user picked after Random Ring took over replaces the one saved earlier.
        if (!setter.isDefaultRingtone(settings.activeClipUri) && !setter.isOwnClip(setter.currentDefaultRingtone())) {
            store.savePreviousRingtone(setter.snapshot())
        }

        // A random song (not the one just used, if there's a choice), then a random point in it.
        // If a song can't be read, try another, up to MAX_TRIES.
        val lastIndex = tracks.indexOfFirst { it.uri == settings.lastTrackUri }.takeIf { it >= 0 }
        val generator = ClipGenerator(app)
        val skipped = mutableListOf<Pair<Track, String>>()
        var clip: ClipGenerator.Clip? = null
        var used: Track? = null
        for (i in SongPicker.order(tracks.size, lastIndex).take(MAX_TRIES)) {
            val track = tracks[i]
            try {
                clip = generator.generate(track.uri, settings.clipLengthSec * 1000L)
                used = track
                break
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Can't use ${track.title}", e)
                skipped += track to reason(app, e)
            }
        }
        if (clip == null || used == null) {
            return if (tracks.size == 1) {
                fail(skipped.first().second.let { app.getString(R.string.error_single_song, it) })
            } else {
                fail(app.getString(R.string.error_all_songs, describe(skipped)))
            }
        }

        val slot = settings.activeSlot.other()
        try {
            val result = setter.install(clip, slot, settings.lines)
            store.recordClip(slot, result.uri, used, clip.startMs, clip.endMs, System.currentTimeMillis())
            val notes = buildList {
                if (skipped.isNotEmpty()) add(app.getString(R.string.error_skipped, describe(skipped)))
                if (result.sim2Set == false) add(app.getString(R.string.error_sim2_refused))
            }
            if (notes.isNotEmpty()) store.recordError(notes.joinToString("\n"))
            Outcome.Success
        } catch (e: CancellationException) {
            throw e
        } catch (e: RingtoneSetter.MissingPermissionException) {
            fail(app.getString(R.string.error_no_settings_permission))
        } catch (e: RingtoneSetter.SecondLineRefusedException) {
            fail(app.getString(R.string.error_sim2_only_refused))
        } catch (e: Exception) {
            Log.w(TAG, "Shuffle failed", e)
            fail(app.getString(R.string.error_generic, e.message ?: e.javaClass.simpleName))
        } finally {
            clip.file.delete()
        }
    }

    /** Why a song couldn't be used, in words. */
    private fun reason(app: Context, e: Exception): String = when (e) {
        is ClipGenerator.UnsupportedFormatException -> app.getString(R.string.reason_unsupported, e.mime ?: "?")
        // A moved or deleted file, or read access that Android took back.
        is FileNotFoundException, is SecurityException -> app.getString(R.string.reason_unreadable)
        else -> e.message ?: e.javaClass.simpleName
    }

    private fun describe(skipped: List<Pair<Track, String>>) =
        skipped.joinToString("; ") { (track, why) -> "${track.title} ($why)" }
}
