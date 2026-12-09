package com.pillreminder.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.pillreminder.app.alarm.AlarmScheduler
import com.pillreminder.app.alarm.NotificationHelper
import com.pillreminder.app.data.MedicationStorage

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val planId = intent.getLongExtra(AlarmScheduler.EXTRA_PLAN_ID, -1L)
        val alarmType = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_TYPE) ?: AlarmScheduler.TYPE_DUE
        if (planId <= 0L) return

        val storage = MedicationStorage(context)
        val plan = storage.getPlanById(planId) ?: return
        if (!plan.enabled) return

        when (alarmType) {
            AlarmScheduler.TYPE_DUE -> {
                // Always schedule tomorrow's daily alarm
                AlarmScheduler.scheduleDailyDue(context, plan)

                if (!storage.isTakenToday(plan.id)) {
                    NotificationHelper.showDueNotification(context, plan)
                    // Automatically schedule missed-dose popup if still not checked in after graceMinutes
                    AlarmScheduler.scheduleMissedFollowUp(context, plan, plan.graceMinutes)
                }
            }

            AlarmScheduler.TYPE_MISSED -> {
                // Only pop up if user still hasn't checked in today
                if (!storage.isTakenToday(plan.id)) {
                    NotificationHelper.showMissedPopupNotification(context, plan)
                }
            }
        }
    }
}
