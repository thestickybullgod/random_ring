// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Planet Archives

package io.github.thestickybullgod.randomring.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun RandomRingApp(vm: MainViewModel = viewModel()) {
    var showAbout by rememberSaveable { mutableStateOf(false) }

    // Permissions are granted in other screens; re-check when the user comes back.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshSystemStatus() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.stopPreview() }

    if (showAbout) {
        BackHandler { showAbout = false }
        AboutScreen(onBack = { showAbout = false })
    } else {
        MainScreen(vm, onAbout = { showAbout = true })
    }
}
