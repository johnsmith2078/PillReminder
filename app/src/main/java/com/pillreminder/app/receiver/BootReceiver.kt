package com.pillreminder.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.pillreminder.app.alarm.AlarmScheduler

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            AlarmScheduler.scheduleAll(context)
        }
    }
}
