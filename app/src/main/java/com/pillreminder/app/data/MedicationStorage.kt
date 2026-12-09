package com.pillreminder.app.data

import android.content.Context
import com.pillreminder.app.model.CheckInRecord
import com.pillreminder.app.model.DoseTime
import com.pillreminder.app.model.MedicationPlan
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MedicationStorage(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getPlans(): List<MedicationPlan> {
        val raw = prefs.getString(KEY_PLANS, "[]") ?: "[]"
        val arr = JSONArray(raw)
        val result = mutableListOf<MedicationPlan>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val times = mutableListOf<DoseTime>()
            // New multi-time format
            val timesArr = obj.optJSONArray("times")
            if (timesArr != null) {
                for (t in 0 until timesArr.length()) {
                    val timeStr = timesArr.getString(t)
                    val parts = timeStr.split(":")
                    times.add(DoseTime(parts[0].toInt(), parts.getOrElse(1) { "0" }.toInt()))
                }
            } else if (obj.has("hour")) {
                // Legacy single-time plan: migrate on read
                times.add(DoseTime(obj.getInt("hour"), obj.getInt("minute")))
            }
            if (times.isEmpty()) times.add(DoseTime(8, 0))
            result.add(
                MedicationPlan(
                    id = obj.getLong("id"),
                    name = obj.getString("name"),
                    dosage = obj.optString("dosage", ""),
                    times = times,
                    graceMinutes = obj.optInt("graceMinutes", 15),
                    enabled = obj.optBoolean("enabled", true)
                )
            )
        }
        return result.sortedBy { it.sortedTimes.firstOrNull()?.minuteOfDay() ?: 0 }
    }

    fun getPlanById(planId: Long): MedicationPlan? {
        return getPlans().firstOrNull { it.id == planId }
    }

    fun savePlan(plan: MedicationPlan) {
        val list = getPlans().toMutableList()
        val idx = list.indexOfFirst { it.id == plan.id }
        if (idx >= 0) {
            list[idx] = plan
        } else {
            list.add(plan)
        }
        writePlans(list)
    }

    fun deletePlan(planId: Long) {
        val list = getPlans().filterNot { it.id == planId }
        writePlans(list)
    }

    private fun writePlans(list: List<MedicationPlan>) {
        val arr = JSONArray()
        for (plan in list) {
            val obj = JSONObject().apply {
                put("id", plan.id)
                put("name", plan.name)
                put("dosage", plan.dosage)
                put("times", JSONArray(plan.sortedTimes.map { it.formatted() }))
                put("graceMinutes", plan.graceMinutes)
                put("enabled", plan.enabled)
            }
            arr.put(obj)
        }
        prefs.edit().putString(KEY_PLANS, arr.toString()).apply()
    }

    fun getRecords(): List<CheckInRecord> {
        val raw = prefs.getString(KEY_RECORDS, "[]") ?: "[]"
        val arr = JSONArray(raw)
        val result = mutableListOf<CheckInRecord>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            result.add(
                CheckInRecord(
                    id = obj.getLong("id"),
                    planId = obj.getLong("planId"),
                    planName = obj.getString("planName"),
                    dosage = obj.optString("dosage", ""),
                    dateKey = obj.getString("dateKey"),
                    scheduledTime = obj.getString("scheduledTime"),
                    takenTimestamp = obj.getLong("takenTimestamp"),
                    isLate = obj.optBoolean("isLate", false)
                )
            )
        }
        return result.sortedByDescending { it.takenTimestamp }
    }

    fun getTodayRecordsForPlan(planId: Long, dateKey: String = todayDateKey()): List<CheckInRecord> {
        return getRecords().filter { it.planId == planId && it.dateKey == dateKey }
    }

    fun getRecordForDose(planId: Long, scheduledTime: String, dateKey: String = todayDateKey()): CheckInRecord? {
        return getRecords().firstOrNull {
            it.planId == planId && it.dateKey == dateKey && it.scheduledTime == scheduledTime
        }
    }

    fun isDoseTakenToday(planId: Long, dose: DoseTime, dateKey: String = todayDateKey()): Boolean {
        return getRecordForDose(planId, dose.formatted(), dateKey) != null
    }

    fun isPlanFullyTakenToday(plan: MedicationPlan, dateKey: String = todayDateKey()): Boolean {
        val taken = getTodayRecordsForPlan(plan.id, dateKey).map { it.scheduledTime }.toSet()
        return plan.sortedTimes.isNotEmpty() && plan.sortedTimes.all { it.formatted() in taken }
    }

    fun markDoseTaken(
        plan: MedicationPlan,
        dose: DoseTime,
        nowMillis: Long = System.currentTimeMillis()
    ): CheckInRecord {
        val timeText = dose.formatted()
        val dateKey = formatDateKey(nowMillis)
        val existing = getRecordForDose(plan.id, timeText, dateKey)
        if (existing != null) {
            return existing
        }

        val scheduledCal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, dose.hour)
            set(Calendar.MINUTE, dose.minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val graceEndMillis = scheduledCal.timeInMillis + plan.graceMinutes * 60_000L
        val isLate = nowMillis > graceEndMillis

        val record = CheckInRecord(
            id = nowMillis,
            planId = plan.id,
            planName = plan.name,
            dosage = plan.dosage,
            dateKey = dateKey,
            scheduledTime = timeText,
            takenTimestamp = nowMillis,
            isLate = isLate
        )

        val list = getRecords().toMutableList()
        list.add(0, record)
        writeRecords(list.take(500))
        return record
    }

    fun undoDoseTaken(planId: Long, scheduledTime: String, dateKey: String = todayDateKey()) {
        val list = getRecords().filterNot {
            it.planId == planId && it.dateKey == dateKey && it.scheduledTime == scheduledTime
        }
        writeRecords(list)
    }

    fun deleteRecord(recordId: Long) {
        val list = getRecords().filterNot { it.id == recordId }
        writeRecords(list)
    }

    private fun writeRecords(list: List<CheckInRecord>) {
        val arr = JSONArray()
        for (record in list) {
            val obj = JSONObject().apply {
                put("id", record.id)
                put("planId", record.planId)
                put("planName", record.planName)
                put("dosage", record.dosage)
                put("dateKey", record.dateKey)
                put("scheduledTime", record.scheduledTime)
                put("takenTimestamp", record.takenTimestamp)
                put("isLate", record.isLate)
            }
            arr.put(obj)
        }
        prefs.edit().putString(KEY_RECORDS, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "pill_reminder_prefs"
        private const val KEY_PLANS = "medication_plans"
        private const val KEY_RECORDS = "checkin_records"

        fun todayDateKey(): String = formatDateKey(System.currentTimeMillis())

        fun formatDateKey(timestamp: Long): String {
            return SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(timestamp))
        }

        fun formatTime(timestamp: Long): String {
            return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))
        }
    }
}
