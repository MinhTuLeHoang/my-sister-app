package com.minhtu.mysisterapp.storage

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.minhtu.mysisterapp.R
import com.minhtu.mysisterapp.theme.ThemeManager
import java.util.Locale

/**
 * Lightweight Canvas-drawn donut chart displaying the proportion of image storage
 * vs other app data (0 external chart dependencies).
 */
class StoragePieChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var imagePercent: Float = 0f
    private var centerText: String = "0 B"

    private val oval = RectF()

    private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.BUTT
        color = ContextCompat.getColor(context, R.color.brand_primary)
    }

    private val otherPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.BUTT
        color = ContextCompat.getColor(context, R.color.brand_secondary)
    }

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = ContextCompat.getColor(context, R.color.surface_search)
    }

    private val centerValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_primary)
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    private val centerLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_secondary)
        textAlign = Paint.Align.CENTER
    }

    fun setData(stats: AppStorageStats) {
        val activeTheme = ThemeManager.getActiveTheme(context)
        imagePaint.color = activeTheme.primaryColor
        otherPaint.color = activeTheme.secondaryColor
        imagePercent = stats.imagePercent.coerceIn(0f, 100f)
        centerText = StorageStatsHelper.formatSize(stats.totalBytes)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = minOf(width, height).toFloat()
        val strokeWidth = size * 0.17f
        imagePaint.strokeWidth = strokeWidth
        otherPaint.strokeWidth = strokeWidth
        trackPaint.strokeWidth = strokeWidth

        val pad = strokeWidth / 2f + 4f
        oval.set(
            (width - size) / 2f + pad,
            (height - size) / 2f + pad,
            (width + size) / 2f - pad,
            (height + size) / 2f - pad
        )

        val cx = width / 2f
        val cy = height / 2f

        // Empty track
        canvas.drawArc(oval, 0f, 360f, false, trackPaint)

        if (centerText != "0 B") {
            val imageSweep = (imagePercent / 100f) * 360f
            val otherSweep = 360f - imageSweep

            var startAngle = -90f
            if (imageSweep > 0f) {
                canvas.drawArc(oval, startAngle, imageSweep, false, imagePaint)
                startAngle += imageSweep
            }
            if (otherSweep > 0f) {
                canvas.drawArc(oval, startAngle, otherSweep, false, otherPaint)
            }
        }

        centerValuePaint.textSize = size * 0.135f
        centerLabelPaint.textSize = size * 0.085f
        canvas.drawText(centerText, cx, cy - size * 0.01f, centerValuePaint)
        canvas.drawText("Tổng cộng", cx, cy + size * 0.11f, centerLabelPaint)
    }

    companion object {
        fun formatPercent(pct: Float): String = String.format(Locale.US, "%.1f%%", pct)
    }
}
