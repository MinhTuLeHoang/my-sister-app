package com.minhtu.mysisterapp.ui.design

import android.content.Context
import android.graphics.Color
import android.util.AttributeSet
import android.view.Gravity
import androidx.appcompat.widget.AppCompatEditText
import androidx.core.content.ContextCompat
import com.minhtu.mysisterapp.R
import com.minhtu.mysisterapp.theme.AppTheme
import com.minhtu.mysisterapp.theme.ThemeManager

/**
 * Reusable theme-synced text/number input field.
 * Automatically renders a crisp rounded white box with a subtle theme border
 * that highlights with the active theme's primary color on focus.
 */
class DsInputField @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = androidx.appcompat.R.attr.editTextStyle
) : AppCompatEditText(context, attrs, defStyleAttr) {

    private var theme: AppTheme = ThemeManager.getActiveTheme(context)
    private var externalFocusListener: OnFocusChangeListener? = null

    init {
        setTextColor(ContextCompat.getColor(context, R.color.text_primary))
        setHintTextColor(ContextCompat.getColor(context, R.color.text_hint))
        gravity = gravity or Gravity.CENTER_VERTICAL
        val padH = DesignSystem.dp(context, 12f)
        val padV = DesignSystem.dp(context, 6f)
        if (paddingLeft == 0 && paddingRight == 0) {
            setPadding(padH, padV, padH, padV)
        }
        minHeight = DesignSystem.dp(context, 40f)
        applyBorder(hasFocus())

        super.setOnFocusChangeListener { v, hasFocus ->
            applyBorder(hasFocus)
            externalFocusListener?.onFocusChange(v, hasFocus)
        }
    }

    override fun setOnFocusChangeListener(l: OnFocusChangeListener?) {
        externalFocusListener = l
    }

    fun applyTheme(appTheme: AppTheme) {
        theme = appTheme
        applyBorder(hasFocus())
    }

    private fun applyBorder(focused: Boolean) {
        background = DesignSystem.roundedBox(
            context = context,
            fillColor = Color.WHITE,
            strokeColor = if (focused) theme.primaryColor else theme.borderColor,
            strokeWidthDp = if (focused) 1.6f else 1f,
            cornerRadiusDp = 12f
        )
    }
}
