package com.pillreminder.app.ui

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.pillreminder.app.R
import com.pillreminder.app.data.MedicationStorage
import com.pillreminder.app.model.CheckInRecord

class HistoryAdapter(
    private val onLongClickRecord: (CheckInRecord) -> Unit
) : RecyclerView.Adapter<HistoryAdapter.HistoryViewHolder>() {

    private var records: List<CheckInRecord> = emptyList()

    fun submitList(newRecords: List<CheckInRecord>) {
        records = newRecords
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HistoryViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_history_record, parent, false)
        return HistoryViewHolder(view)
    }

    override fun onBindViewHolder(holder: HistoryViewHolder, position: Int) {
        holder.bind(records[position])
    }

    override fun getItemCount(): Int = records.size

    inner class HistoryViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvName: TextView = itemView.findViewById(R.id.tvHistoryMedName)
        private val tvDetail: TextView = itemView.findViewById(R.id.tvHistoryTimeDetail)
        private val tvStatus: TextView = itemView.findViewById(R.id.tvHistoryStatus)

        fun bind(record: CheckInRecord) {
            val ctx = itemView.context
            tvName.text = if (record.dosage.isNotBlank()) {
                "${record.planName}（${record.dosage}）"
            } else {
                record.planName
            }

            val actualTime = MedicationStorage.formatTime(record.takenTimestamp)
            tvDetail.text = "${record.dateKey} · 计划 ${record.scheduledTime} · 实际 $actualTime"

            if (record.isLate) {
                tvStatus.text = "超时补卡"
                tvStatus.setTextColor(ContextCompat.getColor(ctx, R.color.status_missed_text))
                tvStatus.backgroundTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(ctx, R.color.status_missed_bg)
                )
            } else {
                tvStatus.text = "按时服药"
                tvStatus.setTextColor(ContextCompat.getColor(ctx, R.color.status_done_text))
                tvStatus.backgroundTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(ctx, R.color.status_done_bg)
                )
            }

            itemView.setOnLongClickListener {
                onLongClickRecord(record)
                true
            }
        }
    }
}
