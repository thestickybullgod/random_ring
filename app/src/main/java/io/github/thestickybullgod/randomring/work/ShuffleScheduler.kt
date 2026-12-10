// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Planet Archives

package io.github.thestickybullgod.randomring.work

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

object ShuffleScheduler {
    const val KEY_TRIGGER = "trigger"
    const val KEY_RANG = "rang"
    const val KEY_ANSWERED = "answered"
    const val KEY_SIM_SLOT = "sim_slot"
    const val TRIGGER_MANUAL = "manual"
    const val TRIGGER_CALL = "call"
    const val TRIGGER_PERIODIC = "periodic"

    const val UNIQUE_ONE_TIME = "shuffle-once"
    private const val UNIQUE_PERIODIC = "shuffle-periodic"

    /**
     * Queues one shuffle. If one is already queued or running, this is dropped: a new clip is
     * on its way anyway.
     */
    fun shuffleNow(context: Context, trigger: String) {
        val request = OneTimeWorkRequestBuilder<ShuffleWorker>()
            .setInputData(workDataOf(KEY_TRIGGER to trigger))
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(UNIQUE_ONE_TIME, ExistingWorkPolicy.KEEP, request)
    }

    /** Queues a shuffle for a call that just ended; the worker checks whether it counts. */
    fun shuffleAfterCall(context: Context, rang: Boolean, answered: Boolean, simSlot: Int) {
        val request = OneTimeWorkRequestBuilder<ShuffleWorker>()
            .setInputData(
                workDataOf(
                    KEY_TRIGGER to TRIGGER_CALL,
                    KEY_RANG to rang,
                    KEY_ANSWERED to answered,
                    KEY_SIM_SLOT to simSlot,
                ),
            )
            // Run now, not when Android gets round to it, so the next call rings with the new clip.
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        // Queued after any shuffle still running, so a call on the other line isn't dropped.
        WorkManager.getInstance(context)
            .enqueueUniqueWork(UNIQUE_ONE_TIME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    /** Starts, updates or cancels the "shuffle every N minutes" timer. */
    fun applyPeriodic(
        context: Context,
        enabled: Boolean,
        minutes: Int,
        policy: ExistingPeriodicWorkPolicy = ExistingPeriodicWorkPolicy.UPDATE,
    ) {
        val workManager = WorkManager.getInstance(context)
        if (!enabled) {
            workManager.cancelUniqueWork(UNIQUE_PERIODIC)
            return
        }
        val interval = minutes.coerceAtLeast(15).toLong() // WorkManager's minimum
        val request = PeriodicWorkRequestBuilder<ShuffleWorker>(interval, TimeUnit.MINUTES)
            .setInputData(workDataOf(KEY_TRIGGER to TRIGGER_PERIODIC))
            .setInitialDelay(interval, TimeUnit.MINUTES)
            .build()
        workManager.enqueueUniquePeriodicWork(UNIQUE_PERIODIC, policy, request)
    }
}
