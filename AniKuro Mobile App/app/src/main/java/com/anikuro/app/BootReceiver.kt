package com.anikuro.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.anikuro.app.data.local.AiringNotificationScheduler

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == "android.intent.action.QUICKBOOT_POWERON"
        ) {
            AiringNotificationScheduler.rescheduleFromCache(context)
            AiringNotificationScheduler.ensureBackgroundWorker(context)
        }
    }
}
