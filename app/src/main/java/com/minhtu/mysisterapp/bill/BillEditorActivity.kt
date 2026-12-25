package com.minhtu.mysisterapp.bill

import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.android.material.textfield.TextInputEditText
import com.minhtu.mysisterapp.R
import com.minhtu.mysisterapp.theme.AppTheme
import com.minhtu.mysisterapp.theme.ThemeManager
import java.io.File
import java.util.Calendar
import java.util.Locale
import java.util.UUID

class BillEditorActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_BILL_ID = "extra_bill_id"
        private val SUGGESTED_TAGS = listOf("Ăn uống", "Cafe", "Du lịch", "Mua sắm", "Tiệc", "Khác")
    }

    private lateinit var db: BillDbHelper
    private lateinit var etTitle: TextInputEditText
    private lateinit var etTotalAmount: TextInputEditText
    private lateinit var etDate: TextInputEditText
    private lateinit var etNote: TextInputEditText
    private lateinit var chipGroupTags: ChipGroup
    private lateinit var etCustomTag: EditText
    private lateinit var hsvPhotos: HorizontalScrollView
    private lateinit var llPhotosContainer: LinearLayout
    private lateinit var toggleRule: MaterialButtonToggleGroup
    private lateinit var btnEqualizePercent: MaterialButton
    private lateinit var llMembersContainer: LinearLayout
    private lateinit var tvSummaryHeader: TextView
    private lateinit var tvValidationError: TextView
    private lateinit var llSummaryBreakdown: LinearLayout
    private lateinit var btnDeleteEditorBill: ImageButton

    private var billId: String = UUID.randomUUID().toString()
    private var isEditingExisting: Boolean = false
    private var selectedDateMillis: Long = System.currentTimeMillis()
    private var currentRule: SplitRule = SplitRule.EVEN

    private val members = mutableListOf<BillMember>()
    private val selectedTags = linkedSetOf<String>()
    private val allAvailableTags = linkedSetOf<String>()
    private val imagePaths = mutableListOf<String>()
    private val newlyAddedImages = mutableSetOf<String>()
    private val originalImagePaths = mutableSetOf<String>()
    private lateinit var activeTheme: AppTheme

    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            handlePickedImage(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        activeTheme = ThemeManager.applyStyle(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_bill_editor)
        ThemeManager.applyWindowBackground(this, activeTheme)

        db = BillDbHelper.getInstance(this)
        bindViews()

        allAvailableTags.addAll(SUGGESTED_TAGS)

        val existingId = intent.getStringExtra(EXTRA_BILL_ID)
        if (!existingId.isNullOrBlank()) {
            val existing = db.getBillById(existingId)
            if (existing != null) {
                isEditingExisting = true
                billId = existing.id
                selectedDateMillis = existing.dateMillis
                currentRule = existing.rule
                members.addAll(existing.members)
                selectedTags.addAll(existing.tags)
                allAvailableTags.addAll(existing.tags)
                imagePaths.addAll(existing.imagePaths)
                originalImagePaths.addAll(existing.imagePaths)

                etTitle.setText(existing.title)
                etTotalAmount.setText(BillSplitCalculator.formatNumberInput(existing.totalAmount))
                etNote.setText(existing.note)
                findViewById<TextView>(R.id.tvEditorTitle).text = "Chỉnh sửa hóa đơn"
                btnDeleteEditorBill.visibility = View.VISIBLE
            }
        }

        if (members.isEmpty()) {
            members.add(BillMember(name = "Bạn"))
            members.add(BillMember(name = "Người 2"))
        }

        etDate.setText(BillSplitCalculator.formatDate(selectedDateMillis))
        toggleRule.check(
            if (currentRule == SplitRule.PERCENT) R.id.btnRulePercent else R.id.btnRuleEven
        )
        btnEqualizePercent.visibility =
            if (currentRule == SplitRule.PERCENT) View.VISIBLE else View.GONE

        setupListeners()
        rebuildTagChips()
        rebuildPhotos()
        rebuildMembers()
        updateCalculationPreview()
    }

    private fun bindViews() {
        etTitle = findViewById(R.id.etBillTitle)
        etTotalAmount = findViewById(R.id.etTotalAmount)
        etDate = findViewById(R.id.etBillDate)
        etNote = findViewById(R.id.etBillNote)
        chipGroupTags = findViewById(R.id.chipGroupEditorTags)
        etCustomTag = findViewById(R.id.etCustomTag)
        hsvPhotos = findViewById(R.id.hsvPhotos)
        llPhotosContainer = findViewById(R.id.llPhotosContainer)
        toggleRule = findViewById(R.id.toggleRule)
        btnEqualizePercent = findViewById(R.id.btnEqualizePercent)
        llMembersContainer = findViewById(R.id.llMembersContainer)
        tvSummaryHeader = findViewById(R.id.tvSummaryHeader)
        tvValidationError = findViewById(R.id.tvValidationError)
        llSummaryBreakdown = findViewById(R.id.llSummaryBreakdown)
        btnDeleteEditorBill = findViewById(R.id.btnDeleteEditorBill)
    }

    private fun setupListeners() {
        findViewById<ImageButton>(R.id.btnBack).setOnClickListener {
            cleanupUnsavedImagesIfNeeded()
            finish()
        }

        btnDeleteEditorBill.setOnClickListener {
            confirmDeleteBill()
        }

        etDate.setOnClickListener { showDatePicker() }

        etTotalAmount.addTextChangedListener(object : TextWatcher {
            private var formatting = false
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                if (formatting) return
                formatting = true
                val raw = BillSplitCalculator.parseCurrency(s?.toString())
                val formatted = BillSplitCalculator.formatNumberInput(raw)
                if (formatted != s?.toString()) {
                    etTotalAmount.setText(formatted)
                    etTotalAmount.setSelection(formatted.length)
                }
                formatting = false
                updateCalculationPreview()
            }
        })

        findViewById<MaterialButton>(R.id.btnAddTag).setOnClickListener {
            val tag = etCustomTag.text?.toString()?.trim().orEmpty()
            if (tag.isNotEmpty()) {
                allAvailableTags.add(tag)
                selectedTags.add(tag)
                etCustomTag.setText("")
                rebuildTagChips()
            }
        }

        findViewById<MaterialButton>(R.id.btnPickPhoto).setOnClickListener {
            pickImageLauncher.launch(arrayOf("image/*"))
        }

        toggleRule.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            currentRule = if (checkedId == R.id.btnRulePercent) SplitRule.PERCENT else SplitRule.EVEN
            btnEqualizePercent.visibility =
                if (currentRule == SplitRule.PERCENT) View.VISIBLE else View.GONE
            if (currentRule == SplitRule.PERCENT) {
                val nonSponsors = members.filter { !it.isSponsor }
                if (nonSponsors.isNotEmpty() && nonSponsors.all { it.percent == 0.0 }) {
                    equalizePercents()
                    return@addOnButtonCheckedListener
                }
            }
            rebuildMembers()
            updateCalculationPreview()
        }

        btnEqualizePercent.setOnClickListener { equalizePercents() }

        findViewById<MaterialButton>(R.id.btnAddMember).setOnClickListener {
            members.add(BillMember(name = "Người ${members.size + 1}"))
            rebuildMembers()
            updateCalculationPreview()
        }

        findViewById<MaterialButton>(R.id.btnSaveBill).setOnClickListener {
            saveBill(showToast = true)
        }

        findViewById<MaterialButton>(R.id.btnGeneratePdf).setOnClickListener {
            generateAndPreviewPdf()
        }
    }

    private fun equalizePercents() {
        val nonSponsors = members.filter { !it.isSponsor }
        if (nonSponsors.isEmpty()) return
        val base = Math.floor((100.0 / nonSponsors.size) * 10.0) / 10.0
        val remainder = 100.0 - base * nonSponsors.size
        var idx = 0
        for (i in members.indices) {
            if (!members[i].isSponsor) {
                val extra = if (idx == nonSponsors.lastIndex) remainder else 0.0
                val rounded = Math.round((base + extra) * 10.0) / 10.0
                members[i] = members[i].copy(percent = rounded)
                idx++
            }
        }
        rebuildMembers()
        updateCalculationPreview()
    }

    private fun handlePickedImage(uri: Uri) {
        Toast.makeText(this, "Đang lưu bản sao ảnh vào ứng dụng…", Toast.LENGTH_SHORT).show()
        Thread {
            val result = BillImageStorage.copyAndCompressImage(applicationContext, uri)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                result.onSuccess { localPath ->
                    imagePaths.add(localPath)
                    newlyAddedImages.add(localPath)
                    rebuildPhotos()
                }.onFailure { err ->
                    Toast.makeText(
                        this,
                        "Không thể lưu ảnh: ${err.message ?: "lỗi không xác định"}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }.start()
    }

    private fun rebuildTagChips() {
        chipGroupTags.removeAllViews()
        allAvailableTags.forEach { tag ->
            val chip = Chip(this).apply {
                text = tag
                isCheckable = true
                isChecked = tag in selectedTags
                setOnCheckedChangeListener { _, checked ->
                    if (checked) selectedTags.add(tag) else selectedTags.remove(tag)
                }
            }
            chipGroupTags.addView(chip)
        }
    }

    private fun rebuildPhotos() {
        llPhotosContainer.removeAllViews()
        if (imagePaths.isEmpty()) {
            hsvPhotos.visibility = View.GONE
            return
        }
        hsvPhotos.visibility = View.VISIBLE

        val sizePx = (92 * resources.displayMetrics.density).toInt()
        val marginPx = (8 * resources.displayMetrics.density).toInt()

        imagePaths.forEachIndexed { idx, path ->
            val frame = FrameLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(sizePx, sizePx).apply {
                    marginEnd = marginPx
                }
            }

            val img = ImageView(this).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                scaleType = ImageView.ScaleType.CENTER_CROP
                setBackgroundResource(R.drawable.bg_icon_badge)
                clipToOutline = true
                val bmp = runCatching {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                    BitmapFactory.decodeFile(path, opts)
                }.getOrNull()
                if (bmp != null) setImageBitmap(bmp)
                setOnClickListener { showFullImageDialog(path) }
            }

            val removeBtn = ImageButton(this).apply {
                val btnSize = (26 * resources.displayMetrics.density).toInt()
                layoutParams = FrameLayout.LayoutParams(btnSize, btnSize, Gravity.TOP or Gravity.END).apply {
                    setMargins(4, 4, 4, 4)
                }
                setBackgroundResource(R.drawable.bg_pill_template)
                setImageResource(R.drawable.ic_close)
                setPadding(8, 8, 8, 8)
                setOnClickListener {
                    val removed = imagePaths.removeAt(idx)
                    if (removed in newlyAddedImages) {
                        BillImageStorage.deleteImageFile(removed)
                        newlyAddedImages.remove(removed)
                    }
                    rebuildPhotos()
                }
            }

            frame.addView(img)
            frame.addView(removeBtn)
            llPhotosContainer.addView(frame)
        }
    }

    private fun showFullImageDialog(path: String) {
        val file = File(path)
        if (!file.exists()) return
        val iv = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            val opts = BitmapFactory.Options().apply { inSampleSize = 1 }
            setImageBitmap(BitmapFactory.decodeFile(path, opts))
            setPadding(16, 16, 16, 16)
        }
        AlertDialog.Builder(this)
            .setView(iv)
            .setPositiveButton("Đóng", null)
            .show()
    }

    private fun rebuildMembers() {
        llMembersContainer.removeAllViews()
        val inflater = LayoutInflater.from(this)

        members.forEachIndexed { index, member ->
            val row = inflater.inflate(R.layout.item_bill_member_editor, llMembersContainer, false)
            val etName = row.findViewById<EditText>(R.id.etMemberName)
            val swSponsor = row.findViewById<SwitchMaterial>(R.id.swSponsor)
            val btnRemove = row.findViewById<ImageButton>(R.id.btnRemoveMember)
            val llSponsorRow = row.findViewById<View>(R.id.llSponsorRow)
            val etSponsorAmount = row.findViewById<EditText>(R.id.etSponsorAmount)
            val llPercentRow = row.findViewById<View>(R.id.llPercentRow)
            val etMemberPercent = row.findViewById<EditText>(R.id.etMemberPercent)

            etName.setText(member.name)
            swSponsor.isChecked = member.isSponsor
            etSponsorAmount.setText(BillSplitCalculator.formatNumberInput(member.sponsorAmount))
            etMemberPercent.setText(
                if (member.percent > 0.0) String.format(Locale.US, "%.1f", member.percent).removeSuffix(".0") else ""
            )

            llSponsorRow.visibility = if (member.isSponsor) View.VISIBLE else View.GONE
            llPercentRow.visibility =
                if (!member.isSponsor && currentRule == SplitRule.PERCENT) View.VISIBLE else View.GONE

            etName.addTextChangedListener(SimpleWatcher { text ->
                members[index] = members[index].copy(name = text)
                updateCalculationPreview()
            })

            swSponsor.setOnCheckedChangeListener { _, isChecked ->
                members[index] = members[index].copy(isSponsor = isChecked)
                llSponsorRow.visibility = if (isChecked) View.VISIBLE else View.GONE
                llPercentRow.visibility =
                    if (!isChecked && currentRule == SplitRule.PERCENT) View.VISIBLE else View.GONE
                updateCalculationPreview()
            }

            var formattingSponsor = false
            etSponsorAmount.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    if (formattingSponsor) return
                    formattingSponsor = true
                    val amount = BillSplitCalculator.parseCurrency(s?.toString())
                    val formatted = BillSplitCalculator.formatNumberInput(amount)
                    if (formatted != s?.toString()) {
                        etSponsorAmount.setText(formatted)
                        etSponsorAmount.setSelection(formatted.length)
                    }
                    formattingSponsor = false
                    members[index] = members[index].copy(sponsorAmount = amount)
                    updateCalculationPreview()
                }
            })

            etMemberPercent.addTextChangedListener(SimpleWatcher { text ->
                val pct = text.replace(',', '.').toDoubleOrNull() ?: 0.0
                members[index] = members[index].copy(percent = pct)
                updateCalculationPreview()
            })

            btnRemove.setOnClickListener {
                if (members.size <= 1) {
                    Toast.makeText(this, "Cần ít nhất 1 thành viên.", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                members.removeAt(index)
                rebuildMembers()
                updateCalculationPreview()
            }

            llMembersContainer.addView(row)
        }
    }

    private fun buildCurrentBill(): BillSplitRecord {
        val title = etTitle.text?.toString()?.trim().orEmpty().ifBlank { "Hóa đơn chưa đặt tên" }
        val total = BillSplitCalculator.parseCurrency(etTotalAmount.text?.toString())
        val cleanedMembers = members.mapIndexed { idx, m ->
            m.copy(name = m.name.trim().ifBlank { "Người ${idx + 1}" })
        }
        return BillSplitRecord(
            id = billId,
            title = title,
            dateMillis = selectedDateMillis,
            totalAmount = total,
            rule = currentRule,
            members = cleanedMembers,
            tags = selectedTags.toList(),
            imagePaths = imagePaths.toList(),
            note = etNote.text?.toString()?.trim().orEmpty(),
            updatedAt = System.currentTimeMillis()
        )
    }

    private fun updateCalculationPreview() {
        val bill = buildCurrentBill()
        val calc = BillSplitCalculator.calculate(bill.totalAmount, bill.rule, bill.members)

        tvSummaryHeader.text =
            "Tổng: ${BillSplitCalculator.formatCurrency(calc.totalAmount)}  •  " +
                "Tài trợ: ${BillSplitCalculator.formatCurrency(calc.totalSponsored)}  •  " +
                "Còn chia: ${BillSplitCalculator.formatCurrency(calc.remainingToSplit)}"

        if (calc.validationError != null) {
            tvValidationError.visibility = View.VISIBLE
            tvValidationError.text = calc.validationError
        } else {
            tvValidationError.visibility = View.GONE
        }

        llSummaryBreakdown.removeAllViews()
        calc.shares.forEach { share ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 6, 0, 6)
            }

            val left = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }

            val tvName = TextView(this).apply {
                text = share.member.name
                textSize = 14f
                setTextColor(ContextCompat.getColor(this@BillEditorActivity, R.color.text_primary))
            }
            val tvNote = TextView(this).apply {
                text = share.note
                textSize = 11.5f
                setTextColor(
                    ContextCompat.getColor(
                        this@BillEditorActivity,
                        if (share.member.isSponsor) R.color.status_warn else R.color.text_hint
                    )
                )
            }
            left.addView(tvName)
            left.addView(tvNote)

            val tvAmount = TextView(this).apply {
                text = BillSplitCalculator.formatCurrency(share.amountToPay)
                textSize = 14.5f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(
                    ContextCompat.getColor(
                        this@BillEditorActivity,
                        if (share.member.isSponsor) R.color.status_warn else R.color.brand_primary
                    )
                )
            }

            row.addView(left)
            row.addView(tvAmount)
            llSummaryBreakdown.addView(row)
        }
    }

    private fun saveBill(showToast: Boolean): BillSplitRecord? {
        val bill = buildCurrentBill()
        val titleRaw = etTitle.text?.toString()?.trim().orEmpty()
        if (titleRaw.isBlank()) {
            etTitle.error = "Hãy nhập tên cuộc chia tiền"
            etTitle.requestFocus()
            return null
        }

        // Delete any originally attached images that the user removed before saving
        val removedOriginals = originalImagePaths.filter { it !in imagePaths }
        if (removedOriginals.isNotEmpty()) {
            BillImageStorage.deleteImageFiles(removedOriginals)
        }

        db.upsertBill(bill)
        isEditingExisting = true
        newlyAddedImages.clear()
        originalImagePaths.clear()
        originalImagePaths.addAll(bill.imagePaths)
        btnDeleteEditorBill.visibility = View.VISIBLE

        if (showToast) {
            Toast.makeText(this, "Đã lưu hóa đơn \"${bill.title}\"!", Toast.LENGTH_SHORT).show()
        }
        return bill
    }

    private fun generateAndPreviewPdf() {
        val bill = buildCurrentBill()
        val calc = BillSplitCalculator.calculate(bill.totalAmount, bill.rule, bill.members)
        if (!calc.isValid) {
            Toast.makeText(this, calc.validationError, Toast.LENGTH_LONG).show()
            return
        }

        Toast.makeText(this, "Đang tạo báo cáo PDF…", Toast.LENGTH_SHORT).show()
        Thread {
            val result = BillPdfGenerator.generate(applicationContext, bill, calc)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                result.onSuccess { pdfFile ->
                    val intent = Intent(this, PdfPreviewActivity::class.java).apply {
                        putExtra(PdfPreviewActivity.EXTRA_PDF_PATH, pdfFile.absolutePath)
                        putExtra(PdfPreviewActivity.EXTRA_BILL_TITLE, bill.title)
                    }
                    startActivity(intent)
                }.onFailure { err ->
                    Toast.makeText(
                        this,
                        "Lỗi tạo PDF: ${err.message ?: "không xác định"}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }.start()
    }

    private fun showDatePicker() {
        val cal = Calendar.getInstance().apply { timeInMillis = selectedDateMillis }
        DatePickerDialog(
            this,
            { _, year, month, day ->
                cal.set(year, month, day)
                selectedDateMillis = cal.timeInMillis
                etDate.setText(BillSplitCalculator.formatDate(selectedDateMillis))
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun confirmDeleteBill() {
        AlertDialog.Builder(this)
            .setTitle("Xóa cuộc chia tiền?")
            .setMessage("Toàn bộ dữ liệu và ảnh đính kèm của hóa đơn này sẽ bị xóa.")
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Xóa") { _, _ ->
                BillImageStorage.deleteImageFiles(imagePaths)
                BillImageStorage.deleteImageFiles(originalImagePaths)
                db.deleteBill(billId)
                finish()
            }
            .show()
    }

    private fun cleanupUnsavedImagesIfNeeded() {
        if (newlyAddedImages.isNotEmpty()) {
            BillImageStorage.deleteImageFiles(newlyAddedImages)
            newlyAddedImages.clear()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        cleanupUnsavedImagesIfNeeded()
        @Suppress("DEPRECATION")
        super.onBackPressed()
    }

    private class SimpleWatcher(private val onChanged: (String) -> Unit) : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
        override fun afterTextChanged(s: Editable?) {
            onChanged(s?.toString().orEmpty())
        }
    }
}
