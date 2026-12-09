package com.pillreminder.app.ui

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import com.pillreminder.app.R
import com.pillreminder.app.data.MedicationStorage
import com.pillreminder.app.model.CheckInRecord
import com.pillreminder.app.model.MedicationPlan
import java.util.Calendar

data class PlanUiItem(
    val plan: MedicationPlan,
    val todayRecord: CheckInRecord?
)

class PlanAdapter(
    private val onToggleCheckIn: (MedicationPlan, Boolean) -> Unit,
    private val onToggleEnabled: (MedicationPlan, Boolean) -> Unit,
    private val onEditPlan: (MedicationPlan) -> Unit
) : RecyclerView.Adapter<PlanAdapter.PlanViewHolder>() {

    private var items: List<PlanUiItem> = emptyList()

    fun submitList(newItems: List<PlanUiItem>) {
        items = newItems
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
        private val tvTime: TextView = itemView.findViewById(R.id.tvPlanTime)
        private val tvBadge: TextView = itemView.findViewById(R.id.tvStatusBadge)
        private val switchEnabled: MaterialSwitch = itemView.findViewById(R.id.switchEnabled)
        private val tvName: TextView = itemView.findViewById(R.id.tvPlanName)
        private val tvMeta: TextView = itemView.findViewById(R.id.tvPlanMeta)
        private val btnCheckIn: MaterialButton = itemView.findViewById(R.id.btnCheckIn)
        private val btnEdit: MaterialButton = itemView.findViewById(R.id.btnEdit)

        fun bind(item: PlanUiItem) {
            val ctx = itemView.context
            val plan = item.plan
            val record = item.todayRecord
            val isTaken = record != null

            tvTime.text = plan.formattedTime()
            tvName.text = plan.name

            val dosagePart = if (plan.dosage.isNotBlank()) "${plan.dosage} · " else ""
            tvMeta.text = "${dosagePart}忘记超过 ${plan.graceMinutes} 分钟自动弹窗提醒"

            // Compute status badge
            val now = Calendar.getInstance()
            val nowMinutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
            val isOverdue = !isTaken && plan.enabled && (nowMinutes > plan.minuteOfDay() + plan.graceMinutes)

            when {
                isTaken -> {
                    val timeStr = MedicationStorage.formatTime(record!!.takenTimestamp)
                    tvBadge.text = "已打卡 $timeStr"
                    tvBadge.setTextColor(ContextCompat.getColor(ctx, R.color.status_done_text))
                    tvBadge.backgroundTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(ctx, R.color.status_done_bg)
                    )
                }
                !plan.enabled -> {
                    tvBadge.text = "已暂停"
                    tvBadge.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
                    tvBadge.backgroundTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(ctx, R.color.divider)
                    )
                }
                isOverdue -> {
                    tvBadge.text = "已超时未服"
                    tvBadge.setTextColor(ContextCompat.getColor(ctx, R.color.status_missed_text))
                    tvBadge.backgroundTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(ctx, R.color.status_missed_bg)
                    )
                }
                else -> {
                    tvBadge.text = "待服用"
                    tvBadge.setTextColor(ContextCompat.getColor(ctx, R.color.status_pending_text))
                    tvBadge.backgroundTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(ctx, R.color.status_pending_bg)
                    )
                }
            }

            switchEnabled.setOnCheckedChangeListener(null)
            switchEnabled.isChecked = plan.enabled
            switchEnabled.setOnCheckedChangeListener { _, isChecked ->
                onToggleEnabled(plan, isChecked)
            }

            if (isTaken) {
                btnCheckIn.text = "已打卡（点击撤销）"
                btnCheckIn.backgroundTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(ctx, R.color.status_done_text)
                )
            } else {
                btnCheckIn.text = "立即打卡"
                btnCheckIn.backgroundTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(ctx, R.color.primary)
                )
            }

            btnCheckIn.setOnClickListener {
                onToggleCheckIn(plan, !isTaken)
            }

            btnEdit.setOnClickListener {
                onEditPlan(plan)
            }
        }
    }
}
