// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Planet Archives

package io.github.thestickybullgod.randomring.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import io.github.thestickybullgod.randomring.data.SettingsStore
import io.github.thestickybullgod.randomring.data.ShuffleAfter

class ShuffleWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val trigger = inputData.getString(ShuffleScheduler.KEY_TRIGGER) ?: ShuffleScheduler.TRIGGER_MANUAL
        val store = SettingsStore(applicationContext)
        val settings = store.current()

        // The receivers don't read settings; the worker drops triggers the user turned off.
        val enabled = when (trigger) {
            ShuffleScheduler.TRIGGER_CALL -> {
                val rang = inputData.getBoolean(ShuffleScheduler.KEY_RANG, false)
                val answered = inputData.getBoolean(ShuffleScheduler.KEY_ANSWERED, false)
                settings.autoShuffle && when (settings.shuffleAfter) {
                    ShuffleAfter.EVERY_CALL -> true
                    ShuffleAfter.EVERY_RING -> rang
                    ShuffleAfter.MISSED_ONLY -> rang && !answered
                    ShuffleAfter.EVERY_NTH_RING -> rang && store.countRing(settings.everyNRings)
                }
            }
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
