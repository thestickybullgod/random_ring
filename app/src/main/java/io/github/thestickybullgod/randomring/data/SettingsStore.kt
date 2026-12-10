// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Planet Archives

package io.github.thestickybullgod.randomring.data

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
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

/** Which ended calls make a new clip (when after-call shuffling is on). */
enum class ShuffleAfter {
    /** Any call that rang: answered, missed or declined. Outgoing calls are ignored. */
    EVERY_RING,

    /** Every call, incoming or outgoing. */
    EVERY_CALL,

    /** Every Nth call that rang. */
    EVERY_NTH_RING,

    /** Calls that rang and weren't answered (missed or declined). */
    MISSED_ONLY,
}

/**
 * The ringtones that were selected before Random Ring took over, so they can be restored.
 * [defaultUri] null means the ringtone was set to silent.
 */
data class RingtoneSnapshot(val defaultUri: String?, val secondLine: Map<String, String>)

/** A song in the user's list. */
data class Track(val uri: Uri, val title: String, val durationMs: Long)

data class Settings(
    /** The songs to pick from; each shuffle picks one at random, then a random point in it. */
    val tracks: List<Track>,
    /** The song the current clip came from. */
    val lastTrackUri: Uri?,
    val lastTrackTitle: String?,
    val clipLengthSec: Int,
    val autoShuffle: Boolean,
    val shuffleAfter: ShuffleAfter,
    val everyNRings: Int,
    val ringCount: Int,
    val lines: Lines,
    val periodicEnabled: Boolean,
    val periodicMinutes: Int,
    val activeSlot: Slot,
    val activeClipUri: Uri?,
    val lastClipAtMillis: Long,
    val lastClipStartMs: Long,
    val lastClipEndMs: Long,
    val lastError: String?,
    /** Null until Random Ring has saved the ringtone it replaced. */
    val previousRingtone: RingtoneSnapshot?,
) {
    companion object {
        const val MIN_CLIP_SEC = 10
        const val MAX_CLIP_SEC = 60
        const val DEFAULT_CLIP_SEC = 30
        const val DEFAULT_PERIODIC_MINUTES = 60
        val PERIODIC_CHOICES = listOf(15, 30, 60, 180, 360, 720, 1440)
        const val DEFAULT_EVERY_N_RINGS = 3
        val EVERY_N_CHOICES = listOf(2, 3, 5, 10)

        /** Android caps how many files an app may keep access to (128 on older versions). */
        const val MAX_TRACKS = 100
    }
}

class SettingsStore(context: Context) {
    private val dataStore = context.applicationContext.dataStore

    private object Keys {
        // Single-song keys from before the song list; read once to migrate.
        val TRACK_URI = stringPreferencesKey("track_uri")
        val TRACK_TITLE = stringPreferencesKey("track_title")
        val TRACK_DURATION = longPreferencesKey("track_duration_ms")
        val TRACKS = stringPreferencesKey("tracks")
        val LAST_TRACK_URI = stringPreferencesKey("last_track_uri")
        val LAST_TRACK_TITLE = stringPreferencesKey("last_track_title")
        val CLIP_LENGTH = intPreferencesKey("clip_length_sec")
        val AUTO_SHUFFLE = booleanPreferencesKey("auto_shuffle")
        val LINES = stringPreferencesKey("lines")
        val SHUFFLE_AFTER = stringPreferencesKey("shuffle_after")
        val EVERY_N_RINGS = intPreferencesKey("every_n_rings")
        val RING_COUNT = intPreferencesKey("ring_count")
        val PERIODIC_ENABLED = booleanPreferencesKey("periodic_enabled")
        val PERIODIC_MINUTES = intPreferencesKey("periodic_minutes")
        val ACTIVE_SLOT = stringPreferencesKey("active_slot")
        val ACTIVE_CLIP_URI = stringPreferencesKey("active_clip_uri")
        val LAST_CLIP_AT = longPreferencesKey("last_clip_at")
        val LAST_CLIP_START = longPreferencesKey("last_clip_start_ms")
        val LAST_CLIP_END = longPreferencesKey("last_clip_end_ms")
        val LAST_ERROR = stringPreferencesKey("last_error")
        val PREV_SAVED = booleanPreferencesKey("prev_saved")
        val PREV_DEFAULT = stringPreferencesKey("prev_default")
        val PREV_SECOND_LINE = stringSetPreferencesKey("prev_second_line")
    }

