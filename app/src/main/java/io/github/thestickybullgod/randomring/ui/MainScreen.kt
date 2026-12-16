// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Planet Archives

package io.github.thestickybullgod.randomring.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import android.provider.Settings as SystemSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import android.media.RingtoneManager
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.thestickybullgod.randomring.R
import io.github.thestickybullgod.randomring.data.Lines
import io.github.thestickybullgod.randomring.data.Settings
import io.github.thestickybullgod.randomring.data.ShuffleAfter
import io.github.thestickybullgod.randomring.data.ShuffleMode
import io.github.thestickybullgod.randomring.data.Sim2Method
import io.github.thestickybullgod.randomring.data.Track
import io.github.thestickybullgod.randomring.work.Line
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MainScreen(vm: MainViewModel, onAbout: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val system by vm.system.collectAsStateWithLifecycle()
    val shuffling by vm.shuffling.collectAsStateWithLifecycle()
    val previewing by vm.previewing.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(shuffling) {
        if (shuffling) vm.stopPreview()
    }

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            vm.messageShown()
        }
    }

    val pickSongs = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        vm.onTracksPicked(uris)
    }
    val pickSim2Songs = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        vm.onTracksPicked(uris, sim2 = true)
    }
    val requestPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        vm.refreshSystemStatus()
    }
    val pickRingtone = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.let {
            @Suppress("DEPRECATION")
            it.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        }
        vm.onRingtonePicked(picked = result.resultCode == android.app.Activity.RESULT_OK, uri = uri)
    }
    val pickRingtoneNow by vm.pickRingtone.collectAsStateWithLifecycle()
    val pickerTitle = stringResource(R.string.restore_picker_title)
    LaunchedEffect(pickRingtoneNow) {
        if (pickRingtoneNow) {
            pickRingtone.launch(
                Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, false)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, pickerTitle),
            )
        }
    }
    var confirmRestore by remember { mutableStateOf(false) }
    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text(stringResource(R.string.restore_button)) },
            text = {
                Text(
                    system.previousTitle?.let { stringResource(R.string.restore_confirm, it) }
                        ?: stringResource(R.string.restore_confirm_pick),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmRestore = false
                    vm.stopAndRestore()
                }) { Text(stringResource(R.string.restore_confirm_yes)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRestore = false }) { Text(stringResource(R.string.restore_confirm_no)) }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = { TextButton(onClick = onAbout) { Text(stringResource(R.string.about)) } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val s = settings ?: return@Scaffold
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ---- Permissions ----
            if (!system.canWriteSettings) {
                PermissionCard(
                    title = stringResource(R.string.perm_settings_title),
                    body = stringResource(R.string.perm_settings_body),
                    button = stringResource(R.string.perm_settings_button),
                ) {
                    context.startActivity(
                        Intent(
                            SystemSettings.ACTION_MANAGE_WRITE_SETTINGS,
                            "package:${context.packageName}".toUri(),
                        ),
                    )
                }
            }
            if (system.needsStoragePermission && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                PermissionCard(
                    title = stringResource(R.string.perm_storage_title),
                    body = stringResource(R.string.perm_storage_body),
                    button = stringResource(R.string.perm_storage_button),
                ) { requestPermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) }
            }
            if (s.autoShuffle && !system.phoneStateGranted) {
                PermissionCard(
                    title = stringResource(R.string.perm_phone_title),
                    body = stringResource(R.string.perm_phone_body),
                    button = stringResource(R.string.perm_phone_button),
                ) { requestPermission.launch(Manifest.permission.READ_PHONE_STATE) }
            }

            // ---- Songs ----
            val separate = s.separateSim2List && s.lines == Lines.BOTH
            SongList(
                title = if (separate) {
                    stringResource(R.string.songs_sim1_title, s.tracks.size)
                } else {
                    pluralStringResource(R.plurals.songs_title, s.tracks.size, s.tracks.size)
                },
                tracks = s.tracks,
                onAdd = { pickSongs.launch(arrayOf("audio/*")) },
                onRemove = { vm.removeTrack(it) },
            )
            if (separate) {
                SongList(
                    title = stringResource(R.string.songs_sim2_title, s.sim2Tracks.size),
                    tracks = s.sim2Tracks,
                    onAdd = { pickSim2Songs.launch(arrayOf("audio/*")) },
                    onRemove = { vm.removeTrack(it, sim2 = true) },
                )
            }

            // ---- Clip ----
            Section(null) {
                Text(stringResource(R.string.mode_title), style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        ShuffleMode.SONG_AND_PART to R.string.mode_song_and_part,
                        ShuffleMode.PART_ONLY to R.string.mode_part_only,
                        ShuffleMode.SONG_ONLY to R.string.mode_song_only,
                    ).forEach { (mode, label) ->
                        FilterChip(
                            selected = s.shuffleMode == mode,
                            onClick = { vm.setShuffleMode(mode) },
                            label = { Text(stringResource(label)) },
                        )
                    }
                }
                Text(
                    stringResource(
                        when (s.shuffleMode) {
                            ShuffleMode.SONG_AND_PART -> R.string.mode_song_and_part_note
                            ShuffleMode.PART_ONLY -> R.string.mode_part_only_note
                            ShuffleMode.SONG_ONLY -> R.string.mode_song_only_note
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
                var length by remember(s.clipLengthSec) { mutableFloatStateOf(s.clipLengthSec.toFloat()) }
                Text(stringResource(if (s.fitToSong) R.string.clip_length_max else R.string.clip_length, length.roundToInt()))
                Slider(
                    value = length,
                    onValueChange = { length = it },
                    onValueChangeFinished = { vm.setClipLength(length.roundToInt()) },
                    valueRange = Settings.MIN_CLIP_SEC.toFloat()..Settings.MAX_CLIP_SEC.toFloat(),
                    steps = (Settings.MAX_CLIP_SEC - Settings.MIN_CLIP_SEC) / 5 - 1,
                )
                SwitchRow(stringResource(R.string.fit_to_song), s.fitToSong, vm::setFitToSong)
                if (s.fitToSong) {
                    Text(stringResource(R.string.fit_to_song_note), style = MaterialTheme.typography.bodySmall)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val haveSongs = (s.lines.includesSim1 && s.tracks.isNotEmpty()) ||
                        (s.lines.includesSim2 && s.sim2List.isNotEmpty())
                    Button(
                        onClick = vm::shuffleNow,
                        enabled = haveSongs && system.canWriteSettings && !shuffling,
                    ) {
                        Text(stringResource(if (shuffling) R.string.shuffling else R.string.shuffle_now))
                    }
                }
                // The clip being previewed is replaced (and deleted) by a shuffle.
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val both = s.lines == Lines.BOTH
                    if (s.lines.includesSim1) {
                        OutlinedButton(
                            onClick = { vm.togglePreview(Line.SIM1) },
                            enabled = s.activeClipUri != null && !shuffling,
                        ) {
                            Text(
                                stringResource(
                                    when {
                                        previewing == Line.SIM1 -> R.string.stop
                                        both -> R.string.preview_sim1
                                        else -> R.string.preview
                                    },
                                ),
                            )
                        }
                    }
                    if (s.lines.includesSim2) {
                        OutlinedButton(
                            onClick = { vm.togglePreview(Line.SIM2) },
                            enabled = s.sim2ClipUri != null && !shuffling,
                        ) {
                            Text(stringResource(if (previewing == Line.SIM2) R.string.stop else R.string.preview_sim2))
                        }
                    }
                }
            }

            // ---- Automatic ----
            Section(stringResource(R.string.auto_title)) {
                SwitchRow(stringResource(R.string.auto_after_call), s.autoShuffle) { on ->
                    vm.setAutoShuffle(on)
                    if (on && !system.phoneStateGranted) requestPermission.launch(Manifest.permission.READ_PHONE_STATE)
                }
                if (s.autoShuffle) {
                    Text(stringResource(R.string.after_title), style = MaterialTheme.typography.bodySmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            ShuffleAfter.EVERY_RING to R.string.after_every_ring,
                            ShuffleAfter.EVERY_CALL to R.string.after_every_call,
                            ShuffleAfter.EVERY_NTH_RING to R.string.after_every_nth,
                            ShuffleAfter.MISSED_ONLY to R.string.after_missed,
                        ).forEach { (after, label) ->
                            FilterChip(
                                selected = s.shuffleAfter == after,
                                onClick = { vm.setShuffleAfter(after) },
                                label = { Text(stringResource(label)) },
                            )
                        }
                    }
                    if (s.shuffleAfter == ShuffleAfter.EVERY_NTH_RING) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Settings.EVERY_N_CHOICES.forEach { n ->
                                FilterChip(
                                    selected = s.everyNRings == n,
                                    onClick = { vm.setEveryNRings(n) },
                                    label = { Text(pluralStringResource(R.plurals.after_n_rings, n, n)) },
                                )
                            }
                        }
                    }
                    Text(
                        stringResource(
                            when (s.shuffleAfter) {
                                ShuffleAfter.EVERY_RING -> R.string.after_every_ring_note
                                ShuffleAfter.EVERY_CALL -> R.string.after_every_call_note
                                ShuffleAfter.EVERY_NTH_RING -> R.string.after_every_nth_note
                                ShuffleAfter.MISSED_ONLY -> R.string.after_missed_note
                            },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                SwitchRow(stringResource(R.string.auto_periodic), s.periodicEnabled) { on ->
                    vm.setPeriodic(on, s.periodicMinutes)
                }
                if (s.periodicEnabled) {
                    Text(stringResource(R.string.auto_periodic_every), style = MaterialTheme.typography.bodySmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Settings.PERIODIC_CHOICES.forEach { minutes ->
                            FilterChip(
                                selected = s.periodicMinutes == minutes,
                                onClick = { vm.setPeriodic(true, minutes) },
                                label = {
                                    Text(
                                        if (minutes < 60) stringResource(R.string.interval_minutes, minutes)
                                        else stringResource(R.string.interval_hours, minutes / 60),
                                    )
                                },
                            )
                        }
                    }
                }
            }

            // ---- Phone line ----
            Section(stringResource(R.string.lines_title)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        Lines.SIM1 to R.string.lines_sim1,
                        Lines.SIM2 to R.string.lines_sim2,
                        Lines.BOTH to R.string.lines_both,
                    ).forEach { (lines, label) ->
                        FilterChip(
                            selected = s.lines == lines,
                            onClick = { vm.setLines(lines) },
                            label = { Text(stringResource(label)) },
                        )
                    }
                }
                Text(stringResource(R.string.lines_note), style = MaterialTheme.typography.bodySmall)
                if (s.lines.includesSim2) {
                    Text(stringResource(R.string.sim2_method_title), style = MaterialTheme.typography.bodySmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            Sim2Method.FIXED_FILE to R.string.sim2_method_file,
                            Sim2Method.PHONE_SETTING to R.string.sim2_method_setting,
                        ).forEach { (method, label) ->
                            FilterChip(
                                selected = s.sim2Method == method,
                                onClick = { vm.setSim2Method(method) },
                                label = { Text(stringResource(label)) },
                            )
                        }
                    }
                    if (s.sim2Method == Sim2Method.FIXED_FILE) {
                        Text(stringResource(R.string.sim2_file_note), style = MaterialTheme.typography.bodySmall)
                        Text(
                            stringResource(
                                when {
                                    s.sim2FileUri == null -> R.string.sim2_file_waiting
                                    system.sim2FileSelected == true -> R.string.sim2_file_selected
                                    system.sim2FileSelected == false -> R.string.sim2_file_not_selected
                                    else -> R.string.sim2_file_ready
                                },
                            ),
                            color = if (system.sim2FileSelected == false) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                        // Android lets no app write the SIM 2 ringtone setting, so this opens the
                        // phone's own SIM 2 ringtone entry, highlighted, for a one-time pick.
                        val selected = system.sim2FileSelected == true
                        val openSim2Setting = {
                            // "ringtone_2" is the SIM 2 entry's key on Motorola, Samsung and
                            // MediaTek phones; other phones just open their sound settings.
                            val key = "ringtone_2"
                            context.startActivity(
                                Intent(SystemSettings.ACTION_SOUND_SETTINGS)
                                    .putExtra(":settings:fragment_args_key", key)
                                    .putExtra(":settings:show_fragment_args", Bundle().apply {
                                        putString(":settings:fragment_args_key", key)
                                    }),
                            )
                            Toast.makeText(context, R.string.sim2_pick_hint, Toast.LENGTH_LONG).show()
                        }
                        if (selected) {
                            OutlinedButton(onClick = openSim2Setting) { Text(stringResource(R.string.sim2_open_sound)) }
                        } else {
                            Button(onClick = openSim2Setting, enabled = s.sim2FileUri != null) {
                                Text(stringResource(R.string.sim2_set_button))
                            }
                        }
                    } else {
                        Text(stringResource(R.string.sim2_setting_note), style = MaterialTheme.typography.bodySmall)
                    }
                    if (s.lines == Lines.BOTH) {
                        SwitchRow(stringResource(R.string.separate_list), s.separateSim2List) { on ->
                            vm.setSeparateSim2List(on)
                        }
                    }
                }
            }

            // ---- Status ----
            Section(stringResource(R.string.status_title)) {
                Text(
                    stringResource(
                        if (system.canWriteSettings) R.string.status_settings_ok else R.string.status_settings_missing,
                    ),
                )
                Text(
                    stringResource(
                        if (system.phoneStateGranted) R.string.status_phone_ok else R.string.status_phone_missing,
                    ),
                )
                val both = s.lines == Lines.BOTH
                if (s.lines.includesSim1) {
                    if (s.lastClipAtMillis > 0) {
                        Text(
                            stringResource(
                                if (both) R.string.status_sim1_clip else R.string.status_last_clip,
                                formatWhen(context, s.lastClipAtMillis),
                                formatDuration(s.lastClipStartMs),
                                formatDuration(s.lastClipEndMs),
                            ),
                        )
                        s.lastTrackTitle?.let { Text(stringResource(R.string.status_last_song, it)) }
                    } else {
                        Text(stringResource(R.string.status_no_clip))
                    }
                }
                if (s.lines.includesSim2 && s.sim2ClipAtMillis > 0 && s.sim2ClipUri != null) {
                    Text(
                        stringResource(
                            R.string.status_sim2_clip,
                            formatWhen(context, s.sim2ClipAtMillis),
                            formatDuration(s.sim2ClipStartMs),
                            formatDuration(s.sim2ClipEndMs),
                        ),
                    )
                    s.sim2TrackTitle?.let { Text(stringResource(R.string.status_last_song, it)) }
                }
                if (s.autoShuffle && s.shuffleAfter == ShuffleAfter.EVERY_NTH_RING) {
                    Text(stringResource(R.string.status_rings_left, s.everyNRings - s.ringCount))
                }
                if (system.lastCallEndMillis > 0) {
                    Text(stringResource(R.string.status_last_call, formatWhen(context, system.lastCallEndMillis)))
                }
                if (!system.ourRingtoneActive) {
                    Text(stringResource(R.string.status_not_active), color = MaterialTheme.colorScheme.tertiary)
                }
                s.lastError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }

            // ---- Stop ----
            if (s.activeClipUri != null || s.sim2ClipUri != null || s.autoShuffle || s.periodicEnabled) {
                Section(null) {
                    Text(
                        system.previousTitle?.let { stringResource(R.string.restore_previous, it) }
                            ?: stringResource(R.string.restore_none_saved),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedButton(onClick = { confirmRestore = true }, enabled = !shuffling) {
                        Text(stringResource(R.string.restore_button))
                    }
                }
            }
        }
    }
}

@Composable
private fun SongList(title: String, tracks: List<Track>, onAdd: () -> Unit, onRemove: (Uri) -> Unit) {
    Section(title) {
        if (tracks.isEmpty()) Text(stringResource(R.string.song_none))
        tracks.forEach { track ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(track.title, style = MaterialTheme.typography.titleSmall)
                    if (track.durationMs > 0) {
                        Text(formatDuration(track.durationMs), style = MaterialTheme.typography.bodySmall)
                    }
                }
                TextButton(onClick = { onRemove(track.uri) }) { Text(stringResource(R.string.song_remove)) }
            }
        }
        OutlinedButton(onClick = onAdd) {
            Text(stringResource(if (tracks.isEmpty()) R.string.song_pick else R.string.song_add))
        }
    }
}

@Composable
private fun Section(title: String?, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (title != null) Text(title, style = MaterialTheme.typography.titleSmall)
            content()
        }
    }
}

@Composable
private fun PermissionCard(title: String, body: String, button: String, onClick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(body)
            Button(onClick = onClick) { Text(button) }
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
