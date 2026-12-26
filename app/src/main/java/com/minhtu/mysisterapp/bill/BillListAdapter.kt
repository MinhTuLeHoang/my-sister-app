package com.minhtu.mysisterapp.bill

import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView
import com.minhtu.mysisterapp.R
import com.minhtu.mysisterapp.theme.AppTheme
import com.minhtu.mysisterapp.theme.ThemeManager
import com.minhtu.mysisterapp.ui.design.DesignSystem
import java.io.File

class BillListAdapter(
    private val onItemClick: (BillSplitRecord) -> Unit,
    private val onItemLongClick: (BillSplitRecord) -> Unit,
    private val onDeleteClick: (BillSplitRecord) -> Unit
) : RecyclerView.Adapter<BillListAdapter.BillViewHolder>() {

    private var items: List<BillSplitRecord> = emptyList()
    private var labelNameMap: Map<String, String> = emptyMap()
    private var personNameMap: Map<String, String> = emptyMap()
    private var selectionMode: Boolean = false
    private var selectedIds: Set<String> = emptySet()

    fun submit(
        newItems: List<BillSplitRecord>,
        newLabelNameMap: Map<String, String>,
        newPersonNameMap: Map<String, String>,
        isSelectionMode: Boolean = selectionMode,
        newSelectedIds: Set<String> = selectedIds
    ) {
        items = newItems
        labelNameMap = newLabelNameMap
        personNameMap = newPersonNameMap
        selectionMode = isSelectionMode
        selectedIds = newSelectedIds
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BillViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_bill_record, parent, false)
        return BillViewHolder(view)
    }

    override fun onBindViewHolder(holder: BillViewHolder, position: Int) {
        val bill = items[position]
        holder.bind(
            bill = bill,
            labelNameMap = labelNameMap,
            personNameMap = personNameMap,
            selectionMode = selectionMode,
            isSelected = bill.id in selectedIds,
            onItemClick = onItemClick,
            onItemLongClick = onItemLongClick,
            onDeleteClick = onDeleteClick
        )
    }

    override fun getItemCount(): Int = items.size

    class BillViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val card: MaterialCardView = itemView.findViewById(R.id.cardBillItem)
        private val tvCheck: TextView = itemView.findViewById(R.id.tvBillCheck)
        private val ivThumb: ImageView = itemView.findViewById(R.id.ivBillThumb)
        private val tvTitle: TextView = itemView.findViewById(R.id.tvBillTitle)
        private val tvMeta: TextView = itemView.findViewById(R.id.tvBillMeta)
        private val tvAmount: TextView = itemView.findViewById(R.id.tvBillAmount)
        private val tvRule: TextView = itemView.findViewById(R.id.tvBillRule)
        private val tvTags: TextView = itemView.findViewById(R.id.tvBillTags)
        private val btnDelete: ImageButton = itemView.findViewById(R.id.btnDeleteBill)

        fun bind(
            bill: BillSplitRecord,
            labelNameMap: Map<String, String>,
            personNameMap: Map<String, String>,
            selectionMode: Boolean,
            isSelected: Boolean,
            onItemClick: (BillSplitRecord) -> Unit,
            onItemLongClick: (BillSplitRecord) -> Unit,
            onDeleteClick: (BillSplitRecord) -> Unit
        ) {
            val ctx = itemView.context
            val theme: AppTheme = ThemeManager.getActiveTheme(ctx)

            tvTitle.text = bill.title
            val sponsorCount = bill.members.count { it.isSponsor }
            val sponsorText = if (sponsorCount > 0) " • $sponsorCount tài trợ" else ""
            val payerName = bill.payerPersonId?.let { personNameMap[it] }
            val payerText = if (!payerName.isNullOrBlank()) " • Trả: $payerName" else ""
            tvMeta.text = "${BillSplitCalculator.formatDate(bill.dateMillis)} • ${bill.members.size} người$sponsorText$payerText"
            tvAmount.text = BillSplitCalculator.formatCurrency(bill.totalAmount)
            val weightMembers = bill.members.filter { !it.isSponsor && !it.isFixed }
            val allEqual = weightMembers.size <= 1 || run {
                val firstW = weightMembers.first().weight
                weightMembers.all { kotlin.math.abs(it.weight - firstW) < 0.001 }
            }
            tvRule.text = if (allEqual) "Chia đều" else "Theo hệ số"
            val displayLabels = bill.labelIds.mapNotNull { labelNameMap[it] }
            tvTags.text = if (displayLabels.isNotEmpty()) {
                displayLabels.joinToString(" ") { "#$it" }
            } else {
                ""
            }

            if (selectionMode) {
                tvCheck.visibility = View.VISIBLE
                btnDelete.visibility = View.GONE
                if (isSelected) {
                    tvCheck.text = "✓"
                    tvCheck.background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(theme.primaryColor)
                    }
                    card.setCardBackgroundColor(theme.primarySoftColor)
                    card.strokeColor = theme.primaryColor
                    card.strokeWidth = DesignSystem.dp(ctx, 1.8f)
                } else {
                    tvCheck.text = ""
                    tvCheck.background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(Color.WHITE)
                        setStroke(DesignSystem.dp(ctx, 1.6f), theme.borderColor)
                    }
                    card.setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.surface_card))
                    card.strokeColor = ContextCompat.getColor(ctx, R.color.border_subtle)
                    card.strokeWidth = DesignSystem.dp(ctx, 1f)
                }
            } else {
                tvCheck.visibility = View.GONE
                btnDelete.visibility = View.VISIBLE
                card.setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.surface_card))
                card.strokeColor = ContextCompat.getColor(ctx, R.color.border_subtle)
                card.strokeWidth = DesignSystem.dp(ctx, 1f)
            }

            val firstExistingImg = bill.imagePaths.firstOrNull { File(it).exists() }
            if (firstExistingImg != null) {
                val bmp = runCatching {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                    BitmapFactory.decodeFile(firstExistingImg, opts)
                }.getOrNull()
                if (bmp != null) {
                    ivThumb.setImageBitmap(bmp)
                    ivThumb.visibility = View.VISIBLE
                } else {
                    ivThumb.visibility = View.GONE
                }
            } else {
                ivThumb.visibility = View.GONE
            }

            card.setOnClickListener { onItemClick(bill) }
            card.setOnLongClickListener {
                onItemLongClick(bill)
                true
            }
            btnDelete.setOnClickListener { onDeleteClick(bill) }
        }
    }
}