    val settings: Flow<Settings> = dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it.toSettings() }

    suspend fun current(): Settings = settings.first()

    /**
     * Adds songs to the list, skipping ones already in it, up to [Settings.MAX_TRACKS].
     * Returns the songs that were actually added.
     */
    suspend fun addTracks(new: List<Track>): List<Track> {
        var added = emptyList<Track>()
        dataStore.edit { prefs ->
            val current = prefs.tracks()
            val known = current.map { it.uri }.toMutableSet()
            added = new.filter { known.add(it.uri) }.take((Settings.MAX_TRACKS - current.size).coerceAtLeast(0))
            prefs.putTracks(current + added)
            prefs.remove(Keys.LAST_ERROR)
        }
        return added
    }

    suspend fun removeTrack(uri: Uri) = dataStore.edit { prefs ->
        prefs.putTracks(prefs.tracks().filterNot { it.uri == uri })
    }

    private fun Preferences.tracks(): List<Track> {
        val json = this[Keys.TRACKS]
        if (json == null) {
            // Migrate the single song from earlier versions.
            val uri = this[Keys.TRACK_URI] ?: return emptyList()
            return listOf(Track(uri.toUri(), this[Keys.TRACK_TITLE] ?: "?", this[Keys.TRACK_DURATION] ?: 0L))
        }
        return runCatching {
            val array = JSONArray(json)
            List(array.length()) { i ->
                val o = array.getJSONObject(i)
                Track(o.getString("uri").toUri(), o.optString("title", "?"), o.optLong("durationMs", 0L))
            }
        }.getOrDefault(emptyList())
    }

    private fun androidx.datastore.preferences.core.MutablePreferences.putTracks(tracks: List<Track>) {
        val array = JSONArray()
        tracks.forEach {
            array.put(JSONObject().put("uri", it.uri.toString()).put("title", it.title).put("durationMs", it.durationMs))
        }
        this[Keys.TRACKS] = array.toString()
        remove(Keys.TRACK_URI)
        remove(Keys.TRACK_TITLE)
        remove(Keys.TRACK_DURATION)
    }

    suspend fun setClipLength(seconds: Int) = dataStore.edit {
        it[Keys.CLIP_LENGTH] = seconds.coerceIn(Settings.MIN_CLIP_SEC, Settings.MAX_CLIP_SEC)
    }

    suspend fun setAutoShuffle(enabled: Boolean) = dataStore.edit { it[Keys.AUTO_SHUFFLE] = enabled }

    suspend fun setShuffleAfter(after: ShuffleAfter) = dataStore.edit {
        it[Keys.SHUFFLE_AFTER] = after.name
        it[Keys.RING_COUNT] = 0
    }

    suspend fun setEveryNRings(n: Int) = dataStore.edit {
        it[Keys.EVERY_N_RINGS] = n.coerceAtLeast(1)
        it[Keys.RING_COUNT] = 0
    }

    /** Counts one more ring; returns true (and starts counting again) when the Nth is reached. */
    suspend fun countRing(every: Int): Boolean {
        var due = false
        dataStore.edit {
            val count = (it[Keys.RING_COUNT] ?: 0) + 1
            due = count >= every
            it[Keys.RING_COUNT] = if (due) 0 else count
        }
        return due
    }

    suspend fun setLines(lines: Lines) = dataStore.edit { it[Keys.LINES] = lines.name }

    suspend fun setPeriodic(enabled: Boolean, minutes: Int) = dataStore.edit {
        it[Keys.PERIODIC_ENABLED] = enabled
        it[Keys.PERIODIC_MINUTES] = minutes
    }

    suspend fun recordClip(slot: Slot, uri: Uri, track: Track, startMs: Long, endMs: Long, atMillis: Long) =
        dataStore.edit {
            it[Keys.LAST_TRACK_URI] = track.uri.toString()
            it[Keys.LAST_TRACK_TITLE] = track.title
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

    suspend fun savePreviousRingtone(snapshot: RingtoneSnapshot) = dataStore.edit {
        it[Keys.PREV_SAVED] = true
        if (snapshot.defaultUri == null) it.remove(Keys.PREV_DEFAULT) else it[Keys.PREV_DEFAULT] = snapshot.defaultUri
        it[Keys.PREV_SECOND_LINE] = snapshot.secondLine.map { (k, v) -> "$k$SEP$v" }.toSet()
    }

    /** After a restore: forget the saved ringtone and the current clip, stop automatic shuffles. */
    suspend fun stopped() = dataStore.edit {
        it.remove(Keys.PREV_SAVED)
        it.remove(Keys.PREV_DEFAULT)
        it.remove(Keys.PREV_SECOND_LINE)
        it.remove(Keys.ACTIVE_CLIP_URI)
        it.remove(Keys.LAST_CLIP_AT)
        it.remove(Keys.LAST_ERROR)
        it[Keys.AUTO_SHUFFLE] = false
        it[Keys.PERIODIC_ENABLED] = false
    }

    private companion object {
        const val SEP = "\u0001"
    }

    private fun Preferences.toSettings() = Settings(
        tracks = tracks(),
        lastTrackUri = this[Keys.LAST_TRACK_URI]?.let(Uri::parse),
        lastTrackTitle = this[Keys.LAST_TRACK_TITLE],
        clipLengthSec = this[Keys.CLIP_LENGTH] ?: Settings.DEFAULT_CLIP_SEC,
        autoShuffle = this[Keys.AUTO_SHUFFLE] ?: true,
        shuffleAfter = this[Keys.SHUFFLE_AFTER]?.let { runCatching { ShuffleAfter.valueOf(it) }.getOrNull() }
            ?: ShuffleAfter.EVERY_RING,
        everyNRings = this[Keys.EVERY_N_RINGS] ?: Settings.DEFAULT_EVERY_N_RINGS,
        ringCount = this[Keys.RING_COUNT] ?: 0,
        lines = this[Keys.LINES]?.let { runCatching { Lines.valueOf(it) }.getOrNull() } ?: Lines.SIM1,
        periodicEnabled = this[Keys.PERIODIC_ENABLED] ?: false,
        periodicMinutes = this[Keys.PERIODIC_MINUTES] ?: Settings.DEFAULT_PERIODIC_MINUTES,
        activeSlot = this[Keys.ACTIVE_SLOT]?.let { runCatching { Slot.valueOf(it) }.getOrNull() } ?: Slot.A,
        activeClipUri = this[Keys.ACTIVE_CLIP_URI]?.let(Uri::parse),
        lastClipAtMillis = this[Keys.LAST_CLIP_AT] ?: 0L,
        lastClipStartMs = this[Keys.LAST_CLIP_START] ?: 0L,
        lastClipEndMs = this[Keys.LAST_CLIP_END] ?: 0L,
        lastError = this[Keys.LAST_ERROR],
        previousRingtone = if (this[Keys.PREV_SAVED] == true) {
            RingtoneSnapshot(
                defaultUri = this[Keys.PREV_DEFAULT],
                secondLine = this[Keys.PREV_SECOND_LINE].orEmpty().mapNotNull { entry ->
                    entry.split(SEP, limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] }
                }.toMap(),
            )
        } else null,
    )
}
