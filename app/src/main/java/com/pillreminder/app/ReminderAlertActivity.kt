package com.pillreminder.app

import android.content.Context
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.pillreminder.app.alarm.AlarmScheduler
import com.pillreminder.app.alarm.NotificationHelper
import com.pillreminder.app.data.MedicationStorage

class ReminderAlertActivity : AppCompatActivity() {

    private var ringtone: Ringtone? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContentView(R.layout.activity_reminder_alert)

        val planId = intent.getLongExtra(AlarmScheduler.EXTRA_PLAN_ID, -1L)
        val storage = MedicationStorage(this)
        val plan = storage.getPlanById(planId)

        if (plan == null || storage.isTakenToday(plan.id)) {
            finish()
            return
        }

        val tvMedName = findViewById<TextView>(R.id.tvAlertMedName)
        val tvDetail = findViewById<TextView>(R.id.tvAlertDetail)
        val btnTakeNow = findViewById<MaterialButton>(R.id.btnAlertTakeNow)
        val btnSnooze = findViewById<MaterialButton>(R.id.btnAlertSnooze)

        tvMedName.text = plan.name
        tvDetail.text = buildString {
            append("原定 ")
            append(plan.formattedTime())
            append(" 服药，已超过 ")
            append(plan.graceMinutes)
            append(" 分钟尚未打卡")
            if (plan.dosage.isNotBlank()) {
                append("\n")
                append(plan.dosage)
            }
        }

        startAlertFeedback()

        btnTakeNow.setOnClickListener {
            stopAlertFeedback()
            storage.markTakenToday(plan)
            AlarmScheduler.cancelMissedFollowUp(this, plan.id)
            NotificationHelper.cancelPlanNotifications(this, plan.id)
            Toast.makeText(this, "已完成今日打卡：${plan.name}", Toast.LENGTH_SHORT).show()
            finish()
        }

        btnSnooze.setOnClickListener {
            stopAlertFeedback()
            NotificationHelper.cancelPlanNotifications(this, plan.id)
            AlarmScheduler.scheduleMissedFollowUp(this, plan, delayMinutes = 10)
            Toast.makeText(this, "将在 10 分钟后再次弹窗提醒", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun startAlertFeedback() {
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ringtone = RingtoneManager.getRingtone(this, uri)?.apply { play() }
        } catch (_: Exception) {
        }

        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            val pattern = longArrayOf(0, 450, 250, 450)
            vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
        } catch (_: Exception) {
        }
    }

    private fun stopAlertFeedback() {
        try {
            ringtone?.stop()
        } catch (_: Exception) {
        }
        ringtone = null
    }

    override fun onDestroy() {
        stopAlertFeedback()
        super.onDestroy()
    }
}
