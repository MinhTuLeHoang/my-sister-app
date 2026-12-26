package com.minhtu.mysisterapp.bill

import android.content.Context
import android.text.InputType
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import com.minhtu.mysisterapp.R
import com.minhtu.mysisterapp.theme.AppTheme
import com.minhtu.mysisterapp.theme.ThemeManager
import com.minhtu.mysisterapp.ui.design.DesignSystem
import com.minhtu.mysisterapp.ui.design.DsInputField

/**
 * Shared Vietnamese dialogs for renaming or deleting persistent bill labels
 * from both the bill list filter bar and the bill editor.
 */
object BillLabelDialogs {

    fun showEditDialog(
        context: Context,
        db: BillDbHelper,
        label: BillLabel,
        theme: AppTheme = ThemeManager.getActiveTheme(context),
        onRenamed: (BillLabel, String) -> Unit,
        onDeleted: (BillLabel, Int) -> Unit
    ) {
        val labelCount = db.getLabelCount()
        val isLastLabel = labelCount <= 1
        val usageCount = db.countBillsUsingLabel(label.id)

        val padH = DesignSystem.dp(context, 20f)
        val padTop = DesignSystem.dp(context, 12f)
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padH, padTop, padH, DesignSystem.dp(context, 4f))
        }

        val input = DsInputField(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                DesignSystem.dp(context, 44f)
            )
            hint = "Tên nhãn"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            maxLines = 1
            textSize = 14f
            applyTheme(theme)
            setText(label.name)
            setSelection(label.name.length)
        }
        container.addView(input)

        val helperText = when {
            isLastLabel -> "Đây là nhãn cuối cùng nên không thể xóa. Hãy tạo thêm nhãn khác trước."
            usageCount > 0 -> "Đang dùng trong $usageCount hóa đơn. Đổi tên hoặc xóa sẽ áp dụng hàng loạt."
            else -> "Đổi tên sẽ cập nhật đồng loạt ở mọi nơi trong ứng dụng."
        }
        val tvHelper = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = DesignSystem.dp(context, 10f)
            }
            text = helperText
            textSize = 12.5f
            setTextColor(
                ContextCompat.getColor(
                    context,
                    if (isLastLabel) R.color.status_warn else R.color.text_hint
                )
            )
        }
        container.addView(tvHelper)

        val dialog = AlertDialog.Builder(context)
            .setTitle("Chỉnh sửa nhãn")
            .setView(container)
            .setPositiveButton("Lưu", null)
            .setNeutralButton("Xóa nhãn", null)
            .setNegativeButton("Hủy", null)
            .create()

        dialog.setOnShowListener {
            val saveBtn = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            val deleteBtn = dialog.getButton(AlertDialog.BUTTON_NEUTRAL)

            deleteBtn.setTextColor(
                ContextCompat.getColor(
                    context,
                    if (isLastLabel) R.color.text_hint else R.color.status_error
                )
            )

            saveBtn.setOnClickListener {
                val newName = input.text?.toString()?.trim().orEmpty()
                if (newName.isEmpty()) {
                    input.error = "Tên nhãn không được để trống"
                    return@setOnClickListener
                }
                val duplicate = db.findLabelByName(newName, excludeId = label.id)
                if (duplicate != null) {
                    input.error = "Nhãn \"${duplicate.name}\" đã tồn tại"
                    return@setOnClickListener
                }
                if (newName == label.name) {
                    dialog.dismiss()
                    return@setOnClickListener
                }
                val updated = db.updateLabelName(label.id, newName)
                if (updated) {
                    dialog.dismiss()
                    onRenamed(label, newName)
                    Toast.makeText(
                        context,
                        "Đã đổi nhãn thành \"$newName\"",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    Toast.makeText(context, "Không thể cập nhật nhãn.", Toast.LENGTH_SHORT).show()
                }
            }

            deleteBtn.setOnClickListener {
                if (db.getLabelCount() <= 1) {
                    Toast.makeText(
                        context,
                        "Không thể xóa nhãn cuối cùng. Hãy tạo thêm nhãn khác trước.",
                        Toast.LENGTH_LONG
                    ).show()
                    return@setOnClickListener
                }
                dialog.dismiss()
                confirmDeleteLabel(context, db, label, onDeleted)
            }
        }

        dialog.show()
    }

    private fun confirmDeleteLabel(
        context: Context,
        db: BillDbHelper,
        label: BillLabel,
        onDeleted: (BillLabel, Int) -> Unit
    ) {
        val usageCount = db.countBillsUsingLabel(label.id)
        val message = if (usageCount > 0) {
            "Nhãn \"${label.name}\" sẽ bị xóa khỏi danh sách nhãn và khỏi $usageCount hóa đơn đang dùng nhãn này."
        } else {
            "Bạn có chắc muốn xóa nhãn \"${label.name}\" khỏi danh sách nhãn?"
        }

        AlertDialog.Builder(context)
            .setTitle("Xóa nhãn?")
            .setMessage(message)
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Xóa") { _, _ ->
                when (val result = db.deleteLabelAndRemoveFromBills(label.id)) {
                    is DeleteLabelResult.Deleted -> {
                        val toastMsg = if (result.affectedBills > 0) {
                            "Đã xóa nhãn \"${label.name}\" khỏi ${result.affectedBills} hóa đơn"
                        } else {
                            "Đã xóa nhãn \"${label.name}\""
                        }
                        Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()
                        onDeleted(label, result.affectedBills)
                    }
                    is DeleteLabelResult.LastLabelBlocked -> {
                        Toast.makeText(
                            context,
                            "Không thể xóa nhãn cuối cùng. Hãy tạo thêm nhãn khác trước.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    is DeleteLabelResult.NotFound -> {
                        Toast.makeText(context, "Không tìm thấy nhãn cần xóa.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .show()
    }
}
