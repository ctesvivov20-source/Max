package com.max

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            // ইউজার আগে যদি 'Always Listen' অন করে থাকে, তবেই চালু হবে
            val prefs = context.getSharedPreferences("MaxPrefs", Context.MODE_PRIVATE)
            if (prefs.getBoolean("always_listen", false)) {
                val serviceIntent = Intent(context, VoiceService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(serviceIntent)
                } else {
                    context.startService(serviceIntent)
                }
            }
        }
    }
}
