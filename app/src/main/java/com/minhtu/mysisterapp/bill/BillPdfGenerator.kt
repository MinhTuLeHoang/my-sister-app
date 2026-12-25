package com.minhtu.mysisterapp.bill

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.File
import java.io.FileOutputStream

/**
 * Generates a clean, friendly PDF summary report for a group bill split into
 * `cacheDir/reports/` (ephemeral cache, regenerated on demand).
 */
object BillPdfGenerator {

    private const val DIR_NAME = "reports"
    private const val PAGE_W = 595 // A4 @ 72dpi
    private const val PAGE_H = 842
    private const val MARGIN = 36f

    private const val COLOR_PRIMARY = 0xFFC94F7C.toInt()
    private const val COLOR_SECONDARY = 0xFF7D63D9.toInt()
    private const val COLOR_TEXT_PRIMARY = 0xFF241921.toInt()
    private const val COLOR_TEXT_SECONDARY = 0xFF6D5D67.toInt()
    private const val COLOR_BG_SOFT = 0xFFFAF5F7.toInt()
    private const val COLOR_ROW_ALT = 0xFFF7F0F4.toInt()
    private const val COLOR_BORDER = 0xFFEAE0E5.toInt()
    private const val COLOR_SPONSOR_BG = 0xFFFFF3E0.toInt()
    private const val COLOR_SPONSOR_TEXT = 0xFFB4690E.toInt()
    private const val COLOR_OK_BG = 0xFFE6F6EE.toInt()
    private const val COLOR_OK_TEXT = 0xFF1F8A5B.toInt()

    fun generate(
        context: Context,
        bill: BillSplitRecord,
        calc: BillCalculationResult
    ): Result<File> = runCatching {
        cleanupOldReports(context)
        val dir = File(context.cacheDir, DIR_NAME).apply { if (!exists()) mkdirs() }
        val safeTitle = bill.title.trim()
            .replace("[^\\p{L}\\p{N}]+".toRegex(), "-")
            .trim('-')
            .take(32)
            .ifBlank { "bao-cao" }
        val outFile = File(dir, "chia-tien-$safeTitle.pdf")

        val doc = PdfDocument()
        try {
            var pageNumber = 1
            var pageInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create()
            var page = doc.startPage(pageInfo)
            var canvas = page.canvas

            val contentWidth = PAGE_W - MARGIN * 2

            // Page background tint (subtle top)
            canvas.drawColor(Color.WHITE)

            // Gradient Header Banner
            val headerRect = RectF(MARGIN, 28f, PAGE_W - MARGIN, 122f)
            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    headerRect.left, headerRect.top,
                    headerRect.right, headerRect.bottom,
                    COLOR_PRIMARY, COLOR_SECONDARY,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(headerRect, 18f, 18f, headerPaint)

            val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xE6FFFFFF.toInt()
                textSize = 11f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText("MY-SISTER-APP  •  BÁO CÁO CHIA TIỀN NHÓM", headerRect.left + 20f, headerRect.top + 28f, brandPaint)

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 20f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText(ellipsize(bill.title, titlePaint, contentWidth - 40f), headerRect.left + 20f, headerRect.top + 56f, titlePaint)

            val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xE6FFFFFF.toInt()
                textSize = 11.5f
            }
            val ruleDisplayLabel = if (calc.isAllWeightsEqual) {
                "Chia đều"
            } else {
                "Theo hệ số"
            }
            val metaText = "Ngày: ${BillSplitCalculator.formatDate(bill.dateMillis)}   •   " +
                "Quy tắc: $ruleDisplayLabel   •   ${bill.members.size} thành viên"
            canvas.drawText(metaText, headerRect.left + 20f, headerRect.top + 78f, metaPaint)

            var y = headerRect.bottom + 18f

            // Tags row (if present)
            if (bill.tags.isNotEmpty()) {
                var tx = MARGIN
                val tagTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = COLOR_PRIMARY
                    textSize = 10f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val tagBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFFFCEBF1.toInt()
                }
                bill.tags.forEach { tag ->
                    val label = "#$tag"
                    val tw = tagTextPaint.measureText(label) + 18f
                    if (tx + tw > PAGE_W - MARGIN) return@forEach
                    val rect = RectF(tx, y, tx + tw, y + 20f)
                    canvas.drawRoundRect(rect, 10f, 10f, tagBgPaint)
                    canvas.drawText(label, tx + 9f, y + 13.5f, tagTextPaint)
                    tx += tw + 6f
                }
                y += 32f
            }

