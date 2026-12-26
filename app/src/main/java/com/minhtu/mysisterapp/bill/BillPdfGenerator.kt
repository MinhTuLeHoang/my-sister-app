package com.minhtu.mysisterapp.bill

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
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
        calc: BillCalculationResult,
        labelNameMap: Map<String, String> = emptyMap(),
        payerName: String? = null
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

            // Payer pill + Tags row (if present)
            val cleanPayer = payerName?.trim()?.takeIf { it.isNotEmpty() }
            val displayTags = bill.labelIds.mapNotNull { labelNameMap[it] }
            if (cleanPayer != null || displayTags.isNotEmpty()) {
                var tx = MARGIN
                val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = 10f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG)

                if (cleanPayer != null) {
                    val payerLabel = ellipsize("Đã ứng trả: $cleanPayer", pillTextPaint, contentWidth - 20f)
                    val pw = pillTextPaint.measureText(payerLabel) + 18f
                    pillBgPaint.color = COLOR_OK_BG
                    pillTextPaint.color = COLOR_OK_TEXT
                    canvas.drawRoundRect(RectF(tx, y, tx + pw, y + 20f), 10f, 10f, pillBgPaint)
                    canvas.drawText(payerLabel, tx + 9f, y + 13.5f, pillTextPaint)
                    tx += pw + 6f
                }

                pillBgPaint.color = 0xFFFCEBF1.toInt()
                pillTextPaint.color = COLOR_PRIMARY
                displayTags.forEach { tag ->
                    val label = "#$tag"
                    val tw = pillTextPaint.measureText(label) + 18f
                    if (tx + tw > PAGE_W - MARGIN) return@forEach
                    val rect = RectF(tx, y, tx + tw, y + 20f)
                    canvas.drawRoundRect(rect, 10f, 10f, pillBgPaint)
                    canvas.drawText(label, tx + 9f, y + 13.5f, pillTextPaint)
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
                val displayNote = listOf(share.roleLabel, share.note)
                    .filter { it.isNotBlank() }
                    .joinToString(" • ")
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
            canvas.drawText("TỔNG CẦN THU", colName, y + 25f, totalLabelPaint)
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

            // Attached receipt images arranged in a smart aspect-ratio-aware grid:
            // - Landscape (e.g. 16:9): full-width 1 per row so text stays readable
            // - Portrait (e.g. 9:16): 2 or 3 side-by-side per row (3→[3], 4→[2,2], 5→[3,2])
            // - Square (e.g. 1:1): 2 side-by-side per row
            val imageMetas = bill.imagePaths
                .mapIndexed { idx, path -> readImageMeta(File(path), idx + 1) }
                .filterNotNull()

            if (imageMetas.isNotEmpty()) {
                val imageRows = buildImageRows(imageMetas)
                val maxContentY = PAGE_H - 54f
                val headingTopMargin = 14f
                val headingBlockH = headingTopMargin + 22f
                val rowGap = 12f
                val rowSpacing = 14f
                val cardPad = 4f
                val captionH = 14f

                val firstRowHeight = estimateRowHeight(imageRows.first(), contentWidth, rowGap, cardPad, captionH)
                if (y + headingBlockH + firstRowHeight > maxContentY) {
                    drawFooter(canvas, pageNumber)
                    doc.finishPage(page)
                    pageNumber++
                    pageInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create()
                    page = doc.startPage(pageInfo)
                    canvas = page.canvas
                    canvas.drawColor(Color.WHITE)
                    y = 44f
                } else {
                    y += headingTopMargin
                }

                canvas.drawText("Hình ảnh hóa đơn / đính kèm (${imageMetas.size})", MARGIN, y, sectionPaint)
                y += 14f

                val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BG_SOFT }
                val captionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = COLOR_TEXT_SECONDARY
                    textSize = 8.8f
                    textAlign = Paint.Align.CENTER
                }

                imageRows.forEach { row ->
                    val cellW = (contentWidth - rowGap * (row.size - 1)) / row.size
                    val rowCardH = estimateRowImageHeight(row, cellW, cardPad) + cardPad * 2
                    val totalRowH = rowCardH + captionH

                    if (y + totalRowH > maxContentY) {
                        drawFooter(canvas, pageNumber)
                        doc.finishPage(page)
                        pageNumber++
                        pageInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create()
                        page = doc.startPage(pageInfo)
                        canvas = page.canvas
                        canvas.drawColor(Color.WHITE)
                        y = 44f
                    }

                    row.forEachIndexed { colIdx, meta ->
                        val cellLeft = MARGIN + colIdx * (cellW + rowGap)
                        val cardRect = RectF(cellLeft, y, cellLeft + cellW, y + rowCardH)
                        canvas.drawRoundRect(cardRect, 10f, 10f, cardBgPaint)

                        val bitmap = decodeScaledBitmap(meta.file, if (row.size == 1) 1000 else 720)
                        if (bitmap != null) {
                            val innerMaxW = (cellW - cardPad * 2).coerceAtLeast(1f)
                            val innerMaxH = (rowCardH - cardPad * 2).coerceAtLeast(1f)
                            val scale = minOf(
                                innerMaxW / bitmap.width.toFloat(),
                                innerMaxH / bitmap.height.toFloat()
                            )
                            val drawW = bitmap.width * scale
                            val drawH = bitmap.height * scale
                            val imgLeft = cellLeft + (cellW - drawW) / 2f
                            val imgTop = y + (rowCardH - drawH) / 2f
                            val dstRect = RectF(imgLeft, imgTop, imgLeft + drawW, imgTop + drawH)

                            val clipPath = Path().apply {
                                addRoundRect(dstRect, 6f, 6f, Path.Direction.CW)
                            }
                            canvas.save()
                            canvas.clipPath(clipPath)
                            canvas.drawBitmap(bitmap, null, dstRect, null)
                            canvas.restore()
                            bitmap.recycle()
                        }

                        canvas.drawRoundRect(cardRect, 10f, 10f, borderPaint)
                        canvas.drawText(
                            "Ảnh ${meta.displayNumber}",
                            cellLeft + cellW / 2f,
                            cardRect.bottom + 11f,
                            captionPaint
                        )
                    }

                    y += totalRowH + rowSpacing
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

    /**
     * Generates a consolidated multi-bill PDF report:
     * 1. Header banner summarizing all selected bills.
     * 2. Each bill ("Chầu 1", "Chầu 2", ...) with its own payer, split table, and nearby receipt images.
     * 3. Final summary page with total paid / owed / net balance per person and simplified transfers.
     */
    fun generateConsolidatedReport(
        context: Context,
        report: ConsolidatedReportResult,
        labelNameMap: Map<String, String> = emptyMap()
    ): Result<File> = runCatching {
        cleanupOldReports(context)
        val dir = File(context.cacheDir, DIR_NAME).apply { if (!exists()) mkdirs() }
        val outFile = File(dir, "tong-hop-${report.items.size}-hoa-don.pdf")

        val doc = PdfDocument()
        try {
            var pageNumber = 1
            var pageInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create()
            var page = doc.startPage(pageInfo)
            var canvas = page.canvas
            val contentWidth = PAGE_W - MARGIN * 2
            val maxContentY = PAGE_H - 54f

            fun newPage() {
                drawFooter(canvas, pageNumber)
                doc.finishPage(page)
                pageNumber++
                pageInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create()
                page = doc.startPage(pageInfo)
                canvas = page.canvas
                canvas.drawColor(Color.WHITE)
            }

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
            canvas.drawText(
                "MY-SISTER-APP  •  BÁO CÁO TỔNG HỢP CHIA TIỀN",
                headerRect.left + 20f,
                headerRect.top + 28f,
                brandPaint
            )

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 20f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText(
                "Tổng hợp ${report.items.size} chầu • ${BillSplitCalculator.formatCurrency(report.totalAmount)}",
                headerRect.left + 20f,
                headerRect.top + 56f,
                titlePaint
            )

            val dateRange = if (report.items.isNotEmpty()) {
                val first = BillSplitCalculator.formatDate(report.items.first().bill.dateMillis)
                val last = BillSplitCalculator.formatDate(report.items.last().bill.dateMillis)
                if (first == last) "Ngày: $first" else "Từ $first đến $last"
            } else {
                ""
            }
            val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xE6FFFFFF.toInt()
                textSize = 11.5f
            }
            canvas.drawText(
                "$dateRange   •   ${report.settlements.size} thành viên   •   ${report.transfers.size} lượt chuyển khoản",
                headerRect.left + 20f,
                headerRect.top + 78f,
                metaPaint
            )

            var y = headerRect.bottom + 18f

            val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_TEXT_PRIMARY
                textSize = 13f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_TEXT_PRIMARY
                textSize = 10.5f
            }
            val cellMutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_TEXT_SECONDARY
                textSize = 9.5f
            }
            val cellBoldRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_TEXT_PRIMARY
                textSize = 10.5f
                textAlign = Paint.Align.RIGHT
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_BORDER
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
            }
            val rowAltPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_ROW_ALT }
            val softBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BG_SOFT }
            val tagTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_PRIMARY
                textSize = 9f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val tagBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFCEBF1.toInt() }

            // Each bill section with its split breakdown and nearby receipt photos
            report.items.forEachIndexed { idx, item ->
                val bill = item.bill
                val calc = item.calc
                val billHeaderH = 54f
                val tableHeadH = 22f
                val rowH = 22f
                val minBlockH = billHeaderH + tableHeadH + rowH * minOf(calc.shares.size, 3) + 12f
                if (y + minBlockH > maxContentY) {
                    newPage()
                    y = 36f
                }

                // Bill Header Card
                val billCardRect = RectF(MARGIN, y, PAGE_W - MARGIN, y + billHeaderH)
                canvas.drawRoundRect(billCardRect, 12f, 12f, softBgPaint)
                canvas.drawRoundRect(billCardRect, 12f, 12f, borderPaint)

                val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = COLOR_PRIMARY
                    textSize = 9.5f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                canvas.drawText("CHẦU ${idx + 1}", MARGIN + 12f, y + 17f, badgePaint)
                val titleBillPaint = Paint(sectionPaint).apply { textSize = 13f }
                canvas.drawText(
                    ellipsize(bill.title, titleBillPaint, contentWidth - 150f),
                    MARGIN + 62f,
                    y + 17f,
                    titleBillPaint
                )
                val billAmtPaint = Paint(cellBoldRight).apply {
                    color = COLOR_PRIMARY
                    textSize = 12.5f
                }
                canvas.drawText(
                    BillSplitCalculator.formatCurrency(bill.totalAmount),
                    PAGE_W - MARGIN - 12f,
                    y + 17f,
                    billAmtPaint
                )

                val payerText = if (!item.payerName.isNullOrBlank()) {
                    "Đã ứng trả: ${item.payerName}"
                } else {
                    "Chưa chọn người trả"
                }
                val subLine = "${BillSplitCalculator.formatDate(bill.dateMillis)}  •  $payerText"
                canvas.drawText(subLine, MARGIN + 12f, y + 34f, cellMutedPaint)

                // Compact tags on right of line 2
                val tags = bill.labelIds.mapNotNull { labelNameMap[it] }
                if (tags.isNotEmpty()) {
                    val tagsStr = tags.joinToString(" ") { "#$it" }
                    val tagRightPaint = Paint(tagTextPaint).apply { textAlign = Paint.Align.RIGHT }
                    canvas.drawText(
                        ellipsize(tagsStr, tagRightPaint, 160f),
                        PAGE_W - MARGIN - 12f,
                        y + 34f,
                        tagRightPaint
                    )
                }

                if (bill.note.isNotBlank()) {
                    canvas.drawText(
                        ellipsize("Ghi chú: ${bill.note}", cellMutedPaint, contentWidth - 24f),
                        MARGIN + 12f,
                        y + 47f,
                        cellMutedPaint
                    )
                }

                y += billHeaderH + 6f

                // Compact Split Table Header
                val thBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF3E2E39.toInt() }
                canvas.drawRoundRect(RectF(MARGIN, y, PAGE_W - MARGIN, y + tableHeadH), 6f, 6f, thBg)
                val thPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = 9.5f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val thRight = Paint(thPaint).apply { textAlign = Paint.Align.RIGHT }
                canvas.drawText("Thành viên", MARGIN + 10f, y + 14.5f, thPaint)
                canvas.drawText("Hình thức / Ghi chú", MARGIN + 190f, y + 14.5f, thPaint)
                canvas.drawText("Phần tiền", PAGE_W - MARGIN - 10f, y + 14.5f, thRight)
                y += tableHeadH + 2f

                calc.shares.forEachIndexed { sIdx, share ->
                    if (y + rowH > maxContentY) {
                        newPage()
                        y = 36f
                    }
                    if (sIdx % 2 == 1) {
                        canvas.drawRect(MARGIN, y, PAGE_W - MARGIN, y + rowH, rowAltPaint)
                    }
                    canvas.drawLine(MARGIN, y + rowH, PAGE_W - MARGIN, y + rowH, borderPaint)
                    canvas.drawText(
                        ellipsize(share.member.name, cellPaint, 170f),
                        MARGIN + 10f,
                        y + 14.5f,
                        cellPaint
                    )
                    val displayNote = listOf(share.roleLabel, share.note)
                        .filter { it.isNotBlank() }
                        .joinToString(" • ")
                    canvas.drawText(
                        ellipsize(displayNote, cellMutedPaint, 195f),
                        MARGIN + 190f,
                        y + 14.5f,
                        cellMutedPaint
                    )
                    cellBoldRight.color = when {
                        share.member.isSponsor -> COLOR_SPONSOR_TEXT
                        share.member.isFixed -> COLOR_SECONDARY
                        else -> COLOR_TEXT_PRIMARY
                    }
                    canvas.drawText(
                        BillSplitCalculator.formatCurrency(share.amountToPay),
                        PAGE_W - MARGIN - 10f,
                        y + 14.5f,
                        cellBoldRight
                    )
                    y += rowH
                }

                // Nearby receipt images for THIS bill
                val imageMetas = bill.imagePaths
                    .mapIndexed { iIdx, path -> readImageMeta(File(path), iIdx + 1) }
                    .filterNotNull()

                if (imageMetas.isNotEmpty()) {
                    y += 8f
                    val imageRows = buildImageRows(imageMetas)
                    val rowGap = 10f
                    val rowSpacing = 8f
                    val cardPad = 3f
                    val captionH = 12f
                    val captionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = COLOR_TEXT_SECONDARY
                        textSize = 8f
                        textAlign = Paint.Align.CENTER
                    }

                    imageRows.forEach { row ->
                        val cellW = (contentWidth - rowGap * (row.size - 1)) / row.size
                        // Keep per-bill images compact so they stay visually close to their bill
                        val rowImgH = (estimateRowImageHeight(row, cellW, cardPad) * 0.68f).coerceAtMost(185f)
                        val rowCardH = rowImgH + cardPad * 2
                        val totalRowH = rowCardH + captionH

                        if (y + totalRowH > maxContentY) {
                            newPage()
                            y = 36f
                        }

                        row.forEachIndexed { colIdx, meta ->
                            val cellLeft = MARGIN + colIdx * (cellW + rowGap)
                            val cardRect = RectF(cellLeft, y, cellLeft + cellW, y + rowCardH)
                            canvas.drawRoundRect(cardRect, 8f, 8f, softBgPaint)

                            val bitmap = decodeScaledBitmap(meta.file, if (row.size == 1) 800 else 560)
                            if (bitmap != null) {
                                val innerMaxW = (cellW - cardPad * 2).coerceAtLeast(1f)
                                val innerMaxH = (rowCardH - cardPad * 2).coerceAtLeast(1f)
                                val scale = minOf(
                                    innerMaxW / bitmap.width.toFloat(),
                                    innerMaxH / bitmap.height.toFloat()
                                )
                                val drawW = bitmap.width * scale
                                val drawH = bitmap.height * scale
                                val imgLeft = cellLeft + (cellW - drawW) / 2f
                                val imgTop = y + (rowCardH - drawH) / 2f
                                val dstRect = RectF(imgLeft, imgTop, imgLeft + drawW, imgTop + drawH)
                                val clipPath = Path().apply {
                                    addRoundRect(dstRect, 5f, 5f, Path.Direction.CW)
                                }
                                canvas.save()
                                canvas.clipPath(clipPath)
                                canvas.drawBitmap(bitmap, null, dstRect, null)
                                canvas.restore()
                                bitmap.recycle()
                            }
                            canvas.drawRoundRect(cardRect, 8f, 8f, borderPaint)
                            canvas.drawText(
                                "Chầu ${idx + 1} - Ảnh ${meta.displayNumber}",
                                cellLeft + cellW / 2f,
                                cardRect.bottom + 9.5f,
                                captionPaint
                            )
                        }
                        y += totalRowH + rowSpacing
                    }
                }

                y += 18f
            }

            // --- Final Consolidated Settlement Summary Page ---
            newPage()
            y = 36f

            val finalHeaderRect = RectF(MARGIN, y, PAGE_W - MARGIN, y + 66f)
            val finalHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    finalHeaderRect.left, finalHeaderRect.top,
                    finalHeaderRect.right, finalHeaderRect.bottom,
                    COLOR_SECONDARY, COLOR_PRIMARY,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(finalHeaderRect, 14f, 14f, finalHeaderPaint)
            val fhTitle = Paint(titlePaint).apply { textSize = 17f }
            canvas.drawText("BẢNG TỔNG KẾT CÔNG NỢ CUỐI CÙNG", MARGIN + 18f, y + 29f, fhTitle)
            canvas.drawText(
                "Cân đối toàn bộ ${report.items.size} chầu • Tối giản còn ${report.transfers.size} lượt chuyển khoản",
                MARGIN + 18f,
                y + 50f,
                metaPaint
            )
            y = finalHeaderRect.bottom + 16f

            // 3 Summary KPI Cards
            val gap = 10f
            val cardW = (contentWidth - gap * 2) / 3f
            val cardH = 60f
            drawKpiCard(
                canvas,
                RectF(MARGIN, y, MARGIN + cardW, y + cardH),
                "TỔNG CHI TIÊU",
                BillSplitCalculator.formatCurrency(report.totalAmount),
                COLOR_BG_SOFT,
                COLOR_TEXT_PRIMARY
            )
            drawKpiCard(
                canvas,
                RectF(MARGIN + cardW + gap, y, MARGIN + cardW * 2 + gap, y + cardH),
                "SỐ CHẦU GỘP",
                "${report.items.size} hóa đơn",
                COLOR_SPONSOR_BG,
                COLOR_SPONSOR_TEXT
            )
            drawKpiCard(
                canvas,
                RectF(MARGIN + (cardW + gap) * 2, y, PAGE_W - MARGIN, y + cardH),
                "LƯỢT CHUYỂN KHOẢN",
                "${report.transfers.size} giao dịch",
                COLOR_OK_BG,
                COLOR_OK_TEXT
            )
            y += cardH + 20f

            if (report.missingPayerCount > 0) {
                val warnBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_SPONSOR_BG }
                val warnRect = RectF(MARGIN, y, PAGE_W - MARGIN, y + 32f)
                canvas.drawRoundRect(warnRect, 8f, 8f, warnBg)
                val warnText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = COLOR_SPONSOR_TEXT
                    textSize = 9.8f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                canvas.drawText(
                    "Lưu ý: Có ${report.missingPayerCount} hóa đơn chưa chọn người đã trả trước nên chưa cộng vào cột \"Đã ứng trả\".",
                    MARGIN + 12f,
                    y + 19.5f,
                    warnText
                )
                y += 42f
            }

            // Per-person Net Balance Table
            canvas.drawText("Bảng cân đối từng thành viên", MARGIN, y, sectionPaint)
            y += 10f

            val sumHeaderBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2F222B.toInt() }
            canvas.drawRoundRect(RectF(MARGIN, y, PAGE_W - MARGIN, y + 26f), 8f, 8f, sumHeaderBg)
            val shPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 10f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val shRight = Paint(shPaint).apply { textAlign = Paint.Align.RIGHT }
            val colPaidR = MARGIN + 275f
            val colOwedR = MARGIN + 395f
            val colNetR = PAGE_W - MARGIN - 12f
            canvas.drawText("Thành viên", MARGIN + 12f, y + 17f, shPaint)
            canvas.drawText("Đã ứng trả", colPaidR, y + 17f, shRight)
            canvas.drawText("Phải chịu", colOwedR, y + 17f, shRight)
            canvas.drawText("Chênh lệch", colNetR, y + 17f, shRight)
            y += 28f

            val sumRowH = 26f
            report.settlements.forEachIndexed { idx, s ->
                if (y + sumRowH > maxContentY) {
                    newPage()
                    y = 36f
                }
                if (idx % 2 == 1) {
                    canvas.drawRect(MARGIN, y, PAGE_W - MARGIN, y + sumRowH, rowAltPaint)
                }
                canvas.drawLine(MARGIN, y + sumRowH, PAGE_W - MARGIN, y + sumRowH, borderPaint)

                canvas.drawText(ellipsize(s.name, cellPaint, 155f), MARGIN + 12f, y + 17f, cellPaint)
                cellBoldRight.color = COLOR_TEXT_PRIMARY
                canvas.drawText(BillSplitCalculator.formatCurrency(s.totalPaid), colPaidR, y + 17f, cellBoldRight)
                canvas.drawText(BillSplitCalculator.formatCurrency(s.totalOwed), colOwedR, y + 17f, cellBoldRight)

                val netPrefix = when {
                    s.netBalance > 0L -> "+"
                    s.netBalance < 0L -> "-"
                    else -> ""
                }
                cellBoldRight.color = when {
                    s.netBalance > 0L -> COLOR_OK_TEXT
                    s.netBalance < 0L -> COLOR_PRIMARY
                    else -> COLOR_TEXT_SECONDARY
                }
                canvas.drawText(
                    "$netPrefix${BillSplitCalculator.formatCurrency(kotlin.math.abs(s.netBalance))}",
                    colNetR,
                    y + 17f,
                    cellBoldRight
                )
                y += sumRowH
            }

            y += 24f

            // Simplified Transfers Section ("Ai chuyển cho ai")
            canvas.drawText("Gợi ý chuyển khoản tối giản", MARGIN, y, sectionPaint)
            y += 12f

            if (report.transfers.isEmpty()) {
                val okRect = RectF(MARGIN, y, PAGE_W - MARGIN, y + 40f)
                canvas.drawRoundRect(okRect, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_OK_BG })
                val okTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = COLOR_OK_TEXT
                    textSize = 11f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val emptyMsg = if (report.missingPayerCount == report.items.size) {
                    "Chưa có hóa đơn nào gắn người ứng trả để tính chuyển khoản."
                } else {
                    "Mọi người đã cân bằng, không cần chuyển thêm tiền!"
                }
                canvas.drawText(emptyMsg, MARGIN + 14f, y + 24f, okTxt)
            } else {
                val transferH = 34f
                report.transfers.forEachIndexed { idx, t ->
                    if (y + transferH > maxContentY) {
                        newPage()
                        y = 36f
                    }
                    val cardRect = RectF(MARGIN, y, PAGE_W - MARGIN, y + transferH)
                    canvas.drawRoundRect(cardRect, 10f, 10f, tagBgPaint)
                    val labelTxt = "${idx + 1}.  ${t.fromName}  →  ${t.toName}"
                    val tPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = COLOR_TEXT_PRIMARY
                        textSize = 11.5f
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    }
                    canvas.drawText(ellipsize(labelTxt, tPaint, contentWidth - 135f), MARGIN + 14f, y + 21f, tPaint)

                    val amtPaint = Paint(cellBoldRight).apply {
                        color = COLOR_PRIMARY
                        textSize = 12.5f
                    }
                    canvas.drawText(
                        BillSplitCalculator.formatCurrency(t.amount),
                        PAGE_W - MARGIN - 14f,
                        y + 21f,
                        amtPaint
                    )
                    y += transferH + 8f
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

    private data class ImageMeta(
        val file: File,
        val displayNumber: Int,
        val width: Int,
        val height: Int
    ) {
        val ratio: Float get() = if (height > 0) width.toFloat() / height.toFloat() else 1f
        val isLandscape: Boolean get() = ratio > 1.15f
        val isPortrait: Boolean get() = ratio < 0.87f
    }

    private fun readImageMeta(file: File, displayNumber: Int): ImageMeta? {
        if (!file.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        return ImageMeta(file, displayNumber, bounds.outWidth, bounds.outHeight)
    }

    /**
     * Groups attached images into visually balanced rows:
     * - Landscape (e.g. 16:9): dedicated full-width row (1 image)
     * - Consecutive non-landscape (portrait 9:16 / square 1:1):
     *   - 1 -> [1]
     *   - 2 -> [2]
     *   - 3 -> [3] (if all portrait) or [2, 1] if mixed with square
     *   - 4 -> [2, 2]
     *   - 5 -> [3, 2]
     *   - 6+ -> packs into rows of 3 (portrait) or 2 (when square is present)
     */
    private fun buildImageRows(metas: List<ImageMeta>): List<List<ImageMeta>> {
        val rows = mutableListOf<List<ImageMeta>>()
        val buffer = mutableListOf<ImageMeta>()

        fun flushBuffer() {
            if (buffer.isEmpty()) return
            val allPortrait = buffer.all { it.isPortrait }
            var i = 0
            while (i < buffer.size) {
                val remaining = buffer.size - i
                val take = when {
                    remaining == 1 -> 1
                    remaining == 2 -> 2
                    remaining == 4 -> 2
                    allPortrait && remaining >= 3 -> 3
                    else -> 2
                }
                rows.add(buffer.subList(i, i + take).toList())
                i += take
            }
            buffer.clear()
        }

        metas.forEach { meta ->
            if (meta.isLandscape) {
                flushBuffer()
                rows.add(listOf(meta))
            } else {
                buffer.add(meta)
            }
        }
        flushBuffer()
        return rows
    }

    private fun estimateRowImageHeight(row: List<ImageMeta>, cellW: Float, cardPad: Float): Float {
        val innerMaxW = (cellW - cardPad * 2).coerceAtLeast(1f)
        val maxH = when {
            row.size == 1 && row.first().isLandscape -> 255f
            row.size == 1 -> 330f
            row.size == 2 -> 300f
            else -> 285f
        }
        return row.maxOf { meta ->
            val h = innerMaxW / meta.ratio
            h.coerceAtMost(maxH)
        }
    }

    private fun estimateRowHeight(
        row: List<ImageMeta>,
        contentWidth: Float,
        rowGap: Float,
        cardPad: Float,
        captionH: Float
    ): Float {
        val cellW = (contentWidth - rowGap * (row.size - 1)) / row.size
        return estimateRowImageHeight(row, cellW, cardPad) + cardPad * 2 + captionH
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
