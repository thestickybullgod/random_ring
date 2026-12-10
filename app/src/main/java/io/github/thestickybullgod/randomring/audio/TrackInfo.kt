// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Planet Archives

package io.github.thestickybullgod.randomring.audio

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns

data class TrackInfo(val title: String, val durationMs: Long)

object TrackInfoReader {
    /** Reads the song's display title and duration. Never throws for unreadable metadata. */
    fun read(context: Context, uri: Uri): TrackInfo {
        var title: String? = null
        var artist: String? = null
        var durationMs = 0L
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
        } catch (_: RuntimeException) {
            // Fall back to the file name below.
        } finally {
            runCatching { retriever.release() }
        }

        val display = when {
            !title.isNullOrBlank() && !artist.isNullOrBlank() -> "$artist – $title"
            !title.isNullOrBlank() -> title
            else -> displayName(context, uri) ?: uri.lastPathSegment ?: "?"
        }
        return TrackInfo(display, durationMs)
    }

    fun durationMs(context: Context, uri: Uri): Long = read(context, uri).durationMs

    private fun displayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull()
}
