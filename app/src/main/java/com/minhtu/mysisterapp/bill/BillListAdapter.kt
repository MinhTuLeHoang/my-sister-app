package com.minhtu.mysisterapp.bill

import android.graphics.BitmapFactory
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.minhtu.mysisterapp.R
import java.io.File

class BillListAdapter(
    private val onItemClick: (BillSplitRecord) -> Unit,
    private val onDeleteClick: (BillSplitRecord) -> Unit
) : RecyclerView.Adapter<BillListAdapter.BillViewHolder>() {

    private var items: List<BillSplitRecord> = emptyList()
    private var labelNameMap: Map<String, String> = emptyMap()

    fun submit(newItems: List<BillSplitRecord>, newLabelNameMap: Map<String, String>) {
        items = newItems
        labelNameMap = newLabelNameMap
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BillViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_bill_record, parent, false)
        return BillViewHolder(view)
    }

    override fun onBindViewHolder(holder: BillViewHolder, position: Int) {
        holder.bind(items[position], labelNameMap, onItemClick, onDeleteClick)
    }

    override fun getItemCount(): Int = items.size

    class BillViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val card: View = itemView.findViewById(R.id.cardBillItem)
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
            onItemClick: (BillSplitRecord) -> Unit,
            onDeleteClick: (BillSplitRecord) -> Unit
        ) {
            tvTitle.text = bill.title
            val sponsorCount = bill.members.count { it.isSponsor }
            val sponsorText = if (sponsorCount > 0) " • $sponsorCount tài trợ" else ""
            tvMeta.text = "${BillSplitCalculator.formatDate(bill.dateMillis)} • ${bill.members.size} người$sponsorText"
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
            btnDelete.setOnClickListener { onDeleteClick(bill) }
        }
    }
}
