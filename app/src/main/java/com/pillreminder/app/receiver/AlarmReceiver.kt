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
        val scheduledTime = intent.getStringExtra(AlarmScheduler.EXTRA_SCHEDULED_TIME) ?: ""
        val doseIndex = intent.getIntExtra(AlarmScheduler.EXTRA_DOSE_INDEX, 0)
        if (planId <= 0L) return

        val storage = MedicationStorage(context)
        val plan = storage.getPlanById(planId) ?: return
        if (!plan.enabled) return

        val dose = plan.doseTimeFor(scheduledTime) ?: plan.sortedTimes.getOrNull(doseIndex) ?: return

        when (alarmType) {
            AlarmScheduler.TYPE_DUE -> {
                // Schedule next day's alarm for this dose
                AlarmScheduler.scheduleDailyDueForDose(context, plan, dose, plan.slotIndex(dose).coerceAtLeast(0))

                if (!storage.isDoseTakenToday(plan.id, dose)) {
                    NotificationHelper.showDueNotification(context, plan, dose, doseIndex)
                    AlarmScheduler.scheduleMissedFollowUp(context, plan, dose, doseIndex, plan.graceMinutes)
                }
            }
            AlarmScheduler.TYPE_MISSED -> {
                if (!storage.isDoseTakenToday(plan.id, dose)) {
                    NotificationHelper.showMissedPopupNotification(context, plan, dose, doseIndex)
                }
            }
        }
    }
}
