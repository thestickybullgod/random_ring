// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Planet Archives

package io.github.thestickybullgod.randomring.data

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.dataStore by preferencesDataStore(name = "settings")

/** The two MediaStore entries the app alternates between (see RingtoneSetter). */
enum class Slot {
    A, B;

    fun other(): Slot = if (this == A) B else A
}

/** Which phone line(s) get the shuffled clip. */
enum class Lines {
    /** The default ringtone (SIM 1 on most dual-SIM phones). Public Android API. */
    SIM1,

    /** The second line only (vendor setting, best-effort). */
    SIM2,

    /** Both lines. */
    BOTH;

    val includesSim1: Boolean get() = this != SIM2
    val includesSim2: Boolean get() = this != SIM1
}

data class Settings(
    val trackUri: Uri?,
    val trackTitle: String?,
    val trackDurationMs: Long,
    val clipLengthSec: Int,
    val autoShuffle: Boolean,
    val lines: Lines,
    val periodicEnabled: Boolean,
    val periodicMinutes: Int,
    val activeSlot: Slot,
    val activeClipUri: Uri?,
    val lastClipAtMillis: Long,
    val lastClipStartMs: Long,
    val lastClipEndMs: Long,
    val lastError: String?,
) {
    companion object {
        const val MIN_CLIP_SEC = 10
        const val MAX_CLIP_SEC = 60
        const val DEFAULT_CLIP_SEC = 30
        const val DEFAULT_PERIODIC_MINUTES = 60
        val PERIODIC_CHOICES = listOf(15, 30, 60, 180, 360, 720, 1440)
    }
}

class SettingsStore(context: Context) {
    private val dataStore = context.applicationContext.dataStore

    private object Keys {
        val TRACK_URI = stringPreferencesKey("track_uri")
        val TRACK_TITLE = stringPreferencesKey("track_title")
        val TRACK_DURATION = longPreferencesKey("track_duration_ms")
        val CLIP_LENGTH = intPreferencesKey("clip_length_sec")
        val AUTO_SHUFFLE = booleanPreferencesKey("auto_shuffle")
        val LINES = stringPreferencesKey("lines")
        val PERIODIC_ENABLED = booleanPreferencesKey("periodic_enabled")
        val PERIODIC_MINUTES = intPreferencesKey("periodic_minutes")
        val ACTIVE_SLOT = stringPreferencesKey("active_slot")
        val ACTIVE_CLIP_URI = stringPreferencesKey("active_clip_uri")
        val LAST_CLIP_AT = longPreferencesKey("last_clip_at")
        val LAST_CLIP_START = longPreferencesKey("last_clip_start_ms")
        val LAST_CLIP_END = longPreferencesKey("last_clip_end_ms")
        val LAST_ERROR = stringPreferencesKey("last_error")
    }

    val settings: Flow<Settings> = dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it.toSettings() }

    suspend fun current(): Settings = settings.first()

    suspend fun setTrack(uri: Uri, title: String, durationMs: Long) = dataStore.edit {
        it[Keys.TRACK_URI] = uri.toString()
        it[Keys.TRACK_TITLE] = title
        it[Keys.TRACK_DURATION] = durationMs
        it.remove(Keys.LAST_ERROR)
    }

    suspend fun setClipLength(seconds: Int) = dataStore.edit {
        it[Keys.CLIP_LENGTH] = seconds.coerceIn(Settings.MIN_CLIP_SEC, Settings.MAX_CLIP_SEC)
    }

    suspend fun setAutoShuffle(enabled: Boolean) = dataStore.edit { it[Keys.AUTO_SHUFFLE] = enabled }

    suspend fun setLines(lines: Lines) = dataStore.edit { it[Keys.LINES] = lines.name }

    suspend fun setPeriodic(enabled: Boolean, minutes: Int) = dataStore.edit {
        it[Keys.PERIODIC_ENABLED] = enabled
        it[Keys.PERIODIC_MINUTES] = minutes
    }

    suspend fun recordClip(slot: Slot, uri: Uri, startMs: Long, endMs: Long, atMillis: Long) =
        dataStore.edit {
            it[Keys.ACTIVE_SLOT] = slot.name
            it[Keys.ACTIVE_CLIP_URI] = uri.toString()
            it[Keys.LAST_CLIP_AT] = atMillis
            it[Keys.LAST_CLIP_START] = startMs
            it[Keys.LAST_CLIP_END] = endMs
            it.remove(Keys.LAST_ERROR)
        }

    suspend fun recordError(message: String?) = dataStore.edit {
        if (message == null) it.remove(Keys.LAST_ERROR) else it[Keys.LAST_ERROR] = message
    }

    private fun Preferences.toSettings() = Settings(
        trackUri = this[Keys.TRACK_URI]?.let(Uri::parse),
        trackTitle = this[Keys.TRACK_TITLE],
        trackDurationMs = this[Keys.TRACK_DURATION] ?: 0L,
        clipLengthSec = this[Keys.CLIP_LENGTH] ?: Settings.DEFAULT_CLIP_SEC,
        autoShuffle = this[Keys.AUTO_SHUFFLE] ?: true,
        lines = this[Keys.LINES]?.let { runCatching { Lines.valueOf(it) }.getOrNull() } ?: Lines.SIM1,
        periodicEnabled = this[Keys.PERIODIC_ENABLED] ?: false,
        periodicMinutes = this[Keys.PERIODIC_MINUTES] ?: Settings.DEFAULT_PERIODIC_MINUTES,
        activeSlot = this[Keys.ACTIVE_SLOT]?.let { runCatching { Slot.valueOf(it) }.getOrNull() } ?: Slot.A,
        activeClipUri = this[Keys.ACTIVE_CLIP_URI]?.let(Uri::parse),
        lastClipAtMillis = this[Keys.LAST_CLIP_AT] ?: 0L,
        lastClipStartMs = this[Keys.LAST_CLIP_START] ?: 0L,
        lastClipEndMs = this[Keys.LAST_CLIP_END] ?: 0L,
        lastError = this[Keys.LAST_ERROR],
    )
}
