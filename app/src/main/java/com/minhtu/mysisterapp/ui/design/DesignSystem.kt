package com.minhtu.mysisterapp.ui.design

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.View
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.textfield.TextInputLayout
import com.minhtu.mysisterapp.R
import com.minhtu.mysisterapp.theme.AppTheme
import com.minhtu.mysisterapp.theme.ThemeManager

/**
 * Reusable theme-aware Design System helpers for consistent inputs, containers,
 * buttons, and high-contrast tag chips across every theme.
 */
object DesignSystem {

    fun dp(context: Context, value: Float): Int =
        (value * context.resources.displayMetrics.density + 0.5f).toInt()

    fun roundedBox(
        context: Context,
        fillColor: Int,
        strokeColor: Int = Color.TRANSPARENT,
        strokeWidthDp: Float = 0f,
        cornerRadiusDp: Float = 12f
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(context, cornerRadiusDp).toFloat()
        setColor(fillColor)
        if (strokeWidthDp > 0f) {
            setStroke(dp(context, strokeWidthDp), strokeColor)
        }
    }

    fun applyNestedCard(
        view: View,
        theme: AppTheme = ThemeManager.getActiveTheme(view.context),
        fillColor: Int = theme.surfaceSoftColor,
        strokeColor: Int = theme.borderColor,
        cornerRadiusDp: Float = 16f
    ) {
        view.background = roundedBox(
            context = view.context,
            fillColor = fillColor,
            strokeColor = strokeColor,
            strokeWidthDp = 1f,
            cornerRadiusDp = cornerRadiusDp
        )
    }

    fun applySponsorCard(view: View) {
        val ctx = view.context
        view.background = roundedBox(
            context = ctx,
            fillColor = ContextCompat.getColor(ctx, R.color.status_warn_soft),
            strokeColor = Color.parseColor("#F0D7B0"),
            strokeWidthDp = 1f,
            cornerRadiusDp = 16f
        )
    }

    /**
     * Styles a circular avatar badge showing a person's 1-based index.
     */
    fun styleIndexAvatar(
        badge: android.widget.TextView,
        index: Int,
        bgColor: Int,
        textColor: Int = Color.WHITE
    ) {
        badge.text = index.toString()
        badge.setTextColor(textColor)
        badge.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(bgColor)
        }
    }

    fun styleTonalButton(button: MaterialButton, theme: AppTheme = ThemeManager.getActiveTheme(button.context)) {
        button.backgroundTintList = ColorStateList.valueOf(theme.primarySoftColor)
        button.setTextColor(theme.primaryColor)
        button.iconTint = ColorStateList.valueOf(theme.primaryColor)
        button.rippleColor = ColorStateList.valueOf(theme.primaryColor).withAlpha(32)
        button.cornerRadius = dp(button.context, 12f)
    }

    fun styleOutlinedButton(button: MaterialButton, theme: AppTheme = ThemeManager.getActiveTheme(button.context)) {
        button.strokeColor = ColorStateList.valueOf(theme.primaryColor)
        button.setTextColor(theme.primaryColor)
        button.iconTint = ColorStateList.valueOf(theme.primaryColor)
        button.rippleColor = ColorStateList.valueOf(theme.primaryColor).withAlpha(24)
        button.cornerRadius = dp(button.context, 14f)
    }

    fun styleTextInputLayout(layout: TextInputLayout, theme: AppTheme = ThemeManager.getActiveTheme(layout.context)) {
        val radius = dp(layout.context, 14f).toFloat()
        val hintColor = ContextCompat.getColor(layout.context, R.color.text_hint)
        layout.setBoxCornerRadii(radius, radius, radius, radius)
        val strokeStates = ColorStateList(
            arrayOf(
                intArrayOf(android.R.attr.state_focused),
                intArrayOf(-android.R.attr.state_enabled),
                intArrayOf()
            ),
            intArrayOf(
                theme.primaryColor,
                theme.borderColor,
                theme.borderColor
            )
        )
        layout.setBoxStrokeColorStateList(strokeStates)
        layout.hintTextColor = ColorStateList.valueOf(theme.primaryColor)
        layout.defaultHintTextColor = ColorStateList(
            arrayOf(
                intArrayOf(android.R.attr.state_focused),
                intArrayOf()
            ),
            intArrayOf(
                theme.primaryColor,
                hintColor
            )
        )
        layout.placeholderTextColor = ColorStateList.valueOf(hintColor)
        layout.editText?.setHintTextColor(hintColor)
    }

    /**
     * Recursively applies theme-consistent outline & soft hint colors to every TextInputLayout
     * under [root].
     */
    fun styleAllTextInputs(root: View, theme: AppTheme = ThemeManager.getActiveTheme(root.context)) {
        if (root is TextInputLayout) {
            styleTextInputLayout(root, theme)
            return
        }
        if (root is android.view.ViewGroup) {
            for (i in 0 until root.childCount) {
                styleAllTextInputs(root.getChildAt(i), theme)
            }
        }
    }

    /**
     * High-contrast reusable tag chip:
     * - Checked: solid active theme color background + crisp white bold text.
     * - Unchecked: pure white background + subtle theme border + secondary text.
     */
    fun createTagChip(
        context: Context,
        label: String,
        theme: AppTheme = ThemeManager.getActiveTheme(context),
        isChecked: Boolean,
        onCheckedChange: ((Boolean) -> Unit)? = null
    ): Chip {
        val checkedStates = arrayOf(
            intArrayOf(android.R.attr.state_checked),
            intArrayOf()
        )
        val bgColors = ColorStateList(
            checkedStates,
            intArrayOf(theme.primaryColor, Color.WHITE)
        )
        val textColors = ColorStateList(
            checkedStates,
            intArrayOf(Color.WHITE, ContextCompat.getColor(context, R.color.text_secondary))
        )
        val strokeColors = ColorStateList(
            checkedStates,
            intArrayOf(theme.primaryColor, theme.borderColor)
        )

        return Chip(context).apply {
            text = label
            isCheckable = true
            isCheckedIconVisible = false
            this.isChecked = isChecked
            chipBackgroundColor = bgColors
            setTextColor(textColors)
            chipStrokeColor = strokeColors
            chipStrokeWidth = dp(context, 1f).toFloat()
            chipCornerRadius = dp(context, 20f).toFloat()
            chipMinHeight = dp(context, 36f).toFloat()
            textStartPadding = dp(context, 10f).toFloat()
            textEndPadding = dp(context, 10f).toFloat()
            rippleColor = ColorStateList.valueOf(theme.primaryColor).withAlpha(28)
            elevation = 0f
            setEnsureMinTouchTargetSize(false)
            typeface = Typeface.create(typeface, if (isChecked) Typeface.BOLD else Typeface.NORMAL)

            setOnCheckedChangeListener { chip, checked ->
                chip.typeface = Typeface.create(Typeface.DEFAULT, if (checked) Typeface.BOLD else Typeface.NORMAL)
                onCheckedChange?.invoke(checked)
            }
        }
    }
}
