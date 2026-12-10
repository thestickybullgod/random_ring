// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Planet Archives

package io.github.thestickybullgod.randomring.ringtone

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import io.github.thestickybullgod.randomring.audio.ClipGenerator
import io.github.thestickybullgod.randomring.data.Lines
import io.github.thestickybullgod.randomring.data.RingtoneSnapshot
import io.github.thestickybullgod.randomring.data.Slot
import java.io.File
import java.io.IOException

/**
 * Publishes clips to MediaStore and sets them as the ringtone.
 *
 * Each clip becomes a new MediaStore entry (named after the A/B slot it fills), and older
 * clips are deleted once the new one is set. A fresh URI every time matters: some phones,
 * Samsung especially, cache the ringtone by URI and ignore a file rewritten in place.
 */
class RingtoneSetter(private val context: Context) {

    class MissingPermissionException(message: String) : SecurityException(message)

    /** The phone refused a write to its second-line ringtone setting. */
    class SecondLineRefusedException : IOException("Second-line ringtone setting refused")

    data class Result(
        val uri: Uri,
        /** Whether the second-line ringtone was set; null if it wasn't asked for. */
        val sim2Set: Boolean?,
    )

    private val resolver get() = context.contentResolver

    fun canWriteSettings(): Boolean = Settings.System.canWrite(context)

    fun needsLegacyStoragePermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED

