// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Planet Archives

package io.github.thestickybullgod.randomring.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.edit
import io.github.thestickybullgod.randomring.work.ShuffleScheduler

/**
 * Queues a new clip when the phone goes back to idle after ringing or a call.
 * No audio work happens here; it's all handed to WorkManager.
 */
class CallStateReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return

        val prefs = CallStateLog.prefs(context)
        val previous = prefs.getString(CallStateLog.KEY_LAST_STATE, TelephonyManager.EXTRA_STATE_IDLE)
        // Some phones send each state twice; only a change of state counts.
        if (state == previous) return
        prefs.edit { putString(CallStateLog.KEY_LAST_STATE, state) }

        when (state) {
            // Ringing: an incoming call, not answered (yet).
            TelephonyManager.EXTRA_STATE_RINGING -> prefs.edit {
                putBoolean(CallStateLog.KEY_RANG, true)
                putBoolean(CallStateLog.KEY_ANSWERED, false)
                putInt(CallStateLog.KEY_SLOT, simSlotOf(intent))
            }
            // Off-hook: answered if it rang first; otherwise an outgoing call.
            TelephonyManager.EXTRA_STATE_OFFHOOK -> prefs.edit {
                putBoolean(CallStateLog.KEY_ANSWERED, prefs.getBoolean(CallStateLog.KEY_RANG, false))
            }
            TelephonyManager.EXTRA_STATE_IDLE -> {
                val rang = prefs.getBoolean(CallStateLog.KEY_RANG, false)
                val answered = prefs.getBoolean(CallStateLog.KEY_ANSWERED, false)
                val slot = if (rang) prefs.getInt(CallStateLog.KEY_SLOT, -1) else -1
                prefs.edit {
                    putInt(CallStateLog.KEY_SLOT, -1)
                    putBoolean(CallStateLog.KEY_RANG, false)
                    putBoolean(CallStateLog.KEY_ANSWERED, false)
                    putLong(CallStateLog.KEY_LAST_CALL_END, System.currentTimeMillis())
                }
                // The worker decides, from the user's settings, whether this call counts.
                ShuffleScheduler.shuffleAfterCall(context, rang = rang, answered = answered, simSlot = slot)
            }
        }
    }

    /**
     * The SIM slot (0 = SIM 1, 1 = SIM 2) a call came in on, or -1 if the phone doesn't say.
     * Android puts the subscription in the broadcast; some phones also add their own extras.
     */
    private fun simSlotOf(intent: Intent): Int {
        val subId = intent.getIntExtra(
            SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX,
            intent.getIntExtra("subscription", SubscriptionManager.INVALID_SUBSCRIPTION_ID),
        )
        if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val slot = SubscriptionManager.getSlotIndex(subId)
            if (slot >= 0) return slot
        }
        return intent.getIntExtra("slot", intent.getIntExtra("phone", -1))
    }
}

/** Small synchronous store for the receiver (and the UI's "last call detected" line). */
object CallStateLog {
    const val KEY_LAST_STATE = "last_state"
    const val KEY_LAST_CALL_END = "last_call_end"
    const val KEY_RANG = "rang"
    const val KEY_ANSWERED = "answered"
    const val KEY_SLOT = "slot"

    fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("call_state", Context.MODE_PRIVATE)

    fun lastCallEnd(context: Context): Long = prefs(context).getLong(KEY_LAST_CALL_END, 0L)
}
