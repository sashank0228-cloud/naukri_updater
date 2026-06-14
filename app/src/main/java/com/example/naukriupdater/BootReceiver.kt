package com.example.naukriupdater

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val prefs = context.getSharedPreferences("naukri_prefs", Context.MODE_PRIVATE)
        if (prefs.getBoolean("schedule_enabled", false)) {
            ScheduleHelper.scheduleDailyAt8AM(context)
        }
    }
}
