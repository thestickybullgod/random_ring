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
import androidx.core.net.toUri
import io.github.thestickybullgod.randomring.audio.ClipGenerator
import io.github.thestickybullgod.randomring.data.RingtoneSnapshot
import java.io.File
import java.io.IOException

/**
 * Publishes clips to MediaStore and sets them as ringtones.
 *
 * SIM 1 (the default ringtone) gets a new MediaStore entry for every clip, named after the A/B
 * slot it fills, and older clips are deleted once the new one is set. A fresh URI every time
 * matters: some phones, Samsung especially, cache the ringtone by URI and ignore a file
 * rewritten in place.
 *
 * SIM 2 has no public API. Random Ring either writes the phone maker's own setting (refused on
 * many phones) or keeps one fixed file the user selects once, and rewrites its contents.
 */
class RingtoneSetter(private val context: Context) {

    class MissingPermissionException(message: String) : SecurityException(message)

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

    /** Puts back the ringtones in [snapshot] and deletes this app's clips, except [keep]. */
    fun restore(snapshot: RingtoneSnapshot, keep: Set<Uri> = emptySet()) {
        setDefault(snapshot.defaultUri?.let(Uri::parse))
        for ((key, value) in snapshot.secondLine) {
            runCatching {
                if (Settings.System.getString(resolver, key) != value) Settings.System.putString(resolver, key, value)
            }
        }
        deleteOtherClips(keep)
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

    private fun checkCanPublish() {
        if (!canWriteSettings()) throw MissingPermissionException("WRITE_SETTINGS not granted")
        if (needsLegacyStoragePermission()) throw MissingPermissionException("Storage permission not granted")
    }

    /** Adds [clip] to MediaStore as a new ringtone entry; [label] goes into its file name. */
    fun publish(clip: ClipGenerator.Clip, label: String, title: String = TITLE): Uri {
        checkCanPublish()
        val name = "random_ring_${label}_${System.currentTimeMillis()}.${clip.extension}"
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            insertScoped(clip, name, title)
        } else {
            insertLegacy(clip, name, title)
        }
    }

    /** Deletes one of this app's entries, ignoring errors. */
    fun delete(uri: Uri) {
        runCatching { resolver.delete(uri, null, null) }
    }

    /**
     * Android has no public API for a second SIM's ringtone; manufacturers store it in their
     * own system setting. Since Android 6, writing a non-standard key is often refused, so
     * this is best-effort: it returns true if at least one known key was written.
     */
    fun setSecondLine(uri: Uri): Boolean {
        checkCanPublish()
        var any = false
        for (key in SECOND_LINE_KEYS) {
            val ok = runCatching { Settings.System.putString(resolver, key, uri.toString()) }
                .getOrDefault(false)
            any = any || ok
        }
        return any
    }

    /**
     * Writes [clip] into the fixed SIM 2 file, which the user selects once as the SIM 2
     * ringtone. Rewrites [existing] in place when it still exists; otherwise creates the file
     * and returns its new URI (the user then has to select it again).
     */
    fun writeFixedFile(existing: Uri?, clip: ClipGenerator.Clip): Uri {
        checkCanPublish()
        if (existing != null && exists(existing)) {
            try {
                resolver.openOutputStream(existing, "wt")?.use { out ->
                    clip.file.inputStream().use { it.copyTo(out) }
                } ?: throw IOException("Can't open the SIM 2 file")
                // MediaStore rescans the file when it's closed.
                return existing
            } catch (e: Exception) {
                if (exists(existing)) throw e
            }
        }
        val name = "$FIXED_SIM2_NAME.${clip.extension}"
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            insertScoped(clip, name, FIXED_SIM2_TITLE)
        } else {
            insertLegacy(clip, name, FIXED_SIM2_TITLE)
        }
    }

    /** True if [uri] still names an entry in MediaStore. */
    fun exists(uri: Uri): Boolean = runCatching {
        resolver.query(uri, arrayOf(MediaStore.MediaColumns._ID), null, null, null)?.use { it.moveToFirst() } ?: false
    }.getOrDefault(false)

    /**
     * Whether the phone's second-line ringtone setting points to [uri]: true or false when the
     * setting can be read, null when Android doesn't let apps read it.
     */
    fun isSecondLineUsing(uri: Uri): Boolean? {
        val id = runCatching { ContentUris.parseId(uri) }.getOrNull() ?: return null
        val values = SECOND_LINE_KEYS.mapNotNull { key ->
            runCatching { Settings.System.getString(resolver, key) }.getOrNull()
        }
        if (values.isEmpty()) return null
        return values.any { v -> runCatching { ContentUris.parseId(v.toUri()) }.getOrNull() == id }
    }

    private fun ringtoneValues(clip: ClipGenerator.Clip, title: String) = ContentValues().apply {
        put(MediaStore.MediaColumns.TITLE, title)
        put(MediaStore.MediaColumns.MIME_TYPE, clip.mimeType)
        put(MediaStore.Audio.AudioColumns.IS_RINGTONE, 1)
        put(MediaStore.Audio.AudioColumns.IS_NOTIFICATION, 0)
        put(MediaStore.Audio.AudioColumns.IS_ALARM, 0)
        put(MediaStore.Audio.AudioColumns.IS_MUSIC, 0)
    }

    private fun insertScoped(clip: ClipGenerator.Clip, name: String, title: String): Uri {
        val values = ringtoneValues(clip, title).apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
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
    private fun insertLegacy(clip: ClipGenerator.Clip, name: String, title: String): Uri {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_RINGTONES), FOLDER)
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Can't create $dir")
        val file = File(dir, name)
        clip.file.copyTo(file, overwrite = true)
        val values = ringtoneValues(clip, title).apply {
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
     * Deletes every clip this app made except those in [keep]. On Android 10+ an app without
     * media read permission only sees its own files, so this can't touch anything else.
     */
    @Suppress("DEPRECATION")
    fun deleteOtherClips(keep: Set<Uri>) {
        val keepIds = keep.mapNotNull { runCatching { ContentUris.parseId(it) }.getOrNull() }.toSet()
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
                    if (id !in keepIds) stale += id to (if (scoped) null else c.getString(1))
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
        const val FIXED_SIM2_TITLE = "Random Ring (SIM 2)"
        private const val FIXED_SIM2_NAME = "random_ring_sim2"
        const val FOLDER = "RandomRing"
        val RELATIVE_PATH = "${Environment.DIRECTORY_RINGTONES}/$FOLDER/"

        /** Known vendor keys for the second SIM's ringtone (Samsung/MediaTek, Oppo/OnePlus/realme, Xiaomi). */
        private val SECOND_LINE_KEYS = listOf("ringtone_2", "ringtone_sim2", "ringtone_sound_slot_2")
    }
}
