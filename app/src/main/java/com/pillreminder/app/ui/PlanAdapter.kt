package com.pillreminder.app.ui

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import com.pillreminder.app.R
import com.pillreminder.app.data.MedicationStorage
import com.pillreminder.app.model.CheckInRecord
import com.pillreminder.app.model.DoseTime
import com.pillreminder.app.model.MedicationPlan
import java.util.Calendar

data class DoseUiItem(
    val dose: DoseTime,
    val doseIndex: Int,
    val record: CheckInRecord?
)

data class PlanUiItem(
    val plan: MedicationPlan,
    val doseItems: List<DoseUiItem>,
    val fullyTaken: Boolean
)

class PlanAdapter(
    private val onToggleDose: (MedicationPlan, DoseTime, Int, Boolean) -> Unit,
    private val onToggleEnabled: (MedicationPlan, Boolean) -> Unit,
    private val onEditPlan: (MedicationPlan) -> Unit
) : RecyclerView.Adapter<PlanAdapter.PlanViewHolder>() {

    private var items: List<PlanUiItem> = emptyList()

    fun submitList(newItems: List<PlanUiItem>) {
        // Fully-taken plans sink to the bottom; within each group sort by first dose time
        items = newItems.sortedWith(
            compareBy(
                { it.fullyTaken },
                { it.plan.sortedTimes.firstOrNull()?.minuteOfDay() ?: 0 }
            )
        )
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PlanViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_medication_plan, parent, false)
        return PlanViewHolder(view)
    }

    override fun onBindViewHolder(holder: PlanViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class PlanViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvName: TextView = itemView.findViewById(R.id.tvPlanName)
        private val tvMeta: TextView = itemView.findViewById(R.id.tvPlanMeta)
        private val switchEnabled: MaterialSwitch = itemView.findViewById(R.id.switchEnabled)
        private val llDoseContainer: LinearLayout = itemView.findViewById(R.id.llDoseContainer)
        private val btnEdit: MaterialButton = itemView.findViewById(R.id.btnEdit)

        fun bind(item: PlanUiItem) {
            val ctx = itemView.context
            val plan = item.plan

            tvName.text = plan.name
            val dosagePart = if (plan.dosage.isNotBlank()) "${plan.dosage} · " else ""
            tvMeta.text = "${dosagePart}忘记超过 ${plan.graceMinutes} 分钟自动弹窗提醒"

            // Dim whole card when fully taken or disabled
            val cardAlpha = when {
                !plan.enabled -> 0.5f
                item.fullyTaken -> 0.55f
                else -> 1f
            }
            itemView.alpha = cardAlpha

            switchEnabled.setOnCheckedChangeListener(null)
            switchEnabled.isChecked = plan.enabled
            switchEnabled.setOnCheckedChangeListener { _, isChecked ->
                onToggleEnabled(plan, isChecked)
            }

            btnEdit.setOnClickListener { onEditPlan(plan) }

            // Build dose rows
            llDoseContainer.removeAllViews()
            val inflater = LayoutInflater.from(ctx)

            // Sort: pending rows first (by scheduled time), taken rows at end
            val sortedDoses = item.doseItems.sortedWith(
                compareBy(
                    { it.record != null },           // taken → end
                    { it.dose.minuteOfDay() }
                )
            )

            val now = Calendar.getInstance()
            val nowMinutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)

            for (doseItem in sortedDoses) {
                val rowView = inflater.inflate(R.layout.item_dose_row, llDoseContainer, false)
                val tvTime = rowView.findViewById<TextView>(R.id.tvDoseTime)
                val tvStatus = rowView.findViewById<TextView>(R.id.tvDoseStatus)
                val btnCheckIn = rowView.findViewById<MaterialButton>(R.id.btnDoseCheckIn)

                val dose = doseItem.dose
                val record = doseItem.record
                val isTaken = record != null
                val isOverdue = !isTaken && plan.enabled &&
                    (nowMinutes > dose.minuteOfDay() + plan.graceMinutes)

                tvTime.text = dose.formatted()

                when {
                    isTaken -> {
                        val takenAt = MedicationStorage.formatTime(record!!.takenTimestamp)
                        tvStatus.text = "已打卡 $takenAt"
                        tvStatus.setTextColor(ContextCompat.getColor(ctx, R.color.status_done_text))
                        tvStatus.backgroundTintList = ColorStateList.valueOf(
                            ContextCompat.getColor(ctx, R.color.status_done_bg)
                        )
                        tvTime.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
                        rowView.alpha = 0.6f
                    }
                    !plan.enabled -> {
                        tvStatus.text = "已暂停"
                        tvStatus.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
                        tvStatus.backgroundTintList = ColorStateList.valueOf(
                            ContextCompat.getColor(ctx, R.color.divider)
                        )
                        tvTime.setTextColor(ContextCompat.getColor(ctx, R.color.primary))
                        rowView.alpha = 1f
                    }
                    isOverdue -> {
                        tvStatus.text = "已超时未服"
                        tvStatus.setTextColor(ContextCompat.getColor(ctx, R.color.status_missed_text))
                        tvStatus.backgroundTintList = ColorStateList.valueOf(
                            ContextCompat.getColor(ctx, R.color.status_missed_bg)
                        )
                        tvTime.setTextColor(ContextCompat.getColor(ctx, R.color.primary))
                        rowView.alpha = 1f
                    }
                    else -> {
                        tvStatus.text = "待服用"
                        tvStatus.setTextColor(ContextCompat.getColor(ctx, R.color.status_pending_text))
                        tvStatus.backgroundTintList = ColorStateList.valueOf(
                            ContextCompat.getColor(ctx, R.color.status_pending_bg)
                        )
                        tvTime.setTextColor(ContextCompat.getColor(ctx, R.color.primary))
                        rowView.alpha = 1f
                    }
                }

                if (isTaken) {
                    btnCheckIn.text = "撤销"
                    btnCheckIn.backgroundTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(ctx, R.color.divider)
                    )
                    btnCheckIn.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
                } else {
                    btnCheckIn.text = "打卡"
                    btnCheckIn.backgroundTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(ctx, R.color.primary)
                    )
                    btnCheckIn.setTextColor(ContextCompat.getColor(ctx, R.color.on_primary))
                }

                btnCheckIn.isEnabled = plan.enabled
                btnCheckIn.setOnClickListener {
                    onToggleDose(plan, dose, doseItem.doseIndex, !isTaken)
                }

                llDoseContainer.addView(rowView)
            }
        }
    }
}
