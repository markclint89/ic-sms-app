package com.interactivecalls.smsapp

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.interactivecalls.smsapp.service.GatewayService

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val token = context.getSharedPreferences(GatewayService.PREFS_NAME, Context.MODE_PRIVATE)
            .getString(GatewayService.PREF_TOKEN, null)
        if (token.isNullOrBlank()) return
        ContextCompat.startForegroundService(context, Intent(context, GatewayService::class.java))
    }
}
