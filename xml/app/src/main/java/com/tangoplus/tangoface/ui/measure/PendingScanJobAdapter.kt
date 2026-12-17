package com.tangoplus.tangoface.ui.measure

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.tangoplus.tangoface.R
import com.tangoplus.tangoface.data.api.ScanHistoryItem
import com.tangoplus.tangoface.databinding.ItemPendingScanJobBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PendingScanJobAdapter(
    private val onSelect: (ScanHistoryItem) -> Unit,
    private val onDelete: (ScanHistoryItem) -> Unit
) : ListAdapter<ScanHistoryItem, PendingScanJobAdapter.JobViewHolder>(DIFF) {

    private var selectedSessionId: String? = null

    fun setSelectedSessionId(sessionId: String?) {
        if (selectedSessionId == sessionId) return
        selectedSessionId = sessionId
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): JobViewHolder {
        val binding = ItemPendingScanJobBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return JobViewHolder(binding)
    }

    override fun onBindViewHolder(holder: JobViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class JobViewHolder(
        private val bd: ItemPendingScanJobBinding
    ) : RecyclerView.ViewHolder(bd.root) {

        fun bind(item: ScanHistoryItem) {
            val ctx = bd.root.context
            val upper = item.status.uppercase()

            val shortId = item.sessionId.take(6).uppercase(Locale.getDefault())
            bd.tvJobPin.text = if (item.pairingCode.isNotBlank()) {
                "PIN ${item.pairingCode}"
            } else {
                "ID #$shortId"
            }

            bd.tvJobTime.text = TIME_FORMAT.format(Date(item.createdAt))

            val (badgeText, badgeColorRes) = when (upper) {
                "PAIRED" -> "연결됨" to R.color.bg300
                "UPLOADED" -> "준비 중" to R.color.accent300
                "PROCESSING" -> "생성 중 ${item.progressPercent}%" to R.color.accent300
                "DONE" -> "완료 · 받기" to R.color.accent
                "FAILED" -> "실패" to R.color.red
                else -> upper to R.color.bg300
            }
            bd.tvJobStatusBadge.text = badgeText
            bd.tvJobStatusBadge.backgroundTintList =
                ColorStateList.valueOf(ContextCompat.getColor(ctx, badgeColorRes))

            bd.pbJobProgress.isVisible = upper == "PROCESSING" || upper == "UPLOADED"
            bd.pbJobProgress.progress = if (upper == "PROCESSING") item.progressPercent else 0

            bd.tvJobMessage.text = when (upper) {
                "DONE" -> "탭하여 완성된 3D 모델을 받아주세요"
                "FAILED" -> item.failReason?.takeIf { it.isNotBlank() } ?: "생성에 실패했습니다."
                else -> item.stageMessage.ifBlank { "진행 상태를 확인하고 있습니다..." }
            }

            val isSelected = item.sessionId == selectedSessionId
            bd.clJobItemRoot.alpha = if (isSelected) 1.0f else 0.85f
            bd.clJobItemRoot.setBackgroundResource(
                if (isSelected) R.drawable.bg_glass_card else R.drawable.bg_scan_card
            )

            bd.clJobItemRoot.setOnClickListener { onSelect(item) }
            bd.btnDeleteJob.setOnClickListener { onDelete(item) }
        }
    }

    companion object {
        private val TIME_FORMAT = SimpleDateFormat("HH:mm", Locale.getDefault())

        private val DIFF = object : DiffUtil.ItemCallback<ScanHistoryItem>() {
            override fun areItemsTheSame(oldItem: ScanHistoryItem, newItem: ScanHistoryItem): Boolean =
                oldItem.sessionId == newItem.sessionId

            override fun areContentsTheSame(oldItem: ScanHistoryItem, newItem: ScanHistoryItem): Boolean =
                oldItem == newItem
        }
    }
}
