package com.pillreminder.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.pillreminder.app.data.MedicationStorage
import com.pillreminder.app.model.DoseTime
import com.pillreminder.app.model.MedicationPlan
import com.pillreminder.app.receiver.AlarmReceiver
import java.util.Calendar

object AlarmScheduler {

    const val EXTRA_PLAN_ID = "extra_plan_id"
    const val EXTRA_ALARM_TYPE = "extra_alarm_type"
    const val EXTRA_SCHEDULED_TIME = "extra_scheduled_time"   // "HH:mm"
    const val EXTRA_DOSE_INDEX = "extra_dose_index"
    const val TYPE_DUE = "type_due"
    const val TYPE_MISSED = "type_missed"

    // Up to 10 dose slots per plan supported by this scheme.
    private const val MAX_DOSES = 10

    fun scheduleAll(context: Context) {
        val storage = MedicationStorage(context)
        for (plan in storage.getPlans()) {
            if (plan.enabled) schedulePlan(context, plan)
            else cancelPlanAlarms(context, plan)
        }
    }

    fun schedulePlan(context: Context, plan: MedicationPlan) {
        if (!plan.enabled) {
            cancelPlanAlarms(context, plan)
            return
        }
        plan.sortedTimes.forEachIndexed { index, dose ->
            scheduleDailyDueForDose(context, plan, dose, index)
        }
    }

    fun scheduleDailyDueForDose(context: Context, plan: MedicationPlan, dose: DoseTime, doseIndex: Int) {
        if (!plan.enabled) return
        val now = Calendar.getInstance()
        val trigger = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, dose.hour)
            set(Calendar.MINUTE, dose.minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now.timeInMillis) add(Calendar.DAY_OF_YEAR, 1)
        }
        setExactAlarm(
            context,
            trigger.timeInMillis,
            buildPendingIntent(context, plan.id, doseIndex, dose.formatted(), TYPE_DUE)
        )
    }

    fun scheduleMissedFollowUp(
        context: Context,
        plan: MedicationPlan,
        dose: DoseTime,
        doseIndex: Int,
        delayMinutes: Int = plan.graceMinutes
    ) {
        val triggerAtMillis = System.currentTimeMillis() + delayMinutes.coerceAtLeast(1) * 60_000L
        setExactAlarm(
            context,
            triggerAtMillis,
            buildPendingIntent(context, plan.id, doseIndex, dose.formatted(), TYPE_MISSED)
        )
    }

    fun cancelMissedFollowUp(context: Context, planId: Long, doseIndex: Int, scheduledTime: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(buildPendingIntent(context, planId, doseIndex, scheduledTime, TYPE_MISSED))
    }

    fun cancelPlanAlarms(context: Context, plan: MedicationPlan) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        plan.sortedTimes.forEachIndexed { index, dose ->
            alarmManager.cancel(buildPendingIntent(context, plan.id, index, dose.formatted(), TYPE_DUE))
            alarmManager.cancel(buildPendingIntent(context, plan.id, index, dose.formatted(), TYPE_MISSED))
        }
        // Also cancel any stale extra slots from a previous version with more doses
        for (i in plan.sortedTimes.size until MAX_DOSES) {
            alarmManager.cancel(buildPendingIntent(context, plan.id, i, "", TYPE_DUE))
            alarmManager.cancel(buildPendingIntent(context, plan.id, i, "", TYPE_MISSED))
        }
    }

    private fun setExactAlarm(context: Context, triggerAtMillis: Long, pendingIntent: PendingIntent) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        }
    }

    fun buildPendingIntent(
        context: Context,
        planId: Long,
        doseIndex: Int,
        scheduledTime: String,
        type: String
    ): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(EXTRA_PLAN_ID, planId)
            putExtra(EXTRA_ALARM_TYPE, type)
            putExtra(EXTRA_SCHEDULED_TIME, scheduledTime)
            putExtra(EXTRA_DOSE_INDEX, doseIndex)
        }
        val reqCode = reqCode(planId, doseIndex, type)
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun reqCode(planId: Long, doseIndex: Int, type: String): Int {
        val base = (planId % 10000L).toInt()
        return base * MAX_DOSES * 2 + doseIndex * 2 + if (type == TYPE_MISSED) 1 else 0
    }
}
