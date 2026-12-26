package com.minhtu.mysisterapp.bill

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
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
    private lateinit var llNormalHeader: View
    private lateinit var llSelectionHeader: View
    private lateinit var tvSelectionCount: TextView
    private lateinit var btnSelectAllBills: MaterialButton
    private lateinit var fabAddBill: ExtendedFloatingActionButton
    private lateinit var llSelectionBottomBar: View
    private lateinit var btnExportConsolidated: MaterialButton

    private var allBills: List<BillSplitRecord> = emptyList()
    private var filteredBills: List<BillSplitRecord> = emptyList()
    private var allLabels: List<BillLabel> = emptyList()
    private var labelNameMap: Map<String, String> = emptyMap()
    private var personNameMap: Map<String, String> = emptyMap()
    private var selectedLabelId: String? = null
    private var isSelectionMode: Boolean = false
    private val selectedBillIds = linkedSetOf<String>()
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
        llNormalHeader = findViewById(R.id.llNormalHeader)
        llSelectionHeader = findViewById(R.id.llSelectionHeader)
        tvSelectionCount = findViewById(R.id.tvSelectionCount)
        btnSelectAllBills = findViewById(R.id.btnSelectAllBills)
        fabAddBill = findViewById(R.id.fabAddBill)
        llSelectionBottomBar = findViewById(R.id.llSelectionBottomBar)
        btnExportConsolidated = findViewById(R.id.btnExportConsolidated)

        btnExportConsolidated.backgroundTintList = ColorStateList.valueOf(activeTheme.primaryColor)
        btnSelectAllBills.setTextColor(activeTheme.primaryColor)

        com.minhtu.mysisterapp.ui.navigation.AppNavigator.registerBackHandler(this)
        findViewById<ImageButton>(R.id.btnBack).setOnClickListener {
            com.minhtu.mysisterapp.ui.navigation.AppNavigator.finishBack(this)
        }
        findViewById<ImageButton>(R.id.btnClose).setOnClickListener {
            com.minhtu.mysisterapp.ui.navigation.AppNavigator.closeLayerToHome(this)
        }
        findViewById<ImageButton>(R.id.btnExitSelection).setOnClickListener {
            exitSelectionMode()
        }
        btnSelectAllBills.setOnClickListener {
            toggleSelectAll()
        }
        btnExportConsolidated.setOnClickListener {
            exportConsolidatedReport()
        }

        adapter = BillListAdapter(
            onItemClick = { bill ->
                if (isSelectionMode) {
                    toggleBillSelection(bill.id)
                } else {
                    openEditor(bill.id)
                }
            },
            onItemLongClick = { bill ->
                if (!isSelectionMode) {
                    isSelectionMode = true
                    selectedBillIds.clear()
                    selectedBillIds.add(bill.id)
                    updateSelectionUi()
                    submitAdapter()
                } else {
                    toggleBillSelection(bill.id)
                }
            },
            onDeleteClick = { bill -> confirmDelete(bill) }
        )
        rvBills.layoutManager = LinearLayoutManager(this)
        rvBills.adapter = adapter

        fabAddBill.setOnClickListener {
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
        personNameMap = db.getPersonNameMap()
        allBills = db.getAllBills()
        val validIds = allBills.map { it.id }.toSet()
        selectedBillIds.retainAll(validIds)
        if (isSelectionMode && selectedBillIds.isEmpty()) {
            isSelectionMode = false
        }
        rebuildTagChips()
        applyFilters()
        updateSelectionUi()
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

        filteredBills = allBills.filter { bill ->
            val matchesTag = activeFilterId == null || activeFilterId in bill.labelIds
            if (!matchesTag) return@filter false
            if (normalizedQuery.isEmpty()) return@filter true

            val titleMatch = BillSplitCalculator.normalizeSearch(bill.title).contains(normalizedQuery)
            val noteMatch = BillSplitCalculator.normalizeSearch(bill.note).contains(normalizedQuery)
            val tagMatch = bill.labelIds.any { id ->
                val displayName = labelNameMap[id] ?: return@any false
                BillSplitCalculator.normalizeSearch(displayName).contains(normalizedQuery)
            }
            val payerMatch = bill.payerPersonId?.let { personNameMap[it] }
                ?.let { BillSplitCalculator.normalizeSearch(it).contains(normalizedQuery) } == true
            val memberMatch = bill.members.any { m ->
                val display = m.personId?.let { personNameMap[it] } ?: m.name
                BillSplitCalculator.normalizeSearch(display).contains(normalizedQuery)
            }
            titleMatch || noteMatch || tagMatch || payerMatch || memberMatch
        }

        submitAdapter()
        tvCountBadge.text = "${filteredBills.size} hóa đơn"
        emptyState.visibility = if (filteredBills.isEmpty()) View.VISIBLE else View.GONE
        rvBills.visibility = if (filteredBills.isEmpty()) View.GONE else View.VISIBLE
        if (isSelectionMode) updateSelectionUi()
    }

    private fun submitAdapter() {
        adapter.submit(
            newItems = filteredBills,
            newLabelNameMap = labelNameMap,
            newPersonNameMap = personNameMap,
            isSelectionMode = isSelectionMode,
            newSelectedIds = selectedBillIds.toSet()
        )
    }

    private fun toggleBillSelection(billId: String) {
        if (billId in selectedBillIds) {
            selectedBillIds.remove(billId)
            if (selectedBillIds.isEmpty()) {
                exitSelectionMode()
                return
            }
        } else {
            selectedBillIds.add(billId)
        }
        updateSelectionUi()
        submitAdapter()
    }

    private fun toggleSelectAll() {
        val visibleIds = filteredBills.map { it.id }
        val allVisibleSelected = visibleIds.isNotEmpty() && visibleIds.all { it in selectedBillIds }
        if (allVisibleSelected) {
            selectedBillIds.removeAll(visibleIds.toSet())
        } else {
            selectedBillIds.addAll(visibleIds)
        }
        updateSelectionUi()
        submitAdapter()
    }

    private fun exitSelectionMode() {
        isSelectionMode = false
        selectedBillIds.clear()
        updateSelectionUi()
        submitAdapter()
    }

    private fun updateSelectionUi() {
        if (isSelectionMode) {
            llNormalHeader.visibility = View.GONE
            llSelectionHeader.visibility = View.VISIBLE
            fabAddBill.visibility = View.GONE
            llSelectionBottomBar.visibility = View.VISIBLE
            tvSelectionCount.text = "Đã chọn ${selectedBillIds.size} hóa đơn"
            val allVisibleSelected = filteredBills.isNotEmpty() &&
                filteredBills.all { it.id in selectedBillIds }
            btnSelectAllBills.text = if (allVisibleSelected) "Bỏ chọn" else "Chọn tất cả"
            btnExportConsolidated.isEnabled = selectedBillIds.isNotEmpty()
            btnExportConsolidated.text = "Xuất báo cáo tổng hợp (${selectedBillIds.size})"
        } else {
            llNormalHeader.visibility = View.VISIBLE
            llSelectionHeader.visibility = View.GONE
            fabAddBill.visibility = View.VISIBLE
            llSelectionBottomBar.visibility = View.GONE
        }
    }

    private fun exportConsolidatedReport() {
        val selectedBills = allBills.filter { it.id in selectedBillIds }
        if (selectedBills.isEmpty()) {
            Toast.makeText(this, "Hãy chọn ít nhất 1 hóa đơn.", Toast.LENGTH_SHORT).show()
            return
        }

        val currentLabels = labelNameMap
        val currentPeople = personNameMap
        Toast.makeText(
            this,
            "Đang tạo báo cáo tổng hợp ${selectedBills.size} hóa đơn…",
            Toast.LENGTH_SHORT
        ).show()

        Thread {
            val report = BillSplitCalculator.calculateConsolidatedReport(selectedBills, currentPeople)
            val result = BillPdfGenerator.generateConsolidatedReport(applicationContext, report, currentLabels)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                result.onSuccess { pdfFile ->
                    exitSelectionMode()
                    val intent = Intent(this, PdfPreviewActivity::class.java).apply {
                        putExtra(PdfPreviewActivity.EXTRA_PDF_PATH, pdfFile.absolutePath)
                        putExtra(PdfPreviewActivity.EXTRA_BILL_TITLE, "Báo cáo tổng hợp (${selectedBills.size} hóa đơn)")
                    }
                    com.minhtu.mysisterapp.ui.navigation.AppNavigator.pushScreen(this, intent)
                }.onFailure { err ->
                    Toast.makeText(
                        this,
                        "Lỗi tạo báo cáo tổng hợp: ${err.message ?: "không rõ"}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }.start()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (isSelectionMode) {
            exitSelectionMode()
            return
        }
        @Suppress("DEPRECATION")
        super.onBackPressed()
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
