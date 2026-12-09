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
        if (planId <= 0L) return

        val storage = MedicationStorage(context)
        val plan = storage.getPlanById(planId) ?: return

        storage.markTakenToday(plan)
        AlarmScheduler.cancelMissedFollowUp(context, plan.id)
        NotificationHelper.cancelPlanNotifications(context, plan.id)

        Toast.makeText(context, "已打卡：${plan.name}", Toast.LENGTH_SHORT).show()
    }

    companion object {
        const val ACTION_MARK_TAKEN = "com.pillreminder.app.ACTION_MARK_TAKEN"
    }
}
