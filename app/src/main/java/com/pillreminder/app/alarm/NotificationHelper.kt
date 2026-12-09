package com.pillreminder.app.alarm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import com.pillreminder.app.MainActivity
import com.pillreminder.app.R
import com.pillreminder.app.ReminderAlertActivity
import com.pillreminder.app.model.DoseTime
import com.pillreminder.app.model.MedicationPlan
import com.pillreminder.app.receiver.NotificationActionReceiver

object NotificationHelper {

    const val CHANNEL_DUE = "pill_due_channel"
    const val CHANNEL_MISSED = "pill_missed_channel"

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val dueSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val dueAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION).build()
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_DUE, "定时吃药提醒", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "到达设定吃药时间时发送提醒"
                enableVibration(true)
                setSound(dueSound, dueAttrs)
            }
        )

        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val alarmAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM).build()
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_MISSED, "忘记吃药自动弹窗提醒", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "超过约定时间仍未打卡时自动弹出强提醒"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 400, 250, 400, 250, 400)
                setSound(alarmSound, alarmAttrs)
            }
        )
    }

    fun showDueNotification(context: Context, plan: MedicationPlan, dose: DoseTime, doseIndex: Int) {
        ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val openPending = PendingIntent.getActivity(
            context,
            notifId(plan.id, doseIndex, false),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val takePending = buildTakePending(context, plan, dose, doseIndex, offset = 10000)

        val detail = if (plan.dosage.isNotBlank()) {
            "计划时间 ${dose.formatted()} · ${plan.dosage}"
        } else {
            "计划时间 ${dose.formatted()}，请按时服药"
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_DUE)
            .setSmallIcon(R.drawable.ic_pill_notification)
            .setContentTitle("该吃药了：${plan.name}")
            .setContentText(detail)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .addAction(0, "立即打卡", takePending)
            .build()

        manager.notify(notifId(plan.id, doseIndex, false), notification)
    }

    fun showMissedPopupNotification(context: Context, plan: MedicationPlan, dose: DoseTime, doseIndex: Int) {
        ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val alertIntent = Intent(context, ReminderAlertActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AlarmScheduler.EXTRA_PLAN_ID, plan.id)
            putExtra(AlarmScheduler.EXTRA_SCHEDULED_TIME, dose.formatted())
            putExtra(AlarmScheduler.EXTRA_DOSE_INDEX, doseIndex)
        }
        val fullScreenPending = PendingIntent.getActivity(
            context,
            notifId(plan.id, doseIndex, true),
            alertIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val takePending = buildTakePending(context, plan, dose, doseIndex, offset = 20000)

        val detail = if (plan.dosage.isNotBlank()) {
            "原定 ${dose.formatted()} 服用（${plan.dosage}），尚未打卡"
        } else {
            "原定 ${dose.formatted()} 服用，尚未打卡"
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_MISSED)
            .setSmallIcon(R.drawable.ic_pill_notification)
            .setContentTitle("忘记吃药提醒：${plan.name}")
            .setContentText(detail)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(fullScreenPending)
            .setFullScreenIntent(fullScreenPending, true)
            .addAction(0, "立即打卡", takePending)
            .build()

        manager.notify(notifId(plan.id, doseIndex, true), notification)

        try {
            context.startActivity(alertIntent)
        } catch (_: Exception) {}
    }

    fun cancelDoseNotification(context: Context, planId: Long, doseIndex: Int) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(notifId(planId, doseIndex, false))
        manager.cancel(notifId(planId, doseIndex, true))
    }

    fun cancelPlanNotifications(context: Context, planId: Long, doseCount: Int = 10) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        for (i in 0 until doseCount) {
            manager.cancel(notifId(planId, i, false))
            manager.cancel(notifId(planId, i, true))
        }
    }

    private fun buildTakePending(
        context: Context,
        plan: MedicationPlan,
        dose: DoseTime,
        doseIndex: Int,
        offset: Int
    ): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_MARK_TAKEN
            putExtra(AlarmScheduler.EXTRA_PLAN_ID, plan.id)
            putExtra(AlarmScheduler.EXTRA_SCHEDULED_TIME, dose.formatted())
            putExtra(AlarmScheduler.EXTRA_DOSE_INDEX, doseIndex)
        }
        return PendingIntent.getBroadcast(
            context,
            notifId(plan.id, doseIndex, false) + offset,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun notifId(planId: Long, doseIndex: Int, isMissed: Boolean): Int {
        val base = (planId % 10000L).toInt() * 20 + doseIndex
        return if (isMissed) base + 300000 else base + 200000
    }
}
