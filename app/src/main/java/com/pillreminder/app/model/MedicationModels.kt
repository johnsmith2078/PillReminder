package com.pillreminder.app.model

import java.util.Locale

data class MedicationPlan(
    val id: Long,
    val name: String,
    val dosage: String,
    val hour: Int,
    val minute: Int,
    val graceMinutes: Int = 15,
    val enabled: Boolean = true
) {
    fun formattedTime(): String {
        return String.format(Locale.getDefault(), "%02d:%02d", hour, minute)
    }

    fun minuteOfDay(): Int = hour * 60 + minute
}

data class CheckInRecord(
    val id: Long,
    val planId: Long,
    val planName: String,
    val dosage: String,
    val dateKey: String,          // yyyy-MM-dd
    val scheduledTime: String,    // HH:mm
    val takenTimestamp: Long,
    val isLate: Boolean
)
