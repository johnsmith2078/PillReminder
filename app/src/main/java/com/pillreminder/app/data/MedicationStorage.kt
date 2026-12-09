package com.pillreminder.app.data

import android.content.Context
import com.pillreminder.app.model.CheckInRecord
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
            result.add(
                MedicationPlan(
                    id = obj.getLong("id"),
                    name = obj.getString("name"),
                    dosage = obj.optString("dosage", ""),
                    hour = obj.getInt("hour"),
                    minute = obj.getInt("minute"),
                    graceMinutes = obj.optInt("graceMinutes", 15),
                    enabled = obj.optBoolean("enabled", true)
                )
            )
        }
        return result.sortedBy { it.minuteOfDay() }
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
                put("hour", plan.hour)
                put("minute", plan.minute)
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

    fun getTodayRecordForPlan(planId: Long, dateKey: String = todayDateKey()): CheckInRecord? {
        return getRecords().firstOrNull { it.planId == planId && it.dateKey == dateKey }
    }

    fun isTakenToday(planId: Long, dateKey: String = todayDateKey()): Boolean {
        return getTodayRecordForPlan(planId, dateKey) != null
    }

    fun markTakenToday(plan: MedicationPlan, nowMillis: Long = System.currentTimeMillis()): CheckInRecord {
        val dateKey = formatDateKey(nowMillis)
        val existing = getTodayRecordForPlan(plan.id, dateKey)
        if (existing != null) {
            return existing
        }

        val scheduledCal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, plan.hour)
            set(Calendar.MINUTE, plan.minute)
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
            scheduledTime = plan.formattedTime(),
            takenTimestamp = nowMillis,
            isLate = isLate
        )

        val list = getRecords().toMutableList()
        list.add(0, record)
        // Keep up to 500 recent records
        writeRecords(list.take(500))
        return record
    }

    fun undoTakenToday(planId: Long, dateKey: String = todayDateKey()) {
        val list = getRecords().filterNot { it.planId == planId && it.dateKey == dateKey }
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