            // 3 Summary KPI Cards
            val gap = 10f
            val cardW = (contentWidth - gap * 2) / 3f
            val cardH = 66f
            drawKpiCard(
                canvas,
                RectF(MARGIN, y, MARGIN + cardW, y + cardH),
                "TỔNG HÓA ĐƠN",
                BillSplitCalculator.formatCurrency(calc.totalAmount),
                COLOR_BG_SOFT,
                COLOR_TEXT_PRIMARY
            )
            drawKpiCard(
                canvas,
                RectF(MARGIN + cardW + gap, y, MARGIN + cardW * 2 + gap, y + cardH),
                "TÀI TRỢ / CỐ ĐỊNH",
                BillSplitCalculator.formatCurrency(calc.totalSponsored + calc.totalFixed),
                COLOR_SPONSOR_BG,
                COLOR_SPONSOR_TEXT
            )
            drawKpiCard(
                canvas,
                RectF(MARGIN + (cardW + gap) * 2, y, PAGE_W - MARGIN, y + cardH),
                "CÒN LẠI CHIA",
                BillSplitCalculator.formatCurrency(calc.remainingToSplit),
                COLOR_OK_BG,
                COLOR_OK_TEXT
            )
            y += cardH + 22f

            // Section Title
            val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_TEXT_PRIMARY
                textSize = 13.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText("Chi tiết đóng góp từng thành viên", MARGIN, y, sectionPaint)
            y += 12f

