// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Planet Archives

package io.github.thestickybullgod.randomring.ui

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkManager
import io.github.thestickybullgod.randomring.R
import io.github.thestickybullgod.randomring.audio.TrackInfoReader
import io.github.thestickybullgod.randomring.data.Lines
import io.github.thestickybullgod.randomring.data.Settings
import io.github.thestickybullgod.randomring.data.SettingsStore
import io.github.thestickybullgod.randomring.data.ShuffleAfter
import io.github.thestickybullgod.randomring.data.Track
import io.github.thestickybullgod.randomring.receivers.CallStateLog
import io.github.thestickybullgod.randomring.ringtone.RingtoneSetter
import io.github.thestickybullgod.randomring.work.ShuffleScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Things the app can't observe, re-read whenever the screen resumes. */
data class SystemStatus(
    val canWriteSettings: Boolean = false,
    val phoneStateGranted: Boolean = false,
    val needsStoragePermission: Boolean = false,
    val ourRingtoneActive: Boolean = true,
    val lastCallEndMillis: Long = 0L,
    /** Title of the ringtone "Stop and restore" would put back; null if none was saved. */
    val previousTitle: String? = null,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val store = SettingsStore(app)
    private val setter = RingtoneSetter(app)

    val settings: StateFlow<Settings?> =
        store.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val shuffling: StateFlow<Boolean> = WorkManager.getInstance(app)
        .getWorkInfosForUniqueWorkFlow(ShuffleScheduler.UNIQUE_ONE_TIME)
        .map { infos -> infos.any { !it.state.isFinished } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _system = MutableStateFlow(SystemStatus())
    val system: StateFlow<SystemStatus> = _system.asStateFlow()

    private val _previewing = MutableStateFlow(false)
    val previewing: StateFlow<Boolean> = _previewing.asStateFlow()
    private var player: MediaPlayer? = null

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init {
        // Re-check "is our clip still the ringtone?" whenever a new clip is recorded.
        viewModelScope.launch { store.settings.collect { refreshSystemStatus() } }
    }

    fun refreshSystemStatus() {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val s = store.current()
            val status = withContext(Dispatchers.IO) {
                SystemStatus(
                    canWriteSettings = setter.canWriteSettings(),
                    phoneStateGranted = app.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) ==
                        PackageManager.PERMISSION_GRANTED,
                    needsStoragePermission = setter.needsLegacyStoragePermission(),
                    ourRingtoneActive = s.activeClipUri == null || !s.lines.includesSim1 ||
                        setter.isDefaultRingtone(s.activeClipUri),
                    lastCallEndMillis = CallStateLog.lastCallEnd(app),
                    previousTitle = s.previousRingtone?.let { prev ->
                        prev.defaultUri?.let { setter.titleOf(it.toUri()) }
                            ?: app.getString(if (prev.defaultUri == null) R.string.restore_silent else R.string.restore_unknown)
                    },
                )
            }
            _system.value = status
        }
    }

    /** Adds the songs the user picked to the list. */
    fun onTracksPicked(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val resolver = app.contentResolver
            val wasEmpty = store.current().tracks.isEmpty()
            val picked = uris.distinct().map { uri ->
                // Keep read access so background shuffles can still open the song.
                runCatching { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                val info = TrackInfoReader.read(app, uri)
                Track(uri, info.title, info.durationMs)
            }
            val added = store.addTracks(picked).map { it.uri }.toSet()
            // Give back access to songs that weren't added (duplicates, or over the limit).
            val current = store.current().tracks.map { it.uri }.toSet()
            picked.filter { it.uri !in added && it.uri !in current }.forEach {
                runCatching { resolver.releasePersistableUriPermission(it.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            }
            if (added.size < picked.size && current.size >= Settings.MAX_TRACKS) {
                _message.value = app.getString(R.string.songs_limit, Settings.MAX_TRACKS)
            }
            if (wasEmpty && added.isNotEmpty() && setter.canWriteSettings()) {
                ShuffleScheduler.shuffleNow(app, ShuffleScheduler.TRIGGER_MANUAL)
            }
        }
    }

    fun removeTrack(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            store.removeTrack(uri)
            runCatching {
                app.contentResolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    fun setClipLength(seconds: Int) = viewModelScope.launch { store.setClipLength(seconds) }

    fun setAutoShuffle(enabled: Boolean) = viewModelScope.launch { store.setAutoShuffle(enabled) }

    fun setShuffleAfter(after: ShuffleAfter) = viewModelScope.launch { store.setShuffleAfter(after) }

    fun setEveryNRings(n: Int) = viewModelScope.launch { store.setEveryNRings(n) }

    fun setLines(lines: Lines) = viewModelScope.launch { store.setLines(lines) }

    fun setPeriodic(enabled: Boolean, minutes: Int) = viewModelScope.launch {
        store.setPeriodic(enabled, minutes)
        ShuffleScheduler.applyPeriodic(getApplication(), enabled, minutes)
    }

    private val _pickRingtone = MutableStateFlow(false)

    /** True when the UI should open the system ringtone picker (no saved ringtone to restore). */
    val pickRingtone: StateFlow<Boolean> = _pickRingtone.asStateFlow()

    /**
     * Stops Random Ring: turns off automatic and timer shuffles, then restores the ringtone it
     * replaced. If none was saved, asks the UI to let the user pick one.
     */
    fun stopAndRestore() {
        val app = getApplication<Application>()
        stopPreview()
        viewModelScope.launch {
            val s = store.current()
            val previous = s.previousRingtone
            ShuffleScheduler.applyPeriodic(app, false, s.periodicMinutes)
            WorkManager.getInstance(app).cancelUniqueWork(ShuffleScheduler.UNIQUE_ONE_TIME)
            if (!setter.canWriteSettings()) {
                store.setAutoShuffle(false)
                store.setPeriodic(false, s.periodicMinutes)
                _message.value = app.getString(R.string.error_no_settings_permission)
                return@launch
            }
            if (previous == null) {
                store.setAutoShuffle(false)
                store.setPeriodic(false, s.periodicMinutes)
                _pickRingtone.value = true
                return@launch
            }
            val ok = withContext(Dispatchers.IO) { runCatching { setter.restore(previous) }.isSuccess }
            if (ok) {
                store.stopped()
                _message.value = app.getString(R.string.restore_done)
            } else {
                _message.value = app.getString(R.string.restore_failed)
            }
            refreshSystemStatus()
        }
    }

    /** Result of the system ringtone picker; [picked] false means the user cancelled. */
    fun onRingtonePicked(picked: Boolean, uri: Uri?) {
        _pickRingtone.value = false
        if (!picked) return
        val app = getApplication<Application>()
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    setter.setDefault(uri)
                    setter.deleteOtherClips(keep = uri?.takeIf { setter.isOwnClip(it) })
                }.isSuccess
            }
            if (ok) {
                store.stopped()
                _message.value = app.getString(R.string.restore_done)
            } else {
                _message.value = app.getString(R.string.restore_failed)
            }
            refreshSystemStatus()
        }
    }

    fun shuffleNow() = ShuffleScheduler.shuffleNow(getApplication(), ShuffleScheduler.TRIGGER_MANUAL)

    fun togglePreview() {
        if (_previewing.value) {
            stopPreview()
            return
        }
        val app = getApplication<Application>()
        val uri = settings.value?.activeClipUri ?: return
        try {
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                setDataSource(app, uri)
                setOnCompletionListener { stopPreview() }
                setOnErrorListener { _, _, _ -> stopPreview(); true }
                prepare()
                start()
            }
            _previewing.value = true
        } catch (e: Exception) {
            stopPreview()
            _message.value = app.getString(R.string.error_preview)
        }
    }

    fun stopPreview() {
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        _previewing.value = false
    }

    fun messageShown() {
        _message.value = null
    }

    override fun onCleared() {
        stopPreview()
    }
}
