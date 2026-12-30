package com.pilseviyesi.koruma

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> {
                val prefs = Prefs(context)
                // Çekirdek anahtarı yeniden başlatmada varsayılana döner.
                prefs.cut = false
                if (prefs.enabled) BatteryService.sync(context)
            }
            Intent.ACTION_MY_PACKAGE_REPLACED -> if (Prefs(context).enabled) BatteryService.sync(context)
        }
    }
}
