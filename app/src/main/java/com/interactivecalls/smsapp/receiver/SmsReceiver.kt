package com.interactivecalls.smsapp.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import com.interactivecalls.smsapp.service.GatewayService

class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        val grouped = mutableMapOf<String, StringBuilder>()
        for (msg in messages) {
            grouped.getOrPut(msg.originatingAddress ?: "") { StringBuilder() }
                .append(msg.messageBody)
        }

        for ((from, bodyBuilder) in grouped) {
            val body = bodyBuilder.toString()
            Log.i("SmsReceiver", "Inbound SMS from $from: ${body.take(60)}")
            GatewayService.forwardInbound(from, body)
        }
    }
}
