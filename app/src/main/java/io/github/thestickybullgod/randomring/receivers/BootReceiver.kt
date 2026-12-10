// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Planet Archives

package io.github.thestickybullgod.randomring.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import androidx.core.content.edit
import androidx.work.ExistingPeriodicWorkPolicy
import io.github.thestickybullgod.randomring.data.SettingsStore
import io.github.thestickybullgod.randomring.work.ShuffleScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Reschedules the optional shuffle timer after a reboot. */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        // A call can't be in progress at boot; clear any state left by a shutdown mid-call.
        CallStateLog.prefs(context).edit {
            putString(CallStateLog.KEY_LAST_STATE, TelephonyManager.EXTRA_STATE_IDLE)
            putBoolean(CallStateLog.KEY_RANG, false)
            putBoolean(CallStateLog.KEY_ANSWERED, false)
        }

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = SettingsStore(context).current()
                ShuffleScheduler.applyPeriodic(
                    context,
                    settings.periodicEnabled,
                    settings.periodicMinutes,
                    ExistingPeriodicWorkPolicy.KEEP,
                )
            } finally {
                pending.finish()
            }
        }
    }
}
