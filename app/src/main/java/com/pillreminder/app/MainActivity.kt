package com.pillreminder.app

import android.Manifest
import android.app.AlarmManager
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.tabs.TabLayout
import com.google.android.material.textfield.TextInputEditText
import com.pillreminder.app.alarm.AlarmScheduler
import com.pillreminder.app.alarm.NotificationHelper
import com.pillreminder.app.data.MedicationStorage
import com.pillreminder.app.model.MedicationPlan
import com.pillreminder.app.ui.HistoryAdapter
import com.pillreminder.app.ui.PlanAdapter
import com.pillreminder.app.ui.PlanUiItem
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var storage: MedicationStorage
    private lateinit var planAdapter: PlanAdapter
    private lateinit var historyAdapter: HistoryAdapter

    private lateinit var tvTodaySummary: TextView
    private lateinit var progressToday: LinearProgressIndicator
    private lateinit var layoutPermissionBanner: LinearLayout
    private lateinit var btnFixPermissions: MaterialButton
    private lateinit var tabLayout: TabLayout
    private lateinit var recyclerPlans: RecyclerView
    private lateinit var recyclerHistory: RecyclerView
    private lateinit var tvEmptyState: TextView
    private lateinit var fabAddPlan: FloatingActionButton

    private val graceOptions = listOf(5, 10, 15, 30, 60)

    private val notificationPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        updatePermissionBanner()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        storage = MedicationStorage(this)
        NotificationHelper.ensureChannels(this)

        bindViews()
        setupLists()
        setupTabs()
        requestNeededPermissionsOnStart()
        AlarmScheduler.scheduleAll(this)
        refreshUi()
    }

    override fun onResume() {
        super.onResume()
        updatePermissionBanner()
        refreshUi()
    }

    private fun bindViews() {
        tvTodaySummary = findViewById(R.id.tvTodaySummary)
        progressToday = findViewById(R.id.progressToday)
        layoutPermissionBanner = findViewById(R.id.layoutPermissionBanner)
        btnFixPermissions = findViewById(R.id.btnFixPermissions)
        tabLayout = findViewById(R.id.tabLayout)
        recyclerPlans = findViewById(R.id.recyclerPlans)
        recyclerHistory = findViewById(R.id.recyclerHistory)
        tvEmptyState = findViewById(R.id.tvEmptyState)
        fabAddPlan = findViewById(R.id.fabAddPlan)

        fabAddPlan.setOnClickListener {
            showPlanDialog(existing = null)
        }

        btnFixPermissions.setOnClickListener {
            handleFixPermissions()
        }
    }

    private fun setupLists() {
        planAdapter = PlanAdapter(
            onToggleCheckIn = { plan, markTaken ->
                if (markTaken) {
                    storage.markTakenToday(plan)
                    AlarmScheduler.cancelMissedFollowUp(this, plan.id)
                    NotificationHelper.cancelPlanNotifications(this, plan.id)
                    Toast.makeText(this, "已打卡：${plan.name}", Toast.LENGTH_SHORT).show()
                } else {
                    storage.undoTakenToday(plan.id)
                    Toast.makeText(this, "已撤销今日打卡：${plan.name}", Toast.LENGTH_SHORT).show()
                }
                refreshUi()
            },
            onToggleEnabled = { plan, enabled ->
                val updated = plan.copy(enabled = enabled)
                storage.savePlan(updated)
                if (enabled) {
                    AlarmScheduler.scheduleDailyDue(this, updated)
                } else {
                    AlarmScheduler.cancelPlanAlarms(this, updated.id)
                    NotificationHelper.cancelPlanNotifications(this, updated.id)
                }
                refreshUi()
            },
            onEditPlan = { plan ->
                showPlanDialog(existing = plan)
            }
        )

        historyAdapter = HistoryAdapter { record ->
            AlertDialog.Builder(this)
                .setTitle("删除打卡记录")
                .setMessage("确定删除 ${record.dateKey} 的「${record.planName}」记录吗？")
                .setPositiveButton("删除") { _, _ ->
                    storage.deleteRecord(record.id)
                    refreshUi()
                }
                .setNegativeButton("取消", null)
                .show()
        }

        recyclerPlans.layoutManager = LinearLayoutManager(this)
        recyclerPlans.adapter = planAdapter

        recyclerHistory.layoutManager = LinearLayoutManager(this)
        recyclerHistory.adapter = historyAdapter
    }

    private fun setupTabs() {
        tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                refreshUi()
            }

            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })
    }

    private fun refreshUi() {
        val todayKey = MedicationStorage.todayDateKey()
        val plans = storage.getPlans()
        val records = storage.getRecords()

        val enabledPlans = plans.filter { it.enabled }
        val takenCount = enabledPlans.count { storage.isTakenToday(it.id, todayKey) }
        val totalEnabled = enabledPlans.size

        tvTodaySummary.text = "$todayKey · 今日已打卡 $takenCount / $totalEnabled"
        progressToday.max = totalEnabled.coerceAtLeast(1)
        progressToday.progress = if (totalEnabled == 0) 0 else takenCount

        val uiItems = plans.map { plan ->
            PlanUiItem(plan = plan, todayRecord = storage.getTodayRecordForPlan(plan.id, todayKey))
        }
        planAdapter.submitList(uiItems)
        historyAdapter.submitList(records)

        val isTodayTab = tabLayout.selectedTabPosition == 0
        if (isTodayTab) {
            recyclerHistory.visibility = View.GONE
            fabAddPlan.show()
            if (plans.isEmpty()) {
                recyclerPlans.visibility = View.GONE
                tvEmptyState.visibility = View.VISIBLE
                tvEmptyState.text = getString(R.string.empty_plans)
            } else {
                recyclerPlans.visibility = View.VISIBLE
                tvEmptyState.visibility = View.GONE
            }
        } else {
            recyclerPlans.visibility = View.GONE
            fabAddPlan.hide()
            if (records.isEmpty()) {
                recyclerHistory.visibility = View.GONE
                tvEmptyState.visibility = View.VISIBLE
                tvEmptyState.text = getString(R.string.empty_history)
            } else {
                recyclerHistory.visibility = View.VISIBLE
                tvEmptyState.visibility = View.GONE
            }
        }
    }

    private fun showPlanDialog(existing: MedicationPlan?) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_edit_plan, null)
        val etName = dialogView.findViewById<TextInputEditText>(R.id.etMedName)
        val etDosage = dialogView.findViewById<TextInputEditText>(R.id.etMedDosage)
        val btnPickTime = dialogView.findViewById<MaterialButton>(R.id.btnPickTime)
        val spinnerGrace = dialogView.findViewById<Spinner>(R.id.spinnerGraceMinutes)

        var selectedHour = existing?.hour ?: 8
        var selectedMinute = existing?.minute ?: 0

        etName.setText(existing?.name ?: "")
        etDosage.setText(existing?.dosage ?: "")
        btnPickTime.text = String.format(Locale.getDefault(), "%02d:%02d", selectedHour, selectedMinute)

        val graceLabels = graceOptions.map { "${it} 分钟后未打卡自动弹窗" }
        spinnerGrace.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            graceLabels
        )
        val initialGraceIndex = graceOptions.indexOf(existing?.graceMinutes ?: 15).coerceAtLeast(0)
        spinnerGrace.setSelection(initialGraceIndex)

        btnPickTime.setOnClickListener {
            TimePickerDialog(
                this,
                { _, hourOfDay, minute ->
                    selectedHour = hourOfDay
                    selectedMinute = minute
                    btnPickTime.text = String.format(
                        Locale.getDefault(),
                        "%02d:%02d",
                        selectedHour,
                        selectedMinute
                    )
                },
                selectedHour,
                selectedMinute,
                true
            ).show()
        }

        val builder = AlertDialog.Builder(this)
            .setTitle(if (existing == null) R.string.add_plan else R.string.edit_plan)
            .setView(dialogView)
            .setPositiveButton("保存") { _, _ ->
                val name = etName.text?.toString()?.trim().orEmpty()
                if (name.isEmpty()) {
                    Toast.makeText(this, "请填写药品名称", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val dosage = etDosage.text?.toString()?.trim().orEmpty()
                val graceMinutes = graceOptions[spinnerGrace.selectedItemPosition]
                val plan = MedicationPlan(
                    id = existing?.id ?: System.currentTimeMillis(),
                    name = name,
                    dosage = dosage,
                    hour = selectedHour,
                    minute = selectedMinute,
                    graceMinutes = graceMinutes,
                    enabled = existing?.enabled ?: true
                )
                storage.savePlan(plan)
                AlarmScheduler.scheduleDailyDue(this, plan)
                refreshUi()
                Toast.makeText(this, "已保存吃药计划：${plan.name}", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("取消", null)

        if (existing != null) {
            builder.setNeutralButton("删除") { _, _ ->
                AlarmScheduler.cancelPlanAlarms(this, existing.id)
                NotificationHelper.cancelPlanNotifications(this, existing.id)
                storage.deletePlan(existing.id)
                refreshUi()
                Toast.makeText(this, "已删除计划：${existing.name}", Toast.LENGTH_SHORT).show()
            }
        }

        builder.show()
    }

    private fun requestNeededPermissionsOnStart() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        updatePermissionBanner()
    }

    private fun updatePermissionBanner() {
        val missingNotif = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED

        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val missingExactAlarm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !alarmManager.canScheduleExactAlarms()

        layoutPermissionBanner.visibility = if (missingNotif || missingExactAlarm) {
            View.VISIBLE
        } else {
            View.GONE
        }
    }

    private fun handleFixPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            if (!alarmManager.canScheduleExactAlarms()) {
                val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
                return
            }
        }
    }
}
