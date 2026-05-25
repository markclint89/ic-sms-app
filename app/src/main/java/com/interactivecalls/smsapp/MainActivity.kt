package com.interactivecalls.smsapp

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.interactivecalls.smsapp.service.GatewayService

class MainActivity : AppCompatActivity() {

    companion object {
        private const val PERMISSIONS_REQUEST = 1
        private val REQUIRED_PERMISSIONS = buildList {
            add(Manifest.permission.SEND_SMS)
            add(Manifest.permission.RECEIVE_SMS)
            add(Manifest.permission.READ_SMS)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        checkAndRequestPermissions()

        val hasToken = GatewayService.instance?.getToken() != null
            || getSharedPreferences(GatewayService.PREFS_NAME, MODE_PRIVATE)
                .getString(GatewayService.PREF_TOKEN, null) != null

        val layoutSetup = findViewById<LinearLayout>(R.id.layout_setup)
        val layoutStats = findViewById<LinearLayout>(R.id.layout_stats)
        val tvStatus    = findViewById<TextView>(R.id.tv_status)

        if (!hasToken) {
            layoutSetup.visibility = android.view.View.VISIBLE
            layoutStats.visibility = android.view.View.GONE
            tvStatus.text = getString(R.string.status_disconnected)
        } else {
            layoutSetup.visibility = android.view.View.GONE
            layoutStats.visibility = android.view.View.VISIBLE
            tvStatus.text = getString(R.string.status_connecting)
            startGatewayService()
        }

        findViewById<Button>(R.id.btn_connect).setOnClickListener {
            val token = findViewById<EditText>(R.id.et_token).text.toString().trim()
            if (token.length != 64) {
                Toast.makeText(this, "Token must be 64 characters", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            getSharedPreferences(GatewayService.PREFS_NAME, MODE_PRIVATE)
                .edit().putString(GatewayService.PREF_TOKEN, token).apply()
            layoutSetup.visibility = android.view.View.GONE
            layoutStats.visibility = android.view.View.VISIBLE
            tvStatus.text = getString(R.string.status_connecting)
            startGatewayService()
        }

        findViewById<Button>(R.id.btn_disconnect).setOnClickListener {
            stopService(Intent(this, GatewayService::class.java))
            getSharedPreferences(GatewayService.PREFS_NAME, MODE_PRIVATE)
                .edit().remove(GatewayService.PREF_TOKEN).apply()
            layoutSetup.visibility = android.view.View.VISIBLE
            layoutStats.visibility = android.view.View.GONE
            tvStatus.text = getString(R.string.status_disconnected)
            Toast.makeText(this, "Disconnected and token cleared", Toast.LENGTH_SHORT).show()
        }
    }

    private fun startGatewayService() {
        val intent = Intent(this, GatewayService::class.java)
        ContextCompat.startForegroundService(this, intent)
    }

    private fun checkAndRequestPermissions() {
        val missing = REQUIRED_PERMISSIONS.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), PERMISSIONS_REQUEST)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, results: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, results)
        if (requestCode == PERMISSIONS_REQUEST) {
            val denied = permissions.filterIndexed { i, _ ->
                results.getOrElse(i) { PackageManager.PERMISSION_DENIED } != PackageManager.PERMISSION_GRANTED
            }
            if (denied.isNotEmpty()) {
                Toast.makeText(this, "SMS permissions required for this app to work", Toast.LENGTH_LONG).show()
            }
        }
    }
}