    fun currentDefaultRingtone(): Uri? =
        runCatching { RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE) }
            .getOrNull()

    /** The ringtones selected right now, to put back later. */
    fun snapshot(): RingtoneSnapshot = RingtoneSnapshot(
        defaultUri = currentDefaultRingtone()?.toString(),
        secondLine = SECOND_LINE_KEYS.mapNotNull { key ->
            runCatching { Settings.System.getString(resolver, key) }.getOrNull()?.let { key to it }
        }.toMap(),
    )

    /** True if [uri] is a clip this app made (it lives in Ringtones/RandomRing/). */
    @Suppress("DEPRECATION")
    fun isOwnClip(uri: Uri?): Boolean {
        if (uri == null || uri.authority != MediaStore.AUTHORITY) return false
        val column = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.MediaColumns.RELATIVE_PATH
        } else {
            MediaStore.MediaColumns.DATA
        }
        return runCatching {
            resolver.query(uri, arrayOf(column), null, null, null)?.use { c ->
                if (!c.moveToFirst()) return@use false
                val path = c.getString(0).orEmpty()
                path.contains("/$FOLDER/") || path.startsWith(RELATIVE_PATH)
            } ?: false
        }.getOrDefault(false)
    }

    /** Sets the default ringtone ([uri] null = silent). */
    fun setDefault(uri: Uri?) {
        if (!canWriteSettings()) throw MissingPermissionException("WRITE_SETTINGS not granted")
        RingtoneManager.setActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE, uri)
    }

    /** Puts back the ringtones in [snapshot] and deletes this app's clips. */
    fun restore(snapshot: RingtoneSnapshot) {
        setDefault(snapshot.defaultUri?.let(Uri::parse))
        for ((key, value) in snapshot.secondLine) {
            runCatching {
                if (Settings.System.getString(resolver, key) != value) Settings.System.putString(resolver, key, value)
            }
        }
        deleteOtherClips(keep = null)
    }

    /** A display name for a ringtone URI, or null if it can't be read. */
    fun titleOf(uri: Uri): String? =
        runCatching { RingtoneManager.getRingtone(context, uri)?.getTitle(context) }.getOrNull()

    /** True if the phone's default ringtone is [clipUri] (compared by media id). */
    fun isDefaultRingtone(clipUri: Uri?): Boolean {
        val current = currentDefaultRingtone() ?: return false
        if (clipUri == null) return false
        val a = runCatching { ContentUris.parseId(current) }.getOrNull()
        val b = runCatching { ContentUris.parseId(clipUri) }.getOrNull()
        return a != null && a == b && current.authority == clipUri.authority
    }

    /** Publishes [clip], sets it for [lines], and removes older clips. */
    fun install(clip: ClipGenerator.Clip, slot: Slot, lines: Lines): Result {
        if (!canWriteSettings()) throw MissingPermissionException("WRITE_SETTINGS not granted")
        if (needsLegacyStoragePermission()) throw MissingPermissionException("Storage permission not granted")

        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            insertScoped(clip, slot)
        } else {
            insertLegacy(clip, slot)
        }

        var sim2Set: Boolean? = null
        try {
            if (lines.includesSim1) {
                RingtoneManager.setActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE, uri)
            }
            if (lines.includesSim2) {
                sim2Set = setSecondLine(uri)
                if (!sim2Set && !lines.includesSim1) {
                    throw SecondLineRefusedException()
                }
            }
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }

        deleteOtherClips(keep = uri)
        return Result(uri, sim2Set)
    }

    /**
     * Android has no public API for a second SIM's ringtone; manufacturers store it in their
     * own system setting. Since Android 6, writing a non-standard key is often refused, so
     * this is best-effort: it returns true if at least one known key was written.
     */
    private fun setSecondLine(uri: Uri): Boolean {
        var any = false
        for (key in SECOND_LINE_KEYS) {
            val ok = runCatching { Settings.System.putString(resolver, key, uri.toString()) }
                .getOrDefault(false)
            any = any || ok
        }
        return any
    }

    private fun displayName(slot: Slot, clip: ClipGenerator.Clip) =
        "random_ring_${slot.name.lowercase()}_${System.currentTimeMillis()}.${clip.extension}"

    private fun ringtoneValues(clip: ClipGenerator.Clip) = ContentValues().apply {
        put(MediaStore.MediaColumns.TITLE, TITLE)
        put(MediaStore.MediaColumns.MIME_TYPE, clip.mimeType)
        put(MediaStore.Audio.AudioColumns.IS_RINGTONE, 1)
        put(MediaStore.Audio.AudioColumns.IS_NOTIFICATION, 0)
        put(MediaStore.Audio.AudioColumns.IS_ALARM, 0)
        put(MediaStore.Audio.AudioColumns.IS_MUSIC, 0)
    }

    private fun insertScoped(clip: ClipGenerator.Clip, slot: Slot): Uri {
        val values = ringtoneValues(clip).apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName(slot, clip))
            put(MediaStore.MediaColumns.RELATIVE_PATH, RELATIVE_PATH)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("MediaStore refused the new ringtone")
        try {
            resolver.openOutputStream(uri, "w")?.use { out ->
                clip.file.inputStream().use { it.copyTo(out) }
            } ?: throw IOException("Can't write the new ringtone")
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
        return uri
    }

    @Suppress("DEPRECATION")
    private fun insertLegacy(clip: ClipGenerator.Clip, slot: Slot): Uri {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_RINGTONES), FOLDER)
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Can't create $dir")
        val file = File(dir, displayName(slot, clip))
        clip.file.copyTo(file, overwrite = true)
        val values = ringtoneValues(clip).apply {
            put(MediaStore.MediaColumns.DATA, file.absolutePath)
            put(MediaStore.MediaColumns.SIZE, file.length())
        }
        return resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
            ?: run {
                file.delete()
                throw IOException("MediaStore refused the new ringtone")
            }
    }

    /**
     * Deletes every clip this app made except [keep]. On Android 10+ an app without media
     * read permission only sees its own files, so this can't touch anything else.
     */
    @Suppress("DEPRECATION")
    fun deleteOtherClips(keep: Uri?) {
        val keepId = keep?.let { runCatching { ContentUris.parseId(it) }.getOrNull() }
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val scoped = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val projection = if (scoped) {
            arrayOf(MediaStore.MediaColumns._ID)
        } else {
            arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DATA)
        }
        val (selection, args) = if (scoped) {
            "${MediaStore.MediaColumns.RELATIVE_PATH} = ?" to arrayOf(RELATIVE_PATH)
        } else {
            "${MediaStore.MediaColumns.DATA} LIKE ?" to arrayOf("%/${Environment.DIRECTORY_RINGTONES}/$FOLDER/%")
        }
        val stale = mutableListOf<Pair<Long, String?>>()
        runCatching {
            resolver.query(collection, projection, selection, args, null)?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    if (id != keepId) stale += id to (if (scoped) null else c.getString(1))
                }
            }
        }
        for ((id, path) in stale) {
            runCatching { resolver.delete(ContentUris.withAppendedId(collection, id), null, null) }
            path?.let { runCatching { File(it).delete() } }
        }
    }

    companion object {
        const val TITLE = "Random Ring"
        const val FOLDER = "RandomRing"
        val RELATIVE_PATH = "${Environment.DIRECTORY_RINGTONES}/$FOLDER/"

        /** Known vendor keys for the second SIM's ringtone (Samsung/MediaTek, Oppo/OnePlus/realme, Xiaomi). */
        private val SECOND_LINE_KEYS = listOf("ringtone_2", "ringtone_sim2", "ringtone_sound_slot_2")
    }
}