            // Table Header
            val tableTop = y
            val rowH = 30f
            val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2F222B.toInt() }
            canvas.drawRoundRect(RectF(MARGIN, tableTop, PAGE_W - MARGIN, tableTop + 28f), 8f, 8f, headerBgPaint)

            val thPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 10.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val thRightPaint = Paint(thPaint).apply { textAlign = Paint.Align.RIGHT }

            val colStt = MARGIN + 12f
            val colName = MARGIN + 42f
            val colRule = MARGIN + 220f
            val colAmountRight = PAGE_W - MARGIN - 14f

            canvas.drawText("#", colStt, tableTop + 18f, thPaint)
            canvas.drawText("Thành viên", colName, tableTop + 18f, thPaint)
            canvas.drawText("Hình thức / Ghi chú", colRule, tableTop + 18f, thPaint)
            canvas.drawText("Cần trả", colAmountRight, tableTop + 18f, thRightPaint)

            y = tableTop + 30f

            val rowBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_ROW_ALT }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_BORDER
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
            }
            val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_TEXT_PRIMARY
                textSize = 11f
            }
            val cellMutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_TEXT_SECONDARY
                textSize = 10f
            }
            val cellBoldRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_TEXT_PRIMARY
                textSize = 11.5f
                textAlign = Paint.Align.RIGHT
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }

            calc.shares.forEachIndexed { index, share ->
                if (y + rowH > PAGE_H - 90f) {
                    drawFooter(canvas, pageNumber)
                    doc.finishPage(page)
                    pageNumber++
                    pageInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create()
                    page = doc.startPage(pageInfo)
                    canvas = page.canvas
                    canvas.drawColor(Color.WHITE)
                    y = 42f
                }

                if (index % 2 == 1) {
                    canvas.drawRect(MARGIN, y, PAGE_W - MARGIN, y + rowH, rowBgPaint)
                }
                canvas.drawLine(MARGIN, y + rowH, PAGE_W - MARGIN, y + rowH, borderPaint)

                canvas.drawText("${index + 1}", colStt, y + 19f, cellMutedPaint)
                canvas.drawText(ellipsize(share.member.name, cellPaint, 165f), colName, y + 19f, cellPaint)
                val noteColor = when {
                    share.member.isSponsor -> COLOR_SPONSOR_TEXT
                    share.member.isFixed -> COLOR_SECONDARY
                    else -> COLOR_TEXT_SECONDARY
                }
                cellMutedPaint.color = noteColor
                val displayNote = if (share.note.isNotBlank()) {
                    "${share.roleLabel} • ${share.note}"
                } else {
                    share.roleLabel
                }
                canvas.drawText(ellipsize(displayNote, cellMutedPaint, 185f), colRule, y + 19f, cellMutedPaint)
                cellMutedPaint.color = COLOR_TEXT_SECONDARY

                cellBoldRight.color = when {
                    share.member.isSponsor -> COLOR_SPONSOR_TEXT
                    share.member.isFixed -> COLOR_SECONDARY
                    else -> COLOR_PRIMARY
                }
                canvas.drawText(
                    BillSplitCalculator.formatCurrency(share.amountToPay),
                    colAmountRight,
                    y + 19f,
                    cellBoldRight
                )

                y += rowH
            }

            // Total Verification Row
            val totalSum = calc.shares.sumOf { it.amountToPay }
            val totalBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFCEBF1.toInt() }
            canvas.drawRoundRect(RectF(MARGIN, y + 6f, PAGE_W - MARGIN, y + 36f), 8f, 8f, totalBg)
            val totalLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_TEXT_PRIMARY
                textSize = 11.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val totalValuePaint = Paint(totalLabelPaint).apply {
                color = COLOR_PRIMARY
                textAlign = Paint.Align.RIGHT
                textSize = 12.5f
            }
            canvas.drawText("TỔNG CỘNG ĐÃ PHÂN BỔ", colName, y + 25f, totalLabelPaint)
            canvas.drawText(BillSplitCalculator.formatCurrency(totalSum), colAmountRight, y + 25f, totalValuePaint)
            y += 52f

            // Optional Note
            if (bill.note.isNotBlank()) {
                val noteBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BG_SOFT }
                val noteRect = RectF(MARGIN, y, PAGE_W - MARGIN, y + 46f)
                canvas.drawRoundRect(noteRect, 10f, 10f, noteBg)
                val noteTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = COLOR_TEXT_SECONDARY
                    textSize = 10f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                canvas.drawText("Ghi chú:", noteRect.left + 14f, noteRect.top + 17f, noteTitlePaint)
                canvas.drawText(
                    ellipsize(bill.note, cellPaint, contentWidth - 28f),
                    noteRect.left + 14f,
                    noteRect.top + 34f,
                    cellPaint
                )
                y += 62f
            }

            // Attached receipt images (placed neatly, creating a new page if needed)
            val existingImages = bill.imagePaths.map { File(it) }.filter { it.exists() }
            if (existingImages.isNotEmpty()) {
                if (y + 220f > PAGE_H - 60f) {
                    drawFooter(canvas, pageNumber)
                    doc.finishPage(page)
                    pageNumber++
                    pageInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create()
                    page = doc.startPage(pageInfo)
                    canvas = page.canvas
                    canvas.drawColor(Color.WHITE)
                    y = 44f
                }

                canvas.drawText("Hình ảnh hóa đơn / đính kèm (${existingImages.size})", MARGIN, y, sectionPaint)
                y += 14f

                existingImages.forEach { file ->
                    val bitmap = decodeScaledBitmap(file, 900) ?: return@forEach
                    val maxImgW = contentWidth
                    val maxImgH = 300f
                    val scale = minOf(maxImgW / bitmap.width.toFloat(), maxImgH / bitmap.height.toFloat(), 1f)
                    val drawW = bitmap.width * scale
                    val drawH = bitmap.height * scale

                    if (y + drawH > PAGE_H - 56f) {
                        drawFooter(canvas, pageNumber)
                        doc.finishPage(page)
                        pageNumber++
                        pageInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create()
                        page = doc.startPage(pageInfo)
                        canvas = page.canvas
                        canvas.drawColor(Color.WHITE)
                        y = 42f
                    }

                    val left = MARGIN + (contentWidth - drawW) / 2f
                    val dstRect = RectF(left, y, left + drawW, y + drawH)
                    canvas.drawBitmap(bitmap, null, dstRect, null)
                    canvas.drawRoundRect(dstRect, 6f, 6f, borderPaint)
                    bitmap.recycle()
                    y += drawH + 14f
                }
            }

            drawFooter(canvas, pageNumber)
            doc.finishPage(page)

            FileOutputStream(outFile).use { out ->
                doc.writeTo(out)
            }
        } finally {
            doc.close()
        }

        outFile
    }

    fun cleanupOldReports(context: Context) {
        val dir = File(context.cacheDir, DIR_NAME)
        if (!dir.exists()) return
        dir.listFiles()?.forEach { file ->
            runCatching { file.delete() }
        }
    }

    private fun drawKpiCard(
        canvas: Canvas,
        rect: RectF,
        label: String,
        value: String,
        bgColor: Int,
        valueColor: Int
    ) {
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
        canvas.drawRoundRect(rect, 12f, 12f, bgPaint)

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_SECONDARY
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = valueColor
            textSize = 14.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(label, rect.left + 12f, rect.top + 22f, labelPaint)
        canvas.drawText(ellipsize(value, valuePaint, rect.width() - 24f), rect.left + 12f, rect.top + 46f, valuePaint)
    }

    private fun drawFooter(canvas: Canvas, pageNumber: Int) {
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BORDER
            strokeWidth = 0.8f
        }
        canvas.drawLine(MARGIN, PAGE_H - 36f, PAGE_W - MARGIN, PAGE_H - 36f, linePaint)

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_SECONDARY
            textSize = 9.5f
        }
        canvas.drawText("Tạo bởi My-Sister-App • Báo cáo tự động", MARGIN, PAGE_H - 20f, footerPaint)

        val pagePaint = Paint(footerPaint).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText("Trang $pageNumber", PAGE_W - MARGIN, PAGE_H - 20f, pagePaint)
    }

    private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "…"
    }

    private fun decodeScaledBitmap(file: File, maxDim: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var sample = 1
        while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
            sample *= 2
        }
        BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()
}
