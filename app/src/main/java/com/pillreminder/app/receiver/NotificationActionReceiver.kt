package com.pillreminder.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.pillreminder.app.alarm.AlarmScheduler
import com.pillreminder.app.alarm.NotificationHelper
import com.pillreminder.app.data.MedicationStorage

class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_MARK_TAKEN) return
        val planId = intent.getLongExtra(AlarmScheduler.EXTRA_PLAN_ID, -1L)
        val scheduledTime = intent.getStringExtra(AlarmScheduler.EXTRA_SCHEDULED_TIME) ?: ""
        val doseIndex = intent.getIntExtra(AlarmScheduler.EXTRA_DOSE_INDEX, 0)
        if (planId <= 0L) return

        val storage = MedicationStorage(context)
        val plan = storage.getPlanById(planId) ?: return
        val dose = plan.doseTimeFor(scheduledTime) ?: plan.sortedTimes.getOrNull(doseIndex) ?: return

        storage.markDoseTaken(plan, dose)
        AlarmScheduler.cancelMissedFollowUp(context, plan.id, doseIndex, scheduledTime)
        NotificationHelper.cancelDoseNotification(context, plan.id, doseIndex)

        Toast.makeText(context, "已打卡：${plan.name} ${dose.formatted()}", Toast.LENGTH_SHORT).show()
    }

    companion object {
        const val ACTION_MARK_TAKEN = "com.pillreminder.app.ACTION_MARK_TAKEN"
    }
}
