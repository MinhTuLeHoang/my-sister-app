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
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.ChipGroup
import com.google.android.material.textfield.TextInputEditText
import com.minhtu.mysisterapp.R
import com.minhtu.mysisterapp.theme.AppTheme
import com.minhtu.mysisterapp.theme.ThemeManager
import com.minhtu.mysisterapp.ui.design.DesignSystem
import com.minhtu.mysisterapp.ui.design.DsInputField
import com.minhtu.mysisterapp.ui.design.DsSegmentedToggle
import java.io.File
import java.util.Calendar
import java.util.Locale
import java.util.UUID

class BillEditorActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_BILL_ID = "extra_bill_id"
        private const val MAX_PICK_IMAGES = 10
        private const val STATE_PENDING_CAMERA_PATH = "state_pending_camera_path"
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
    private lateinit var btnResetWeights: MaterialButton
    private lateinit var tvNoSponsors: TextView
    private lateinit var llSponsorsContainer: LinearLayout
    private lateinit var llMembersContainer: LinearLayout
    private lateinit var tvSummaryHeader: TextView
    private lateinit var tvValidationError: TextView
    private lateinit var llSummaryBreakdown: LinearLayout
    private lateinit var btnDeleteEditorBill: ImageButton

    private var billId: String = UUID.randomUUID().toString()
    private var isEditingExisting: Boolean = false
    private var selectedDateMillis: Long = System.currentTimeMillis()
    private var currentRule: SplitRule = SplitRule.WEIGHT
    private var pendingCameraPath: String? = null

    private val sponsors = mutableListOf<BillMember>()
    private val splitMembers = mutableListOf<BillMember>()
    private val selectedLabelIds = linkedSetOf<String>()
    private val allAvailableLabels = mutableListOf<BillLabel>()
    private val imagePaths = mutableListOf<String>()
    private val newlyAddedImages = mutableSetOf<String>()
    private val originalImagePaths = mutableSetOf<String>()
    private lateinit var activeTheme: AppTheme

    private val pickImagesLauncher = registerForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(MAX_PICK_IMAGES)
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            handlePickedImages(uris)
        }
    }

    private val takePictureLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success: Boolean ->
        val path = pendingCameraPath
        pendingCameraPath = null
        val file = path?.let { File(it) }
        if (success && file != null && file.exists() && file.length() > 0L) {
            val uri = FileProvider.getUriForFile(
                this,
                "${packageName}.fileprovider",
                file
            )
            handlePickedImages(listOf(uri)) {
                runCatching { file.delete() }
            }
        } else {
            runCatching { file?.delete() }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        activeTheme = ThemeManager.applyStyle(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_bill_editor)
        ThemeManager.applyWindowBackground(this, activeTheme)

        pendingCameraPath = savedInstanceState?.getString(STATE_PENDING_CAMERA_PATH)

        db = BillDbHelper.getInstance(this)
        bindViews()

        allAvailableLabels.clear()
        allAvailableLabels.addAll(db.getAllLabels())

        val existingId = intent.getStringExtra(EXTRA_BILL_ID)
        if (!existingId.isNullOrBlank()) {
            val existing = db.getBillById(existingId)
            if (existing != null) {
                isEditingExisting = true
                billId = existing.id
                selectedDateMillis = existing.dateMillis
                currentRule = existing.rule
                existing.members.forEach { m ->
                    if (m.isSponsor) sponsors.add(m) else splitMembers.add(m)
                }
                val validIds = allAvailableLabels.map { it.id }.toSet()
                selectedLabelIds.addAll(existing.labelIds.filter { it in validIds })
                imagePaths.addAll(existing.imagePaths)
                originalImagePaths.addAll(existing.imagePaths)

                etTitle.setText(existing.title)
                etTotalAmount.setText(BillSplitCalculator.formatNumberInput(existing.totalAmount))
                etNote.setText(existing.note)
                findViewById<TextView>(R.id.tvEditorTitle).text = "Chỉnh sửa hóa đơn"
                btnDeleteEditorBill.visibility = View.VISIBLE
            }
        }

        if (splitMembers.isEmpty() && sponsors.isEmpty()) {
            splitMembers.add(BillMember(name = "Bạn", weight = 1.0))
            splitMembers.add(BillMember(name = "Người 2", weight = 1.0))
        }

        currentRule = SplitRule.WEIGHT
        etDate.setText(BillSplitCalculator.formatDate(selectedDateMillis))

        setupListeners()
        rebuildTagChips()
        rebuildPhotos()
        rebuildSponsors()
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
        btnResetWeights = findViewById(R.id.btnResetWeights)
        tvNoSponsors = findViewById(R.id.tvNoSponsors)
        llSponsorsContainer = findViewById(R.id.llSponsorsContainer)
        llMembersContainer = findViewById(R.id.llMembersContainer)
        tvSummaryHeader = findViewById(R.id.tvSummaryHeader)
        tvValidationError = findViewById(R.id.tvValidationError)
        llSummaryBreakdown = findViewById(R.id.llSummaryBreakdown)
        btnDeleteEditorBill = findViewById(R.id.btnDeleteEditorBill)

        // Apply active theme tokens consistently via DesignSystem
        DesignSystem.styleTonalButton(findViewById(R.id.btnAddTag), activeTheme)
        DesignSystem.styleTonalButton(findViewById(R.id.btnPickPhoto), activeTheme)
        DesignSystem.styleTonalButton(findViewById(R.id.btnAddSponsor), activeTheme)
        DesignSystem.styleTonalButton(findViewById(R.id.btnAddMember), activeTheme)
        DesignSystem.styleOutlinedButton(findViewById(R.id.btnGeneratePdf), activeTheme)
        DesignSystem.styleAllTextInputs(findViewById(android.R.id.content), activeTheme)
    }

    private fun setupListeners() {
        com.minhtu.mysisterapp.ui.navigation.AppNavigator.registerBackHandler(this) {
            cleanupUnsavedImagesIfNeeded()
        }
        findViewById<ImageButton>(R.id.btnBack).setOnClickListener {
            cleanupUnsavedImagesIfNeeded()
            com.minhtu.mysisterapp.ui.navigation.AppNavigator.finishBack(this)
        }
        findViewById<ImageButton>(R.id.btnClose).setOnClickListener {
            cleanupUnsavedImagesIfNeeded()
            com.minhtu.mysisterapp.ui.navigation.AppNavigator.closeLayerToHome(this)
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
            val rawName = etCustomTag.text?.toString()?.trim().orEmpty()
            if (rawName.isEmpty()) {
                Toast.makeText(this, "Hãy nhập tên nhãn trước.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val existing = db.findLabelByName(rawName)
            val label = existing ?: db.addLabel(rawName)
            if (existing != null) {
                Toast.makeText(
                    this,
                    "Nhãn \"${existing.name}\" đã tồn tại — đã chọn sẵn.",
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                Toast.makeText(
                    this,
                    "Đã lưu nhãn \"${label.name}\" để dùng cho các hóa đơn sau.",
                    Toast.LENGTH_SHORT
                ).show()
            }
            reloadLabels()
            selectedLabelIds.add(label.id)
            etCustomTag.setText("")
            rebuildTagChips()
        }

        findViewById<MaterialButton>(R.id.btnPickPhoto).setOnClickListener {
            showPhotoSourceDialog()
        }

        btnResetWeights.setOnClickListener { resetAllWeightsToOne() }

        findViewById<MaterialButton>(R.id.btnAddSponsor).setOnClickListener {
            sponsors.add(BillMember(name = "Người tài trợ ${sponsors.size + 1}", isSponsor = true))
            rebuildSponsors()
            rebuildMembers()
            updateCalculationPreview()
        }

        findViewById<MaterialButton>(R.id.btnAddMember).setOnClickListener {
            splitMembers.add(BillMember(name = "Người ${splitMembers.size + 1}", isSponsor = false))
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

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_PENDING_CAMERA_PATH, pendingCameraPath)
    }

    private fun showPhotoSourceDialog() {
        val sheet = com.google.android.material.bottomsheet.BottomSheetDialog(this)
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_photo_source, null, false)

        val root = view.findViewById<View>(R.id.rootPhotoSourceSheet)
        val topRadius = DesignSystem.dp(this, 26f).toFloat()
        root.background = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.RECTANGLE
            cornerRadii = floatArrayOf(topRadius, topRadius, topRadius, topRadius, 0f, 0f, 0f, 0f)
            setColor(ContextCompat.getColor(this@BillEditorActivity, R.color.surface_card))
        }

        view.findViewById<View>(R.id.viewDragHandle).background = DesignSystem.roundedBox(
            context = this,
            fillColor = activeTheme.borderColor,
            cornerRadiusDp = 99f
        )

        val optionCamera = view.findViewById<View>(R.id.optionCamera)
        val optionGallery = view.findViewById<View>(R.id.optionGallery)
        DesignSystem.applyNestedCard(optionCamera, activeTheme)
        DesignSystem.applyNestedCard(optionGallery, activeTheme)

        val badgeBg = DesignSystem.roundedBox(
            context = this,
            fillColor = activeTheme.primarySoftColor,
            cornerRadiusDp = 14f
        )
        val badgeBg2 = DesignSystem.roundedBox(
            context = this,
            fillColor = activeTheme.primarySoftColor,
            cornerRadiusDp = 14f
        )
        val primaryTint = android.content.res.ColorStateList.valueOf(activeTheme.primaryColor)
        val hintTint = android.content.res.ColorStateList.valueOf(
            ContextCompat.getColor(this, R.color.text_hint)
        )

        view.findViewById<ImageView>(R.id.ivCameraBadge).apply {
            background = badgeBg
            imageTintList = primaryTint
        }
        view.findViewById<ImageView>(R.id.ivGalleryBadge).apply {
            background = badgeBg2
            imageTintList = primaryTint
        }
        view.findViewById<ImageView>(R.id.ivCameraChevron).imageTintList = hintTint
        view.findViewById<ImageView>(R.id.ivGalleryChevron).imageTintList = hintTint

        val btnCancel = view.findViewById<MaterialButton>(R.id.btnCancelPhotoSource)
        DesignSystem.styleTonalButton(btnCancel, activeTheme)
        btnCancel.cornerRadius = DesignSystem.dp(this, 14f)

        optionCamera.setOnClickListener {
            sheet.dismiss()
            launchCamera()
        }
        optionGallery.setOnClickListener {
            sheet.dismiss()
            pickImagesLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }
        btnCancel.setOnClickListener {
            sheet.dismiss()
        }

        sheet.setContentView(view)
        sheet.show()
        // Clear default BottomSheetDialog frame background so custom top corner radius renders cleanly
        sheet.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            ?.setBackgroundColor(android.graphics.Color.TRANSPARENT)
    }

    private fun launchCamera() {
        val captureFile = runCatching {
            val dir = File(cacheDir, "camera").apply { if (!exists()) mkdirs() }
            File(dir, "capture_${System.currentTimeMillis()}.jpg")
        }.getOrElse { err ->
            Toast.makeText(
                this,
                "Không thể chuẩn bị tệp ảnh tạm: ${err.message ?: "lỗi không rõ"}",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        val uri = runCatching {
            FileProvider.getUriForFile(this, "${packageName}.fileprovider", captureFile)
        }.getOrElse { err ->
            runCatching { captureFile.delete() }
            Toast.makeText(
                this,
                "Không thể mở máy ảnh: ${err.message ?: "lỗi không rõ"}",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        pendingCameraPath = captureFile.absolutePath
        runCatching {
            takePictureLauncher.launch(uri)
        }.onFailure {
            pendingCameraPath = null
            runCatching { captureFile.delete() }
            Toast.makeText(this, "Thiết bị không có ứng dụng máy ảnh.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun resetAllWeightsToOne() {
        for (i in splitMembers.indices) {
            if (!splitMembers[i].isFixed) {
                splitMembers[i] = splitMembers[i].copy(weight = 1.0)
            }
        }
        rebuildMembers()
        updateCalculationPreview()
    }

    private fun handlePickedImages(uris: List<Uri>, onComplete: (() -> Unit)? = null) {
        Toast.makeText(
            this,
            "Đang lưu bản sao ${uris.size} ảnh vào ứng dụng…",
            Toast.LENGTH_SHORT
        ).show()

        Thread {
            val savedPaths = mutableListOf<String>()
            var lastError: String? = null
            var failedCount = 0

            uris.forEach { uri ->
                val result = BillImageStorage.copyAndCompressImage(applicationContext, uri)
                result.onSuccess { localPath ->
                    savedPaths.add(localPath)
                }.onFailure { err ->
                    failedCount++
                    lastError = err.message
                }
            }
            onComplete?.invoke()

            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (savedPaths.isNotEmpty()) {
                    imagePaths.addAll(savedPaths)
                    newlyAddedImages.addAll(savedPaths)
                    rebuildPhotos()
                }
                when {
                    failedCount == 0 -> {
                        Toast.makeText(
                            this,
                            "Đã thêm ${savedPaths.size} ảnh!",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    savedPaths.isNotEmpty() -> {
                        Toast.makeText(
                            this,
                            "Đã thêm ${savedPaths.size} ảnh, $failedCount ảnh lỗi (${lastError ?: "không rõ"}).",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    else -> {
                        Toast.makeText(
                            this,
                            "Không thể lưu ảnh: ${lastError ?: "lỗi không xác định"}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }.start()
    }

    private fun reloadLabels() {
        allAvailableLabels.clear()
        allAvailableLabels.addAll(db.getAllLabels())
        val validIds = allAvailableLabels.map { it.id }.toSet()
        selectedLabelIds.retainAll(validIds)
    }

    private fun rebuildTagChips() {
        chipGroupTags.removeAllViews()
        allAvailableLabels.forEach { label ->
            val chip = DesignSystem.createTagChip(
                context = this,
                label = label.name,
                theme = activeTheme,
                isChecked = label.id in selectedLabelIds
            ) { checked ->
                if (checked) selectedLabelIds.add(label.id) else selectedLabelIds.remove(label.id)
            }.apply {
                setOnLongClickListener {
                    BillLabelDialogs.showEditDialog(
                        context = this@BillEditorActivity,
                        db = db,
                        label = label,
                        theme = activeTheme,
                        onRenamed = { _, _ ->
                            reloadLabels()
                            rebuildTagChips()
                        },
                        onDeleted = { deleted, _ ->
                            selectedLabelIds.remove(deleted.id)
                            reloadLabels()
                            rebuildTagChips()
                        }
                    )
                    true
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

    private fun rebuildSponsors() {
        llSponsorsContainer.removeAllViews()
        tvNoSponsors.visibility = if (sponsors.isEmpty()) View.VISIBLE else View.GONE
        val inflater = LayoutInflater.from(this)

        sponsors.forEachIndexed { index, sponsor ->
            val row = inflater.inflate(R.layout.item_bill_sponsor_editor, llSponsorsContainer, false)
            DesignSystem.applySponsorCard(row)
            val tvIndex = row.findViewById<TextView>(R.id.tvSponsorIndex)
            val etName = row.findViewById<DsInputField>(R.id.etSponsorName)
            val etAmount = row.findViewById<DsInputField>(R.id.etSponsorAmount)
            val etNote = row.findViewById<DsInputField>(R.id.etSponsorNote)
            val btnRemove = row.findViewById<ImageButton>(R.id.btnRemoveSponsor)

            DesignSystem.styleIndexAvatar(
                badge = tvIndex,
                index = index + 1,
                bgColor = ContextCompat.getColor(this, R.color.status_warn)
            )
            etName.applyTheme(activeTheme)
            etAmount.applyTheme(activeTheme)
            etNote.applyTheme(activeTheme)

            etName.setText(sponsor.name)
            etAmount.setText(BillSplitCalculator.formatNumberInput(sponsor.sponsorAmount))
            etNote.setText(sponsor.note)

            etName.addTextChangedListener(SimpleWatcher { text ->
                sponsors[index] = sponsors[index].copy(name = text)
                updateCalculationPreview()
            })

            etNote.addTextChangedListener(SimpleWatcher { text ->
                sponsors[index] = sponsors[index].copy(note = text)
                updateCalculationPreview()
            })

            var formattingAmount = false
            etAmount.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    if (formattingAmount) return
                    formattingAmount = true
                    val amount = BillSplitCalculator.parseCurrency(s?.toString())
                    val formatted = BillSplitCalculator.formatNumberInput(amount)
                    if (formatted != s?.toString()) {
                        etAmount.setText(formatted)
                        etAmount.setSelection(formatted.length)
                    }
                    formattingAmount = false
                    sponsors[index] = sponsors[index].copy(sponsorAmount = amount)
                    updateCalculationPreview()
                }
            })

            btnRemove.setOnClickListener {
                sponsors.removeAt(index)
                rebuildSponsors()
                rebuildMembers()
                updateCalculationPreview()
            }

            llSponsorsContainer.addView(row)
        }
    }

    private fun rebuildMembers() {
        llMembersContainer.removeAllViews()
        val inflater = LayoutInflater.from(this)
        val indexOffset = sponsors.size

        splitMembers.forEachIndexed { index, member ->
            val row = inflater.inflate(R.layout.item_bill_member_editor, llMembersContainer, false)
            DesignSystem.applyNestedCard(row, activeTheme)
            val tvIndex = row.findViewById<TextView>(R.id.tvMemberIndex)
            val etName = row.findViewById<DsInputField>(R.id.etMemberName)
            val btnRemove = row.findViewById<ImageButton>(R.id.btnRemoveMember)
            val toggleMode = row.findViewById<DsSegmentedToggle>(R.id.toggleMemberMode)
            val llWeightControls = row.findViewById<View>(R.id.llWeightControls)
            val etWeight = row.findViewById<DsInputField>(R.id.etMemberWeight)
            val etFixedAmount = row.findViewById<DsInputField>(R.id.etFixedAmount)
            val etNote = row.findViewById<DsInputField>(R.id.etMemberNote)

            DesignSystem.styleIndexAvatar(
                badge = tvIndex,
                index = indexOffset + index + 1,
                bgColor = activeTheme.primaryColor
            )
            etName.applyTheme(activeTheme)
            etWeight.applyTheme(activeTheme)
            etFixedAmount.applyTheme(activeTheme)
            etNote.applyTheme(activeTheme)
            toggleMode.applyTheme(activeTheme)
            toggleMode.setOptions(listOf("Hệ số", "Cố định"), if (member.isFixed) 1 else 0)

            etName.setText(member.name)
            etWeight.setText(BillSplitCalculator.formatWeight(member.weight))
            etFixedAmount.setText(BillSplitCalculator.formatNumberInput(member.fixedAmount))
            etNote.setText(member.note)

            fun applyModeVisibility(isFixed: Boolean) {
                llWeightControls.visibility = if (isFixed) View.GONE else View.VISIBLE
                etFixedAmount.visibility = if (isFixed) View.VISIBLE else View.GONE
            }

            applyModeVisibility(member.isFixed)

            etName.addTextChangedListener(SimpleWatcher { text ->
                splitMembers[index] = splitMembers[index].copy(name = text)
                updateCalculationPreview()
            })

            etNote.addTextChangedListener(SimpleWatcher { text ->
                splitMembers[index] = splitMembers[index].copy(note = text)
                updateCalculationPreview()
            })

            toggleMode.onOptionSelected = { selectedIdx ->
                val fixed = (selectedIdx == 1)
                splitMembers[index] = splitMembers[index].copy(isFixed = fixed)
                applyModeVisibility(fixed)
                updateCalculationPreview()
            }

            etWeight.addTextChangedListener(SimpleWatcher { text ->
                val w = text.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                splitMembers[index] = splitMembers[index].copy(weight = w)
                updateCalculationPreview()
            })

            var formattingFixed = false
            etFixedAmount.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    if (formattingFixed) return
                    formattingFixed = true
                    val amount = BillSplitCalculator.parseCurrency(s?.toString())
                    val formatted = BillSplitCalculator.formatNumberInput(amount)
                    if (formatted != s?.toString()) {
                        etFixedAmount.setText(formatted)
                        etFixedAmount.setSelection(formatted.length)
                    }
                    formattingFixed = false
                    splitMembers[index] = splitMembers[index].copy(fixedAmount = amount)
                    updateCalculationPreview()
                }
            })

            btnRemove.setOnClickListener {
                if (splitMembers.size <= 1 && sponsors.isEmpty()) {
                    Toast.makeText(this, "Cần ít nhất 1 thành viên.", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                splitMembers.removeAt(index)
                rebuildMembers()
                updateCalculationPreview()
            }

            llMembersContainer.addView(row)
        }
    }

    private fun buildCurrentBill(): BillSplitRecord {
        val title = etTitle.text?.toString()?.trim().orEmpty().ifBlank { "Hóa đơn chưa đặt tên" }
        val total = BillSplitCalculator.parseCurrency(etTotalAmount.text?.toString())
        val cleanedSponsors = sponsors.mapIndexed { idx, s ->
            s.copy(
                name = s.name.trim().ifBlank { "Người tài trợ ${idx + 1}" },
                isSponsor = true,
                isFixed = false,
                fixedAmount = 0L,
                note = s.note.trim()
            )
        }
        val cleanedMembers = splitMembers.mapIndexed { idx, m ->
            m.copy(
                name = m.name.trim().ifBlank { "Người ${idx + 1}" },
                isSponsor = false,
                sponsorAmount = 0L,
                note = m.note.trim()
            )
        }
        return BillSplitRecord(
            id = billId,
            title = title,
            dateMillis = selectedDateMillis,
            totalAmount = total,
            rule = currentRule,
            members = cleanedSponsors + cleanedMembers,
            labelIds = selectedLabelIds.toList(),
            imagePaths = imagePaths.toList(),
            note = etNote.text?.toString()?.trim().orEmpty(),
            updatedAt = System.currentTimeMillis()
        )
    }

    private fun updateCalculationPreview() {
        val bill = buildCurrentBill()
        val calc = BillSplitCalculator.calculate(bill.totalAmount, bill.rule, bill.members)

        val fixedPart = if (calc.totalFixed > 0L) "  •  Cố định: ${BillSplitCalculator.formatCurrency(calc.totalFixed)}" else ""
        tvSummaryHeader.text =
            "Tổng: ${BillSplitCalculator.formatCurrency(calc.totalAmount)}  •  " +
                "Tài trợ: ${BillSplitCalculator.formatCurrency(calc.totalSponsored)}$fixedPart  •  " +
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
            val subtitleText = listOf(share.roleLabel, share.note)
                .filter { it.isNotBlank() }
                .joinToString(" • ")
            val tvNote = TextView(this).apply {
                text = subtitleText
                textSize = 11.5f
                visibility = if (subtitleText.isBlank()) View.GONE else View.VISIBLE
                setTextColor(
                    ContextCompat.getColor(
                        this@BillEditorActivity,
                        when {
                            share.member.isSponsor -> R.color.status_warn
                            share.member.isFixed -> R.color.brand_secondary
                            else -> R.color.text_hint
                        }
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
                        when {
                            share.member.isSponsor -> R.color.status_warn
                            share.member.isFixed -> R.color.brand_secondary
                            else -> R.color.brand_primary
                        }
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

        val labelNameMap = allAvailableLabels.associate { it.id to it.name }
        Toast.makeText(this, "Đang tạo báo cáo PDF…", Toast.LENGTH_SHORT).show()
        Thread {
            val result = BillPdfGenerator.generate(applicationContext, bill, calc, labelNameMap)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                result.onSuccess { pdfFile ->
                    val intent = Intent(this, PdfPreviewActivity::class.java).apply {
                        putExtra(PdfPreviewActivity.EXTRA_PDF_PATH, pdfFile.absolutePath)
                        putExtra(PdfPreviewActivity.EXTRA_BILL_TITLE, bill.title)
                    }
                    com.minhtu.mysisterapp.ui.navigation.AppNavigator.pushScreen(this, intent)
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
                com.minhtu.mysisterapp.ui.navigation.AppNavigator.finishBack(this)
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
