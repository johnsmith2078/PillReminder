package com.pillreminder.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.pillreminder.app.data.MedicationStorage
import com.pillreminder.app.model.MedicationPlan
import com.pillreminder.app.receiver.AlarmReceiver
import java.util.Calendar

object AlarmScheduler {

    const val EXTRA_PLAN_ID = "extra_plan_id"
    const val EXTRA_ALARM_TYPE = "extra_alarm_type"
    const val TYPE_DUE = "type_due"
    const val TYPE_MISSED = "type_missed"

    fun scheduleAll(context: Context) {
        val storage = MedicationStorage(context)
        for (plan in storage.getPlans()) {
            if (plan.enabled) {
                scheduleDailyDue(context, plan)
            } else {
                cancelPlanAlarms(context, plan.id)
            }
        }
    }

    fun scheduleDailyDue(context: Context, plan: MedicationPlan) {
        if (!plan.enabled) {
            cancelPlanAlarms(context, plan.id)
            return
        }

        val now = Calendar.getInstance()
        val trigger = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, plan.hour)
            set(Calendar.MINUTE, plan.minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now.timeInMillis) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        setExactAlarm(
            context = context,
            triggerAtMillis = trigger.timeInMillis,
            pendingIntent = buildPendingIntent(context, plan.id, TYPE_DUE)
        )
    }

    fun scheduleMissedFollowUp(context: Context, plan: MedicationPlan, delayMinutes: Int = plan.graceMinutes) {
        val safeMinutes = delayMinutes.coerceAtLeast(1)
        val triggerAtMillis = System.currentTimeMillis() + safeMinutes * 60_000L
        setExactAlarm(
            context = context,
            triggerAtMillis = triggerAtMillis,
            pendingIntent = buildPendingIntent(context, plan.id, TYPE_MISSED)
        )
    }

    fun cancelMissedFollowUp(context: Context, planId: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(buildPendingIntent(context, planId, TYPE_MISSED))
    }

    fun cancelPlanAlarms(context: Context, planId: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(buildPendingIntent(context, planId, TYPE_DUE))
        alarmManager.cancel(buildPendingIntent(context, planId, TYPE_MISSED))
    }

    private fun setExactAlarm(context: Context, triggerAtMillis: Long, pendingIntent: PendingIntent) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }

    private fun buildPendingIntent(context: Context, planId: Long, type: String): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(EXTRA_PLAN_ID, planId)
            putExtra(EXTRA_ALARM_TYPE, type)
        }
        val reqCode = ((planId % 100000L).toInt()) * 2 + if (type == TYPE_MISSED) 1 else 0
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
