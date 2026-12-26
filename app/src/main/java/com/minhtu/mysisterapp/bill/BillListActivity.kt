package com.minhtu.mysisterapp.bill

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import com.minhtu.mysisterapp.R
import com.minhtu.mysisterapp.theme.AppTheme
import com.minhtu.mysisterapp.theme.ThemeManager
import com.minhtu.mysisterapp.ui.design.DesignSystem

class BillListActivity : AppCompatActivity() {

    companion object {
        private const val TAG_ALL = "Tất cả"
    }

    private lateinit var db: BillDbHelper
    private lateinit var adapter: BillListAdapter
    private lateinit var rvBills: RecyclerView
    private lateinit var emptyState: View
    private lateinit var tvCountBadge: TextView
    private lateinit var etSearch: EditText
    private lateinit var btnClearSearch: ImageButton
    private lateinit var chipGroupTags: ChipGroup

    private var allBills: List<BillSplitRecord> = emptyList()
    private var allLabels: List<BillLabel> = emptyList()
    private var labelNameMap: Map<String, String> = emptyMap()
    private var selectedLabelId: String? = null
    private lateinit var activeTheme: AppTheme

    override fun onCreate(savedInstanceState: Bundle?) {
        activeTheme = ThemeManager.applyStyle(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_bill_list)
        ThemeManager.applyWindowBackground(this, activeTheme)

        db = BillDbHelper.getInstance(this)

        rvBills = findViewById(R.id.rvBills)
        emptyState = findViewById(R.id.emptyBillsState)
        tvCountBadge = findViewById(R.id.tvCountBadge)
        etSearch = findViewById(R.id.etSearchBill)
        btnClearSearch = findViewById(R.id.btnClearBillSearch)
        chipGroupTags = findViewById(R.id.chipGroupTags)

        com.minhtu.mysisterapp.ui.navigation.AppNavigator.registerBackHandler(this)
        findViewById<ImageButton>(R.id.btnBack).setOnClickListener {
            com.minhtu.mysisterapp.ui.navigation.AppNavigator.finishBack(this)
        }
        findViewById<ImageButton>(R.id.btnClose).setOnClickListener {
            com.minhtu.mysisterapp.ui.navigation.AppNavigator.closeLayerToHome(this)
        }

        adapter = BillListAdapter(
            onItemClick = { bill -> openEditor(bill.id) },
            onDeleteClick = { bill -> confirmDelete(bill) }
        )
        rvBills.layoutManager = LinearLayoutManager(this)
        rvBills.adapter = adapter

        findViewById<ExtendedFloatingActionButton>(R.id.fabAddBill).setOnClickListener {
            openEditor(null)
        }

        btnClearSearch.setOnClickListener {
            etSearch.setText("")
            etSearch.clearFocus()
        }

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                val query = s?.toString().orEmpty()
                btnClearSearch.visibility = if (query.isNotEmpty()) View.VISIBLE else View.GONE
                applyFilters()
            }
        })
    }

    override fun onResume() {
        super.onResume()
        if (ThemeManager.getActiveTheme(this) != activeTheme) {
            recreate()
            return
        }
        loadBills()
    }

    private fun loadBills() {
        allLabels = db.getAllLabels()
        labelNameMap = allLabels.associate { it.id to it.name }
        allBills = db.getAllBills()
        rebuildTagChips()
        applyFilters()
    }

    private fun rebuildTagChips() {
        val currentSelected = selectedLabelId
        if (currentSelected != null && allLabels.none { it.id == currentSelected }) {
            selectedLabelId = null
        }

        chipGroupTags.setOnCheckedStateChangeListener(null)
        chipGroupTags.removeAllViews()

        val allChip = DesignSystem.createTagChip(
            context = this,
            label = TAG_ALL,
            theme = activeTheme,
            isChecked = (selectedLabelId == null)
        ).apply {
            id = View.generateViewId()
            tag = null
        }
        chipGroupTags.addView(allChip)

        allLabels.forEach { label ->
            val chip = DesignSystem.createTagChip(
                context = this,
                label = label.name,
                theme = activeTheme,
                isChecked = (label.id == selectedLabelId)
            ).apply {
                id = View.generateViewId()
                tag = label.id
                setOnLongClickListener {
                    BillLabelDialogs.showEditDialog(
                        context = this@BillListActivity,
                        db = db,
                        label = label,
                        theme = activeTheme,
                        onRenamed = { _, _ -> loadBills() },
                        onDeleted = { deleted, _ ->
                            if (selectedLabelId == deleted.id) {
                                selectedLabelId = null
                            }
                            loadBills()
                        }
                    )
                    true
                }
            }
            chipGroupTags.addView(chip)
        }

        chipGroupTags.setOnCheckedStateChangeListener { group, checkedIds ->
            val checkedId = checkedIds.firstOrNull()
            val chip = checkedId?.let { group.findViewById<Chip>(it) }
            selectedLabelId = chip?.tag as? String
            applyFilters()
        }
    }

    private fun applyFilters() {
        val normalizedQuery = BillSplitCalculator.normalizeSearch(etSearch.text?.toString().orEmpty().trim())
        val activeFilterId = selectedLabelId

        val filtered = allBills.filter { bill ->
            val matchesTag = activeFilterId == null || activeFilterId in bill.labelIds
            if (!matchesTag) return@filter false
            if (normalizedQuery.isEmpty()) return@filter true

            val titleMatch = BillSplitCalculator.normalizeSearch(bill.title).contains(normalizedQuery)
            val noteMatch = BillSplitCalculator.normalizeSearch(bill.note).contains(normalizedQuery)
            val tagMatch = bill.labelIds.any { id ->
                val displayName = labelNameMap[id] ?: return@any false
                BillSplitCalculator.normalizeSearch(displayName).contains(normalizedQuery)
            }
            val memberMatch = bill.members.any { BillSplitCalculator.normalizeSearch(it.name).contains(normalizedQuery) }
            titleMatch || noteMatch || tagMatch || memberMatch
        }

        adapter.submit(filtered, labelNameMap)
        tvCountBadge.text = "${filtered.size} hóa đơn"
        emptyState.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
        rvBills.visibility = if (filtered.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun openEditor(billId: String?) {
        val intent = Intent(this, BillEditorActivity::class.java).apply {
            if (billId != null) {
                putExtra(BillEditorActivity.EXTRA_BILL_ID, billId)
            }
        }
        com.minhtu.mysisterapp.ui.navigation.AppNavigator.pushScreen(this, intent)
    }

    private fun confirmDelete(bill: BillSplitRecord) {
        AlertDialog.Builder(this)
            .setTitle("Xóa cuộc chia tiền?")
            .setMessage("Bạn có chắc muốn xóa \"${bill.title}\"? Ảnh đính kèm lưu trong ứng dụng cũng sẽ được xóa.")
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Xóa") { _, _ ->
                BillImageStorage.deleteImageFiles(bill.imagePaths)
                db.deleteBill(bill.id)
                loadBills()
            }
            .show()
    }
}
