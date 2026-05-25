package com.interactivecalls.smsapp.service

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.telephony.SmsManager
import android.util.Log
import androidx.core.app.NotificationCompat
import io.socket.client.IO
import io.socket.client.Socket
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean

class GatewayService : Service() {

    companion object {
        const val TAG = "GatewayService"
        const val NOTIF_ID = 1
        const val CHANNEL_ID = "ic_gateway"
        const val SERVER_URL = "https://chat.interactivecalls.com.au"
        const val PREFS_NAME = "ic_gateway"
        const val PREF_TOKEN = "device_token"

        var instance: GatewayService? = null

        fun forwardInbound(from: String, body: String) {
            instance?.emitSmsReceived(from, body)
        }
    }

    private var socket: Socket? = null
    private val isConnected = AtomicBoolean(false)
    private val reconnectHandler = android.os.Handler(android.os.Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        createNotificationChannel()
        startForeground(NOTIF_ID, buildNotification(getString(R.string.notif_text_connecting)))
        connect()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        super.onDestroy()
        instance = null
        reconnectHandler.removeCallbacksAndMessages(null)
        socket?.disconnect()
        socket = null
    }

    private fun connect() {
        socket?.off()
        socket?.disconnect()
        socket = null

        val token = getToken() ?: run {
            Log.w(TAG, "No token stored — waiting for setup")
            stopSelf()
            return
        }

        try {
            val opts = IO.Options.builder()
                .setPath("/socket.io/")
                .setTransports(arrayOf("websocket"))
                .build()

            socket = IO.socket("$SERVER_URL/gateway", opts).also { s ->
                s.on(Socket.EVENT_CONNECT) {
                    Log.i(TAG, "Socket connected — authenticating")
                    s.emit("authenticate", JSONObject().put("token", token))
                }

                s.on("auth_ok") { args ->
                    val data = args[0] as JSONObject
                    Log.i(TAG, "Auth OK: deviceId=${data.optString("deviceId")}")
                    isConnected.set(true)
                    updateNotification(getString(R.string.notif_text_connected))
                }

                s.on("auth_fail") { args ->
                    val data = args.getOrNull(0) as? JSONObject
                    Log.e(TAG, "Auth failed: ${data?.optString("reason")}")
                    isConnected.set(false)
                    stopSelf()
                }

                s.on("send_sms") { args ->
                    val payload = args[0] as JSONObject
                    val messageId = payload.optString("messageId")
                    val to        = payload.optString("to")
                    val body      = payload.optString("body")
                    sendSms(messageId, to, body)
                }

                s.on(Socket.EVENT_DISCONNECT) { _ ->
                    Log.w(TAG, "Socket disconnected — reconnecting in 5s")
                    isConnected.set(false)
                    updateNotification(getString(R.string.notif_text_connecting))
                    reconnectHandler.removeCallbacksAndMessages(null)
                    reconnectHandler.postDelayed({ connect() }, 5000)
                }

                s.on(Socket.EVENT_CONNECT_ERROR) { args ->
                    Log.e(TAG, "Connect error: ${args.getOrNull(0)}")
                    reconnectHandler.removeCallbacksAndMessages(null)
                    reconnectHandler.postDelayed({ connect() }, 10000)
                }

                s.connect()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Socket setup error: ${e.message}")
        }
    }

    @Suppress("DEPRECATION")
    private fun sendSms(messageId: String, to: String, body: String) {
        try {
            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                applicationContext.getSystemService(SmsManager::class.java)
            } else {
                SmsManager.getDefault()
            }
            val parts = smsManager.divideMessage(body)
            smsManager.sendMultipartTextMessage(to, null, parts, null, null)
            Log.i(TAG, "SMS sent: messageId=$messageId to=$to")
            socket?.emit("sms_sent", JSONObject().put("messageId", messageId))
        } catch (e: Exception) {
            Log.e(TAG, "SMS send failed: ${e.message}")
            socket?.emit("sms_failed", JSONObject()
                .put("messageId", messageId)
                .put("error", e.message ?: "unknown"))
        }
    }

    fun emitSmsReceived(from: String, body: String) {
        if (!isConnected.get()) {
            Log.w(TAG, "Received SMS but not connected — dropping: $from")
            return
        }
        val payload = JSONObject()
            .put("from", from)
            .put("body", body)
            .put("timestamp", System.currentTimeMillis())
        socket?.emit("sms_received", payload)
        Log.i(TAG, "sms_received emitted: from=$from")
    }

    fun getToken(): String? {
        return getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(PREF_TOKEN, null)
            .takeIf { !it.isNullOrBlank() }
    }

    fun saveToken(token: String) {
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(PREF_TOKEN, token).apply()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        val intent = Intent(this, com.interactivecalls.smsapp.MainActivity::class.java)
        val pi = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(text: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIF_ID, buildNotification(text))
    }

    private val R get() = com.interactivecalls.smsapp.R
}
