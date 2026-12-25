package com.minhtu.mysisterapp.theme

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable

/**
 * Renders each theme's pastel canvas with a crisp, repeating decorative pattern
 * inspired by `money-management-web` (`globals.css`):
 * - Cánh hoa hồng: hearts & falling petals
 * - Sương tím: crescent moons & tiny sparkles
 * - Trà sữa ấm: cute teddy bear silhouettes
 * - Tối giản: clean solid pastel canvas
 */
class ThemePatternDrawable(
    private val theme: AppTheme,
    private val density: Float
) : Drawable() {

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = theme.canvasColor
        style = Paint.Style.FILL
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = theme.patternColor
        style = Paint.Style.FILL
        alpha = 36 // ~14% opacity so text remains crisp and readable
    }

    private val softFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = theme.patternColor
        style = Paint.Style.FILL
        alpha = 26
    }

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = theme.patternColor
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 1.4f * density
        alpha = 40
    }

    private val tempPath = Path()
    private val tempRect = RectF()

    override fun draw(canvas: Canvas) {
        val b = bounds
        canvas.drawRect(b, bgPaint)

        if (theme.patternType == AppTheme.PatternType.NONE) return

        val tile = 132f * density
        var y = b.top.toFloat()
        while (y < b.bottom + tile) {
            var x = b.left.toFloat()
            while (x < b.right + tile) {
                canvas.save()
                canvas.translate(x, y)
                when (theme.patternType) {
                    AppTheme.PatternType.HEARTS_AND_PETALS -> drawHeartsAndPetals(canvas, density)
                    AppTheme.PatternType.MOONS_AND_STARS -> drawMoonsAndStars(canvas, density)
                    AppTheme.PatternType.TEDDY_BEARS -> drawTeddyBears(canvas, density)
                    AppTheme.PatternType.NONE -> Unit
                }
                canvas.restore()
                x += tile
            }
            y += tile
        }
    }

    private fun drawHeartsAndPetals(canvas: Canvas, d: Float) {
        drawHeart(canvas, 34f * d, 28f * d, 9f * d)
        drawHeart(canvas, 96f * d, 96f * d, 7.2f * d)

        // Floating petals
        canvas.save()
        canvas.translate(98f * d, 30f * d)
        canvas.rotate(-28f)
        tempRect.set(-6f * d, -3.2f * d, 6f * d, 3.2f * d)
        canvas.drawOval(tempRect, fillPaint)
        canvas.restore()

        canvas.save()
        canvas.translate(108f * d, 38f * d)
        canvas.rotate(24f)
        tempRect.set(-5.2f * d, -3f * d, 5.2f * d, 3f * d)
        canvas.drawOval(tempRect, softFillPaint)
        canvas.restore()

        canvas.save()
        canvas.translate(30f * d, 96f * d)
        canvas.rotate(20f)
        tempRect.set(-5.8f * d, -3.2f * d, 5.8f * d, 3.2f * d)
        canvas.drawOval(tempRect, fillPaint)
        canvas.restore()

        // Tiny pollen dots
        canvas.drawCircle(64f * d, 62f * d, 2.1f * d, fillPaint)
        canvas.drawCircle(42f * d, 108f * d, 1.8f * d, softFillPaint)
    }

    private fun drawHeart(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        tempPath.reset()
        tempPath.moveTo(cx, cy + s * 0.7f)
        tempPath.cubicTo(
            cx - s * 1.2f, cy - s * 0.1f,
            cx - s * 0.9f, cy - s * 1.0f,
            cx, cy - s * 0.35f
        )
        tempPath.cubicTo(
            cx + s * 0.9f, cy - s * 1.0f,
            cx + s * 1.2f, cy - s * 0.1f,
            cx, cy + s * 0.7f
        )
        tempPath.close()
        canvas.drawPath(tempPath, fillPaint)
    }

    private fun drawMoonsAndStars(canvas: Canvas, d: Float) {
        // Crescent moon
        canvas.save()
        canvas.translate(32f * d, 30f * d)
        canvas.rotate(-18f)
        val outer = Path().apply { addCircle(0f, 0f, 9f * d, Path.Direction.CW) }
        val inner = Path().apply { addCircle(3.8f * d, -2.5f * d, 7.6f * d, Path.Direction.CW) }
        outer.op(inner, Path.Op.DIFFERENCE)
        canvas.drawPath(outer, fillPaint)
        canvas.restore()

        // 4-point sparkles
        drawSparkle(canvas, 96f * d, 32f * d, 7.5f * d)
        drawSparkle(canvas, 34f * d, 98f * d, 6.2f * d)
        drawSparkle(canvas, 98f * d, 92f * d, 5.5f * d)

        // Tiny star dots
        canvas.drawCircle(60f * d, 64f * d, 2.0f * d, fillPaint)
        canvas.drawCircle(76f * d, 112f * d, 1.8f * d, softFillPaint)
    }

    private fun drawSparkle(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        val inner = r * 0.28f
        tempPath.reset()
        tempPath.moveTo(cx, cy - r)
        tempPath.lineTo(cx + inner, cy - inner)
        tempPath.lineTo(cx + r, cy)
        tempPath.lineTo(cx + inner, cy + inner)
        tempPath.lineTo(cx, cy + r)
        tempPath.lineTo(cx - inner, cy + inner)
        tempPath.lineTo(cx - r, cy)
        tempPath.lineTo(cx - inner, cy - inner)
        tempPath.close()
        canvas.drawPath(tempPath, fillPaint)
    }

    private fun drawTeddyBears(canvas: Canvas, d: Float) {
        drawTeddy(canvas, 34f * d, 34f * d, 1.0f * d, -10f)
        drawTeddy(canvas, 96f * d, 94f * d, 0.88f * d, 12f)

        canvas.drawCircle(100f * d, 30f * d, 2.0f * d, fillPaint)
        canvas.drawCircle(34f * d, 102f * d, 1.9f * d, softFillPaint)
        canvas.drawCircle(64f * d, 66f * d, 1.6f * d, softFillPaint)
    }

    private fun drawTeddy(canvas: Canvas, cx: Float, cy: Float, s: Float, degrees: Float) {
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(degrees)

        // Ears
        canvas.drawCircle(-8.5f * s, -8.5f * s, 4.2f * s, softFillPaint)
        canvas.drawCircle(-8.5f * s, -8.5f * s, 4.2f * s, strokePaint)
        canvas.drawCircle(8.5f * s, -8.5f * s, 4.2f * s, softFillPaint)
        canvas.drawCircle(8.5f * s, -8.5f * s, 4.2f * s, strokePaint)

        // Head
        tempRect.set(-10.5f * s, -9f * s, 10.5f * s, 9.5f * s)
        canvas.drawOval(tempRect, softFillPaint)
        canvas.drawOval(tempRect, strokePaint)

        // Eyes
        canvas.drawCircle(-3.6f * s, -1.2f * s, 1.2f * s, fillPaint)
        canvas.drawCircle(3.6f * s, -1.2f * s, 1.2f * s, fillPaint)

        // Snout & nose
        tempRect.set(-3.2f * s, 1.2f * s, 3.2f * s, 5.5f * s)
        canvas.drawOval(tempRect, fillPaint)
        canvas.drawCircle(0f, 2.6f * s, 1.0f * s, strokePaint)

        canvas.restore()
    }

    override fun setAlpha(alpha: Int) {
        bgPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        bgPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
