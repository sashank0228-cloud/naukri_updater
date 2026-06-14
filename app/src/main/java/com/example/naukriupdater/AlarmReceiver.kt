package com.example.naukriupdater

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prefs = context.getSharedPreferences("naukri_prefs", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("consent_given", false)) return
        ContextCompat.startForegroundService(context, Intent(context, NaukriUpdateService::class.java))
        // Reschedule for next day
        ScheduleHelper.scheduleDailyAt8AM(context)
    }
}
