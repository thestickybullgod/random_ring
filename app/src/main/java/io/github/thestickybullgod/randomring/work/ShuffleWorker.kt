// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Planet Archives

package io.github.thestickybullgod.randomring.work

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import io.github.thestickybullgod.randomring.R
import io.github.thestickybullgod.randomring.data.SettingsStore
import io.github.thestickybullgod.randomring.data.ShuffleAfter

class ShuffleWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    /**
     * Shuffles run as expedited work, so the next call already rings with the new clip. Android
     * 12+ runs that as an expedited job; Android 8 to 11 runs it as a foreground service for the
     * few seconds it takes, which needs this quiet notification.
     */
    override suspend fun getForegroundInfo(): ForegroundInfo {
        val app = applicationContext
        val manager = app.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, app.getString(R.string.notif_channel), NotificationManager.IMPORTANCE_MIN),
        )
        val notification = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(app.getString(R.string.notif_making_clip))
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setSilent(true)
            .build()
        return ForegroundInfo(NOTIFICATION_ID, notification)
    }

    private companion object {
        const val CHANNEL = "shuffle"
        const val NOTIFICATION_ID = 1
    }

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

        // After a call, only the line that rang gets a new clip, when the phone says which.
        val only = when (inputData.getInt(ShuffleScheduler.KEY_SIM_SLOT, -1)) {
            0 -> Line.SIM1
            1 -> Line.SIM2
            else -> null
        }.takeIf { trigger == ShuffleScheduler.TRIGGER_CALL }

        return when (Shuffler.shuffle(applicationContext, only)) {
            Shuffler.Outcome.Success -> Result.success()
            // The error is stored for the UI. Don't retry: the cause (no song, no permission,
            // unsupported format) won't fix itself, and the next call or timer tries again.
            is Shuffler.Outcome.Failed -> Result.failure()
        }
    }
}
