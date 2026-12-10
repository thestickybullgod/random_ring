// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Planet Archives

package io.github.thestickybullgod.randomring.work

import android.content.Context
import android.util.Log
import io.github.thestickybullgod.randomring.R
import io.github.thestickybullgod.randomring.audio.ClipGenerator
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

        val track = settings.trackUri ?: return fail(app.getString(R.string.error_no_song))
        if (!setter.canWriteSettings()) return fail(app.getString(R.string.error_no_settings_permission))
        if (setter.needsLegacyStoragePermission()) return fail(app.getString(R.string.error_no_storage_permission))

        // Remember the ringtone being replaced, so "Stop and restore" can put it back. A ringtone
        // the user picked after Random Ring took over replaces the one saved earlier.
        if (!setter.isDefaultRingtone(settings.activeClipUri) && !setter.isOwnClip(setter.currentDefaultRingtone())) {
            store.savePreviousRingtone(setter.snapshot())
        }

        val slot = settings.activeSlot.other()
        var clip: ClipGenerator.Clip? = null
        try {
            clip = ClipGenerator(app).generate(track, settings.clipLengthSec * 1000L)
            val result = setter.install(clip, slot, settings.lines)
            store.recordClip(slot, result.uri, clip.startMs, clip.endMs, System.currentTimeMillis())
            if (result.sim2Set == false) {
                store.recordError(app.getString(R.string.error_sim2_refused))
            }
            Outcome.Success
        } catch (e: CancellationException) {
            throw e
        } catch (e: ClipGenerator.UnsupportedFormatException) {
            fail(app.getString(R.string.error_unsupported, e.mime ?: "?"))
        } catch (e: FileNotFoundException) {
            fail(app.getString(R.string.error_song_unreadable))
        } catch (e: RingtoneSetter.MissingPermissionException) {
            fail(app.getString(R.string.error_no_settings_permission))
        } catch (e: SecurityException) {
            // Most often: the persisted read permission for the song was revoked.
            fail(app.getString(R.string.error_song_unreadable))
        } catch (e: Exception) {
            Log.w(TAG, "Shuffle failed", e)
            fail(app.getString(R.string.error_generic, e.message ?: e.javaClass.simpleName))
        } finally {
            clip?.file?.delete()
        }
    }
}
