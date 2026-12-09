package com.pillreminder.app.model

import java.util.Locale

data class DoseTime(val hour: Int, val minute: Int) : Comparable<DoseTime> {
    fun formatted(): String = String.format(Locale.getDefault(), "%02d:%02d", hour, minute)
    fun minuteOfDay(): Int = hour * 60 + minute
    override fun compareTo(other: DoseTime): Int = minuteOfDay().compareTo(other.minuteOfDay())
}

data class MedicationPlan(
    val id: Long,
    val name: String,
    val dosage: String,
    val times: List<DoseTime>,
    val graceMinutes: Int = 15,
    val enabled: Boolean = true
) {
    val sortedTimes: List<DoseTime> get() = times.sorted()

    fun formattedTimes(): String = sortedTimes.joinToString(" / ") { it.formatted() }

    fun doseTimeFor(timeText: String): DoseTime? =
        sortedTimes.firstOrNull { it.formatted() == timeText }

    fun slotIndex(dose: DoseTime): Int = sortedTimes.indexOf(dose)
}

data class CheckInRecord(
    val id: Long,
    val planId: Long,
    val planName: String,
    val dosage: String,
    val dateKey: String,          // yyyy-MM-dd
    val scheduledTime: String,    // HH:mm, identifies which dose slot was taken
    val takenTimestamp: Long,
    val isLate: Boolean
)
