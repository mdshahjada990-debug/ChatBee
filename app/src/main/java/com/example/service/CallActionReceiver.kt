package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.repository.BartaRepository
import com.example.util.CallRingtoneHelper
import com.example.util.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val callId = intent?.getStringExtra("callId").orEmpty()
        if (callId.isBlank()) return
        val newStatus = when (intent?.action) {
            ACTION_DECLINE_CALL -> "declined"
            ACTION_END_CALL -> "ended"
            else -> return
        }
        CallRingtoneHelper.stopAll()
        NotificationHelper.cancelCallNotification(context, callId)
        CallForegroundService.endActiveCall(context)
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                BartaRepository(context.applicationContext).updateCallStatus(callId, newStatus)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_DECLINE_CALL = "com.example.ACTION_DECLINE_CALL"
        const val ACTION_END_CALL = "com.example.ACTION_END_CALL"
    }
}
