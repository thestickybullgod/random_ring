// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Planet Archives

package io.github.thestickybullgod.randomring.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import io.github.thestickybullgod.randomring.data.SettingsStore

class ShuffleWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val trigger = inputData.getString(ShuffleScheduler.KEY_TRIGGER) ?: ShuffleScheduler.TRIGGER_MANUAL
        val settings = SettingsStore(applicationContext).current()

        // The receivers don't read settings; the worker drops triggers the user turned off.
        val enabled = when (trigger) {
            ShuffleScheduler.TRIGGER_CALL -> settings.autoShuffle
            ShuffleScheduler.TRIGGER_PERIODIC -> settings.periodicEnabled
            else -> true
        }
        if (!enabled) return Result.success()

        return when (Shuffler.shuffle(applicationContext)) {
            Shuffler.Outcome.Success -> Result.success()
            // The error is stored for the UI. Don't retry: the cause (no song, no permission,
            // unsupported format) won't fix itself, and the next call or timer tries again.
            is Shuffler.Outcome.Failed -> Result.failure()
        }
    }
}
